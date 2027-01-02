package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import io.dataease.ai.dao.entity.CoreAiIllustration;
import io.dataease.ai.dao.repository.CoreAiIllustrationRepository;
import io.dataease.ai.dao.repository.CoreAiSettingRepository;
import io.dataease.api.ai.conversation.AiVisualizationDtos.ArtDetails;
import io.dataease.api.ai.conversation.AiVisualizationDtos.DesignAsset;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Illustration;
import io.dataease.utils.ImageContentGuard;
import jakarta.annotation.Resource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Historical materials are read only. Recipes for newly issued canvas resources
 * are held briefly for local redraw; saved canvases depend only on the image. */
@Service
public class IllustrationArchive {
    private static final Logger LOG = LoggerFactory.getLogger(IllustrationArchive.class);
    private static final ObjectMapper JSON = new ObjectMapper();
    private final CoreAiIllustrationRepository records;
    private final CoreAiSettingRepository settings;
    @Resource
    private CanvasArtwork canvas;
    @Autowired(required = false)
    private CanvasImageSource imageSource;
    private final Cache<DesignAsset, Drawing> recent = CacheBuilder.newBuilder()
            .maximumSize(512).expireAfterAccess(6, TimeUnit.HOURS).build();
    private final Cache<DesignAsset, ArtDetails> credits = CacheBuilder.newBuilder()
            .maximumSize(256).expireAfterAccess(6, TimeUnit.HOURS).build();

    public IllustrationArchive(CoreAiIllustrationRepository records, CoreAiSettingRepository settings) {
        this.records = records;
        this.settings = settings;
    }

    boolean online() {
        return Boolean.TRUE.equals(settings.onlineMaterialsEnabled());
    }

    private static Long id(DesignAsset asset) {
        return VisualizationCatalog.id(asset.reference().substring("material://".length()));
    }

    boolean exists(DesignAsset asset) {
        return canvas.exists(asset);
    }

    DesignAsset create(String label, Drawing drawing) {
        if (imageSource != null && drawing.spec().description() != null && !drawing.spec().description().isBlank()) {
            try {
                var image = imageSource.take(drawing.brief(label)).orElse(null);
                if (image != null && image.encoding() != null && image.content() != null
                        && image.content().length > 0 && image.content().length <= ImageContentGuard.maxBytes()) {
                    String extension = image.encoding() == CanvasImageSource.Encoding.PNG ? "png" : "jpg";
                    // Raster pictures have no independent SVG layers. Do not offer
                    // local layer editing or persist an unrelated vector recipe.
                    return canvas.save(label, drawing.format(), extension, image.content());
                }
            } catch (RuntimeException unavailable) {
                LOG.warn("Using the validated vector drawing ({})", unavailable.getClass().getSimpleName());
            }
        }
        return vector(label, drawing);
    }

    // A partial redraw must preserve the existing vector layers and composition.
    DesignAsset vector(String label, Drawing drawing) {
        var asset = canvas.save(label, drawing.format(), "svg", drawing.render());
        recent.put(asset, drawing);
        return asset;
    }

    DesignAsset reviewed(String label, ReviewedImageSource source, IllustrationSvg.Format format, byte[] bytes) {
        if (!online()) throw new IllegalStateException("Online imports disabled");
        var asset = canvas.save(label, format, "jpg", bytes);
        credits.put(asset, new ArtDetails(source.page, ReviewedImageSource.LICENSE, source.creator, null, null));
        return asset;
    }

    record Drawing(IllustrationSpec spec, IllustrationSvg.Format format, boolean dark, long seed, Double aspect) {
        Drawing(IllustrationSpec spec, IllustrationSvg.Format format, boolean dark, long seed) {
            this(spec, format, dark, seed, null);
        }

        CanvasImageSource.Brief brief(String label) {
            int width = switch (format) {
                case PANORAMA, SCENE, BANNER -> 1920;
                case PICTURE, BACKGROUND, PANEL -> 1280;
            };
            int height = switch (format) {
                case PANORAMA, BACKGROUND, PANEL -> 480;
                case PICTURE -> aspect != null ? (int) Math.round(width / aspect) : spec.painted() ? 640 : 480;
                case SCENE -> 1080;
                case BANNER -> 160;
            };
            int quiet = switch (format) {
                case PANORAMA -> 34;
                case BANNER -> 56;
                case BACKGROUND -> 48;
                default -> 0;
            };
            return new CanvasImageSource.Brief(label, spec.description(), spec.scene(),
                    format.placement(), width, height, quiet, dark,
                    List.of(spec.ink(), spec.light()));
        }

        byte[] render() {
            return IllustrationSvg.draw(spec, format, dark, seed, aspect);
        }

        Drawing redraw(String region, IllustrationSpec patch) {
            var changed = spec.redraw(region, patch);
            return changed == null ? null : new Drawing(changed, format, dark, seed, aspect);
        }
    }

    private static Drawing read(CoreAiIllustration row) {
        if (row.getDrawing() == null) return null;
        try {
            return JSON.readValue(row.getDrawing(), Drawing.class);
        } catch (JsonProcessingException unknownVersion) {
            return null;
        }
    }

    @Transactional(readOnly = true)
    public Drawing drawing(DesignAsset material) {
        if (CanvasArtwork.generated(material)) return recent.getIfPresent(material);
        return records.findById(id(material)).map(IllustrationArchive::read).orElse(null);
    }

    @Transactional(readOnly = true)
    public Illustration describe(Illustration offer) {
        var result = new LinkedHashMap<String, ArtDetails>();
        for (var asset : offer.choices()) {
            Drawing recipe;
            ArtDetails entry;
            if (CanvasArtwork.generated(asset)) {
                recipe = recent.getIfPresent(asset);
                entry = credits.getIfPresent(asset);
            } else {
                var row = records.findById(id(asset)).orElse(null);
                if (row == null) continue;
                recipe = read(row);
                entry = row.getSourceUrl() == null ? null
                        : new ArtDetails(row.getSourceUrl(), row.getLicense(), row.getCreator(), null, null);
            }
            if (recipe != null) entry = new ArtDetails(null, null, null,
                    List.of(recipe.spec.ink(), recipe.spec.light()), recipe.spec.regions());
            if (entry != null) result.put(asset.reference(), entry);
        }
        return new Illustration(offer.placement(), offer.targetId(), offer.scene(), offer.dark(),
                offer.generated(), offer.choices(), offer.choice(), result);
    }
}

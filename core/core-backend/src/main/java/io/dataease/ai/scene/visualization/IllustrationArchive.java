package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.ai.dao.entity.CoreAiIllustration;
import io.dataease.ai.dao.repository.CoreAiIllustrationRepository;
import io.dataease.ai.dao.repository.CoreAiSettingRepository;
import io.dataease.api.ai.conversation.AiVisualizationDtos.ArtDetails;
import io.dataease.api.ai.conversation.AiVisualizationDtos.DesignAsset;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Illustration;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.Supplier;

/** Read only after re-resolving the requested material inside the current resource. */
@Service
public class IllustrationArchive {
    private static final ObjectMapper JSON = new ObjectMapper();
    private final CoreAiIllustrationRepository records;
    private final CoreAiSettingRepository settings;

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

    @Transactional
    public DesignAsset record(Supplier<DesignAsset> upload, Drawing drawing, ReviewedImageSource source) {
        var data = new CoreAiIllustration();
        if (source != null) {
            // Check again after the download. Revocation also stops a pending import.
            if (!online()) throw new IllegalStateException("Online material imports disabled");
            data.setSourceUrl(source.page);
            data.setCreator(source.creator);
            data.setLicense(ReviewedImageSource.LICENSE);
        } else {
            try {
                data.setDrawing(JSON.writeValueAsString(drawing));
            } catch (JsonProcessingException invalid) {
                throw new IllegalStateException("Cannot persist the illustration", invalid);
            }
        }
        var asset = upload.get();
        data.setMaterialId(id(asset));
        records.saveAndFlush(data);
        return asset;
    }

    record Drawing(IllustrationSpec spec, IllustrationSvg.Format format, boolean dark, long seed) {
        byte[] render() {
            return IllustrationSvg.draw(spec, format, dark, seed);
        }

        Drawing redraw(String region, IllustrationSpec patch) {
            var changed = spec.redraw(region, patch);
            return changed == null ? null : new Drawing(changed, format, dark, seed);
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
        return records.findById(id(material)).map(IllustrationArchive::read).orElse(null);
    }

    // Only rank references already resolved by the current editor. Prefer the chosen
    // colorway, then offer a distinct silhouette before close variants of the first.
    @Transactional(readOnly = true)
    public List<DesignAsset> rank(List<DesignAsset> assets, List<String> colors, boolean matchReference) {
        if (assets.isEmpty()) return List.of();
        var drawings = new HashMap<Long, IllustrationSpec>();
        for (var row : records.findAllById(assets.stream().map(IllustrationArchive::id).toList())) {
            var drawing = read(row);
            if (drawing != null) drawings.put(row.getMaterialId(), drawing.spec());
        }
        var order = new ArrayList<>(assets);
        if (colors != null && !colors.isEmpty()) {
            order.sort(Comparator.comparingInt(a -> distance(drawings.get(id(a)), colors)));
            // Avoid replacing an explicit reference by an unrelated illustration.
            if (matchReference && distance(drawings.get(id(order.getFirst())), colors) > 48 * 48) return List.of();
        }
        var leading = new ArrayList<DesignAsset>();
        var similar = new ArrayList<DesignAsset>();
        var seen = new HashSet<List<?>>();
        for (var asset : order) {
            var drawing = drawings.get(id(asset));
            if (drawing == null || seen.add(List.of(drawing.ink(), drawing.focus(), drawing.mirror(),
                    drawing.shapes(), drawing.features().stream().filter(f -> !"sky".equals(IllustrationSpec.layer(f))).toList())))
                leading.add(asset);
            else similar.add(asset);
        }
        leading.addAll(similar);
        return List.copyOf(leading);
    }

    private static int distance(IllustrationSpec drawing, List<String> colors) {
        if (drawing == null) return Integer.MAX_VALUE;
        int score = 0;
        for (var color : List.of(drawing.ink(), drawing.light())) {
            int a = Integer.parseInt(color.substring(1), 16);
            int nearest = Integer.MAX_VALUE;
            for (var reference : colors) {
                int b = Integer.parseInt(reference.substring(1), 16);
                int diff = 0;
                for (int bit = 0; bit < 24; bit += 8) {
                    int delta = ((a >> bit) & 255) - ((b >> bit) & 255);
                    diff += delta * delta;
                }
                nearest = Math.min(nearest, diff);
            }
            score = Math.max(score, nearest);
        }
        return score;
    }

    @Transactional(readOnly = true)
    public Illustration describe(Illustration offer) {
        var result = new LinkedHashMap<String, ArtDetails>();
        for (var row : records.findAllById(offer.choices().stream().map(IllustrationArchive::id).toList())) {
            var drawing = read(row);
            var key = "material://" + row.getMaterialId();
            if (drawing != null) {
                result.put(key, new ArtDetails(null, null, null, List.of(drawing.spec.ink(), drawing.spec.light()),
                        List.of("sky", "subject", "foreground")));
            } else if (row.getSourceUrl() != null) {
                result.put(key, new ArtDetails(row.getSourceUrl(), row.getLicense(), row.getCreator(), null, null));
            }
        }
        return new Illustration(offer.placement(), offer.targetId(), offer.scene(), offer.dark(),
                offer.generated(), offer.choices(), offer.choice(), result);
    }
}

package io.dataease.ai.scene.visualization;

import io.dataease.api.ai.conversation.AiVisualizationDtos.DesignAsset;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Illustration;
import io.dataease.api.material.MaterialApi;
import io.dataease.i18n.Translator;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import static io.dataease.ai.scene.visualization.IllustrationSvg.Format;

/** A material lookup is only for an explicit existing name. New work uses canvas resources. */
final class IllustrationLibrary {
    private final MaterialApi api;
    private final String resource;
    private final String type;
    private final boolean folder;
    private IllustrationArchive archive;

    private IllustrationLibrary(MaterialApi api, String resource, String type, boolean folder) {
        this.api = api;
        this.resource = resource;
        this.type = type;
        this.folder = folder;
    }

    static IllustrationLibrary open(MaterialApi api, String resource, String type, boolean folder) {
        return new IllustrationLibrary(api, resource, type, folder);
    }

    IllustrationLibrary withArchive(IllustrationArchive store) {
        archive = store;
        return this;
    }

    Illustration describe(Illustration offer) {
        return archive == null ? offer : archive.describe(offer);
    }

    boolean online() {
        return archive != null && archive.online();
    }

    boolean available(DesignAsset asset) {
        if (CanvasArtwork.generated(asset)) return archive != null && archive.exists(asset);
        return asset.equals(named(asset.materialName()));
    }

    IllustrationArchive.Drawing original(DesignAsset asset) {
        return archive != null && available(asset) ? archive.drawing(asset) : null;
    }

    private DesignAsset named(String name) {
        return new DesignAsset(name, NativeMaterialSelection.find(api, resource, type, name, folder));
    }

    Illustration reuse(String name, String placement, String target, String hint, boolean dark) {
        var asset = named(name);
        var original = archive == null ? null : archive.drawing(asset);
        String scene = IllustrationSpec.SCENES.contains(hint) ? hint : "geometry";
        if (original != null) {
            scene = original.spec().scene();
            dark = original.dark();
        }
        return new Illustration(placement, target, scene, dark, false, List.of(asset), 1);
    }

    DesignAsset store(IllustrationSpec drawing, Format format, boolean dark, String keyword, Double aspect) {
        var recipe = new IllustrationArchive.Drawing(drawing.defaults(dark), format, dark,
                ThreadLocalRandom.current().nextLong(), aspect);
        return archive.create(label(recipe, keyword), recipe);
    }

    DesignAsset redraw(IllustrationArchive.Drawing recipe, String keyword) {
        return archive.vector(label(recipe, keyword), recipe);
    }

    private static String label(IllustrationArchive.Drawing recipe, String keyword) {
        return keyword != null && !keyword.isBlank() && keyword.length() <= 32
                && keyword.chars().noneMatch(Character::isISOControl)
                ? keyword.strip() : Translator.get("i18n_ai_art_" + recipe.spec().scene());
    }

    DesignAsset reviewed(ReviewedImageSource source, Format format) throws Exception {
        if (source == null || !online()) return null;
        return archive.reviewed(Translator.get("i18n_ai_art_" + source.scene), source, format, source.fetch());
    }
}

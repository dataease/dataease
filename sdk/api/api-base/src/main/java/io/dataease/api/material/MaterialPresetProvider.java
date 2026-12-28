package io.dataease.api.material;

import java.util.List;

/**
 * Bundled, immutable SVG pictures contributed at startup. Each category and image has a
 * stable, globally allocated id. An updated drawing must be published with a new id.
 * No request data, customer names, or model output may be used in this catalogue.
 */
public interface MaterialPresetProvider {
    long categoryId();

    String categoryNameKey();

    List<Picture> pictures();

    record Picture(long id, String nameKey, String svg) { }
}

package io.dataease.ai.scene.visualization;

import java.util.List;
import java.util.Optional;

/**
 * Optional delivery boundary for a future image model. A provider must resolve
 * only the current authorised invocation's completed result, never perform remote
 * work here. Model selection, audit and cancellation belong to the AI runtime.
 * No provider is registered by default. The local vector renderer is always available.
 */
public interface CanvasImageSource {
    record Brief(String subject, String description, String scene, String placement,
                 int width, int height, int quietLeftPercent, boolean dark, List<String> palette) { }

    enum Encoding { PNG, JPEG }

    /** Original image bytes only. The model cannot supply a resource path or executable SVG. */
    record Image(Encoding encoding, byte[] content) { }

    Optional<Image> take(Brief brief);
}

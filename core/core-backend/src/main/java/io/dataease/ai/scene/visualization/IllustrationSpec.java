package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * A drawing, never an SVG document from the model. All geometry is bounded and
 * independent of the author's data. Custom shapes share a 200 by 100 artboard.
 */
record IllustrationSpec(String scene, String ink, String light, int focus, int density,
                        List<Feature> features, List<IllustrationShape> shapes, boolean mirror, String paper) {
    static final Set<String> SCENES = Set.of("city", "landscape", "harbor", "energy", "flow", "geometry", "orbit", "custom");
    private static final Set<String> FEATURES = Set.of("sun", "moon", "birds", "sail", "liner", "crane",
            "bridge", "tower", "spire", "pavilion", "turbine", "pine", "rings", "stars", "orb", "cloud", "balloon", "solar", "beacon");
    record Feature(String kind, int x, int size) { }

    static IllustrationSpec read(JsonNode node, String fallback, boolean dark) {
        String scene = node.path("scene").asText("");
        if (!SCENES.contains(scene)) scene = fallback;
        if (scene == null || !SCENES.contains(scene)) return null;
        var features = new ArrayList<Feature>();
        for (var entry : node.path("features")) {
            if (features.size() == 7) break;
            String kind = entry.path(0).asText("");
            if (FEATURES.contains(kind)) features.add(new Feature(kind,
                    bounded(entry.path(1), 2, 98, 64), bounded(entry.path(2), 30, 105, 85)));
        }
        var layers = node.path("shapes");
        var shapes = "custom".equals(scene) ? IllustrationShape.subject(layers) : IllustrationShape.read(layers);
        if ("custom".equals(scene) && shapes.isEmpty()) return null;
        return new IllustrationSpec(scene, color(node.path("ink"), dark ? "#2784de" : "#128f86"),
                color(node.path("light"), dark ? "#57efff" : "#f7aa55"),
                bounded(node.path("focus"), 28, 84, 66), bounded(node.path("density"), 15, 90, 65),
                List.copyOf(features), shapes, false, "custom".equals(scene) ? color(node.path("paper"), null) : null);
    }

    static IllustrationSpec readPatch(JsonNode node, String region, boolean dark) {
        // A layer-only request does not have to resupply a custom subject's geometry.
        if (("sky".equals(region) || "foreground".equals(region)) && node.isObject()) {
            var layer = JsonNodeFactory.instance.objectNode();
            layer.set("features", node.path("features"));
            return read(layer, "flow", dark);
        }
        return read(node, "flow", dark);
    }

    static String layer(Feature feature) {
        return switch (feature.kind()) {
            case "sun", "moon", "birds", "stars", "cloud" -> "sky";
            case "liner", "sail", "pine", "solar" -> "foreground";
            default -> "subject";
        };
    }

    IllustrationSpec defaults(boolean night) {
        if (!features.isEmpty() || !Set.of("city", "harbor", "energy", "landscape").contains(scene)) return this;
        var defaults = new ArrayList<Feature>();
        defaults.add(new Feature(night ? "moon" : "sun", 39, 84));
        defaults.addAll(switch (scene) {
            case "city" -> List.of(new Feature("tower", focus, 105), new Feature("bridge", 83, 77));
            case "harbor" -> List.of(new Feature("crane", focus, 75), new Feature("liner", 39, 68));
            case "energy" -> List.of(new Feature("turbine", focus, 88), new Feature("turbine", 21, 55));
            default -> List.of(new Feature("birds", 52, 67), new Feature("sail", 80, 68));
        });
        return new IllustrationSpec(scene, ink, light, focus, density, List.copyOf(defaults), shapes, mirror, paper);
    }

    // Change one logical painting layer. Keep every other outline, position, color and seed.
    IllustrationSpec redraw(String region, IllustrationSpec patch) {
        if (patch == null || !Set.of("sky", "subject", "foreground").contains(region)) return null;
        var added = patch.features.stream().filter(f -> layer(f).equals(region)).toList();
        boolean subject = "subject".equals(region);
        if (added.isEmpty() && (!subject || patch.shapes.isEmpty())) return null;
        var retained = new ArrayList<>(features.stream().filter(f -> !layer(f).equals(region)).toList());
        int room = 12 - retained.size();
        if (room < 1 && !added.isEmpty()) return null;
        retained.addAll(added.subList(0, Math.min(room, added.size())));
        var updated = new IllustrationSpec(scene, ink, light, focus, density, List.copyOf(retained),
                subject ? patch.shapes : shapes, !subject && mirror, paper);
        if (features.stream().filter(f -> layer(f).equals(region)).toList().equals(added)
                && shapes.equals(updated.shapes) && mirror == updated.mirror) return null;
        return updated;
    }

    // An unprovided alternative still needs a different silhouette, not just different stars or windows.
    IllustrationSpec alternate(JsonNode request, boolean dark) {
        var other = request.isObject() ? read(request, scene, dark) : null;
        if (request.isArray() && !"custom".equals(scene)) {
            var variant = JsonNodeFactory.instance.objectNode();
            variant.set("features", request);
            other = read(variant, scene, dark);
        }
        if (other != null && !other.scene.equals(scene)) other = null;
        var details = other == null ? List.<Feature>of() : other.features;
        if (details.isEmpty() || details.equals(features)) {
            details = features.stream().map(f -> new Feature(f.kind, 100 - f.x,
                    f.size < 76 ? f.size + 21 : f.size - 17)).toList();
        }
        boolean reflect = other == null || other.shapes.isEmpty() || other.shapes.equals(shapes);
        return new IllustrationSpec(scene, ink, light, focus >= 56 ? 36 : 74, density > 55 ? 40 : 78,
                details, reflect ? shapes : other.shapes, reflect, paper);
    }

    private static int bounded(JsonNode node, int min, int max, int fallback) {
        return node.isNumber() && node.canConvertToInt() ? Math.clamp(node.intValue(), min, max) : fallback;
    }

    static String color(JsonNode node, String fallback) {
        String color = node.asText("");
        if (color.matches("[a-fA-F0-9]{6}")) return "#" + color;
        return color.matches("#[a-fA-F0-9]{6}") ? color : fallback;
    }
}

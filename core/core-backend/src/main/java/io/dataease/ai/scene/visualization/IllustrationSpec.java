package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * A drawing, never an SVG document from the model. All geometry is bounded and
 * independent of the author's data. Custom shapes share a 200 by 100 artboard.
 */
record IllustrationSpec(String scene, String ink, String light, int focus, int density,
                        List<Feature> features, List<IllustrationShape> shapes, boolean mirror, String paper,
                        List<Landmark> landmarks, String description) {
    // Jackson also reads historical recipes without these optional fields.
    IllustrationSpec {
        landmarks = landmarks == null ? List.of() : List.copyOf(landmarks);
    }

    record Landmark(String profile, int x, int height, int width, String light) {
        private static final Set<String> PROFILES = Set.of("mast", "twist", "frame", "steps", "glass", "dome", "needle", "arch");

        static List<Landmark> read(JsonNode nodes, String light) {
            if (!nodes.isArray() || nodes.size() > 12) return List.of();
            var landmarks = new ArrayList<Landmark>();
            for (var entry : nodes) {
                // Reuse the tower/spire vocabulary of features in a landmark array as well.
                String profile = switch (entry.path(0).asText("")) {
                    case "tower" -> "mast";
                    case "spire" -> "needle";
                    default -> entry.path(0).asText("");
                };
                if (!PROFILES.contains(profile) || !entry.path(1).isNumber() || !entry.path(2).isNumber()) continue;
                landmarks.add(new Landmark(profile, bounded(entry.path(1), 4, 96, 50),
                        bounded(entry.path(2), 15, 100, 75), bounded(entry.path(3), 6, 48, 14),
                        color(entry.path(4), light)));
            }
            return List.copyOf(landmarks);
        }
    }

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
        var layers = IllustrationShape.rows(node);
        if (layers == null) return null;
        String ink = color(node.path("ink"), dark ? "#2784de" : "#128f86");
        var shapes = IllustrationShape.subject(layers, ink);
        if ("custom".equals(scene) && shapes.isEmpty()) return null;
        String description = node.path("description").asText("").strip();
        if (description.length() > 600 || description.chars().anyMatch(Character::isISOControl)) description = "";
        var skyline = Landmark.read(node.path("landmarks"), color(node.path("light"), "#75dcff"));
        return new IllustrationSpec(scene, ink,
                color(node.path("light"), dark ? "#57efff" : "#f7aa55"),
                bounded(node.path("focus"), 28, 84, 66), bounded(node.path("density"), 15, 90, 65),
                List.copyOf(features), shapes, false, "custom".equals(scene) ? color(node.path("paper"), null) : null, skyline, description);
    }

    static void validateLayers(JsonNode drawing, IllustrationSpec parsed) {
        if (parsed == null)
            throw new InvalidAnswer(
                    "请重新画出完整的 layers 或 shapes。路径只用 200×100 内的绝对指令 M L H V C Q S T Z。圆及椭圆用 [中心x,中心y,水平半径,垂直半径]，勿用旋转圆弧。");
        if (drawing.hasNonNull("landmarks") && (!drawing.path("landmarks").isArray()
                || parsed.landmarks.size() != drawing.path("landmarks").size()))
            throw new InvalidAnswer(
                    "建筑轮廓不完整。请用 [轮廓名,横向百分比,高度,宽度,灯光色] 数组，检查所有标志建筑。");
        if (!completeShapes(drawing, parsed))
            throw new InvalidAnswer(
                    "存在不完整的轮廓，请检查绝对路径，不能丢失关键图层。");
    }

    // Shape parsing is atomic. One nested group can expand into several outlines.
    private static boolean completeShapes(JsonNode drawing, IllustrationSpec parsed) {
        if (!drawing.hasNonNull("shapes") && !drawing.hasNonNull("layers")) return true;
        var rows = IllustrationShape.rows(drawing);
        return rows != null && rows.isArray() && (rows.isEmpty() || !parsed.shapes.isEmpty());
    }

    static IllustrationSpec readPatch(JsonNode node, String region, boolean dark) {
        // A layer-only request does not have to resupply a custom subject's geometry.
        if (!node.isObject()) return null;
        var layer = JsonNodeFactory.instance.objectNode();
        layer.set("features", node.path("features"));
        if (node.hasNonNull("layers")) {
            var groups = node.path("layers");
            if (!groups.isObject() || !groups.has(region)) return null;
            layer.set("shapes", groups.path(region));
        } else if (node.hasNonNull("shapes")) layer.set("shapes", node.path("shapes"));
        if ("sky".equals(region) && layer.hasNonNull("shapes") && !IllustrationShape.inSky(layer.get("shapes")))
            return null;
        if ("subject".equals(region)) {
            layer.set("landmarks", node.path("landmarks"));
            layer.set("description", node.path("description"));
        }
        var patch = read(layer, "flow", dark);
        if (patch == null || !completeShapes(layer, patch)
                || "subject".equals(region) && node.hasNonNull("landmarks")
                && (!node.path("landmarks").isArray() || patch.landmarks.size() != node.path("landmarks").size())) return null;
        return patch;
    }

    static String layer(Feature feature) {
        return switch (feature.kind()) {
            case "sun", "moon", "birds", "stars", "cloud" -> "sky";
            case "liner", "sail", "pine", "solar" -> "foreground";
            default -> "subject";
        };
    }

    // A complete freehand composition has its own sky and shoreline. Never
    // place that artboard as a smaller rectangle on another generated scene.
    boolean painted() {
        return "custom".equals(scene) || landmarks.isEmpty()
                && shapes.stream().filter(s -> "subject".equals(s.layer()) || "ground".equals(s.layer())).count() >= 5;
    }

    // A flat scene can hide a replacement sky behind an opaque subject.
    // Keep the original drawing usable even when its layer map was unavailable.
    boolean flattened() {
        return painted() && shapes.size() >= 5 && shapes.stream().allMatch(s -> "subject".equals(s.layer()))
                && features.stream().noneMatch(f -> "sky".equals(layer(f)));
    }

    List<String> regions() {
        return flattened() ? List.of("subject", "foreground") : List.of("sky", "subject", "foreground");
    }

    IllustrationSpec defaults(boolean night) {
        if (!features.isEmpty() || !landmarks.isEmpty() || !shapes.isEmpty() || !Set.of("city", "harbor", "energy", "landscape").contains(scene)) return this;
        var defaults = new ArrayList<Feature>();
        defaults.add(new Feature(night ? "moon" : "sun", 39, 84));
        defaults.addAll(switch (scene) {
            case "city" -> List.of(new Feature("tower", focus, 105), new Feature("bridge", 83, 77));
            case "harbor" -> List.of(new Feature("crane", focus, 75), new Feature("liner", 39, 68));
            case "energy" -> List.of(new Feature("turbine", focus, 88), new Feature("turbine", 21, 55));
            default -> List.of(new Feature("birds", 52, 67), new Feature("sail", 80, 68));
        });
        return new IllustrationSpec(scene, ink, light, focus, density, List.copyOf(defaults), shapes, mirror, paper, landmarks, description);
    }

    // Change one logical painting layer. Keep every other outline, position, color and seed.
    IllustrationSpec redraw(String region, IllustrationSpec patch) {
        if (patch == null || !regions().contains(region)) return null;
        var added = patch.features.stream().filter(f -> layer(f).equals(region)).toList();
        boolean subject = "subject".equals(region);
        if (added.isEmpty() && patch.shapes.isEmpty() && (!subject || patch.landmarks.isEmpty())) return null;
        var layers = new ArrayList<>(shapes.stream().filter(s -> !region.equals(s.layer())).toList());
        var replacements = patch.shapes.stream().map(s -> s.on(region)).toList();
        if (layers.size() + replacements.size() > IllustrationShape.MAX_SHAPES) return null;
        layers.addAll(replacements);
        var retained = new ArrayList<>(features.stream().filter(f -> !layer(f).equals(region)).toList());
        int room = 12 - retained.size();
        if (room < 1 && !added.isEmpty()) return null;
        retained.addAll(added.subList(0, Math.min(room, added.size())));
        var updated = new IllustrationSpec(scene, ink, light, focus, density, List.copyOf(retained),
                List.copyOf(layers), !subject && mirror, paper, subject ? patch.landmarks : landmarks,
                subject && patch.description != null && !patch.description.isBlank() ? patch.description : description);
        if (updated.painted() != painted()) return null;
        if (features.stream().filter(f -> layer(f).equals(region)).toList().equals(added)
                && shapes.stream().filter(s -> region.equals(s.layer())).toList().equals(replacements) && landmarks.equals(updated.landmarks) && mirror == updated.mirror) return null;
        return updated;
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

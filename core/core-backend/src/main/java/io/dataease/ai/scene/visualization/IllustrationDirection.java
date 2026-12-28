package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;

import java.text.BreakIterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.check;

/** The same vocabulary is used for open requests, whole-page design and native header additions. */
final class IllustrationDirection {
    static final Map<String, Set<String>> OPTIONS = Map.of(
            "block", Set.of("standard", "ribbon", "centered"),
            "icon", Set.of("bars", "compass", "trend", "none"),
            "motion", Set.of("off", "glow", "scan"),
            "metrics", Set.of("standard", "soft", "clean")
    );

    private IllustrationDirection() { }

    static void validate(Open open) {
        var request = open.illustration();
        if (request == null) return;
        boolean page = "create".equals(open.action());
        check(page || "illustrate".equals(open.action()));
        if (page) check(!request.regenerate() && request.placement() == null
                && request.scene() == null && request.region() == null);
        if (request.region() != null) check(request.regenerate() && request.placement() != null
                && Set.of("sky", "subject", "foreground").contains(request.region()));
        var pref = request.preference();
        if (pref != null) {
            check(pref.pattern() == null || Set.of("landscape", "city", "flow", "geometry").contains(pref.pattern()));
            check(pref.composition() == null || Set.of("balanced", "feature", "compare").contains(pref.composition()));
            check(pref.block() == null || OPTIONS.get("block").contains(pref.block()));
            check(pref.icon() == null || OPTIONS.get("icon").contains(pref.icon()));
            check(pref.metrics() == null || OPTIONS.get("metrics").contains(pref.metrics()));
            check(pref.scene() == null || IllustrationSpec.SCENES.contains(pref.scene()));
            check(pref.intensity() == null || pref.intensity() >= 0 && pref.intensity() <= 100);
            colors(pref.palette());
        }
        colors(request.referenceColors());
        colors(request.canvasColors());
    }

    private static void colors(List<String> palette) {
        if (palette != null) check(!palette.isEmpty() && palette.size() <= 5
                && palette.stream().allMatch(s -> s != null && s.matches("#[0-9a-fA-F]{6}")));
    }

    static void describe(Map<String, Object> directory, IllustrationRequest request) {
        if (request == null) return;
        if (request.referenceColors() != null) directory.put("referenceColors", request.referenceColors());
        if (request.canvasColors() != null) directory.put("canvasColors", request.canvasColors());
        if (request.preference() != null) {
            var pref = request.preference();
            var hints = new LinkedHashMap<String, Object>();
            hints.put("pattern", pref.pattern());
            hints.put("composition", pref.composition());
            hints.put("block", pref.block());
            hints.put("icon", pref.icon());
            hints.put("metrics", pref.metrics());
            hints.put("scene", pref.scene());
            hints.put("intensity", pref.intensity());
            hints.put("palette", pref.palette());
            hints.values().removeIf(java.util.Objects::isNull);
            directory.put("preferredStyle", hints);
        }
    }

    // Like authorRows, the content model can pin explicit requests with a verbatim quote.
    // The visual model still chooses everything else. Never copy arbitrary JSON into a plan.
    static Map<String, String> requirements(JsonNode brief, String request) {
        if (request == null || request.isBlank() || brief.size() > 12) return Map.of();
        var result = new LinkedHashMap<String, String>();
        Iterable<JsonNode> entries = brief.isArray() ? brief : List.of(brief);
        for (var entry : entries) {
            String quote = entry.path("quote").asText("").strip();
            if (!matchesExcerpt(request, quote)) continue;
            String field = entry.path("field").asText("");
            String value = entry.path("value").asText("");
            for (var key : List.of("block", "icon", "motion", "metrics")) {
                var selected = key.equals(field) ? option(key, value) : choice(entry, key, "");
                if (OPTIONS.get(key).contains(selected)) result.put(key, selected);
            }
            String scene = "backdrop".equals(field) ? value : entry.path("backdrop").asText("");
            if ("canvas".equals(entry.path("target").asText())
                    && ("none".equals(scene) || IllustrationSpec.SCENES.contains(scene))) result.put("backdrop", scene);
        }
        return result;
    }

    // A visual brief may join two sentences around unrelated data instructions.
    // Verify the model's evidence verbatim and in order, never infer intent from keywords.
    private static boolean matchesExcerpt(String request, String quote) {
        if (quote.length() < 2 || quote.length() > 256) return false;
        if (request.contains(quote)) return true;
        var sentences = BreakIterator.getSentenceInstance(Locale.ROOT);
        sentences.setText(quote);
        int offset = 0;
        int start = sentences.first();
        for (int end = sentences.next(); end != BreakIterator.DONE; start = end, end = sentences.next()) {
            String sentence = quote.substring(start, end).strip();
            int found = request.indexOf(sentence, offset);
            if (sentence.length() < 2 || found < 0) return false;
            offset = found + sentence.length();
        }
        return offset > 0;
    }

    static JsonNode apply(JsonNode output, Map<String, String> required, Open open, boolean creating) {
        boolean headerRequested = creating && required.containsKey("block");
        if (!(output instanceof ObjectNode) && !headerRequested) return output;
        ObjectNode design = output instanceof ObjectNode raw ? raw.deepCopy() : JsonNodeFactory.instance.objectNode();
        // A hero illustration is not permission to overwrite an independent page background.
        // Require an explicitly scoped brief or a quoted backdrop from the visual designer.
        if (design.has("backdrop") && !required.containsKey("backdrop")
                && !quoted(open, design.path("backdrop").path("quote"))) {
            design.remove("backdrop");
        }
        // Keep static headers static and existing animations unchanged on unrelated follow-ups.
        if (!required.containsKey("motion") && !quoted(open, design.path("motionQuote"))) {
            design.remove("motion");
            for (String key : List.of("effects", "header")) {
                if (design.path(key) instanceof ObjectNode container) container.remove("motion");
            }
        }
        var request = open.illustration();
        var preferred = request == null ? null : request.preference();
        // Only quoted header instructions override a missing or headerless design.
        // Keep the designer's other decisions. A native header needs no new model or material write.
        if (headerRequested && !CreationDesignAgent.headerPattern(design.path("pattern").textValue())) {
            String pattern = preferred == null ? null : preferred.pattern();
            design.put("pattern", CreationDesignAgent.headerPattern(pattern) ? pattern : "flow");
            if (!design.hasNonNull("drawing") && !design.hasNonNull("material")) design.put("builtin", true);
        }
        if (creating && preferred != null) {
            inherit(design, "block", preferred.block());
            inherit(design, "icon", preferred.icon());
            inherit(design, "metrics", preferred.metrics());
            if (preferred.intensity() != null && !design.hasNonNull("intensity"))
                design.put("intensity", preferred.intensity());
        }
        for (var entry : required.entrySet()) {
            String key = entry.getKey(), value = entry.getValue();
            if (!"backdrop".equals(key) || "none".equals(value)) {
                design.put(key, value);
                continue;
            }
            var backdrop = design.path(key) instanceof ObjectNode node ? node : design.putObject(key);
            backdrop.put("scene", value);
            design.put("replaceBackdrop", true);
        }
        return design;
    }

    private static boolean quoted(Open open, JsonNode node) {
        String quote = node.asText("").strip();
        return quote.length() >= 2 && quote.length() <= 256 && open.purpose() != null && open.purpose().contains(quote);
    }

    private static void inherit(ObjectNode design, String key, String value) {
        if (value != null && choice(design, key, null) == null) design.put(key, value);
    }

    static PageEffects effects(JsonNode design, PageDesign previous) {
        var before = previous == null ? null : previous.effects();
        String block = choice(design, "block", before == null ? "standard" : before.block());
        String icon = choice(design, "icon", before == null ? "bars" : before.icon());
        String motion = choice(design, "motion", before == null ? "off" : before.motion());
        String metrics = choice(design, "metrics", before == null ? "standard" : before.metrics());
        DesignAsset backdrop = before == null || "none".equals(design.path("backdrop").asText()) ? null : before.backdrop();
        if ("standard".equals(block) && "bars".equals(icon) && "off".equals(motion)
                && "standard".equals(metrics) && backdrop == null) return null;
        return new PageEffects(block, icon, motion, metrics, backdrop,
                backdrop == null ? null : before.backdropOffer());
    }

    static PageEffects backdrop(PageEffects current, DesignAsset asset, Illustration offer) {
        return current == null ? new PageEffects("standard", "bars", "off", "standard", asset, offer)
                : new PageEffects(current.block(), current.icon(), current.motion(), current.metrics(), asset, offer);
    }

    // The content model can pass the editor's exact animation option as a typed value.
    // Keep the persisted values and the visual agent protocol language-independent.
    private static String option(String key, String value) {
        if (!"motion".equals(key)) return value;
        return switch (value) {
            case "关闭" -> "off";
            case "柔光" -> "glow";
            case "流光" -> "scan";
            default -> value;
        };
    }

    private static String choice(JsonNode design, String key, String fallback) {
        // Some models group the same typed controls inside header or effects.
        // Accept only these containers and the declared enum. Explicit top-level values win.
        var value = design.path(key);
        if (value.isMissingNode()) value = design.path("effects").path(key);
        if (value.isMissingNode()) value = design.path("header").path(key);
        if (value.isMissingNode() && "block".equals(key)) value = design.path("header").path("style");
        String selected = option(key, value.asText(""));
        return OPTIONS.get(key).contains(selected) ? selected : fallback;
    }
}

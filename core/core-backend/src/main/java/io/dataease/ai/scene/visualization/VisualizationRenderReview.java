package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;

import java.util.*;

import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.check;
import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.items;

/** Measured repair selection, native presentation proposals and independent image comparisons. */
final class VisualizationRenderReview {
    private static final Set<String> METRICS = Set.of("titlePx", "titleOverflow", "numberPx", "numberWidth", "titleContrast", "numberContrast",
            "numberHeight", "numberOverflow", "labelPx", "plotWidth", "plotHeight", "tickCollisions",
            "labelCollisions", "pointOverlap", "visibleLabels", "brokenLabels", "legendWidth", "legendHeight", "clipped",
            "controlHeight", "controlOverflow", "controlOffset", "empty",
            "reportLabel", "reportValue", "fitLabel", "fitValue", "reportOverflow", "reportCollisions", "detailView",
            "rankSkipped", "rankUnscaled", "missingCategories",
            "headingPx", "headingOverflow", "headingRatio", "artContrast", "artEdges", "artHues", "imageLoss", "wrappedPercent");
    private static final Set<String> ACTIONS = Set.of("readableText", "fitTitle", "fitNumber", "emphasizeNumber", "restoreContrast",
            "rotateTicks", "dockLegend", "balanceRow", "splitSide", "fitControls", "fitPieLabels", "protectText", "fitArtwork", "balanceHeading");
    private final Map<String, Object> context;
    private final Set<String> choices = new LinkedHashSet<>();
    private static final Set<String> IMAGE_ISSUES = Set.of("contrast", "background", "hierarchy", "palette");
    private static final Set<String> IMAGE_SIGNALS = Set.of("titleContrast", "numberContrast", "titleOverflow", "numberOverflow",
            "tickCollisions", "labelCollisions", "clipped", "controlOverflow", "empty", "headingOverflow", "headingRatio",
            "artContrast", "artEdges", "artHues", "imageLoss");
    private final Map<String, String> imageTargets = new HashMap<>();
    private final Set<String> readableIndicators = new HashSet<>();
    private final boolean hasImage;
    private final VisualizationDesigner designer;

    VisualizationRenderReview(Open open, Map<String, String> aliases, Map<String, Component> components) {
        CheckLayout layout = open.checkLayout();
        check(Boolean.TRUE.equals(layout.modelFirst()) && items(layout.layers(), 0).isEmpty()
                && items(layout.candidates(), 0).isEmpty() && open.plan() == null && open.dialogue() == null);
        check(components.size() == open.components().size());
        var review = layout.render();
        hasImage = review.previewId() != null;
        if (hasImage) check(review.previewId().matches("[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}"));
        if (review.referenceId() != null) {
            check(hasImage && review.designer() != null && review.referenceId().matches("[0-9a-f-]{36}")
                    && open.creative() != null && open.creative().reference() != null);
        }
        var candidates = items(review.options(), 64);
        boolean observationsOnly = hasImage && candidates.isEmpty() && review.designer() == null;
        var boxes = new ArrayList<Map<String, Object>>();
        var seen = new HashSet<String>();
        var lowContrast = new HashSet<String>();
        var brokenPies = new HashSet<String>();
        var weakArtwork = new HashSet<String>();
        var cropped = new HashSet<String>();
        var headings = new HashSet<String>();
        for (var box : items(review.boxes(), 66)) {
            String alias = aliases.get(box.id());
            check(alias != null && seen.add(box.id()));
            String kind = components.get(alias).type();
            check(kind != null && kind.matches("[a-zA-Z0-9_-]{1,64}"));
            if (hasImage) imageTargets.put(alias, box.id());
            check(box.x() >= 0 && box.y() >= 0 && box.width() > 0 && box.height() > 0
                    && box.x() + (long) box.width() <= 1_000_000 && box.y() + (long) box.height() <= 1_000_000);
            var metrics = box.metrics();
            check(metrics != null && metrics.size() <= METRICS.size());
            metrics.forEach((key, value) -> check(METRICS.contains(key) && value != null && value >= 0 && value <= 1_000_000));
            check(!metrics.containsKey("detailView") || hasImage && metrics.get("detailView") == 1);
            check(!metrics.containsKey("empty") || metrics.get("empty") == 1);
            check(!metrics.containsKey("rankSkipped") || metrics.get("rankSkipped") == 1 && "bar-horizontal".equals(kind));
            check(!metrics.containsKey("rankUnscaled") || metrics.get("rankUnscaled") == 1
                    && "bar-horizontal".equals(kind) && metrics.getOrDefault("visibleLabels", 0) == 0);
            if (metrics.containsKey("missingCategories")) {
                int count = metrics.get("missingCategories");
                check(count >= 1 && count <= 10 && Set.of("bar", "bar-group", "chart-mix-group").contains(kind));
            }
            if (metrics.containsKey("wrappedPercent")) {
                check(!hasImage && metrics.get("wrappedPercent") == 1 && ("pie".equals(kind) || "pie-donut".equals(kind))
                        && Integer.valueOf(0).equals(metrics.get("labelCollisions")));
                brokenPies.add(box.id());
            }
            if (metrics.containsKey("visibleLabels") || metrics.containsKey("brokenLabels")) {
                int visible = metrics.getOrDefault("visibleLabels", 0);
                int broken = metrics.getOrDefault("brokenLabels", 0);
                check(hasImage && visible > 0 && visible <= 256 && broken <= visible);
                if (("pie".equals(kind) || "pie-donut".equals(kind)) && broken > 0 && Integer.valueOf(0).equals(metrics.get("labelCollisions")))
                    brokenPies.add(box.id());
            }
            // Local measurements can be supplied without image permission. Only integer ratios
            // leave the native renderer. A candidate must be backed by evidence on every target.
            int contrast = metrics.getOrDefault("artContrast", 0);
            int edges = metrics.getOrDefault("artEdges", 0);
            int hues = metrics.getOrDefault("artHues", 0);
            int loss = metrics.getOrDefault("imageLoss", 0);
            int ratio = metrics.getOrDefault("headingRatio", 0);
            boolean heading = "DePageHeader".equals(kind);
            check(!metrics.containsKey("artContrast") || contrast >= 100 && contrast <= 2100);
            check(edges <= 100 && hues <= 8 && loss <= 100 && ratio <= 10000);
            check(contrast != 0 || edges == 0 && hues == 0);
            if (contrast > 0 && (contrast < (heading ? 300 : 450) || edges >= 16 || hues >= 4))
                weakArtwork.add(box.id());
            if (loss >= 35 && (heading || "Picture".equals(kind))) cropped.add(box.id());
            if (heading && metrics.getOrDefault("headingPx", 0) > 0
                    && (metrics.getOrDefault("headingOverflow", 0) > 0 || ratio > 0 && ratio < 120))
                headings.add(box.id());
            // Shrinking a single digit to a few pixels can make a readable card look faint.
            // Trust the measured foreground and background in the full-size render.
            if (hasImage && metrics.getOrDefault("numberContrast", 0) >= 450
                    && (!metrics.containsKey("titlePx") || metrics.getOrDefault("titleContrast", 0) >= 450)) {
                readableIndicators.add(alias);
            }
            var readings = new TreeMap<String, Integer>();
            metrics.forEach((key, value) -> {
                if ("artContrast".equals(key) && value >= 450 && !weakArtwork.contains(box.id())) return;
                if ("headingRatio".equals(key) && value >= 120 || "headingPx".equals(key) && !headings.contains(box.id())) return;
                if ("titleContrast".equals(key) || "numberContrast".equals(key)) {
                    check(hasImage && value >= 100 && value <= 2100);
                    if (value < 300) lowContrast.add(box.id());
                    if (value >= 450) return;
                }
                if (value > 0 && (!observationsOnly || IMAGE_SIGNALS.contains(key))) readings.put(key, value);
            });
            var rect = List.of(box.x(), box.y(), box.width(), box.height());
            boxes.add(observationsOnly && readings.isEmpty() ? Map.of("id", alias, "type", kind, "rect", rect)
                    : Map.of("id", alias, "type", kind, "rect", rect, "measure", readings));
        }
        check(!boxes.isEmpty() && seen.size() == components.size());
        var options = new ArrayList<Map<String, Object>>();
        for (var option : candidates) {
            check(option.action() != null && ACTIONS.contains(option.action()));
            var targets = items(option.targets(), 16);
            check(!targets.isEmpty() && seen.containsAll(targets) && new HashSet<>(targets).size() == targets.size());
            check(!"splitSide".equals(option.action()) || targets.size() == 3);
            check(!"balanceRow".equals(option.action()) || targets.size() == 2);
            check(!"restoreContrast".equals(option.action()) || hasImage && lowContrast.containsAll(targets));
            check(!"fitPieLabels".equals(option.action()) || brokenPies.containsAll(targets));
            check(!"protectText".equals(option.action()) || weakArtwork.containsAll(targets));
            check(!"fitArtwork".equals(option.action()) || cropped.containsAll(targets));
            check(!"balanceHeading".equals(option.action()) || headings.containsAll(targets));
            var refs = targets.stream().map(aliases::get).toList();
            for (String ref : refs) check(!Boolean.TRUE.equals(components.get(ref).locked()));
            String key = "v" + (options.size() + 1);
            choices.add(key);
            var suggestion = new LinkedHashMap<String, Object>();
            suggestion.put("id", key);
            suggestion.put("action", option.action());
            suggestion.put("targets", refs);
            if ("splitSide".equals(option.action()) || "balanceRow".equals(option.action())) {
                var sizes = items(option.after(), targets.size());
                check(sizes.size() == targets.size());
                for (var size : sizes) {
                    check(size.width() > 0 && size.height() > 0 && size.width() <= 1_000_000 && size.height() <= 1_000_000);
                }
                suggestion.put("after", sizes.stream().map(size -> List.of(size.width(), size.height())).toList());
            } else check(option.after() == null);
            options.add(suggestion);
        }
        check(hasImage || !options.isEmpty());
        designer = review.designer() == null ? null : new VisualizationDesigner(review, aliases, components);
        context = designer == null ? Map.of("canvasType", open.canvasType(), "boxes", boxes, "options", options)
                : Map.of("canvasType", open.canvasType(), "boxes", boxes, "options", options, "design", designer.context());
    }

    Map<String, Object> context() { return context; }

    Plan answer(JsonNode model, String name) {
        if (designer == null)
            return result(name, selection(model), hasImage ? findings(model.path("findings")) : null, null);
        if (designer.comparison())
            return result(name, List.of(), null, designer.decision(model, List.of()));
        if (!model.isObject()) return revision(name, "syntax");

        // A proposal is all-or-nothing. Only the next proposal sees a controlled
        // revision reason. A malformed comparison can never select a winner.
        List<String> accepted;
        try {
            accepted = selection(model);
        } catch (InvalidAnswer invalid) {
            return revision(name, "option");
        }
        DesignDecision decision;
        try {
            decision = designer.decision(model, accepted);
        } catch (InvalidAnswer invalid) {
            return revision(name, "structure");
        }
        if (decision.revision() != null) return result(name, List.of(), List.of(), decision);
        try {
            var observations = model.has("findings") ? findings(model.path("findings")) : List.<ImageFinding>of();
            return result(name, accepted, observations, decision);
        } catch (InvalidAnswer invalid) {
            return revision(name, "observation");
        }
    }

    private Plan revision(String name, String reason) {
        return result(name, List.of(), List.of(), new DesignDecision("revise", false, "readability", List.of(),
                Map.of(), new DesignRevision(reason, null, null)));
    }

    private Plan result(String name, List<String> accepted, List<ImageFinding> observations, DesignDecision decision) {
        return new Plan(name, "keep", "keep", List.of(), List.of(), List.of(), List.of(), null,
                null, null, null, null, null, null, null, "layout", null, null, null, null, null, accepted,
                observations, null, null, decision);
    }

    private List<String> selection(JsonNode model) {
        if (designer != null && !model.has("adopt")) return List.of();
        var selected = model.path("adopt");
        boolean all = selected.isTextual() && "all".equals(selected.textValue());
        if (!model.isObject() || designer == null && model.size() != (hasImage ? 2 : 1)
                || (!all && (!selected.isArray() || selected.size() > choices.size())))
            throw new InvalidAnswer(hasImage ? "仅返回 adopt 和 findings。" : "仅返回 adopt，值为 all 或选项编号数组。");
        var accepted = new LinkedHashSet<String>();
        if (all) accepted.addAll(choices);
        for (var entry : selected) {
            if (!entry.isTextual() || !choices.contains(entry.textValue()) || !accepted.add(entry.textValue()))
                throw new InvalidAnswer("adopt 中每个选项必须来自本次 options，且不得重复。");
        }
        return List.copyOf(accepted);
    }

    private List<ImageFinding> findings(JsonNode entries) {
        if (!entries.isArray() || entries.size() > 3) throw new InvalidAnswer("图片评审最多给出三项观察。");
        var unique = new LinkedHashSet<ImageFinding>();
        var observations = new ArrayList<ImageFinding>();
        for (var entry : entries) {
            String alias = entry.path("target").asText("");
            String issue = entry.path("issue").asText("");
            var finding = new ImageFinding(imageTargets.get(alias), issue);
            if (!entry.isObject() || entry.size() != 2 || !imageTargets.containsKey(alias)
                    || !IMAGE_ISSUES.contains(issue) || !unique.add(finding))
                throw new InvalidAnswer("图片观察只能引用本次组件和允许的外观问题。");
            if ("contrast".equals(issue) && readableIndicators.contains(alias)) continue;
            observations.add(finding);
        }
        return List.copyOf(observations);
    }
}

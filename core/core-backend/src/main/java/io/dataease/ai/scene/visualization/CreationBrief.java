package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.support.AiPromptResources;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.*;

/** A brief can suggest a design, never provide evidence for a filter, a binding or a hard layout constraint. */
final class CreationBrief {
    static final Set<String> CASES = Set.of("civic", "executive", "command", "regions", "showcase", "concise", "analytical");
    static final String CATALOG = section("设计目录");
    static final String PLAN = section("策划") + "\n" + CATALOG;
    static final String CONTENT = section("编排");
    static final String REVIEW = section("对照评审");

    private CreationBrief() { }

    static String section(String name) {
        return AiPromptResources.section("visualization-planning.md", name);
    }

    static boolean initial(Open open) {
        return CreationPlanRevision.inEditor(open) && open.plan() == null && open.dialogue().isEmpty();
    }

    static void validate(Open open) {
        CreativeContext hint = open.creative();
        boolean guide = "guide".equals(open.action());
        boolean reference = guide && "reference".equals(open.purpose());
        if (guide) {
            check(Set.of("recommend", "expand", "palette", "reference").contains(Objects.toString(open.purpose(), "")));
            CreationPlanRevision.requireBlankEditor(open);
            check(open.plan() == null && open.dialogue() == null && open.nativeReads() == null && open.routeContext() == null
                    && open.illustration() == null && open.layout() == null && open.theme() == null);
            var selected = items(open.datasetIds(), 128);
            check(!"recommend".equals(open.purpose()) || !selected.isEmpty());
            if (reference || "palette".equals(open.purpose())) check(selected.isEmpty() && hint != null && hint.style() != null);
        }
        if (hint == null) return;
        boolean review = "check".equals(open.action()) && open.checkLayout() != null && open.checkLayout().render() != null;
        check(guide || review || CreationPlanRevision.inEditor(open));
        if (hint.automatic() != null) check(!guide && Boolean.TRUE.equals(hint.automatic()));
        check(reference == (hint.previewId() != null));
        if (reference) check(hint.previewId().matches("[0-9a-f-]{36}"));
        check(hint.designCase() == null || CASES.contains(hint.designCase()));
        if (hint.style() != null) validateStyle(hint.style());
        optional(hint.topic(), 80);
        optional(hint.emphasis(), 160);
        optional(hint.supplement(), 360);
        if (hint.recommendedFields() != null) {
            var fields = items(hint.recommendedFields(), 5);
            check(!guide && hint.topic() != null && !fields.isEmpty() && fields.stream().distinct().count() == fields.size());
            if (!review) {
                var selected = items(open.datasetIds(), 128);
                check(fields.stream().allMatch(f -> f != null && selected.contains(f.datasetId())
                        && f.fieldId() != null && !"-1".equals(f.fieldId())));
            }
        }
        if (hint.excluded() != null) {
            check(guide && "recommend".equals(open.purpose()));
            strings(hint.excluded(), 12, 80);
        }
        var goal = hint.goal();
        if (goal != null) {
            check(review && goal.designCase() != null && CASES.contains(goal.designCase()));
            text(goal.subject(), 80);
            optional(goal.audience(), 64);
            strings(goal.chapters(), 8, 72);
            optional(goal.emphasis(), 160);
            optional(goal.artwork(), 128);
        }
    }

    static void validateStyle(DesignProfile style) {
        check(style.theme() == null || Set.of("dark", "light").contains(style.theme()));
        check(style.density() == null || Set.of("airy", "balanced", "dense").contains(style.density()));
        check(style.focus() == null || Set.of("left", "center", "right", "top", "balanced").contains(style.focus()));
        check(style.heading() == null || Set.of("left", "center", "minimal").contains(style.heading()));
        check(style.surface() == null || Set.of("flat", "outlined", "soft", "glass").contains(style.surface()));
        check(style.decoration() == null || Set.of("none", "lines", "gradient", "illustration").contains(style.decoration()));
        check(items(style.bands(), 6).stream().allMatch(n -> n > 0 && n <= 8));
        check(items(style.widths(), 8).stream().allMatch(n -> n > 0 && n <= 100));
        check(items(style.palette(), 5).stream().allMatch(color -> color.matches("#[a-fA-F0-9]{6}")));
    }

    static String line(JsonNode value, int limit) {
        if (value == null || !value.isTextual()) return null;
        String line = value.textValue().strip();
        return line.isEmpty() || line.length() > limit || line.chars().anyMatch(Character::isISOControl) ? null : line;
    }

    // A poor optional recommendation must not invalidate a sound query plan.
    // Some models put optional layout hints beside the goal. Keep them out
    // of the strict source schema. The same single-row and quotation checks
    // apply regardless of placement. Never remove a predicate from a source.
    private static final Set<String> GOAL_HINTS = Set.of("allMeasures", "metricGroups");

    // Some providers finish a brief, then append its coverage metadata in a
    // second goal. There must be one actual brief and one disjoint hint object.
    static boolean mergeGoalHints(JsonNode first, JsonNode second) {
        if (!(first instanceof ObjectNode goal) || !(second instanceof ObjectNode extra)) return false;
        var hints = first.hasNonNull("subject") ? extra : goal;
        var brief = hints == extra ? goal : extra;
        if (!brief.path("subject").isTextual() || hints.isEmpty()
                || hints.properties().stream().anyMatch(f -> !GOAL_HINTS.contains(f.getKey()) || brief.has(f.getKey())))
            return false;
        goal.setAll(extra);
        return true;
    }

    static JsonNode takeGoal(ObjectNode answer) {
        var goal = answer.remove("goal");
        if (goal == null && GOAL_HINTS.stream().anyMatch(answer::has)) goal = answer.objectNode();
        if (goal instanceof ObjectNode brief) {
            for (String key : GOAL_HINTS) {
                var hint = answer.remove(key);
                if (hint != null && !brief.has(key)) brief.set(key, hint);
            }
        }
        return goal;
    }

    static PageGoal read(JsonNode value, Open open) {
        if (!initial(open) || value == null || !value.isObject()) return null;
        var subject = line(value.path("subject"), 80);
        if (subject == null) return null;
        String method = value.path("designCase").asText("");
        if (!CASES.contains(method)) method = selectedCase(open);
        if (method == null) method = "dashboard".equals(open.canvasType()) ? "concise" : "executive";
        var chapters = new ArrayList<String>();
        for (var chapter : value.path("chapters")) {
            String title = line(chapter, 72);
            if (title != null && !chapters.contains(title)) chapters.add(title);
            if (chapters.size() == 8) break;
        }
        return new PageGoal(subject, line(value.path("audience"), 64), List.copyOf(chapters),
                line(value.path("emphasis"), 160), method, line(value.path("artwork"), 128));
    }

    static boolean measure(Field field) {
        return !"-1".equals(field.id()) && !field.parameterized()
                && (Boolean.TRUE.equals(field.agg()) || "q".equals(field.groupType()));
    }

    // A report's text panels aggregate without grouping. A narrow series or
    // dimension-heavy event log needs native grouped plots, not a succession
    // of identical totals with different headings. Artwork is available to both.
    static String presentation(String format, List<Dataset> datasets) {
        if (!"report".equals(format) || datasets.size() != 1) return format;
        var fields = datasets.getFirst().fields().stream()
                .filter(f -> !f.parameterized() && !"-1".equals(f.id())).toList();
        long measures = fields.stream().filter(CreationBrief::measure).count();
        boolean dated = fields.stream().anyMatch(f -> f.deType() == 1 && "d".equals(f.groupType()));
        return measures < 2 || dated && fields.size() - measures > measures ? "charts" : format;
    }

    record MetricGroup(String value, String change, String detail) { }

    // A copied user turn proves no particular constraint. Exhaustiveness
    // needs a specific excerpt about the measures, even for short requests.
    // The independent content review can still report named omissions.
    static boolean measureScope(JsonNode excerpt, String request) {
        if (!VisualizationIntentRouter.quoted(excerpt, request)) return false;
        String phrase = excerpt.textValue().strip();
        int start = request.indexOf(phrase);
        return request.substring(0, start).codePoints().anyMatch(Character::isLetterOrDigit)
                || request.substring(start + phrase.length()).codePoints().anyMatch(Character::isLetterOrDigit);
    }

    record ReportHints(String scene, List<MetricGroup> groups, Map<String, String> allMeasures) {
        static final ReportHints NONE = new ReportHints(null, List.of(), Map.of());

        static ReportHints read(JsonNode brief, CreationFindings findings, String request) {
            if (brief == null) return NONE;
            String scene = brief.path("scene").asText(brief.path("artwork").asText(""));
            return new ReportHints(IllustrationSpec.SCENES.contains(scene) ? scene : null,
                    metricGroups(brief.path("metricGroups"), findings), Map.of()).confirm(brief, findings.singleRowSources(), request);
        }

        // Later stages can recover an omitted requirement, but cannot remove one.
        // A scalar excerpt is unambiguous only with one verified snapshot and an
        // explicit matching source. Never apply it to every selected dataset.
        ReportHints confirm(JsonNode proposal, Set<String> singles, String request) {
            var scope = proposal.path("allMeasures");
            if (singles.isEmpty() || scope.isMissingNode()) return this;
            var quotes = new LinkedHashMap<>(allMeasures);
            for (String alias : singles) {
                var quote = scope.isTextual() && singles.size() == 1 && alias.equals(proposal.path("datasetId").asText())
                        ? scope : scope.path(alias);
                if (measureScope(quote, request)) quotes.putIfAbsent(alias, quote.textValue().strip());
            }
            return quotes.size() == allMeasures.size() ? this : new ReportHints(scene, groups, Map.copyOf(quotes));
        }
    }

    static boolean percentage(String field) {
        return field != null && (field.contains("%") || field.contains("％"));
    }

    // A wide, single-record source can mix amounts, rates and levels. Let the
    // analyst identify related fields before the designer assigns panel slots.
    // Retain only disjoint, same-source measure aliases, never values or labels.

    static List<MetricGroup> metricGroups(JsonNode proposal, CreationFindings findings) {
        if (proposal == null || !proposal.isArray() || proposal.size() > 48) return List.of();
        var eligible = new LinkedHashMap<String, String>();
        for (var observation : findings.observations()) {
            if (!observation.singleRow() || !observation.limitations.isEmpty()) continue;
            var plan = observation.plan;
            for (var field : plan.dataset().fields()) {
                if (measure(field) && plan.tokens().containsKey(field.id()))
                    eligible.put(plan.tokens().get(field.id()), field.name());
            }
        }
        // A quantity can also be suggested as a secondary measure for a
        // different card. Reserve it for its own change first, independent of
        // the order of those two suggestions. No measurements are inferred.
        var candidates = new ArrayList<JsonNode>();
        proposal.forEach(candidates::add);
        candidates.sort(Comparator.comparing((JsonNode item) -> !item.path(1).isTextual())
                .thenComparing(item -> !item.path(2).isTextual()));
        var groups = new ArrayList<MetricGroup>();
        for (var item : candidates) {
            if (!item.isArray() || item.size() < 2 || item.size() > 3) continue;
            String value = item.path(0).textValue();
            if (value == null || !eligible.containsKey(value)) continue;
            String source = value.substring(0, value.indexOf('F') + 1);
            var members = new HashSet<String>();
            boolean valid = true;
            for (var member : item) {
                if (member.isNull()) continue;
                String field = member.textValue();
                if (field == null || !eligible.containsKey(field) || !field.startsWith(source) || !members.add(field)) {
                    valid = false;
                    break;
                }
            }
            if (!valid || members.size() < 2) continue;
            // Three-field hints are reserved for composition (amount, growth rate, share).
            // Never turn an arbitrary third quantity into a rate or a percentage.
            if (members.size() == 3 && (percentage(eligible.get(value))
                    || !percentage(eligible.get(item.get(1).textValue()))
                    || !percentage(eligible.get(item.get(2).textValue())))) continue;
            eligible.keySet().removeAll(members);
            groups.add(new MetricGroup(value, item.path(1).textValue(), item.path(2).textValue()));
        }
        return List.copyOf(groups);
    }

    // Verify the full authorized directory independently of the broad planner.
    // A planning response may pair adjacent fields that have different subjects.
    static Map<String, String> groupFields(CreationFindings findings) {
        var fields = new LinkedHashMap<String, String>();
        for (var observation : findings.observations()) {
            if (!observation.singleRow() || !observation.limitations.isEmpty()) continue;
            var plan = observation.plan;
            var source = new LinkedHashMap<String, String>();
            for (var field : plan.dataset().fields()) {
                var token = plan.tokens().get(field.id());
                if (token != null && measure(field)) source.put(token, field.name());
            }
            // Never present a partial field list as a complete directory.
            if (source.size() >= 12 && fields.size() + source.size() <= 96) fields.putAll(source);
        }
        return fields;
    }

    static String selectedCase(Open open) {
        return open.creative() == null ? null : open.creative().designCase();
    }

    static String example(String key) {
        return key != null && CASES.contains(key) ? "\n\n" + section(key) : "";
    }

    static String chartExample(String key) {
        return "civic".equals(key) ? "\n\n" + section("公报图表") : example(key);
    }

    static String handoff(Open open, PageGoal goal) {
        if (!initial(open)) return "";
        return "\n\n" + section("设计交接") + chartExample(goal == null ? selectedCase(open) : goal.designCase());
    }
}

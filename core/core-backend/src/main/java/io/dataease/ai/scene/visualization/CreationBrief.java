package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.ai.support.AiPromptResources;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.*;

/** A brief can suggest a design, never provide evidence for a filter, a binding or a hard layout constraint. */
final class CreationBrief {
    static final int MAX_REPORT_MEASURES = 96;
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
            check(Set.of("recommend", "expand", "palette", "reference", "match", "suggest", "populate", "sections", "locate", "captions").contains(Objects.toString(open.purpose(), "")));
            CreationPlanRevision.requireBlankEditor(open);
            check(open.plan() == null && open.dialogue() == null && open.nativeReads() == null && open.routeContext() == null
                    && open.illustration() == null && open.layout() == null && open.theme() == null);
            var selected = items(open.datasetIds(), 128);
            check(!"recommend".equals(open.purpose()) || !selected.isEmpty());
            if (reference || "palette".equals(open.purpose())) check(selected.isEmpty() && hint != null && hint.style() != null);
        }
        boolean match = guide && ("match".equals(open.purpose()) || "suggest".equals(open.purpose()));
        if (match) {
            check(hint != null && hint.templates() != null && !hint.templates().isEmpty());
            strings(hint.templates(), 160, 128);
        }
        boolean populate = guide && "populate".equals(open.purpose());
        boolean sections = populate || guide && Set.of("sections", "locate", "captions").contains(open.purpose());
        check(sections == (hint != null && hint.grouping() != null));
        if (sections) {
            check(items(open.datasetIds(), 128).isEmpty());
            check(items(hint.grouping().regions(), 40).size() >= (populate || "captions".equals(open.purpose()) ? 1 : 2));
            strings(hint.grouping().regions(), populate ? 40 : 8, 240);
            strings(hint.grouping().charts(), 40, 164);
        }
        if (hint == null) return;
        check(match == (hint.templates() != null));
        boolean review = "check".equals(open.action()) && open.checkLayout() != null && open.checkLayout().render() != null;
        check(guide || review || CreationPlanRevision.inEditor(open));
        if (hint.automatic() != null) check(!guide && Boolean.TRUE.equals(hint.automatic()));
        check(reference == (hint.previewId() != null));
        if (reference) check(hint.previewId().matches("[0-9a-f-]{36}"));
        check(hint.designCase() == null || CASES.contains(hint.designCase()));
        if (hint.style() != null) validateStyle(hint.style());
        if (hint.reference() != null) {
            check(!guide && (review || CreationPlanRevision.inEditor(open)));
            var design = hint.reference();
            check(Set.of("market", "manage", "file", "material").contains(Objects.toString(design.source(), "")));
            check(Set.of("layout", "style", "palette").contains(Objects.toString(design.mode(), "")));
            var features = items(design.features(), 4);
            check(!features.isEmpty() && features.stream().distinct().count() == features.size()
                    && Set.of("layout", "charts", "art", "colors").containsAll(features));
            if (design.nativeLayout() != null) {
                check(Boolean.TRUE.equals(design.nativeLayout()) && Set.of("market", "manage").contains(design.source())
                        && "layout".equals(design.mode()) && features.contains("layout")
                        && design.regions() != null && !design.regions().isEmpty());
            }
            for (var box : items(design.regions(), 40)) check(validBox(box));
        }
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

    static boolean validBox(ReferenceBox box) {
        return box != null && Set.of("header", "metric", "trend", "share", "rank", "plot", "table", "map", "feature", "query")
                .contains(Objects.toString(box.role(), ""))
                && box.x() >= 0 && box.x() < 1000 && box.y() >= 0 && box.y() < 1000
                && box.w() > 0 && box.w() <= 1000 - box.x() && box.h() > 0 && box.h() <= 1000 - box.y()
                && (box.color() == null || box.color().matches("#[0-9A-Fa-f]{6}"))
                && (box.size() == null || box.size() >= 8 && box.size() <= 99)
                && (box.type() == null || box.type().matches("[a-z][a-z0-9-]{0,31}"));
    }

    static boolean nativeTemplate(Open open) {
        return placed(open) && Boolean.TRUE.equals(open.creative().reference().nativeLayout());
    }

    static boolean placed(Open open) {
        var reference = open.creative() == null ? null : open.creative().reference();
        return reference != null && "layout".equals(reference.mode()) && reference.features().contains("layout")
                && reference.regions() != null && !reference.regions().isEmpty();
    }

    // Decide before optional exploration. Timeouts and compact retries start
    // from the same grammar as a successful plan. Preserve an existing report.
    static boolean referenceCharts(Open open) {
        return placed(open) && ScreenReportCompiler.supported(open)
                && (open.plan() == null || open.plan().design() == null || open.plan().design().report() == null);
    }

    static int referenceChartCount(Open open) {
        if (!placed(open)) return 0;
        int positions = (int) open.creative().reference().regions().stream()
                .filter(r -> !Set.of("header", "query").contains(r.role())).count();
        return positions + Math.max(0, subjectCards(open) - 1);
    }

    static boolean primaryIllustration(Open open) {
        return subject(open) != null;
    }

    private static ReferenceBox subject(Open open) {
        if (!"dataV".equals(open.canvasType()) || !placed(open)) return null;
        var ref = open.creative().reference();
        if (!ref.features().contains("art")) return null;
        return ref.regions().stream().filter(box -> "feature".equals(box.role())
                && "illustration".equals(box.type()) && box.w() >= 250 && box.h() >= 240).findFirst().orElse(null);
    }

    static int subjectCards(Open open) {
        var box = subject(open);
        return box == null ? 0 : Math.min(3, box.w() / 116);
    }

    // The native picture shares its column with any extra summary cards. Draw
    // the skyline at this aspect instead of stretching a horizontal banner.
    static Double subjectAspect(Open open, Plan page) {
        var box = subject(open);
        if (box == null) return null;
        long sideCharts = open.creative().reference().regions().stream()
                .filter(region -> !Set.of("query", "header").contains(region.role()) && region != box).count();
        boolean cards = page.charts().size() > sideCharts && page.charts().stream().anyMatch(c -> "indicator".equals(c.type()));
        int inset = cards ? Math.min(165, Math.round(box.h() * 0.23f)) + 9 : 0;
        var frame = CreationSurface.of(open.canvasType(), open.creationFrame());
        double ratio = (double) frame.width() * box.w() / (frame.height() * (box.h() - inset));
        return Math.clamp(ratio, 0.75, 4.0);
    }

    static boolean templateArt(Open open) {
        if (!placed(open)) return false;
        var reference = open.creative().reference();
        return reference.features().contains("art") && !primaryIllustration(open)
                && reference.regions().stream().anyMatch(r -> "header".equals(r.role()) || "primary".equals(r.type()));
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
    private static final Set<String> GOAL_HINTS = Set.of("allMeasures", "metricGroups", "chartScope", "queryScope");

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
        if (!"report".equals(format) || datasets.isEmpty()) return format;
        if (datasets.size() > 1) {
            // Dated detail sources need visible groups and trends. A report
            // matrix would aggregate each of those groups into one cell.
            // Keep mixed reports that include a public summary or a wide snapshot.
            return datasets.stream().allMatch(CreationBrief::datedBreakdown) ? "charts" : format;
        }
        var fields = datasets.getFirst().fields().stream()
                .filter(f -> !f.parameterized() && !"-1".equals(f.id())).toList();
        long measures = fields.stream().filter(CreationBrief::measure).count();
        boolean dated = fields.stream().anyMatch(f -> f.deType() == 1 && "d".equals(f.groupType()));
        return measures < 2 || dated && fields.size() - measures > measures ? "charts" : format;
    }

    private static boolean datedBreakdown(Dataset source) {
        var fields = source.fields().stream().filter(f -> !f.parameterized() && !"-1".equals(f.id())).toList();
        long measures = fields.stream().filter(CreationBrief::measure).count();
        return measures > 0 && measures <= 4
                && fields.stream().anyMatch(f -> f.deType() == 1 && "d".equals(f.groupType()))
                && fields.stream().anyMatch(f -> f.deType() != 1 && "d".equals(f.groupType()));
    }

    record Intent(PageGoal goal, ChartScope chartScope, Controls controls) {
        static final Intent EMPTY = new Intent(null, null, null);
        Intent(PageGoal goal, ChartScope chartScope) {
            this(goal, chartScope, null);
        }
    }

    // An author request can require a new query strip even when the
    // template contains none. Use the planner's quoted evidence, never a
    // keyword scan. The layout pass cannot silently remove such a strip.
    record Controls(String quote, List<String> fields) {
        static Controls read(JsonNode brief, Open open, String request, Map<String, String> aliases, List<Dataset> catalog) {
            if (brief == null || !initial(open) || !nativeTemplate(open)) return null;
            var scope = brief.path("queryScope");
            if (scope.isBoolean() && !scope.booleanValue()) return new Controls(null, List.of());
            var quote = line(scope.path("quote"), 256);
            if (quote == null || !VisualizationIntentRouter.quoted(scope.get("quote"), request)) return null;
            var fields = new LinkedHashSet<String>();
            for (var item : scope.path("fields")) {
                String token = line(item, 32);
                if (token == null || token.indexOf('F') <= 1 || !aliases.containsKey(token)) continue;
                String dataset = aliases.get(token.substring(0, token.indexOf('F')));
                String field = aliases.get(token);
                if (!"-1".equals(field) && catalog.stream().filter(d -> d.id().equals(dataset))
                        .flatMap(d -> d.fields().stream()).anyMatch(f -> f.id().equals(field)
                                && !f.agg() && !f.parameterized() && Set.of(0, 1, 2, 3, 5).contains(f.deType())))
                    fields.add(token);
                if (fields.size() >= 32) break;
            }
            return new Controls(quote, List.copyOf(fields));
        }

        // A planner can explicitly decline to add a control bar. Unknown
        // intent, defaults, query slots or an author quote protect it.
        boolean redundant(Open open, Plan plan) {
            return quote == null && !plan.queries().isEmpty()
                    && open.creative().reference().regions().stream().noneMatch(b -> "query".equals(b.role()))
                    && plan.queries().stream().allMatch(q -> q.row() == null && q.defaults().isEmpty())
                    && plan.charts().stream().allMatch(c -> c.filters().isEmpty());
        }

        void review(Plan plan, Map<String, String> aliases) {
            if (quote == null) return;
            var missing = fields.stream().filter(token -> {
                String dataset = aliases.get(token.substring(0, token.indexOf('F')));
                String field = aliases.get(token);
                if (dataset == null || field == null || "-1".equals(field)) return false;
                return plan.charts().stream().anyMatch(c -> dataset.equals(c.datasetId())
                        && !CreationContentReview.fixedValue(c, field))
                        && plan.queries().stream().noneMatch(q -> dataset.equals(q.datasetId()) && field.equals(q.fieldId()));
            }).toList();
            if (plan.queries().isEmpty() || !missing.isEmpty())
                throw new InvalidAnswer("作者在 requestedControls 中明确要求查询组件。模板没有查询栏时也要提供 queries。"
                        + "请核对原话并补全可用条件 " + missing + "，日期用 date-range，默认联动所有可筛选的同源图表。"
                        + "保留数据、口径及现有图表，缺少可用字段时说明限制。");
        }
    }

    // An independent reading of the author's list before chart generation.
    // It can trigger a correction, never delete or add a binding, synthesize
    // a measure, or constrain a later conversation.
    record ChartScope(String quote, Integer total, Integer indicators) {
        static ChartScope read(JsonNode brief, Open open, String request) {
            if (!initial(open) || !placed(open) || brief == null) return null;
            var scope = brief.path("chartScope");
            if (!scope.isObject() || !measureScope(scope.path("quote"), request)) return null;
            String quote = line(scope.path("quote"), 256);
            Integer total = count(scope.path("total"), 1);
            Integer indicators = count(scope.path("indicators"), 0);
            if (quote == null || total == null && indicators == null
                    || total != null && indicators != null && indicators > total) return null;
            return new ChartScope(quote, total, indicators);
        }

        private static Integer count(JsonNode value, int min) {
            return value.isIntegralNumber() && value.canConvertToInt()
                    && value.intValue() >= min && value.intValue() <= 64 ? value.intValue() : null;
        }

        void review(List<Chart> charts) {
            long cards = charts.stream().filter(c -> "indicator".equals(c.type())).count();
            if ((total == null || charts.size() == total) && (indicators == null || cards == indicators)) return;
            throw new InvalidAnswer(
                    "请按本轮原话复核 requestedCharts。当前有 " + charts.size() + " 张图，其中指标卡 " + cards + " 张。"
                    + (total == null ? "" : "按清单预计共 " + total + " 张。")
                    + (indicators == null ? "" : "其中要求指标卡 " + indicators + " 张。")
                    + "保留作者点名的图表、来源、统计口径和查询关系。删除为填满模板而增加的内容，空余分区由编辑器合并。"
                    + "若原话另有要求或字段不足，按真实依据处理，不能编造。返回完整 JSON。");
        }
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

        static ReportHints read(JsonNode brief, CreationFindings findings, String request, Map<String, String> aliases) {
            if (brief == null) return NONE;
            String scene = brief.path("scene").asText(brief.path("artwork").asText(""));
            var sources = findings.singleRowSources();
            // A rejected probe (e.g. an unquoted filter) is not permission to read the source
            // without that filter. Keep only the explicitly quoted display requirement for a
            // selected, authorized source. Never infer its grain, aggregation or metric pairs.
            if (brief.path("allMeasures").isObject()) {
                var unresolved = new HashSet<String>();
                for (var selected : findings.selected()) unresolved.add(selected.id());
                for (var observation : findings.observations()) unresolved.remove(observation.plan.dataset().id());
                aliases.forEach((alias, id) -> {
                    if (unresolved.contains(id) && alias.matches("D[0-9]+")) sources.add(alias);
                });
            }
            return new ReportHints(IllustrationSpec.SCENES.contains(scene) ? scene : null,
                    metricGroups(brief.path("metricGroups"), findings), Map.of()).confirm(brief, sources, request);
        }

        // A list of topics is not a demand to render every numeric field.
        // Only an independent review can dispute the initial scope,
        // and only by identifying the same source and the exact original text.
        ReportHints checkScope(JsonNode proposal, Set<String> sources) {
            var selected = proposal.path("selectedTopics");
            if (allMeasures.isEmpty() || !selected.isObject()) return this;
            var verified = new LinkedHashMap<>(allMeasures);
            for (var alias : sources) {
                if (selected.path(alias).isTextual())
                    verified.remove(alias, selected.path(alias).textValue().strip());
            }
            return verified.size() == allMeasures.size() ? this : new ReportHints(scene, groups, Map.copyOf(verified));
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
            if (source.size() >= 12 && fields.size() + source.size() <= MAX_REPORT_MEASURES) fields.putAll(source);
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

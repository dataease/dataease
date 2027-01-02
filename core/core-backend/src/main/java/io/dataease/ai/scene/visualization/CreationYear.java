package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;
import io.dataease.chart.util.AnnualSnapshot;
import io.dataease.i18n.Translator;

import java.util.*;

import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.check;

/** Annual wide tables have one fact row per edition. A dataset name is never evidence of a row's period. */
record CreationYear(String field, String value, String mode, List<String> required) {
    record Request(String field, String mode, boolean filterSeries) {
        static Request from(String field, JsonNode node, String message) {
            String mode = node.path("mode").asText();
            return new Request(field, mode, VisualizationIntentRouter.quoted(node.path("seriesQuote"), message));
        }

        boolean explicit() { return !"auto".equals(mode); }
        boolean dynamic() { return "latestComplete".equals(mode) || "followQuery".equals(mode); }
    }

    // Review only selector semantics. A source with a real predicate, inherited
    // scope or unrelated breakdown is ineligible. The verdict cannot add fields
    // or supply values, filters or measures for the query.
    record Selector(String field, ObjectNode proposal, int index, boolean placeholder) {
        String confirmed(JsonNode verdict, String message) {
            if (!VisualizationIntentRouter.quoted(verdict.get("quote"), message)
                    || field.equalsIgnoreCase(verdict.path("quote").asText().strip())) return null;
            boolean latest = "latest".equals(verdict.path("role").asText());
            boolean page = "page".equals(verdict.path("scope").asText());
            if (latest) {
                if (verdict.size() != 2) return null;
            } else if (!"selector".equals(verdict.path("role").asText())) return null;
            else if (page) {
                if (verdict.size() != 4 || !VisualizationIntentRouter.quoted(verdict.get("seriesQuote"), message)
                        || field.equalsIgnoreCase(verdict.path("seriesQuote").asText().strip())) return null;
            } else if (verdict.size() != 3 || !"cards".equals(verdict.path("scope").asText())) return null;
            var corrected = proposal.deepCopy();
            var source = (ObjectNode) corrected.path("sources").get(index);
            if (placeholder) source.remove("filters");
            var annual = (ObjectNode) source.get("annual");
            if (latest && "followQuery".equals(annual.path("mode").asText())) return null;
            annual.put("mode", latest ? "latestComplete" : "followQuery");
            if (!VisualizationIntentRouter.quoted(annual.get("quote"), message))
                annual.set("quote", verdict.get("quote"));
            if (page) annual.set("seriesQuote", verdict.get("seriesQuote"));
            else annual.remove("seriesQuote");
            return AiVisualizationScene.json(corrected);
        }
    }

    static Selector selector(ObjectNode proposal, List<Dataset> datasets, Map<String, String> aliases, String message) {
        var sources = proposal.path("sources");
        if (!sources.isArray() || sources.isEmpty() || sources.size() > 2) return null;
        String alias = sources.get(0).path("dataset").asText("");
        var dataset = datasets.stream().filter(d -> d.id().equals(aliases.get(alias))).findFirst().orElse(null);
        if (dataset == null || alias.contains("F")) return null;
        int index = sources.path(0).has("annual") ? 0 : 1;
        if (!sources.path(index).has("annual")) return missingScope(proposal, dataset, alias, aliases, message);
        var source = sources.get(index);
        if (source.has("inheritScope") || !(source.path("annual") instanceof ObjectNode annual)) return null;
        String token = annual.path("field").asText("");
        String mode = annual.path("mode").asText("");
        if (!Set.of("followQuery", "latestComplete").contains(mode) || !alias.equals(source.path("dataset").asText())
                || !token.startsWith(alias + "F") || !aliases.containsKey(token)) return null;
        var field = dataset.fields().stream().filter(f -> f.id().equals(aliases.get(token)) && possible(f))
                .findFirst().orElse(null);
        if (field == null) return null;
        String name = field.name().strip();
        if (!emptyArray(source, "filters")) {
            if (sources.size() != 1 || !namePlaceholder(source.get("filters"), token, name, message)) return null;
            return new Selector(name, proposal, index, true);
        }
        var trend = sources.size() == 1 ? source : sources.get(1 - index);
        if (trend != source && trend.has("annual") || !compatible(trend, alias, token)) return null;
        if (emptyArray(trend, "groups") && emptyArray(trend, "time") && !annual.has("seriesQuote")) return null;
        return new Selector(name, proposal, index, false);
    }

    // A plan grouped by year is not evidence that the author asked for
    // independent per-column maxima. Ask about the one eligible schema field;
    // only a verified quote can promote it to a dynamic annual scope.
    private static Selector missingScope(ObjectNode proposal, Dataset dataset, String alias,
                                         Map<String, String> aliases, String message) {
        var years = dataset.fields().stream().filter(CreationYear::yearColumn).toList();
        if (years.size() != 1) return null;
        var field = years.getFirst();
        String token = aliases.entrySet().stream().filter(e -> e.getKey().startsWith(alias + "F")
                && field.id().equals(e.getValue())).map(Map.Entry::getKey).findFirst().orElse(null);
        if (token == null) return null;
        var sources = proposal.get("sources");
        int index = 0;
        for (int i = 0; i < sources.size(); i++) {
            var source = sources.get(i);
            if (!compatible(source, alias, token) || !source.path("metrics").isArray()
                    || source.path("metrics").isEmpty()) return null;
            if (emptyArray(source, "groups") && emptyArray(source, "time")) index = i;
        }
        var copy = proposal.deepCopy();
        var target = (ObjectNode) copy.path("sources").get(index);
        var root = copy.remove("annual");
        if (root != null) {
            if (!annualMode(root) || !token.equals(root.path("field").asText())
                    || !Request.from(field.id(), root, message).dynamic()) return null;
            target.set("annual", root);
        } else target.putObject("annual").put("field", token);
        return new Selector(field.name().strip(), copy, index, false);
    }

    private static boolean compatible(JsonNode source, String alias, String token) {
        return alias.equals(source.path("dataset").textValue()) && annualScope(source, token);
    }

    private static boolean annualScope(JsonNode source, String token) {
        if (source.has("inheritScope") || source.has("split") || source.has("explore")
                || !emptyArray(source, "filters") || !emptyArray(source, "periods")
                || !"none".equals(source.path("compare").asText("none"))) return false;
        var groups = source.path("groups");
        var time = source.path("time");
        return (emptyArray(source, "groups") || groups.isArray() && groups.size() == 1
                && token.equals(groups.get(0).textValue()))
                && (emptyArray(source, "time") || time.isArray() && token.equals(time.path(0).textValue())
                && (time.size() == 1 || time.size() == 2 && "y".equals(time.path(1).textValue())));
    }

    // A literal matching the column name can be an unresolved reference. A
    // selected year, multiple predicates or an unverified citation never qualify.
    private static boolean namePlaceholder(JsonNode filters, String token, String name, String message) {
        if (!filters.isArray() || filters.isEmpty() || filters.size() > 2) return false;
        var condition = filters.get(0);
        if (!condition.isArray() || condition.size() < 3 || condition.size() > 4
                || !token.equals(condition.path(0).asText()) || !"eq".equals(condition.path(1).asText())
                || !condition.path(2).isArray() || condition.path(2).size() != 1
                || !condition.path(2).path(0).isTextual()) return false;
        if (filters.size() == 2 && (condition.size() != 3 || !VisualizationIntentRouter.quoted(filters.get(1), message))
                || condition.size() == 4 && !VisualizationIntentRouter.quoted(condition.get(3), message)) return false;
        String value = condition.path(2).path(0).textValue().strip();
        return value.equalsIgnoreCase(name) && value.codePoints().anyMatch(Character::isLetter);
    }

    // One analyzer item can describe both the year used by the cards and a
    // series over that exact same field. Keep the two populations separate.
    // A comparison hint for the series is not a predicate on its cards.
    // Keep it on the series only. Never remove periods or filters.
    static List<JsonNode> probes(JsonNode source) {
        var annual = source.path("annual");
        var year = annual.path("field");
        if (!(source instanceof ObjectNode node) || !annualMode(annual) || !year.isTextual()) return List.of(source);
        boolean series = !emptyArray(source, "groups");
        var scalar = node.deepCopy();
        if (series && Set.of("previous", "yearAgo").contains(node.path("compare").asText("")))
            scalar.put("compare", "none");
        if (!annualScope(scalar, year.textValue())) return List.of(source);
        if (!series && emptyArray(source, "time")) return List.of(source);
        // The regular source validator still checks each field, its type, the
        // permitted aggregation, and the evidence for a followQuery request.
        scalar.remove(List.of("time", "groups"));
        if (!series) return List.of(scalar);
        var timeline = node.deepCopy();
        timeline.remove(List.of("annual", "time"));
        return List.of(scalar, timeline);
    }

    private static boolean emptyArray(JsonNode source, String key) {
        var node = source.path(key);
        return !source.hasNonNull(key) || node.isArray() && node.isEmpty();
    }

    private static boolean annualMode(JsonNode node) {
        return node.isObject() && Set.of("latestComplete", "followQuery", "snapshot").contains(node.path("mode").asText(""));
    }

    // Some planners put additional numeric columns in groups on a current-year
    // card request. Such columns cannot be dimensions. Verify the annual grain
    // through the existing row/count probe, without turning them into metrics.
    static boolean misplacedMeasures(JsonNode source, Map<String, Field> fields) {
        var annual = source.path("annual");
        if (!(source instanceof ObjectNode node) || !Set.of("latestComplete", "followQuery")
                .contains(annual.path("mode").asText(""))) return false;
        var groups = source.path("groups");
        var token = annual.path("field").asText("");
        var year = fields.get(token);
        if (year == null || !yearColumn(year) || !groups.isArray() || groups.isEmpty() || groups.size() > 2
                || !emptyArray(source, "time") || !emptyArray(source, "groupQuotes")
                || source.has("timeQuote") || source.has("stages") || source.has("stageColumns")) return false;
        for (var key : groups) {
            var field = fields.get(key.asText(""));
            if (!key.isTextual() || field == null || field.id().equals(year.id()) || "-1".equals(field.id())
                    || field.agg() || field.parameterized() || !"q".equals(field.groupType())
                    || !Set.of(2, 3).contains(field.deType())) return false;
        }
        var scalar = node.deepCopy();
        scalar.remove("groups");
        return annualScope(scalar, token);
    }

    // Preserve the declared scope separately from the optional probes. A rejected
    // fragment, a depleted query budget or a surviving trend must not turn four
    // cards for one year into four independent maxima across the whole dataset.
    static Map<String, Request> declared(JsonNode answer, Map<String, String> aliases, String message) {
        var result = new LinkedHashMap<String, Request>();
        for (var source : answer.path("sources")) {
            var node = source.path("annual");
            if (!annualMode(node)) continue;
            String alias = source.path("dataset").asText("");
            String token = node.path("field").asText("");
            if (alias.contains("F") || !aliases.containsKey(alias)
                    || !token.startsWith(alias + "F") || !aliases.containsKey(token)) continue;
            var request = Request.from(aliases.get(token), node, message);
            if (request.dynamic()) result.putIfAbsent(aliases.get(alias), request);
        }
        return Map.copyOf(result);
    }

    static Request request(JsonNode node, Map<String, Field> fields, String message, boolean scalar) {
        if (!scalar) return null;
        if (!node.isMissingNode() && !node.isNull()) {
            var field = fields.get(node.path("field").asText());
            var mode = node.path("mode").asText("");
            if ("series".equals(mode)) return null;
            check(annualMode(node) && field != null && possible(field));
            var scope = Request.from(field.id(), node, message);
            // A verified whole-page selection includes the period cards. The
            // planner may cite that one instruction only in seriesQuote.
            if (scope.mode().equals("followQuery"))
                check(scope.filterSeries() || VisualizationIntentRouter.quoted(node.path("quote"), message));
            return scope;
        }
        // Only the schema is examined here. The model chooses explicit time intent.
        var years = fields.values().stream().filter(CreationYear::yearColumn).toList();
        return years.size() == 1 ? new Request(years.getFirst().id(), "auto", false) : null;
    }

    static boolean yearColumn(Field field) {
        return possible(field) && Set.of("统计年", "統計年", "统计年份", "统计年度", "統計年份", "統計年度", "年度", "年份", "year", "report_year")
                .contains(field.name().strip().toLowerCase(Locale.ROOT));
    }

    private static boolean possible(Field field) {
        return !field.agg() && !field.parameterized() && !"-1".equals(field.id()) && Set.of(0, 2).contains(field.deType());
    }

    static CreationYear resolve(CreationAnalysisPlan plan, CreationQueries.Reader reader) throws Exception {
        var request = plan.annual();
        if (request == null || !plan.tokens().containsKey("-1")) return null;
        var counts = new ArrayList<Metric>();
        counts.add(new Metric("-1", "count", null));
        var required = plan.dataset().fields().stream().filter(f -> !"-1".equals(f.id()) && !f.id().equals(request.field())
                        && plan.tokens().containsKey(f.id()) && !f.parameterized() && !f.agg()
                        && Set.of(2, 3).contains(f.deType()) && "q".equals(f.groupType()))
                .map(Field::id).toList();
        if (required.isEmpty() || required.size() > AnnualSnapshot.MAX_FIELDS) return null;
        boolean dynamic = request.dynamic();
        if (dynamic) required.forEach(key -> counts.add(new Metric(key, "count", null)));
        var rows = reader.aggregate(List.of(new Dimension(request.field(), null)), counts,
                dynamic ? AnnualSnapshot.MAX_YEARS : 1);
        if (!dynamic && rows.size() != 1) return null;
        var year = AnnualSnapshot.select(rows, request.field(), "-1", dynamic ? required : List.of("-1"));
        return year == null ? null : new CreationYear(request.field(), year,
                dynamic ? request.mode() : "snapshot", dynamic ? required : List.of());
    }

    boolean dynamic() { return !required.isEmpty(); }
    Filter current() { return new Filter(field, "eq", List.of(value)); }
    private Filter binding() { return dynamic() ? new Filter(field, "eq", List.of(value), required) : current(); }

    private boolean eligible(Plan page, Chart chart) {
        if (!chart.filters().isEmpty() || !chart.dimensions().isEmpty()
                || !Set.of("brief", "indicator", "gauge", "liquid").contains(chart.type())) return false;
        return dynamic() || page.queries() == null || page.queries().stream().noneMatch(q -> q.fieldId().equals(field)
                && q.targets().contains(chart.key()));
    }

    static boolean singlePeriod(Plan page, Chart chart, CreationObservations obs) {
        return verified(obs) && obs.plan.dataset().id().equals(chart.datasetId())
                && obs.year.eligible(page, chart);
    }

    private static boolean verified(CreationObservations obs) {
        return obs.year != null && Long.valueOf(1).equals(obs.rows)
                && Collections.disjoint(obs.limitations, Set.of("budget", "unavailable", "changed"));
    }

    static void reviewDeclared(Plan page, CreationFindings findings) {
        findings.annualRequests().forEach((id, request) -> {
            if (findings.observations().stream().anyMatch(obs -> id.equals(obs.plan.dataset().id())
                    && request.equals(obs.plan.annual()) && verified(obs))) return;
            if (page.charts().stream().anyMatch(c -> id.equals(c.datasetId()) && c.dimensions().isEmpty()
                    && Set.of("indicator", "brief", "gauge", "liquid").contains(c.type())))
                throw new InvalidAnswer("最新完整年度未核实。不能拼接各年的最大值，也不能改成固定年份。"
                        + "请用同一张按年份分组的表格展示各项原值，保留趋势并说明未确认最新完整年度。");
        });
    }

    // A single observed row is conclusive only for a verified, unfiltered
    // source. Never infer this from a sample, a selected period, a failed
    // probe or the current edition of a dynamic series.
    static Plan omitEmptyChoice(Plan plan, CreationFindings findings, JsonNode evidence) {
        if (plan.queries().isEmpty() || evidence.has("filterScopeQuote")
                || !evidence.path("authorRows").isEmpty()) return plan;
        var kept = new ArrayList<Query>();
        for (var query : plan.queries()) {
            var facts = findings.observations().stream()
                    .filter(obs -> query.datasetId().equals(obs.plan.dataset().id())).toList();
            if (query.row() == null && "single".equals(query.control()) && query.defaults().isEmpty()
                    && !facts.isEmpty() && facts.stream().allMatch(obs -> obs.singleRow()
                    && obs.limitations.isEmpty() && CreationFindings.verified(obs)
                    && obs.plan.dataset().fields().stream().anyMatch(field ->
                            query.fieldId().equals(field.id()) && yearColumn(field)))) continue;
            kept.add(query);
        }
        return kept.size() == plan.queries().size() ? plan : plan.withContent(plan.charts(), List.copyOf(kept));
    }

    // A single-select with no default will otherwise combine each column's
    // all-time maximum on first load. Fail closed if the annual review was
    // unavailable. Explicit independent extrema remain valid.
    static void reviewSelectors(Plan page, List<Dataset> datasets, CreationFindings findings, JsonNode evidence) {
        for (var query : page.queries()) {
            if (!"single".equals(query.control()) || !query.defaults().isEmpty()) continue;
            var dataset = datasets.stream().filter(d -> d.id().equals(query.datasetId())).findFirst().orElse(null);
            if (dataset == null || dataset.fields().stream().noneMatch(f -> f.id().equals(query.fieldId())
                    && yearColumn(f))) continue;
            var observations = findings == null ? List.<CreationObservations>of() : findings.observations().stream()
                    .filter(obs -> query.datasetId().equals(obs.plan.dataset().id())).toList();
            if (observations.stream().anyMatch(obs -> verified(obs) && obs.year.field().equals(query.fieldId())
                    && obs.year.dynamic())) continue;
            if (observations.stream().anyMatch(obs -> obs.singleRow() && obs.limitations.isEmpty()
                    && (obs.year == null || !obs.year.dynamic()))) {
                if (!evidence.has("filterScopeQuote"))
                    throw new InvalidAnswer("该来源已确认只有单期数据。请移除无其他年份可选的查询条件，保留原有指标和其他查询。"
                            + "若作者明确要求为单期数据添加年份选择器，在顶层用 filterScopeQuote 逐字摘录该要求。");
                continue;
            }
            if (evidence.has("annualExtremaQuote")) continue;
            long extrema = page.charts().stream()
                    .filter(c -> query.datasetId().equals(c.datasetId()) && query.targets().contains(c.key())
                            && c.dimensions().isEmpty() && c.filters().isEmpty()
                            && Set.of("brief", "indicator", "liquid", "gauge").contains(c.type()))
                    .flatMap(c -> c.metrics().stream())
                    .filter(m -> "max".equals(m.aggregation()) || "min".equals(m.aggregation()))
                    .map(Metric::fieldId).distinct().count();
            if (extrema > 1)
                throw new InvalidAnswer("年份选择器未核实初始年度，不能把多项跨年极值拼成当年指标。"
                        + "请保留趋势，用按年份分组的表格展示各项原值，说明未确认最新完整年度。"
                        + "仅当作者明确要求分别展示历年极值时，在顶层 annualExtremaQuote 摘录该要求原话。");
        }
    }

    static void review(Plan page, CreationObservations obs) {
        var request = obs.plan.annual();
        if (request == null || !request.explicit()) return;
        for (var chart : page.charts()) {
            if (!chart.datasetId().equals(obs.plan.dataset().id()) || !chart.dimensions().isEmpty()
                    || !chart.filters().isEmpty() || !Set.of("brief", "indicator").contains(chart.type())) continue;
            if (!verified(obs))
                throw new InvalidAnswer(obs.plan.alias() + " 未验证出唯一完整年度。不要分列取极值拼成一期，改用年度分组展示原值并说明范围。");
            var selectors = page.queries() == null ? List.<Query>of() : page.queries().stream()
                    .filter(q -> q.datasetId().equals(chart.datasetId()) && q.fieldId().equals(obs.year.field)
                            && q.targets().contains(chart.key())).toList();
            if (obs.year.dynamic() && selectors.stream().flatMap(q -> q.defaults().stream()).anyMatch(v -> !AnnualSnapshot.valid(v)))
                throw new InvalidAnswer("年度最新值由查询时计算，请用 defaults:[]。只有作者要求预选固定年份时才填写实际四位年份。");
            if ("followQuery".equals(obs.year.mode) && selectors.isEmpty())
                throw new InvalidAnswer("年度查询必须关联全部同源年度卡片，不要手写年份筛选。");
        }
    }

    // A report can refer to the future card bindings by positional identifiers
    // that do not exist until compilation. Recover only an unambiguous selector
    // covering the entire annual snapshot. The historical plots are excluded
    // from the final linkage by preservedSeries, not by guessing card indices.
    static boolean completeSelector(ObjectNode page, CreationFindings findings) {
        var screen = page.path("screen");
        if (findings == null || findings.annualRequests().size() != 1 || !screen.isObject()
                || page.has("filterScopeQuote") || page.has("fixedFilterQuote") || page.has("reuseContent")
                || !page.path("authorRows").isEmpty() || !screen.path("filters").isEmpty()
                || !page.path("queries").isArray() || page.get("queries").size() != 1
                || !(page.at("/queries/0") instanceof ObjectNode selector)
                || !"single".equals(selector.path("control").textValue()) || selector.has("row")
                || !selector.path("defaults").isArray() || !selector.get("defaults").isEmpty()
                || !selector.path("targets").isArray()) return false;
        var request = findings.annualRequests().entrySet().iterator().next();
        var scope = request.getValue();
        String source = selector.path("datasetId").textValue();
        String field = selector.path("fieldId").textValue();
        if (source == null || field == null || !source.equals(screen.path("datasetId").textValue())
                || !"latestComplete".equals(scope.mode()) || scope.filterSeries()
                || findings.observations().stream().noneMatch(obs -> verified(obs) && obs.year.dynamic()
                && request.getKey().equals(obs.plan.dataset().id()) && scope.equals(obs.plan.annual())
                && source.equals(obs.plan.alias()) && field.equals(obs.plan.tokens().get(scope.field())))) return false;
        var targets = new HashSet<String>();
        for (var token : selector.path("targets"))
            if (!token.isTextual() || token.textValue().isBlank() || !targets.add(token.textValue())) return false;
        var plots = page.path("charts");
        if (!plots.isArray() || plots.isEmpty()) return false;
        for (var chart : plots) {
            if (!source.equals(chart.path("datasetId").textValue()) || !chart.path("filters").isEmpty()
                    || !historical(chart.path("type").asText("")) || chart.path("dimensions").size() != 1
                    || !field.equals(chart.at("/dimensions/0/fieldId").textValue())
                    || !targets.remove(chart.path("key").textValue())) return false;
        }
        int dataPanels = 0;
        boolean namedPanel = false;
        int count = targets.size();
        for (var row : screen.path("rows")) for (var panel : row) {
            if (panel.path("items").isEmpty()) continue;
            if (!source.equals(panel.path("datasetId").asText(source)) || !panel.path("filters").isEmpty()
                    || panel.hasNonNull("rank") || panel.hasNonNull("plot")) return false;
            dataPanels++;
            namedPanel |= targets.remove(panel.path("key").textValue());
        }
        if (!namedPanel || count < dataPanels || targets.isEmpty()) return false;
        for (String token : targets) if (!token.matches("c[1-9][0-9]?")) return false;
        selector.put("targets", "all");
        return true;
    }

    private static boolean historical(String type) {
        return Set.of("line", "area", "area-stack", "bar", "bar-group", "bar-stack", "dual", "chart-mix-group").contains(type);
    }

    // A card selector on the same field as a historical series would collapse it to a single point.
    // Only narrow the generated linkage of a verified selector. Preserve explicit page-wide filtering,
    // presets, detail views, independent queries and all fixed conditions on the charts.
    static Set<String> preservedSeries(Query query, Plan page, CreationFindings findings) {
        if (findings == null) return Set.of();
        var scope = findings.annualRequests().get(query.datasetId());
        if (scope == null || !scope.dynamic() || scope.filterSeries()
                || !scope.field().equals(query.fieldId()) || !"single".equals(query.control())
                || !query.defaults().isEmpty()) return Set.of();
        var year = findings.observations().stream()
                .filter(obs -> query.datasetId().equals(obs.plan.dataset().id()) && scope.equals(obs.plan.annual())
                        && verified(obs) && obs.year.dynamic())
                .map(obs -> obs.year).findFirst().orElse(null);
        if (year == null) return Set.of();
        boolean selectsCards = false;
        var series = new HashSet<String>();
        for (var chart : page.charts()) {
            if (!query.datasetId().equals(chart.datasetId())) continue;
            if (query.targets().contains(chart.key()) && year.eligible(page, chart)) selectsCards = true;
            if (historical(chart.type()) && chart.dimensions().stream().anyMatch(d -> scope.field().equals(d.fieldId())))
                series.add(chart.key());
        }
        return selectsCards ? series : Set.of();
    }

    private static Query linkYears(Query query, Plan page, CreationFindings findings) {
        var series = preservedSeries(query, page, findings);
        if (Collections.disjoint(query.targets(), series)) return query;
        var targets = query.targets().stream().filter(key -> !series.contains(key)).toList();
        return new Query(query.key(), query.title(), query.datasetId(), query.fieldId(), query.control(),
                targets, query.defaults(), query.row());
    }

    /** Called after the model's scopes were checked and before the result is signed. */
    static Plan apply(Plan page, CreationFindings findings, Locale locale) {
        if (!CreationLayoutAgent.eligible(page)) return page;
        reviewDeclared(page, findings);
        var scopes = new LinkedHashMap<String, CreationYear>();
        for (var obs : findings.observations()) {
            String source = obs.plan.dataset().id();
            var declared = findings.annualRequests().get(source);
            if (verified(obs) && (declared == null || declared.equals(obs.plan.annual())))
                scopes.merge(source, obs.year, (first, next) -> first.dynamic() ? first : next);
        }
        if (scopes.isEmpty()) return page;
        var queries = page.queries() == null ? List.<Query>of() : page.queries();
        var labels = new LinkedHashSet<String>();
        var charts = new ArrayList<Chart>();
        for (var chart : page.charts()) {
            var scope = scopes.get(chart.datasetId());
            if (scope == null || !scope.eligible(page, chart)) {
                charts.add(chart);
                continue;
            }
            // Initial latest-complete and a selector can coexist. Derive the badge from the
            // actual control rather than labeling a user-selected historical year as latest.
            boolean selected = queries.stream().anyMatch(q -> q.datasetId().equals(chart.datasetId())
                    && q.fieldId().equals(scope.field()) && q.targets().contains(chart.key()));
            String period = scope.dynamic() ? Translator.getForLocale(locale, selected
                    ? "i18n_ai_visualization_selected_year" : "i18n_ai_visualization_latest_year") : scope.value;
            labels.add(period);
            String title = chart.title();
            if (scope.dynamic()) title = title.replace(scope.value + "年", "").replace(scope.value, "").strip();
            if (title.isEmpty()) title = period;
            charts.add(new Chart(chart.key(), title, chart.type(), chart.datasetId(), chart.dimensions(),
                    chart.metrics(), List.of(scope.binding()), chart.basis(), chart.questions(), chart.slot(), chart.limit()));
        }
        if (labels.isEmpty()) return page;
        var controls = queries.stream()
                .map(query -> linkYears(query, page, findings))
                .toList();
        Plan bound = page.withContent(List.copyOf(charts), controls);
        var design = bound.design();
        if (design == null || design.report() == null) return bound;
        var report = design.report();
        String badge = labels.size() == 1 ? labels.iterator().next() : null;
        if (badge != null && page.charts().stream().anyMatch(c -> !scopes.containsKey(c.datasetId()))
                && !badge.equals(report.period())) badge = null;
        var updated = new ScreenReport(report.badge(), report.kicker(), badge, report.source(), report.rows());
        return bound.withDesign(new PageDesign(design.version(), design.pattern(), design.composition(), design.intensity(),
                design.accent(), design.caption(), design.marks(), design.asset(), design.palettePattern(),
                design.cardImages(), design.effects(), updated));
    }
}

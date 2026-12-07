package io.dataease.ai.scene.visualization;

import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.ai.scene.calc.CalcFieldExpression;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;
import io.dataease.api.chart.request.ChartCalcFieldValidateRequest;
import io.dataease.chart.manage.ChartDataManage;
import io.dataease.visualization.dao.auto.mapper.SnapshotCoreChartViewRepository;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class NativePivotFormulas {
    static final String PATH = "/pivotFormulas";
    private static final Pattern ID = Pattern.compile("\\[(-?[0-9]{1,19})]");
    private static final Pattern AGGREGATE = Pattern.compile("\\b(?:SUM|COUNT|AVG|MIN|MAX)\\(");
    @jakarta.annotation.Resource
    private io.dataease.visualization.dao.auto.mapper.SnapshotDataVisualizationInfoRepository canvases;
    private final ChartDataManage chartData;
    private final SnapshotCoreChartViewRepository charts;

    public NativePivotFormulas(ChartDataManage chartData, SnapshotCoreChartViewRepository charts) {
        this.chartData = chartData;
        this.charts = charts;
    }

    private static InvalidAnswer invalid() {
        return new InvalidAnswer("Use row/col, total/subtotal, a bound metric alias and a scalar aggregate formula such as SUM([f1])/NULLIF(SUM([f2]),0). Reference permitted metric fields from this chart's dataset.");
    }

    static List<Map<String,String>> convert(Object value, Function<Object,String> field, boolean encode) {
        if (!(value instanceof List<?> rows) || rows.size() > 16) throw invalid();
        var result = new ArrayList<Map<String,String>>();
        var seen = new HashSet<List<String>>();
        for (Object raw : rows) {
            if (!(raw instanceof Map<?,?> row) || !(row.keySet().equals(Set.of("axis","total","metric","formula")) || row.keySet().equals(Set.of("axis","total","metric","formula","device")))
                    || !(row.get("axis") instanceof String axis) || !Set.of("row","col").contains(axis)
                    || !(row.get("total") instanceof String total) || !Set.of("total","subtotal").contains(total)
                    || !(row.get("formula") instanceof String input) || !(row.get("metric") instanceof String metric)) throw invalid();
            Object device = row.containsKey("device") ? row.get("device") : "desktop";
            if (!"desktop".equals(device) && !"mobile".equals(device)) throw invalid();
            String target = field.apply(metric);
            if (target == null || !seen.add(List.of((String)device,axis,total,target))) throw invalid();
            String formula;
            try {
                // The scalar parser admits only its supported functions, literals and verified field references.
                // The native Provider receives a reconstructed expression, never model-authored SQL.
                formula = CalcFieldExpression.bindPivot(input, token -> {
                    String id = encode ? token : field.apply(token);
                    if (id == null || encode && field.apply(id) == null) throw invalid();
                    return id;
                });
                if (!AGGREGATE.matcher(formula).find() || formula.indexOf('\'') >= 0) throw invalid();
                if (encode) formula = ID.matcher(formula).replaceAll(m -> Matcher.quoteReplacement("["+field.apply(m.group(1))+"]"));
            } catch (IllegalArgumentException ex) { throw invalid(); }
            var mapped = new LinkedHashMap<>(Map.of("axis",axis,"total",total,"metric",target,"formula",formula));
            if ("mobile".equals(device)) mapped.put("device","mobile");
            result.add(mapped);
        }
        return result;
    }

    void verify(Plan plan, Open opening, String canvas, List<Dataset> authorized) {
        if (plan.changes() == null) return;
        long count = plan.changes().stream().filter(c -> c.values() != null && c.values().get(PATH) instanceof List<?>)
                .mapToLong(c -> ((List<?>)c.values().get(PATH)).size()).sum();
        if (count > 16) throw invalid();
        for (var change : plan.changes()) {
            if (change.values() == null || !change.values().containsKey(PATH)) continue;
            var item = opening.components().stream().filter(c -> Objects.equals(c.id(),change.id())).findFirst().orElseThrow(NativePivotFormulas::invalid);
            if (!"table-pivot".equals(item.type()) || item.datasetId() == null || !item.id().matches("[1-9][0-9]{0,18}")) throw invalid();
            if (plan.changes().stream().anyMatch(c -> Objects.equals(c.id(),item.id()) && c.values() != null && c.values().keySet().stream()
                    .anyMatch(p -> p.equals("/type") || p.equals("/tableId") || p.equals("/yAxis") || p.contains("/calcTotals/cfg/") || p.contains("/calcSubTotals/cfg/")))) throw invalid();
            var dataset = authorized.stream().filter(d -> d.id().equals(item.datasetId())).findFirst().orElseThrow(NativePivotFormulas::invalid);
            Set<String> metrics = new HashSet<>();
            for (var f : dataset.fields()) if ("q".equals(f.groupType()) && !"-1".equals(f.id())) metrics.add(f.id());
            var chart = opening.nativeEdit().items().stream().filter(i -> i.id().equals(item.id())).findFirst().orElseThrow(NativePivotFormulas::invalid);
            if (!(chart.view().get("/yAxis") instanceof List<?> bound)) throw invalid();
            var formulas = convert(change.values().get(PATH), f -> f instanceof String id && metrics.contains(id) ? id : null,false);
            if (formulas.isEmpty()) throw invalid();
            if (formulas.stream().anyMatch(f -> "mobile".equals(f.get("device")))) {
                var info = opening.nativeEdit().resource();
                boolean enabled = info != null && info.containsKey("/mobileLayout") ? Boolean.TRUE.equals(info.get("/mobileLayout"))
                        : canvas.matches("[1-9][0-9]{0,18}") && canvases.findById(Long.parseLong(canvas)).map(c -> Boolean.TRUE.equals(c.getMobileLayout())).orElse(false);
                if (!"dashboard".equals(opening.canvasType()) || !enabled || plan.changes().stream().anyMatch(c ->
                        "dvInfo".equals(c.scope()) && c.values() != null && Boolean.FALSE.equals(c.values().get("/mobileLayout"))))
                    throw new InvalidAnswer("A mobile pivot formula requires this dashboard's independent mobile layout to be enabled.");
            }
            long chartId = Long.parseLong(item.id());
            var stored = charts.findById(chartId);
            if (stored.isPresent() && !Objects.equals(String.valueOf(stored.get().getSceneId()),canvas)) throw invalid();
            Set<String> checked = new HashSet<>();
            for (var formula : formulas) {
                if (!bound.contains(formula.get("metric"))) throw invalid();
                if (!checked.add(formula.get("formula"))) continue;
                var request = new ChartCalcFieldValidateRequest();
                request.setDatasetId(Long.valueOf(dataset.id()));
                // A new chart or a locally switched dataset has no persisted fields in this binding.
                request.setChartId(stored.isPresent() && Objects.equals(String.valueOf(stored.get().getTableId()),dataset.id()) ? chartId : -1L);
                request.setOriginName(formula.get("formula"));
                request.setParams(List.of());
                try { chartData.validateCalcField(request); }
                catch (Exception rejected) { throw new InvalidAnswer("The native data source rejected this pivot aggregate formula or its field access. Correct the expression using this dataset's available metrics."); }
            }
        }
    }
}

package io.dataease.ai.scene.visualization;

import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.chart.util.AuthoringDisplayUnit;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;

import java.util.*;

/** Expands a model-requested format into the native display slots of a single bound metric. */
record NativeMetricDisplay(String id, String fieldName, String fieldId, String suffix, Object divisor) {
    private static final String FIELD = "/yAxis/0/formatterCfg/";
    private static final String TOOLTIP = "/customAttr/tooltip/";
    private static final String LABEL = "/customAttr/label/";

    static NativeMetricDisplay from(NativeItem item, Component chart, List<Dataset> sources, Map<String, Object> cells) {
        if (chart.axes() == null || item.chartType() == null || item.chartType().startsWith("table-")) return null;
        var main = chart.axes().getOrDefault("/yAxis", List.of());
        if (main.size() != 1 || !chart.axes().getOrDefault("/yAxisExt", List.of()).isEmpty()
                || Objects.toString(main.getFirst().aggregation(), "").toLowerCase(Locale.ROOT).contains("count")
                || !(cells.get(FIELD + "suffix") instanceof String suffix)
                || !(cells.get(FIELD + "unit") instanceof Number divisor)
                || "percent".equals(cells.get(FIELD + "type"))) return null;
        var source = sources.stream().filter(ds -> ds.id().equals(chart.datasetId())).findFirst().orElse(null);
        if (source == null) return null;
        var measure = source.fields().stream().filter(f -> f.id().equals(main.getFirst().fieldId())
                && (f.deType() == 2 || f.deType() == 3) && f.percentPoints() == null).findFirst().orElse(null);
        return measure == null ? null : new NativeMetricDisplay(chart.id(),
                AuthoringDisplayUnit.annotated(measure.name(), measure.description()), measure.id(), suffix, divisor);
    }

    Map<String, Object> description() {
        return Map.of("field", fieldName, "currentDivisor", divisor, "currentSuffix", suffix);
    }

    NativeChange change(NativeItem item, Component chart, Map<String, Object> cells, NativeNumberFormat format) {
        String target = format.displayUnit();
        if (!AuthoringDisplayUnit.compatible(fieldName, target, null))
            throw new InvalidAnswer("目标单位与字段的原始单位不同，不能仅靠更改后缀完成换算。");
        // A stored scale such as 万元 is not an arbitrary previous suffix.
        if (!AuthoringDisplayUnit.alreadyIn(fieldName, suffix, null)
                || !AuthoringDisplayUnit.sameBase(fieldName, target)) format.verifyScale(suffix, divisor);
        var values = new LinkedHashMap<String, Object>();
        addGroup(values, cells, FIELD, format);
        updateTitleUnit(values, cells, format);
        String axis = Set.of("bar-horizontal", "bar-stack-horizontal").contains(item.chartType())
                ? "/customStyle/xAxis/" : "/customStyle/yAxis/";
        if (!Boolean.FALSE.equals(cells.get(axis + "show")) && !Boolean.FALSE.equals(cells.get(axis + "axisLabel/show")))
            addGroup(values, cells, axis + "axisLabelFormatter/", format);
        if (Boolean.TRUE.equals(cells.get(TOOLTIP + "show")))
            addSeries(values, cells, item, TOOLTIP + "seriesTooltipFormatter/", TOOLTIP + "tooltipFormatter/",
                    chart.axes().getOrDefault("/extTooltip", List.of()).isEmpty(), fieldId, format);
        if (!Boolean.FALSE.equals(cells.get(LABEL + "show")))
            addSeries(values, cells, item, LABEL + "seriesLabelFormatter/", LABEL + "labelFormatter/",
                    Boolean.TRUE.equals(cells.get(LABEL + "show")) && chart.axes().getOrDefault("/extLabel", List.of()).isEmpty(),
                    fieldId, format);
        return new NativeChange("set", "canvasViewInfo", id, values, null, null);
    }

    // A final unit annotation is part of the rendered chart title. Leave free-form wording intact.
    private void updateTitleUnit(Map<String, Object> values, Map<String, Object> cells, NativeNumberFormat format) {
        if (!(cells.get("/title") instanceof String title)) return;
        String previous = NativeNumberFormat.displayUnit(divisor, cells.get(FIELD + "unitLanguage"), suffix);
        String next = format.displayUnit();
        if (previous.isBlank() || next.isBlank() || previous.equals(next)) return;
        if (!title.endsWith("（" + previous + "）") && !title.endsWith("(" + previous + ")")) return;
        int start = title.length() - previous.length() - 1;
        String renamed = title.substring(0, start) + next + title.charAt(title.length() - 1);
        if (renamed.length() <= 100) values.put("/title", renamed);
    }

    private static void addSeries(Map<String, Object> values, Map<String, Object> cells, NativeItem item, String prefix,
                                  String defaultFormat, boolean defaultIsUnique, String fieldId, NativeNumberFormat format) {
        for (String path : cells.keySet()) {
            if (!path.startsWith(prefix) || !path.endsWith("/formatterCfg/unit")) continue;
            String row = path.substring(0, path.length() - "formatterCfg/unit".length());
            if (Boolean.FALSE.equals(cells.get(row + "show"))) continue;
            if (fieldId.equals(item.view().get(row + "id"))) {
                addGroup(values, cells, row + "formatterCfg/", format);
            } else {
                // The default might also feed this unrelated or unidentified series.
                defaultIsUnique = false;
            }
        }
        if (defaultIsUnique) addGroup(values, cells, defaultFormat, format);
    }

    private static boolean addGroup(Map<String, Object> values, Map<String, Object> cells,
                                    String root, NativeNumberFormat format) {
        if (!cells.keySet().containsAll(List.of(root + "unit", root + "unitLanguage", root + "suffix"))
                || "percent".equals(cells.get(root + "type"))) return false;
        values.put(root + "unit", format.divisor());
        values.put(root + "unitLanguage", format.language());
        values.put(root + "suffix", format.suffix());
        if (cells.containsKey(root + "explicitUnitLanguage")) values.put(root + "explicitUnitLanguage", true);
        if (format.decimalCount() != null) {
            // Native automatic formatting bypasses decimal rounding.
            if (!cells.containsKey(root + "type") || !cells.containsKey(root + "decimalCount"))
                throw new InvalidAnswer("当前显示位置没有可写的小数位配置，请核对指标格式。");
            values.put(root + "type", "value");
            values.put(root + "decimalCount", format.decimalCount());
        } else if (cells.containsKey(root + "type") && cells.get(root + "type") == null) {
            values.put(root + "type", "value");
        }
        return true;
    }

}

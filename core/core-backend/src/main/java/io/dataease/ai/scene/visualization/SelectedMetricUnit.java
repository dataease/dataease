package io.dataease.ai.scene.visualization;

import io.dataease.api.ai.conversation.AiVisualizationDtos.*;
import java.util.*;
import java.util.regex.Pattern;

/** An unqualified display-unit edit on a selected, single-measure Cartesian chart. */
record SelectedMetricUnit(String id, String field, String display, Map<String, Object> writes) {
    private static final Pattern REQUEST = Pattern.compile(
            "^(?:(?:麻烦|麻煩|请|請|帮我|幫我|给我|給我)\\s*)*(?:把|将|將)?\\s*"
                    + "([\\p{L}\\p{N}_ ]{1,64}?)(?:的)?(?:显示|顯示|展示)?(?:单位|單位)\\s*"
                    + "(?:改为|改為|改成|调整为|調整為|设为|設為|设置为|設置為|切换为|切換為|换成|換成)\\s*"
                    + "([\\p{L}]{1,16})\\s*[。.!！]?$");
    private static final String FIELD = "/yAxis/0/formatterCfg/";
    private static final String AXIS = "/customStyle/yAxis/";
    private static final String TOOLTIP = "/customAttr/tooltip/";
    private static final String LABEL = "/customAttr/label/";

    static SelectedMetricUnit resolve(Open open, NativeItem item, Component selected, List<Dataset> sources, Map<String, Object> cells) {
        if (item == null || selected == null || !Set.of("bar", "line").contains(Objects.toString(item.chartType(), ""))
                || open.plan() != null || selected.axes() == null || cells.isEmpty()) return null;
        var request = REQUEST.matcher(Objects.toString(open.purpose(), "").strip());
        if (!request.matches()) return null;
        String subject = request.group(1).strip();
        String unit = request.group(2);
        var main = selected.axes().getOrDefault("/yAxis", List.of());
        if (main.size() != 1 || !selected.axes().getOrDefault("/yAxisExt", List.of()).isEmpty()) return null;
        var source = sources.stream().filter(ds -> ds.id().equals(selected.datasetId())).findFirst().orElse(null);
        if (source == null) return null;
        var measure = source.fields().stream().filter(f -> f.id().equals(main.getFirst().fieldId())
                && (f.deType() == 2 || f.deType() == 3) && f.percentPoints() == null).findFirst().orElse(null);
        if (measure == null || subject.isEmpty()) return null;
        boolean matches = subject.equals(measure.name()) || Objects.toString(selected.title(), "").contains(subject);
        if (!matches || open.components().stream().anyMatch(c -> !c.id().equals(selected.id()) && subject.equals(c.title()))) return null;
        if (source.fields().stream().anyMatch(f -> !f.id().equals(measure.id()) && subject.equals(f.name()))) return null;
        if (!(cells.get(FIELD + "suffix") instanceof String originalSuffix) || "percent".equals(cells.get(FIELD + "type"))) return null;
        var format = NativeNumberFormat.scaledUnit(unit, originalSuffix, cells.get(FIELD + "unit"));
        if (format == null && unit.equals(originalSuffix) && cells.get(FIELD + "unit") instanceof Number n && n.doubleValue() == 1
                && NativeNumberFormat.hasScale(unit)) {
            return new SelectedMetricUnit(selected.id(), measure.name(), unit, Map.of());
        }
        if (format == null) return null;

        var values = new LinkedHashMap<String, Object>();
        if (!addGroup(values, cells, FIELD, format)) return null;
        if (!Boolean.FALSE.equals(cells.get(AXIS + "show")) && !Boolean.FALSE.equals(cells.get(AXIS + "axisLabel/show"))) {
            addGroup(values, cells, AXIS + "axisLabelFormatter/", format);
        }
        if (Boolean.TRUE.equals(cells.get(TOOLTIP + "show"))) {
            addSeries(values, cells, item, TOOLTIP + "seriesTooltipFormatter/", TOOLTIP + "tooltipFormatter/",
                    selected.axes().getOrDefault("/extTooltip", List.of()).isEmpty(), measure.id(), format);
        }
        if (!Boolean.FALSE.equals(cells.get(LABEL + "show"))) {
            addSeries(values, cells, item, LABEL + "seriesLabelFormatter/", LABEL + "labelFormatter/",
                    Boolean.TRUE.equals(cells.get(LABEL + "show")) && selected.axes().getOrDefault("/extLabel", List.of()).isEmpty(),
                    measure.id(), format);
        }
        return new SelectedMetricUnit(selected.id(), measure.name(), unit, Collections.unmodifiableMap(values));
    }

    private static void addSeries(Map<String, Object> values, Map<String, Object> cells, NativeItem item, String prefix,
                                  String defaultFormat, boolean defaultIsUnique, String fieldId, NativeNumberFormat.Unit format) {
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
                                    String root, NativeNumberFormat.Unit format) {
        if (!cells.keySet().containsAll(List.of(root + "unit", root + "unitLanguage", root + "suffix"))
                || "percent".equals(cells.get(root + "type"))) return false;
        values.put(root + "unit", format.divisor());
        values.put(root + "unitLanguage", format.language());
        values.put(root + "suffix", format.suffix());
        if (cells.containsKey(root + "explicitUnitLanguage")) values.put(root + "explicitUnitLanguage", true);
        if (cells.containsKey(root + "type") && cells.get(root + "type") == null) values.put(root + "type", "value");
        return true;
    }

    NativeChange change() {
        return new NativeChange("set", "canvasViewInfo", id, writes, null, null);
    }
}

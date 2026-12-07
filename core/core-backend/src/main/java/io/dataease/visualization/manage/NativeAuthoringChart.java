package io.dataease.visualization.manage;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Chart;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Filter;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Metric;
import io.dataease.chart.util.PercentScale;
import io.dataease.extensions.view.dto.ChartViewDTO;
import io.dataease.extensions.view.dto.ChartViewFieldDTO;
import io.dataease.extensions.view.dto.FormatterCfgDTO;
import io.dataease.extensions.view.filter.FilterTreeItem;
import io.dataease.extensions.view.filter.FilterTreeObj;
import org.springframework.beans.BeanUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

import static io.dataease.visualization.manage.AuthoringCanvasBinder.check;
import static io.dataease.visualization.manage.AuthoringCanvasBinder.invalid;

final class NativeAuthoringChart {
    private NativeAuthoringChart() { }

    record Theme(String background, String surface, String text, List<String> colors) {
        static Theme of(String key) {
            return switch (Objects.toString(key, "keep")) {
                case "business" -> new Theme("#f5f6f7", "#ffffff", "#1f2329",
                        List.of("#3370ff", "#36aa9c", "#e99842", "#855bc8", "#df6680"));
                case "teal" -> new Theme("#eaf5f5", "#faffff", "#133c44",
                        List.of("#16818a", "#397ec2", "#1b9f84", "#916ab5", "#cb8350"));
                case "keep" -> null;
                default -> throw invalid();
            };
        }
    }

    static String render(String type) {
        return "indicator".equals(type) ? "custom" : "antv";
    }

    static String type(Chart c) {
        boolean grouped = c.dimensions().size() == 2;
        return switch (c.type()) {
            case "bar" -> grouped ? "bar-group" : "bar";
            case "line" -> "line";
            case "dual" -> "chart-mix-group";
            case "table" -> "table-normal";
            case "pie", "indicator" -> c.type();
            default -> throw invalid();
        };
    }

    static ChartViewDTO bind(Chart chart, ChartViewDTO input, long id, Map<String, ChartViewFieldDTO> fields) {
        String type = type(chart);
        check(type.equals(input.getType()) && render(type).equals(input.getRender())
                && chart.title().equals(input.getTitle()) && chart.datasetId().equals(Objects.toString(input.getTableId())));
        emptyBindings(input, false);
        var dimensions = chart.dimensions().stream()
                .map(d -> axis(fields.get(d.fieldId()), d.dateStyle(), null)).toList();
        var metrics = chart.metrics().stream()
                .map(m -> axis(fields.get(m.fieldId()), null, m)).toList();
        boolean mix = type.startsWith("chart-mix");
        boolean series = Set.of("line", "bar-group", "chart-mix-group", "chart-mix-dual-line").contains(type)
                && dimensions.size() == 2;
        var view = base(id, chart.title(), type);
        view.setTableId(input.getTableId());
        view.setXAxis(match(series ? dimensions.subList(0, 1) : dimensions, input.getXAxis()));
        view.setXAxisExt(match(series ? dimensions.subList(1, 2) : List.of(), input.getXAxisExt()));
        view.setExtBubble(match(mix && series ? dimensions.subList(1, 2) : List.of(), input.getExtBubble()));
        view.setYAxis(match(mix ? metrics.subList(0, 1) : metrics, input.getYAxis()));
        view.setYAxisExt(match(mix ? metrics.subList(1, metrics.size()) : List.of(), input.getYAxisExt()));
        var filter = filters(chart.filters(), fields);
        var submitted = input.getCustomFilter() == null ? new FilterTreeObj() : input.getCustomFilter();
        check(filter.equals(submitted));
        view.setCustomFilter(filter);
        return view;
    }

    static void emptyBindings(ChartViewDTO input, boolean query) {
        check(input.getData() == null && input.getSql() == null && input.getSourceTableId() == null
                && input.getChartExtRequest() == null && input.getDataFrom() == null && !Boolean.TRUE.equals(input.getIsPlugin())
                && !Boolean.TRUE.equals(input.getLinkageActive()) && !Boolean.TRUE.equals(input.getJumpActive())
                && Stream.of(input.getExtColor(), input.getExtStack(), input.getExtTooltip(), input.getExtLabel(),
                input.getViewFields(), input.getDrillFields(), input.getCalParams(), input.getDrillFilters(),
                input.getFlowMapStartName(), input.getFlowMapEndName(), input.getSortPriority())
                .allMatch(v -> v == null || v.isEmpty()));
        if (query) {
            check(Stream.of(input.getXAxis(), input.getXAxisExt(), input.getYAxis(), input.getYAxisExt(), input.getExtBubble())
                    .allMatch(v -> v == null || v.isEmpty()));
            check(input.getCustomFilter() == null || new FilterTreeObj().equals(input.getCustomFilter()));
        }
    }

    static ChartViewDTO base(long id, String title, String type) {
        var view = new ChartViewDTO();
        view.setId(id);
        view.setTitle(title);
        view.setType(type);
        view.setRender(render(type));
        view.setResultMode("custom");
        view.setResultCount(1000);
        view.setIsPlugin(false);
        view.setRefreshViewEnable(false);
        view.setRefreshTime(5);
        view.setRefreshUnit("minute");
        view.setXAxis(List.of());
        view.setXAxisExt(List.of());
        view.setYAxis(List.of());
        view.setYAxisExt(List.of());
        view.setExtBubble(List.of());
        view.setExtStack(List.of());
        view.setExtTooltip(List.of());
        view.setExtLabel(List.of());
        view.setDrillFields(List.of());
        view.setViewFields(List.of());
        view.setSortPriority(List.of());
        view.setFlowMapStartName(List.of());
        view.setFlowMapEndName(List.of());
        view.setCustomFilter(new FilterTreeObj());
        return view;
    }

    private static ChartViewFieldDTO axis(ChartViewFieldDTO source, String dateStyle, Metric metric) {
        check(source != null);
        var field = new ChartViewFieldDTO();
        BeanUtils.copyProperties(source, field);
        field.setSort(metric == null && Objects.equals(source.getDeType(), 1) ? "asc" : "none");
        field.setDateStyle(Objects.requireNonNullElse(dateStyle, "y_M_d"));
        field.setDatePattern("date_sub");
        field.setSummary(metric == null ? null : "none".equals(metric.aggregation()) ? "" : metric.aggregation());
        field.setFormatterCfg(format(metric, source));
        field.setCustomSort(List.of());
        field.setFilter(List.of());
        field.setHide(false);
        return field;
    }

    private static FormatterCfgDTO format(Metric metric, ChartViewFieldDTO source) {
        String unit = metric == null ? null : metric.unit();
        var f = new FormatterCfgDTO().setType("auto").setUnitLanguage("ch").setUnit(1).setSuffix("")
                .setDecimalCount(2).setThousandSeparator(true);
        if (unit == null || unit.isBlank()) return f;
        if ("%".equals(unit)) {
            var points = PercentScale.isPercentagePoints(source);
            if (points == null) points = metric.percentPoints();
            if (points == null) return f;
            return points ? f.setType("value").setSuffix("%") : f.setType("percent");
        }
        var units = Map.of("千", 1000, "万", 10000, "百万", 1000000, "亿", 100000000, "K", 1000, "M", 1000000, "B", 1000000000);
        var scaled = java.util.regex.Pattern.compile("^(百万|亿|万|千|[KMB](?=$|[^a-zA-Z]))(.*)$").matcher(unit);
        if (scaled.matches()) {
            var prefix = scaled.group(1);
            return f.setType("value").setUnit(units.get(prefix)).setSuffix(scaled.group(2))
                    .setUnitLanguage(Set.of("K", "M", "B").contains(prefix) ? "en" : "ch")
                    .setExplicitUnitLanguage(true);
        }
        return f.setType("value").setSuffix(unit);
    }

    private static List<ChartViewFieldDTO> match(List<ChartViewFieldDTO> expected, List<ChartViewFieldDTO> input) {
        check(input != null && expected.size() == input.size());
        for (int i = 0; i < expected.size(); i++) {
            var f = expected.get(i);
            var supplied = input.get(i);
            check(supplied != null && Objects.equals(f.getId(), supplied.getId())
                    && Objects.equals(f.getSummary(), supplied.getSummary())
                    && Objects.equals(f.getDateStyle(), supplied.getDateStyle())
                    && Objects.equals(f.getDatePattern(), supplied.getDatePattern())
                    && Objects.equals(f.getSort(), supplied.getSort())
                    && (supplied.getFilter() == null || supplied.getFilter().isEmpty())
                    && (supplied.getCompareCalc() == null || Objects.equals(f.getCompareCalc(), supplied.getCompareCalc())));
            var fmt = supplied.getFormatterCfg();
            check(fmt != null && Set.of("ch", "en").contains(fmt.getUnitLanguage()));
            var expectedFormat = f.getFormatterCfg();
            // Unit 1 is language-neutral. The plan fixes the language of an explicit scaling unit.
            if (expectedFormat.getUnit() == 1) expectedFormat.setUnitLanguage(fmt.getUnitLanguage());
            if (Boolean.TRUE.equals(expectedFormat.getExplicitUnitLanguage()) && fmt.getExplicitUnitLanguage() == null) {
                fmt.setExplicitUnitLanguage(true);
            }
            check(expectedFormat.equals(fmt));
        }
        return expected;
    }

    private static FilterTreeObj filters(List<Filter> filters, Map<String, ChartViewFieldDTO> fields) {
        var tree = new FilterTreeObj();
        var items = new ArrayList<FilterTreeItem>();
        for (var f : filters == null ? List.<Filter>of() : filters) {
            var field = fields.get(f.fieldId());
            check(field != null);
            switch (f.operator()) {
                case "in" -> {
                    var item = rule(field, null, null);
                    item.setFilterType("enum");
                    item.setEnumValue(f.values());
                    items.add(item);
                }
                case "not_in" -> f.values().forEach(v -> items.add(rule(field, "not_eq", v)));
                case "between" -> {
                    check(f.values().size() == 2);
                    items.add(rule(field, "ge", f.values().getFirst()));
                    items.add(rule(field, "le", f.values().getLast()));
                }
                case "eq", "not_eq" -> items.add(rule(field, f.operator(), f.values().getFirst()));
                default -> throw invalid();
            }
        }
        if (!items.isEmpty()) {
            tree.setLogic("and");
            tree.setItems(items);
        }
        return tree;
    }

    private static FilterTreeItem rule(ChartViewFieldDTO field, String op, String value) {
        var item = new FilterTreeItem();
        item.setType("item");
        item.setFieldId(field.getId());
        item.setFilterType("logic");
        item.setFilterTypeTime("dateValue");
        item.setTerm(op);
        item.setValue(value);
        return item;
    }

    static void style(ObjectMapper mapper, ChartViewDTO view, ObjectNode visual, Theme theme, Integer font) {
        var basic = visual.withObject("/customAttr/basicStyle");
        if (font != null) check(font >= 10 && font <= 72);
        if (theme != null && basic.path("seriesColor").isEmpty()
                && "default".equals(basic.path("colorScheme").asText("default"))
                && !visual.at("/senior/threshold/enable").asBoolean()) {
            basic.set("colors", mapper.valueToTree(theme.colors()));
        }
        font(visual, "/customStyle/text", "fontSize", 16, "color", theme, font);
        font(visual, "/customStyle/legend", "fontSize", 12, "color", theme, font);
        for (var a : List.of("xAxis", "yAxis", "yAxisExt")) {
            font(visual, "/customStyle/" + a, "fontSize", 12, "color", theme, font);
            font(visual, "/customStyle/" + a + "/axisLabel", "fontSize", 12, "color", theme, font);
        }
        font(visual, "/customAttr/label", "fontSize", 12, "color", theme, font);
        if ("indicator".equals(view.getType())) {
            font(visual, "/customAttr/indicator", "fontSize", 20, null, theme, font);
            font(visual, "/customAttr/indicatorName", "fontSize", 18, "color", theme, font);
        }
        if ("table-normal".equals(view.getType())) {
            font(visual, "/customAttr/tableCell", "tableItemFontSize", 12, "tableFontColor", theme, font);
            for (var key : List.of("tableTitleFontSize", "tableTitleCornerFontSize", "tableTitleColFontSize"))
                font(visual, "/customAttr/tableHeader", key, 12, null, theme, font);
        }
        var metrics = Stream.concat(view.getYAxis().stream(), view.getYAxisExt().stream()).toList();
        if (metrics.stream().noneMatch(f -> !"auto".equals(f.getFormatterCfg().getType()))) return;
        for (String axis : List.of("yAxis", "yAxisExt")) {
            var fields = "yAxis".equals(axis) ? view.getYAxis() : view.getYAxisExt();
            if (!fields.isEmpty() && fields.stream().map(ChartViewFieldDTO::getFormatterCfg).distinct().count() == 1) {
                visual.withObject("/customStyle/" + axis).set("axisLabelFormatter", mapper.valueToTree(fields.getFirst().getFormatterCfg()));
            }
        }
        var tips = visual.withObject("/customAttr/tooltip").putArray("seriesTooltipFormatter");
        for (var metric : metrics) {
            tips.addObject().put("id", metric.getId().toString()).put("show", true)
                    .set("formatterCfg", mapper.valueToTree(metric.getFormatterCfg()));
        }
    }

    private static void font(ObjectNode visual, String path, String key, int size, String colorKey, Theme theme, Integer font) {
        if (!(visual.at(path) instanceof ObjectNode node)) return;
        if (font != null || theme != null) node.put(key, font != null ? font : size);
        if (theme != null && colorKey != null) node.put(colorKey, theme.text());
    }
}

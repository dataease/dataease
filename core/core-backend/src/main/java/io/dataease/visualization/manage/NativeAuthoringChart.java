package io.dataease.visualization.manage;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Chart;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Filter;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Metric;
import io.dataease.chart.util.AuthoringDisplayUnit;
import io.dataease.chart.util.PercentScale;
import io.dataease.extensions.view.dto.ChartViewDTO;
import io.dataease.extensions.view.dto.ChartViewFieldDTO;
import io.dataease.extensions.view.dto.FormatterCfgDTO;
import io.dataease.extensions.view.filter.DynamicTimeSetting;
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

    static String render(String type) {
        return "indicator".equals(type) ? "custom" : "antv";
    }

    static String type(Chart c) {
        return type(c, null);
    }

    static String type(Chart c, String mark) {
        boolean grouped = c.dimensions().size() == 2;
        return switch (c.type()) {
            case "bar" -> grouped ? "bar-group" : "horizontal".equals(mark) && c.metrics().size() == 1 ? "bar-horizontal" : "bar";
            case "line" -> "line";
            case "dual" -> "chart-mix-group";
            case "table" -> "table-normal";
            case "detail" -> "table-info";
            case "pie" -> "donut".equals(mark) ? "pie-donut" : "pie";
            case "indicator", "funnel" -> c.type();
            default -> throw invalid();
        };
    }

    static ChartViewDTO bind(Chart chart, ChartViewDTO input, long id, Map<String, ChartViewFieldDTO> fields) {
        return bind(chart, input, id, fields, null);
    }

    static ChartViewDTO bind(Chart chart, ChartViewDTO input, long id, Map<String, ChartViewFieldDTO> fields, String mark) {
        String type = type(chart, mark);
        check(type.equals(input.getType()) && render(type).equals(input.getRender())
                && chart.title().equals(input.getTitle()) && chart.datasetId().equals(Objects.toString(input.getTableId())));
        emptyBindings(input, false);
        boolean defaultOrder = chart.dimensions().stream().allMatch(d -> d.sort() == null)
                && chart.metrics().stream().allMatch(m -> m.sort() == null);
        var dimensions = chart.dimensions().stream()
                .map(d -> axis(fields.get(d.fieldId()), d.dateStyle(), null, d.sort(), defaultOrder)).toList();
        var metrics = chart.metrics().stream()
                .map(m -> axis(fields.get(m.fieldId()), null, m, m.sort(), false)).toList();
        boolean mix = type.startsWith("chart-mix");
        boolean series = Set.of("line", "bar-group", "chart-mix-group", "chart-mix-dual-line").contains(type)
                && dimensions.size() == 2;
        var view = base(id, chart.title(), type);
        if (chart.limit() != null) {
            check("custom".equals(input.getResultMode()) && chart.limit().equals(input.getResultCount()));
            view.setResultCount(chart.limit());
        } else if ("table-info".equals(type) && "all".equals(input.getResultMode())) {
            // The server-owned native defaults for a detail table use
            // server-side pagination. Keep the same totals as its preview.
            view.setResultMode("all");
        }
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

    private static ChartViewFieldDTO axis(ChartViewFieldDTO source, String dateStyle, Metric metric, String sort, boolean defaultOrder) {
        check(source != null);
        var field = new ChartViewFieldDTO();
        BeanUtils.copyProperties(source, field);
        field.setSort(Objects.requireNonNullElse(sort, defaultOrder && Objects.equals(source.getDeType(), 1) ? "asc" : "none"));
        field.setDateStyle(Objects.requireNonNullElse(dateStyle, "y_M_d"));
        field.setDatePattern("date_sub");
        // Counting a dimension produces a measure on this chart only.
        if (metric != null && ("count".equals(metric.aggregation()) || "count_distinct".equals(metric.aggregation())))
            field.setGroupType("q");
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
        String annotated = AuthoringDisplayUnit.annotated(source.getName(), source.getDescription());
        boolean alreadyScaled = AuthoringDisplayUnit.alreadyIn(annotated, unit, metric.aggregation());
        if ("%".equals(unit)) {
            var points = PercentScale.isPercentagePoints(source);
            if (points == null) points = metric.percentPoints();
            if (points == null && alreadyScaled) points = true;
            if (points == null) return f;
            return points ? f.setType("value").setSuffix("%") : f.setType("percent");
        }
        var conversion = AuthoringDisplayUnit.conversion(annotated, unit, metric.aggregation());
        if (conversion.target() > 0) f.setUnitLanguage(conversion.language()).setExplicitUnitLanguage(true);
        else if (Set.of("count", "count_distinct").contains(metric.aggregation())) f.setDecimalCount(0);
        return f.setType("value").setUnit(conversion.divisor()).setSourceUnit(conversion.multiplier())
                .setSuffix(conversion.suffix());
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
                case "period" -> {
                    String granularity = f.periodGranularity();
                    check(granularity != null && Objects.equals(field.getDeType(), 1));
                    var item = rule(field, "eq", null);
                    var setting = new DynamicTimeSetting();
                    setting.setTimeGranularity(granularity);
                    setting.setRelativeToCurrent(f.values().getFirst());
                    item.setFilterTypeTime("dynamicDate");
                    item.setTimeType(granularity);
                    item.setDynamicTimeSetting(setting);
                    items.add(item);
                }
                case "between" -> {
                    check(f.values().size() == 2);
                    items.add(rule(field, "ge", f.values().getFirst()));
                    items.add(rule(field, "le", f.values().getLast()));
                }
                case "latest" -> {
                    var item = rule(field, "eq", f.values().getFirst());
                    io.dataease.chart.manage.DailySnapshot.mark(item);
                    items.add(item);
                }
                case "eq", "not_eq" -> {
                    var item = rule(field, f.operator(), f.values().getFirst());
                    if (f.latestCompleteYear() != null)
                        item.configurationExtension("latestCompleteYear", Map.of("year", f.values().getFirst(), "field", f.fieldId(),
                                "fields", f.latestCompleteYear()));
                    items.add(item);
                }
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

    static void style(ObjectMapper mapper, ChartViewDTO view, ObjectNode visual, Integer font) {
        if (font != null) {
            check(font >= 10 && font <= 72);
            var style = visual.withObject("/customStyle");
            for (var section : List.of("text", "legend", "xAxis", "yAxis", "yAxisExt")) {
                var part = style.withObject("/" + section);
                part.put("fontSize", font);
                if (part.get("axisLabel") instanceof ObjectNode label) label.put("fontSize", font);
            }
            visual.withObject("/customAttr/label").put("fontSize", font);
            if ("indicator".equals(view.getType())) {
                visual.withObject("/customAttr/indicator").put("fontSize", font);
                visual.withObject("/customAttr/indicatorName").put("fontSize", font);
            }
            if (Set.of("table-normal", "table-info").contains(view.getType())) {
                visual.withObject("/customAttr/tableCell").put("tableItemFontSize", font);
                for (var key : List.of("tableTitleFontSize", "tableTitleCornerFontSize", "tableTitleColFontSize"))
                    visual.withObject("/customAttr/tableHeader").put(key, font);
            }
        }
        var metrics = Stream.concat(view.getYAxis().stream(), view.getYAxisExt().stream()).toList();
        if (metrics.stream().noneMatch(f -> !"auto".equals(f.getFormatterCfg().getType()))) return;
        for (String axis : List.of("yAxis", "yAxisExt")) {
            var fields = "yAxis".equals(axis) ? view.getYAxis() : view.getYAxisExt();
            if (!fields.isEmpty() && fields.stream().map(ChartViewFieldDTO::getFormatterCfg).distinct().count() == 1) {
                String display = "bar-horizontal".equals(view.getType()) && "yAxis".equals(axis) ? "xAxis" : axis;
                visual.withObject("/customStyle/" + display).set("axisLabelFormatter", mapper.valueToTree(fields.getFirst().getFormatterCfg()));
            }
        }
        var tips = visual.withObject("/customAttr/tooltip").putArray("seriesTooltipFormatter");
        for (var metric : metrics) {
            tips.addObject().put("id", metric.getId().toString()).put("show", true)
                    .set("formatterCfg", mapper.valueToTree(metric.getFormatterCfg()));
        }
    }
}

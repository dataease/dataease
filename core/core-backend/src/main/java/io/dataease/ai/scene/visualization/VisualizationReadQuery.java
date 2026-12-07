package io.dataease.ai.scene.visualization;

import io.dataease.extensions.view.dto.*;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Field;

import java.util.*;
import java.util.stream.Stream;

import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.*;

/** Only the native aggregate chart's effective, reproducible viewing controls may be replayed. */
final class VisualizationReadQuery {
    private static final Set<String> OPERATORS = Set.of("eq", "not_eq", "lt", "gt", "le", "ge", "in", "not in",
            "like", "not like", "between", "null", "not_null", "empty", "not_empty", "like_left", "like_right");
    static final Set<String> TYPES = Set.of("indicator", "bar", "bar-horizontal", "bar-group", "line", "pie");
    private static final Set<String> AGGREGATIONS = Set.of("sum", "avg", "count", "count_distinct", "min", "max",
            "stddev_pop", "var_pop", "stddev_samp", "var_samp");
    private static final Set<String> DATE_STYLES = Set.of("y", "y_Q", "y_M", "y_W", "y_M_d", "H_m_s",
            "y_M_d_H", "y_M_d_H_m", "y_M_d_H_m_s");
    static final int MAX_GROUPS = 32;

    static ChartExtRequest apply(ChartViewDTO view, ChartExtRequest effective, Map<String, Field> authorizedFields) {
        var fields = authorizedFields.keySet();
        check(TYPES.contains(view.getType()) && !Boolean.TRUE.equals(view.getIsPlugin()) && !list(view.getYAxis()).isEmpty());
        var axes = Stream.of(view.getXAxis(), view.getXAxisExt(), view.getYAxis(), view.getYAxisExt(), view.getExtStack(),
                view.getExtLabel(), view.getExtTooltip(), view.getDrillFields()).flatMap(v -> list(v).stream()).toList();
        check(axes.stream().allMatch(f -> f != null && fields.contains(String.valueOf(f.getId()))));
        // Native grouped points identify measures by field ID. Two aggregations on the same field
        // cannot be distinguished in that representation.
        if (!"indicator".equals(view.getType())) unique(view.getYAxis(), ChartViewFieldDTO::getId);
        for (var axis : list(view.getYAxis())) {
            var field = authorizedFields.get(String.valueOf(axis.getId()));
            String summary = Objects.toString(axis.getSummary(), "");
            check(field != null && (AGGREGATIONS.contains(summary) || field.agg() && summary.isBlank()));
        }
        checkFilterFields(view.getCustomFilter(), fields);
        ChartExtRequest selected = effective == null ? new ChartExtRequest() : effective;
        check(!Boolean.TRUE.equals(selected.getExcelExportFlag()) && list(selected.getOuterParamsFilters()).isEmpty()
                && list(selected.getWebParamsFilters()).isEmpty());
        var safe = new ChartExtRequest();
        safe.setFilter(filters(selected.getFilter(), view.getId(), fields));
        safe.setLinkageFilters(filters(selected.getLinkageFilters(), view.getId(), fields));
        var steps = items(selected.getDrill(), 8);
        var drillFields = list(view.getDrillFields());
        if (!steps.isEmpty()) {
            check(steps.size() < drillFields.size());
            var allowed = drillFields.stream().map(ChartViewFieldDTO::getId).collect(java.util.stream.Collectors.toSet());
            for (int i = 0; i < steps.size(); i++) {
                Long expectedId = drillFields.get(i).getId();
                var dimensions = items(steps.get(i).getDimensionList(), 8);
                check(dimensions.stream().anyMatch(d -> expectedId.equals(d.getId())));
                for (var dimension : dimensions) {
                    check(allowed.contains(dimension.getId()));
                    text(dimension.getValue(), 256);
                }
            }
        }
        safe.setDrill(steps);
        // Limit at the native query, and report the limit in the model evidence.
        int max = MAX_GROUPS + 1;
        if ("custom".equals(view.getResultMode()) && view.getResultCount() != null)
            max = Math.min(max, view.getResultCount());
        if ("custom".equals(selected.getResultMode()) && selected.getResultCount() != null)
            max = Math.min(max, selected.getResultCount());
        check(max > 0 && (selected.getGoPage() == null || selected.getGoPage() <= 1));
        safe.setResultMode("custom");
        safe.setResultCount(max);
        safe.setCache(false);
        return safe;
    }

    private static void checkFilterFields(io.dataease.extensions.view.filter.FilterTreeObj tree, Set<String> fields) {
        if (tree == null) return;
        for (var item : list(tree.getItems())) {
            if ("tree".equals(item.getType())) checkFilterFields(item.getSubTree(), fields);
            else check(item.getFieldId() != null && fields.contains(item.getFieldId().toString()));
        }
    }

    private static List<ChartExtFilterDTO> filters(List<ChartExtFilterDTO> source, Long viewId, Set<String> fields) {
        var result = new ArrayList<ChartExtFilterDTO>();
        for (var f : items(source, 32)) {
            if (!list(f.getViewIds()).isEmpty() && !f.getViewIds().contains(viewId)) continue;
            check(!Boolean.TRUE.equals(f.getIsTree()) && f.getTreePaths() == null && f.getCustomFilter() == null
                    && list(f.getParameters()).isEmpty() && fields.contains(f.getFieldId())
                    && OPERATORS.contains(Objects.toString(f.getOperator(), "")) && f.getFilterType() >= 0 && f.getFilterType() <= 2);
            if (optional(f.getTimeZone(), 64) != null) java.time.ZoneId.of(f.getTimeZone());
            if (optional(f.getDateStyle(), 32) != null) check(DATE_STYLES.contains(f.getDateStyle()));
            if (optional(f.getDatePattern(), 32) != null) check(Set.of("date_sub", "date_format").contains(f.getDatePattern()));
            var clean = new ChartExtFilterDTO();
            clean.setFieldId(f.getFieldId());
            clean.setOperator(f.getOperator());
            clean.setValue(strings(f.getValue(), 100, 512));
            clean.setViewIds(List.of(viewId));
            clean.setComponentId(f.getComponentId());
            clean.setFilterType(f.getFilterType());
            clean.setTimeZone(optional(f.getTimeZone(), 64));
            clean.setDateStyle(optional(f.getDateStyle(), 32));
            clean.setDatePattern(optional(f.getDatePattern(), 32));
            result.add(clean);
        }
        return result;
    }

    static <T> List<T> list(List<T> v) { return v == null ? List.of() : v; }
    private VisualizationReadQuery() { }
}

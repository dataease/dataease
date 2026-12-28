package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.ai.support.AiErrors;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;
import io.dataease.api.ai.runtime.AiPromptFingerprint;
import io.dataease.chart.manage.ChartDataManage;
import io.dataease.chart.manage.ChartViewQueryManage;
import io.dataease.dataset.manage.DatasetGroupManage;
import io.dataease.dataset.manage.PermissionManage;
import io.dataease.extensions.view.dto.*;
import io.dataease.extensions.view.filter.DynamicTimeSetting;
import io.dataease.extensions.view.filter.FilterTreeItem;
import io.dataease.extensions.view.filter.FilterTreeObj;
import io.dataease.permission.util.V3UserUtil;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Component;

import java.util.*;

/** Native, aggregate-only queries. No SQL, table names, expressions, axes or caller identities from the model. */
@Component
final class CreationQueries {
    private final ChartViewQueryManage columns;
    private final ChartDataManage charts;
    private final DatasetGroupManage datasets;
    private final PermissionManage permissions;
    private final ObjectMapper mapper;

    CreationQueries(ChartViewQueryManage columns, ChartDataManage charts, DatasetGroupManage datasets,
                    PermissionManage permissions, ObjectMapper mapper) {
        this.columns = columns;
        this.charts = charts;
        this.datasets = datasets;
        this.permissions = permissions;
        this.mapper = mapper;
    }

    String rowPolicy(String id) {
        var rows = permissions.getRowPermissionsTree(VisualizationCatalog.id(id), V3UserUtil.getUid());
        try {
            return AiPromptFingerprint.of(new Prompt(mapper.writeValueAsString(rows)));
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw AiErrors.error("permission_unconfirmed");
        }
    }

    interface Reader {
        List<Map<String, Object>> aggregate(List<Dimension> axes, List<Metric> metrics, int cap) throws Exception;
    }

    Reader open(CreationAnalysisPlan plan) {
        long id = VisualizationCatalog.id(plan.dataset().id());
        var parameters = datasets.getSqlParams(List.of(id));
        if (parameters != null && !parameters.isEmpty()) return null;
        // Use full, current field definitions only inside the native engine. The catalog excludes masked columns.
        var directory = new HashMap<String, String>();
        plan.dataset().fields().forEach(f -> directory.put(f.id(), f.dataeaseName()));
        var fields = new HashMap<String, ChartViewFieldDTO>();
        columns.listByDQ(id, null, null).values().forEach(group -> group.forEach(field -> {
            String key = String.valueOf(field.getId());
            if (!Boolean.TRUE.equals(field.getDesensitized()) && plan.tokens().containsKey(key)
                    && Objects.equals(directory.get(key), field.getDataeaseName()))
                fields.put(key, field);
        }));
        if (!fields.keySet().containsAll(plan.tokens().keySet())) throw AiErrors.error("scope_changed");
        return (axes, metrics, cap) -> {
            var view = view(id, plan.filters(), cap);
            for (var dimension : axes) {
                var field = mapper.convertValue(fields.get(dimension.fieldId()), ChartViewFieldDTO.class);
                if (dimension.dateStyle() != null) {
                    field.setDateStyle(dimension.dateStyle());
                    field.setSort("asc");
                }
                view.getXAxis().add(field);
            }
            for (var metric : metrics) {
                var field = mapper.convertValue(fields.get(metric.fieldId()), ChartViewFieldDTO.class);
                field.setGroupType("q");
                field.setSummary("none".equals(metric.aggregation()) ? "" : metric.aggregation());
                view.getYAxis().add(field);
            }
            if (axes.isEmpty()) {
                view.setRender("custom");
                view.setType("indicator");
            }
            var keys = new LinkedHashMap<String, String>();
            for (var field : List.of(view.getXAxis(), view.getYAxis())) {
                for (var f : field) keys.put(f.getId().toString(), f.getDataeaseName());
            }
            if (metrics.isEmpty() || keys.size() != axes.size() + metrics.size()
                    || new HashSet<>(keys.values()).size() != keys.size()) throw AiErrors.error("invalid");
            return project(charts.calcData(view), keys, cap);
        };
    }

    private static ChartViewDTO view(long dataset, List<Filter> filters, int cap) {
        var view = new ChartViewDTO();
        view.setTableId(dataset);
        view.setSceneId(0L);
        view.setRender("antv");
        view.setType("bar");
        view.setIsPlugin(false);
        view.setXAxis(new ArrayList<>());
        view.setYAxis(new ArrayList<>());
        view.setXAxisExt(new ArrayList<>());
        view.setYAxisExt(new ArrayList<>());
        view.setExtLabel(new ArrayList<>());
        view.setExtTooltip(new ArrayList<>());
        view.setExtStack(new ArrayList<>());
        view.setDrillFields(new ArrayList<>());
        view.setViewFields(new ArrayList<>());
        view.setCalParams(new ArrayList<>());
        view.setCustomAttr(new HashMap<>());
        view.setCustomStyle(new HashMap<>());
        view.setSenior(new HashMap<>());
        view.setCustomFilter(conditions(filters));
        var request = new ChartExtRequest();
        request.setCache(false);
        request.setFilter(List.of());
        request.setLinkageFilters(List.of());
        request.setDrill(List.of());
        request.setResultMode("custom");
        request.setResultCount(cap + 1);
        view.setChartExtRequest(request);
        return view;
    }

    // Mirrors buildFilters in authoringChartOptions. A rejected predicate must never widen the query.
    static FilterTreeObj conditions(List<Filter> filters) {
        var tree = new FilterTreeObj();
        tree.setLogic("and");
        var items = new ArrayList<FilterTreeItem>();
        for (var filter : filters) {
            var values = filter.values();
            switch (filter.operator()) {
                case "period" -> {
                    String grain = filter.periodGranularity();
                    if (grain == null) throw AiErrors.error("invalid");
                    var field = item(filter, "eq", null);
                    field.setFilterTypeTime("dynamicDate");
                    field.setTimeType(grain);
                    var setting = new DynamicTimeSetting();
                    setting.setRelativeToCurrent(values.getFirst());
                    setting.setTimeGranularity(grain);
                    field.setDynamicTimeSetting(setting);
                    items.add(field);
                }
                case "in" -> {
                    var field = item(filter, null, null);
                    field.setFilterType("enum");
                    field.setEnumValue(new ArrayList<>(values));
                    items.add(field);
                }
                case "not_in" -> values.forEach(value -> items.add(item(filter, "not_eq", value)));
                case "between" -> {
                    items.add(item(filter, "ge", values.getFirst()));
                    items.add(item(filter, "le", values.getLast()));
                }
                case "eq", "not_eq" -> items.add(item(filter, filter.operator(), values.getFirst()));
                default -> throw AiErrors.error("invalid");
            }
        }
        tree.setItems(items);
        return tree;
    }

    private static FilterTreeItem item(Filter filter, String term, String value) {
        var item = new FilterTreeItem();
        item.setType("item");
        item.setFieldId(VisualizationCatalog.id(filter.fieldId()));
        item.setFilterType("logic");
        item.setFilterTypeTime("dateValue");
        item.setTerm(term);
        item.setValue(value);
        return item;
    }

    private static List<Map<String, Object>> project(ChartViewDTO view, Map<String, String> keys, int cap) {
        if (view == null || view.getData() == null || !(view.getData().get("tableRow") instanceof List<?> rows))
            throw AiErrors.error("visualization_no_results");
        var result = new ArrayList<Map<String, Object>>();
        for (Object row : rows) {
            if (!(row instanceof Map<?, ?> values) || !values.keySet().containsAll(keys.values()))
                throw AiErrors.error("visualization_no_results");
            var point = new HashMap<String, Object>();
            keys.forEach((id, name) -> point.put(id, values.get(name)));
            result.add(point);
            if (result.size() > cap) break;
        }
        return result;
    }
}

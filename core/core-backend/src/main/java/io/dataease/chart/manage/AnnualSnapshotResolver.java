package io.dataease.chart.manage;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.chart.util.AnnualSnapshot;
import io.dataease.chart.util.NativeAggregate;
import io.dataease.exception.DEException;
import io.dataease.extensions.view.dto.*;
import io.dataease.extensions.view.filter.FilterTreeItem;
import io.dataease.extensions.view.filter.FilterTreeObj;
import io.dataease.i18n.Translator;
import io.dataease.utils.BeanUtils;

import java.util.*;

/** Resolve this chart’s annual binding again on refresh. Never persist or cache the effective year. */
final class AnnualSnapshotResolver {
    private static final ObjectMapper FILTERS = new ObjectMapper();
    private AnnualSnapshotResolver() { }

    record Binding(FilterTreeObj filter, String year) { }

    @FunctionalInterface
    interface Read { ChartViewDTO execute(ChartViewDTO view) throws Exception; }

    static Binding resolve(ChartViewDTO view, List<ChartViewFieldDTO> directory, Set<Long> permitted,
                           Set<String> masked, ChartViewQueryManage fields, Read read) throws Exception {
        var tree = view.getCustomFilter();
        if (tree == null || tree.getItems() == null || tree.getItems().size() != 1) return null;
        var item = tree.getItems().getFirst();
        if (item == null || !(item.configurationExtensions().get(AnnualSnapshot.MARKER) instanceof Map<?, ?> spec)
                || !"eq".equals(item.getTerm()) || !"logic".equals(item.getFilterType())
                || !AnnualSnapshot.valid(item.getValue()) || !item.getValue().equals(spec.get("year"))) return null;
        // A manual change of field, condition or year detaches the dynamic selection.
        if (item.getFieldId() == null) throw invalid();
        if (!item.getFieldId().toString().equals(spec.get("field"))) return null;
        if (!(spec.get("fields") instanceof List<?> required) || required.isEmpty()
                || required.size() > AnnualSnapshot.MAX_FIELDS || new HashSet<>(required).size() != required.size())
            throw invalid();
        var available = new HashMap<String, ChartViewFieldDTO>();
        for (var field : directory) {
            if (field.getId() == null || field.getDeType() == null || field.getDataeaseName() == null
                    || field.getDataeaseName().isBlank()) continue;
            if (permitted.contains(field.getId()) && !masked.contains(field.getDataeaseName())
                    && !Boolean.TRUE.equals(field.getDesensitized()) && !field.isAgg())
                available.put(field.getId().toString(), field);
        }
        var year = available.get(item.getFieldId().toString());
        if (year == null || !Set.of(0, 2).contains(year.getDeType())) throw invalid();
        // Use only server-resolved fields. The inner read has no dynamic marker and goes through calcData,
        // including row permissions, current query controls, and the provider's own aggregation.
        var probe = NativeAggregate.view(view.getTableId(), new FilterTreeObj(), AnnualSnapshot.MAX_YEARS);
        inheritControls(view, probe);
        probe.getXAxis().add(column(year, false));
        var total = fields.transFieldDTO(List.of(fields.createCountField(view.getTableId()))).getFirst();
        probe.getYAxis().add(total);
        var names = new ArrayList<String>();
        for (var id : required) {
            var field = available.get(id);
            if (field == null || field == year || !Set.of(2, 3).contains(field.getDeType())) throw invalid();
            probe.getYAxis().add(column(field, true));
            names.add(field.getDataeaseName());
        }
        var result = read.execute(probe);
        if (result == null || result.getData() == null || !(result.getData().get("tableRow") instanceof List<?> data))
            throw invalid();
        var rows = new ArrayList<Map<?, ?>>();
        for (var row : data) {
            if (!(row instanceof Map<?, ?> values)) throw invalid();
            rows.add(values);
        }
        var value = AnnualSnapshot.select(rows, year.getDataeaseName(), total.getDataeaseName(), names);
        if (value == null) throw invalid().setMessageKey(AnnualSnapshot.MISSING_YEAR);
        var resolved = new FilterTreeItem();
        BeanUtils.copyBean(resolved, item);
        resolved.setValue(value);
        var local = new FilterTreeObj();
        local.setLogic("and");
        local.setItems(new ArrayList<>(List.of(resolved)));
        return new Binding(local, value);
    }

    static FilterTreeObj copyFilters(FilterTreeObj filters) {
        return FILTERS.convertValue(filters, FilterTreeObj.class);
    }

    static void inheritControls(ChartViewDTO view, ChartViewDTO probe) {
        // Targeted controls match viewIds and share access is checked against the scene.
        // Filter collection mutates parameter and linkage trees, so each read needs its own copy.
        probe.setId(view.getId());
        probe.setSceneId(view.getSceneId());
        if (view.getChartExtRequest() != null) {
            var request = FILTERS.convertValue(view.getChartExtRequest(), ChartExtRequest.class);
            var target = probe.getChartExtRequest();
            target.setUser(request.getUser());
            target.setFilter(request.getFilter());
            target.setLinkageFilters(request.getLinkageFilters());
            target.setOuterParamsFilters(request.getOuterParamsFilters());
            target.setWebParamsFilters(request.getWebParamsFilters());
        }
    }

    private static ChartViewFieldDTO column(ChartViewFieldDTO original, boolean measure) {
        var field = new ChartViewFieldDTO();
        BeanUtils.copyBean(field, original);
        field.setGroupType(measure ? "q" : "d");
        field.setSummary(measure ? "count" : "");
        field.setSort("none");
        return field;
    }

    private static DEException invalid() {
        return new DEException(io.dataease.result.ResultCode.DATA_IS_WRONG.code(),
                Translator.get(AnnualSnapshot.MISSING_YEAR));
    }
}

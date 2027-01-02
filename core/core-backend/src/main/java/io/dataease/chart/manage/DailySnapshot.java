package io.dataease.chart.manage;

import io.dataease.chart.util.NativeAggregate;
import io.dataease.exception.DEException;
import io.dataease.extensions.view.dto.ChartViewDTO;
import io.dataease.extensions.view.dto.ChartViewFieldDTO;
import io.dataease.extensions.view.filter.FilterTreeItem;
import io.dataease.extensions.view.filter.FilterTreeObj;
import io.dataease.i18n.Translator;
import io.dataease.result.ResultCode;
import io.dataease.utils.BeanUtils;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;

/** A balance has many rows per day. Select one visible date, then group its rows normally. */
public final class DailySnapshot {
    private DailySnapshot() { }

    public static final String MARKER = "latestSnapshotDate";
    public static final String MISSING = "i18n_ai_visualization_missing_snapshot_date";

    public static void mark(FilterTreeItem item) {
        item.configurationExtension(MARKER, Map.of("field", item.getFieldId().toString(), "date", item.getValue()));
    }

    record Binding(FilterTreeObj conditions, String date) { }

    static Binding resolve(ChartViewDTO view, List<ChartViewFieldDTO> directory, Set<Long> permitted,
                          Set<String> masked, ChartViewQueryManage fields, Read read) throws Exception {
        var tree = view.getCustomFilter();
        if (tree == null || tree.getItems() == null) return null;
        int position = -1;
        for (int index = 0; index < tree.getItems().size(); index++) {
            var item = tree.getItems().get(index);
            if (item == null || !(item.configurationExtensions().get(MARKER) instanceof Map<?, ?> spec)) continue;
            // Editing the effective native predicate detaches the AI binding.
            if (!"logic".equals(item.getFilterType()) || !"eq".equals(item.getTerm()) || item.getFieldId() == null
                    || !item.getFieldId().toString().equals(spec.get("field")) || !Objects.equals(item.getValue(), spec.get("date")))
                continue;
            if (position >= 0 || !"and".equalsIgnoreCase(tree.getLogic())) throw invalid();
            position = index;
        }
        if (position < 0) return null;
        var target = tree.getItems().get(position);
        var id = target.getFieldId();
        var source = directory.stream().filter(f -> id.equals(f.getId())).findFirst().orElseThrow(DailySnapshot::invalid);
        if (!permitted.contains(id) || source.getDataeaseName() == null || masked.contains(source.getDataeaseName())
                || Boolean.TRUE.equals(source.getDesensitized()) || source.isAgg()
                || !Integer.valueOf(1).equals(source.getDeType())) throw invalid();

        // Retain local predicates, query controls and row permissions. Remove
        // the sole marker before re-entering the native query engine.
        var remaining = new FilterTreeObj();
        remaining.setLogic("and");
        var others = new ArrayList<>(tree.getItems());
        others.remove(position);
        // The native engine mutates the filter tree while preparing SQL.
        remaining.setItems(others);
        remaining = AnnualSnapshotResolver.copyFilters(remaining);
        var probe = NativeAggregate.view(view.getTableId(), remaining, 1);
        AnnualSnapshotResolver.inheritControls(view, probe);
        String day = readDay(probe, source, fields, read);
        var scoped = AnnualSnapshotResolver.copyFilters(tree);
        scoped.getItems().get(position).setValue(day);
        return new Binding(scoped, day);
    }

    @FunctionalInterface
    public interface Read { ChartViewDTO execute(ChartViewDTO view) throws Exception; }

    public static String readDay(ChartViewDTO probe, ChartViewFieldDTO source,
                                 ChartViewQueryManage fields, Read read) throws Exception {
        var axis = new ChartViewFieldDTO();
        BeanUtils.copyBean(axis, source);
        axis.setGroupType("d");
        axis.setSummary("");
        axis.setDateStyle("y_M_d");
        axis.setSort("desc");
        probe.getXAxis().add(axis);
        probe.getYAxis().add(fields.transFieldDTO(List.of(fields.createCountField(probe.getTableId()))).getFirst());
        var result = read.execute(probe);
        if (result == null || result.getData() == null || !(result.getData().get("tableRow") instanceof List<?> data))
            throw invalid();
        return newest(data, source.getDataeaseName());
    }

    static String newest(List<?> rows, String field) {
        // The extra row covers providers that order nulls first.
        LocalDate latest = null;
        for (var item : rows) {
            if (!(item instanceof Map<?, ?> row) || !row.containsKey(field)) throw invalid();
            Object value = row.get(field);
            if (value == null || "".equals(value)) continue;
            try {
                var date = LocalDate.parse(value.toString());
                if (latest == null || date.isAfter(latest)) latest = date;
            } catch (DateTimeParseException invalidDate) {
                throw invalid();
            }
        }
        if (latest == null) throw invalid();
        return latest.toString();
    }

    private static DEException invalid() {
        return new DEException(ResultCode.DATA_IS_WRONG.code(), Translator.get(MISSING)).setMessageKey(MISSING);
    }
}

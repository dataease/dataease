package io.dataease.chart.charts.impl.numeric;

import io.dataease.engine.trans.CustomWhere2Str;
import io.dataease.engine.utils.Utils;
import io.dataease.extensions.view.dto.ChartExtFilterDTO;
import io.dataease.extensions.view.filter.FilterTreeItem;
import io.dataease.extensions.view.filter.FilterTreeObj;
import io.dataease.utils.BeanUtils;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Map;
import java.util.function.Function;

/**
 * 按对比字段复制业务日期条件，保留其他字段和过滤树的逻辑关系
 */
final class MetricWindow {
    private final Long field;
    private final ChronoUnit unit;
    private final List<ChartExtFilterDTO> ranges = new ArrayList<>();
    private FilterTreeItem condition;
    private int matches;
    private ZoneId zone = ZoneId.systemDefault();
    private Long start;
    private Long end;
    private boolean missing;
    private boolean ambiguous;

    MetricWindow(Long field, ChronoUnit unit) {
        this.field = field;
        this.unit = unit;
    }

    boolean groupsByDate(Long id) {
        return field.equals(id);
    }

    /**
     * 分组比平移单位更粗时，一个本期分组可能跨越多个历史分组，不能直接取其中一个
     */
    boolean supportsGrouping(String style) {
        return switch (style == null ? "" : style) {
            case "y", "y_Q", "M_d" -> unit == ChronoUnit.YEARS;
            case "y_M" -> unit != ChronoUnit.DAYS;
            case "y_W" -> false;
            default -> true;
        };
    }

    /**
     * 由本期分组反查上一期，避免月末或闰日复用同一个基期值
     */
    String previousMember(String key, String style) {
        if (key == null) {
            return null;
        }
        if ("H_m_s".equals(style) || "M_d".equals(style)) {
            return key;
        }
        if (key.length() < 4) {
            return null;
        }
        String date = key.replace('/', '-');
        try {
            if ("y".equals(style) || "y_Q".equals(style)) {
                return (Integer.parseInt(key.substring(0, 4)) - 1) + key.substring(4);
            }
            if ("y_M".equals(style)) {
                var prior = YearMonth.parse(date).minus(1, unit);
                return prior.toString().replace('-', key.charAt(4));
            }
            if (date.length() < 10) {
                return null;
            }
            var current = LocalDate.parse(date.substring(0, 10));
            var prior = current.minus(1, unit);
            if (unit != ChronoUnit.DAYS && current.getDayOfMonth() != prior.getDayOfMonth()) {
                return null;
            }
            return prior.toString().replace('-', key.charAt(4)) + key.substring(10);
        } catch (DateTimeParseException | NumberFormatException ignored) {
            // 无法唯一定位历史分组时不使用同名的本期数据
            return null;
        }
    }

    boolean ambiguous() {
        return ambiguous;
    }

    boolean matched() {
        return start != null || end != null;
    }

    boolean missing() {
        return missing;
    }

    /**
     * 先对同一字段的所有条件取交集，再整体平移，避免拆开的月初和月末丢失自然月语义
     */
    List<ChartExtFilterDTO> copyFilters(List<ChartExtFilterDTO> filters) {
        var result = new ArrayList<ChartExtFilterDTO>(filters.size());
        for (var filter : filters) {
            if (!field.toString().equals(filter.getFieldId()) || filter.getValue() == null || filter.getValue().isEmpty()
                    || "null".equals(filter.getOperator()) || "not_null".equals(filter.getOperator())) {
                result.add(filter);
                continue;
            }
            var values = filter.getValue();
            if (!"between".equalsIgnoreCase(filter.getOperator()) || values.size() != 2) {
                ambiguous = true;
                continue;
            }
            if (filter.getTimeZone() != null && !filter.getTimeZone().isBlank()) {
                zone = ZoneId.of(filter.getTimeZone());
            }
            lower(Long.parseLong(values.getFirst()));
            upper(Long.parseLong(values.getLast()));
            var copy = BeanUtils.copyBean(new ChartExtFilterDTO(), filter);
            ranges.add(copy);
            result.add(copy);
        }
        return result;
    }

    private void lower(long value) {
        start = start == null ? value : Math.max(start, value);
    }

    private void upper(long value) {
        end = end == null ? value : Math.min(end, value);
    }

    FilterTreeObj copyTree(FilterTreeObj tree) {
        if (tree == null || tree.getItems() == null) {
            return tree;
        }
        int before = matches;
        var copy = BeanUtils.copyBean(new FilterTreeObj(), tree);
        List<FilterTreeItem> items = new ArrayList<>();
        for (var item : tree.getItems()) {
            var target = BeanUtils.copyBean(new FilterTreeItem(), item);
            items.add(target);
            if (item.getSubTree() != null) {
                target.setSubTree(copyTree(item.getSubTree()));
            } else if (Objects.equals(field, item.getFieldId()) && !"null".equals(item.getTerm()) && !"not_null".equals(item.getTerm())) {
                var dates = Utils.parseDateTimeValue(CustomWhere2Str.fixValue(item));
                long first = dates.get("startTime");
                long last = dates.get("endTime");
                switch (item.getTerm()) {
                    case "eq" -> {
                        lower(first);
                        upper(last);
                    }
                    case "ge" -> lower(first);
                    case "gt" -> lower(last + 1);
                    case "le" -> upper(last);
                    case "lt" -> upper(first - 1);
                    default -> ambiguous = true;
                }
                // 交集只写回一次，避免多条上下界条件重复生成相同的 SQL
                matches++;
                if (condition == null) {
                    condition = target;
                } else {
                    items.removeLast();
                }
            }
        }
        // 日期与其他条件组成并集时不能从中推导唯一的对比窗口
        if (before != matches && tree.getItems().size() > 1 && "or".equalsIgnoreCase(tree.getLogic())) {
            ambiguous = true;
        }
        copy.setItems(items);
        return copy;
    }

    /**
     * 只对缺失的一端查询最值，保留用户给定的另一端。副本仅供对比期查询使用
     */
    Map<String, Object> prepare(Function<Boolean, String> boundary) {
        String auto = "";
        if (start == null || end == null) {
            boolean minimum = start == null;
            String value = boundary.apply(minimum);
            if (value == null || value.isBlank()) {
                missing = true;
                return Map.of();
            }
            var dates = Utils.parseDateTimeValue(value);
            if (minimum) {
                start = dates.get("startTime");
                auto = "start";
            } else {
                end = dates.get("endTime");
                auto = "end";
            }
        }
        if (start > end) {
            missing = true;
            return Map.of();
        }
        var prior = previous(start, end, zone);
        for (var filter : ranges) {
            filter.setValue(List.of(String.valueOf(prior[0]), String.valueOf(prior[1])));
        }
        if (condition != null) {
            var subtree = new FilterTreeObj();
            subtree.setLogic("and");
            subtree.setItems(List.of(bound(condition, "ge", prior[0]), bound(condition, "le", prior[1])));
            condition.setType("tree");
            condition.setSubTree(subtree);
        }
        return Map.of("current", dates(start, end), "prior", missing ? List.of() : dates(prior[0], prior[1]), "auto", auto);
    }

    private List<String> dates(long from, long to) {
        var formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(zone);
        return List.of(formatter.format(Instant.ofEpochMilli(from)), formatter.format(Instant.ofEpochMilli(to)));
    }

    private FilterTreeItem bound(FilterTreeItem source, String term, long ts) {
        var item = BeanUtils.copyBean(new FilterTreeItem(), source);
        item.setTerm(term);
        item.setValue(Utils.transLong2Str(ts));
        item.setFilterTypeTime("dateValue");
        item.setDynamicTimeSetting(null);
        return item;
    }

    long[] previous(long start, long end, ZoneId zone) {
        if (start > end) {
            throw MetricBoardHandler.error("metric_board.date");
        }
        ZonedDateTime a = Instant.ofEpochMilli(start).atZone(zone);
        ZonedDateTime b = Instant.ofEpochMilli(end).atZone(zone);
        var from = a.minus(1, unit);
        var to = b.minus(1, unit);
        // 单日缺少对应日期时保留空值；完整月则保留月末边界
        if (a.toLocalDate().equals(b.toLocalDate())) {
            missing |= unit != ChronoUnit.DAYS && from.getDayOfMonth() != a.getDayOfMonth();
        } else if (unit != ChronoUnit.DAYS && b.getDayOfMonth() == b.toLocalDate().lengthOfMonth()
                && a.getDayOfMonth() == 1 && a.toLocalTime().toSecondOfDay() == 0
                && (b.toLocalTime().toSecondOfDay() == 86399 || b.toLocalTime().toSecondOfDay() == 0)) {
            to = to.withDayOfMonth(to.toLocalDate().lengthOfMonth());
        }
        return new long[]{from.toInstant().toEpochMilli(), to.toInstant().toEpochMilli()};
    }
}

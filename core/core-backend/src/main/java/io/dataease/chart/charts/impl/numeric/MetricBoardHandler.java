package io.dataease.chart.charts.impl.numeric;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.api.dataset.union.DatasetGroupInfoDTO;
import io.dataease.chart.charts.impl.DefaultChartHandler;
import io.dataease.chart.constant.ChartConstants;
import io.dataease.chart.utils.ChartDataBuild;
import io.dataease.engine.sql.SQLProvider;
import io.dataease.engine.trans.Dimension2SQLObj;
import io.dataease.engine.trans.ExtWhere2Str;
import io.dataease.engine.utils.Utils;
import io.dataease.extensions.datasource.dto.DatasourceRequest;
import io.dataease.extensions.view.util.FieldUtil;
import io.dataease.exception.DEException;
import io.dataease.extensions.datasource.dto.DatasourceSchemaDTO;
import io.dataease.extensions.datasource.model.SQLMeta;
import io.dataease.extensions.datasource.provider.Provider;
import io.dataease.extensions.view.dto.*;
import io.dataease.extensions.view.filter.FilterTreeObj;
import io.dataease.i18n.Translator;
import io.dataease.result.ResultCode;
import io.dataease.utils.BeanUtils;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.IntStream;

/**
 * 本期、对比期和趋势分别聚合，避免从日汇总反推去重数和比率
 */
@Component
public class MetricBoardHandler extends DefaultChartHandler {
    private static final ObjectMapper MAPPER = new ObjectMapper()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
    private static final Map<String, Set<String>> PERIODS = Map.of(
            "y", Set.of("year_mom"),
            "y_M", Set.of("month_mom", "year_yoy"),
            "y_M_d", Set.of("day_mom", "month_yoy", "year_yoy"));
    private static final int MAX_CELLS = 200_000;

    private record Item(String type, String resultData) {}
    private record Comparison(Long timeFieldId, String grain, List<Item> items) {}
    private record Metric(String uid, String parentUid, Comparison comparison) {}
    private record Trend(boolean enabled, Long timeFieldId, String scope, Set<String> uids, String grain,
                         String resultMode, Integer resultCount, Boolean followMain) {
        TrendTime time() {
            // 历史看板默认按日展示全部，全部模式下保留的最近周期数不参与分组
            return new TrendTime(timeFieldId, grain == null ? "y_M_d" : grain,
                    "recent".equals(resultMode) ? resultCount : null);
        }
    }
    private record TrendTime(Long fieldId, String grain, Integer recent) {}
    private record TrendBatch(ChartViewFieldDTO field, Map<String, ChartViewFieldDTO> metrics) {}
    private record TrendQuery(String scope, List<String> members) {}
    private record TrendPlan(List<ChartViewFieldDTO> dimensions, Trend trend, Map<TrendTime, TrendBatch> batches,
                             Map<String, Integer> index, String members) {}
    private record Options(String mode, Trend trend, Trend secondaryTrend, TrendQuery trendQuery) {}
    private record Period(Long fieldId, ChronoUnit unit) {}
    private record Column(int metric, Item item, int output) {}
    private record Detail(Map<String, Object> range, String[][] values, String[] priorMembers) {}
    private record Batch(MetricWindow window, List<ChartExtFilterDTO> filters, FilterTreeObj tree, List<Column> columns) {}

    @Override
    public String getRender() {
        return "custom";
    }

    @Override
    public String getType() {
        return "metric-board";
    }

    @Override
    public Map<String, Object> buildResult(ChartViewDTO view, AxisFormatResult axes, CustomFilterResult filters, List<String[]> rows) {
        // 合并完所有窗口后只构造一次明细
        return Map.of();
    }

    static DEException error(String key, Object... args) {
        return new DEException(ResultCode.DATA_IS_WRONG.code(), Translator.get(key, args)).setMessageKey(key).setArgs(args);
    }

    private record Aggregate(List<String[]> rows, int width) {
        boolean exceeded() {
            return rows.size() > MAX_CELLS / width;
        }

        long cellCount() {
            return (long) rows.size() * width;
        }

        Object[] counts() {
            // 超限只多读一行，能确定的是总量下界
            return new Object[]{rows.size(), width, cellCount(), MAX_CELLS};
        }

        List<String[]> checkedRows(String key) {
            if (exceeded()) {
                throw error(key, counts());
            }
            return rows;
        }
    }

    private static void require(boolean ok) {
        if (!ok) {
            throw error("metric_board.invalid");
        }
    }

    private static ChartViewFieldDTO resolve(Map<Long, ChartViewFieldDTO> fields, Long id, boolean date) {
        var field = fields.get(id);
        if (field == null || date && !Objects.equals(field.getDeType(), 1)) {
            throw error("metric_board.field");
        }
        return BeanUtils.copyBean(new ChartViewFieldDTO(), field);
    }

    private static ChartViewFieldDTO bind(Map<Long, ChartViewFieldDTO> fields, ChartViewFieldDTO axis, boolean quota) {
        var copy = BeanUtils.copyBean(new ChartViewFieldDTO(), axis);
        copy.setCompareCalc(null);
        if (quota && "*".equals(axis.getDataeaseName())) {
            require(Objects.equals(axis.getId(), -1L) && "count".equalsIgnoreCase(axis.getSummary()));
            copy.setOriginName("*");
            copy.setExtField(0);
        } else {
            var trusted = resolve(fields, axis.getId(), false);
            require(Objects.equals(axis.getDataeaseName(), trusted.getDataeaseName()));
            copy.setOriginName(trusted.getOriginName());
            copy.setExtField(trusted.getExtField());
            copy.setDeType(trusted.getDeType());
        }
        return copy;
    }

    private static ChartViewFieldDTO column(ChartViewFieldDTO field, Metric metric, Item item) {
        var out = BeanUtils.copyBean(new ChartViewFieldDTO(), field);
        out.setGroupType("q");
        out.setDeType(3);
        String name = field.getChartShowName();
        if (name == null || name.isBlank()) {
            name = field.getName();
        }
        String key = "mb_" + metric.uid();
        if (item != null) {
            key += "_" + item.type();
            name += " · " + Translator.get("metric_board." + item.type());
            if ("percent".equals(item.resultData())) {
                out.setFormatterCfg(new FormatterCfgDTO().setType("percent").setDecimalCount(2));
            }
        }
        out.setDataeaseName(key);
        out.setName(name);
        out.setChartShowName(name);
        return out;
    }

    public ChartViewDTO query(ChartViewDTO view, AxisFormatResult axes, List<ChartExtFilterDTO> filters,
                              FilterTreeObj tree, Set<Long> permitted, Map<String, Object> sqlMap, Provider provider,
                              BiFunction<List<ChartExtFilterDTO>, FilterTreeObj, SQLMeta> meta) {
        var allowed = new HashMap<Long, ChartViewFieldDTO>();
        var masked = (Map<?, ?>) axes.getContext().get("desensitizationList");
        for (var field : (List<ChartViewFieldDTO>) axes.getContext().get("allFields")) {
            if (permitted.contains(field.getId()) && !masked.containsKey(field.getDataeaseName())) {
                allowed.put(field.getId(), field);
            }
        }
        var x = axes.getAxisMap().get(ChartAxis.xAxis);
        var y = axes.getAxisMap().get(ChartAxis.yAxis);
        require(x.size() <= 1 && !y.isEmpty() && x.size() == view.getXAxis().size() && y.size() == view.getYAxis().size());
        var dimensions = x.stream().map(f -> bind(allowed, f, false)).toList();
        var metrics = y.stream().map(f -> bind(allowed, f, true)).toList();
        require(view.getSenior() != null);
        var options = MAPPER.convertValue(view.getSenior().get("metricBoard"), Options.class);
        require(options != null && Set.of("grouped", "independent").contains(options.mode()));
        var trend = options.trend();
        var secondary = options.secondaryTrend();
        boolean independentTime = "grouped".equals(options.mode()) && secondary != null && Boolean.FALSE.equals(secondary.followMain());
        var partial = view.getIsExcelExport() ? null : options.trendQuery();
        if (partial != null) {
            require(partial.scope() != null && Set.of("all", "main", "secondary").contains(partial.scope()));
            require(partial.members() != null && (x.isEmpty() ? partial.members().isEmpty()
                    : !partial.members().isEmpty() && partial.members().size() <= MAX_CELLS));
        }
        boolean split = independentTime && trend != null && !secondary.time().equals(trend.time());
        var trends = new LinkedHashMap<TrendTime, TrendBatch>();
        var columns = new ArrayList<>(dimensions);
        // 缺值原因独立于明细与导出列，按本期行号记录例外情况
        var reasons = new HashMap<String, Map<String, String>>();
        var batches = new LinkedHashMap<Period, Batch>();
        var ids = new HashSet<String>();
        var current = new int[y.size()];
        var fieldIds = new HashSet<Long>();
        var mainIds = new HashSet<String>();
        var parents = new HashSet<String>();
        for (int i = 0; i < y.size(); i++) {
            require(fieldIds.add(y.get(i).getId()));
            var metric = MAPPER.convertValue(y.get(i).configurationExtensions().get("metricBoard"), Metric.class);
            require(metric != null && metric.uid() != null && metric.uid().matches("[a-zA-Z0-9-]{1,64}") && ids.add(metric.uid()));
            if (metric.parentUid() == null) {
                mainIds.add(metric.uid());
            } else {
                parents.add(metric.parentUid());
            }
            current[i] = columns.size();
            columns.add(column(metrics.get(i), metric, null));
            boolean sub = independentTime && metric.parentUid() != null;
            boolean requested = partial == null || !split || "all".equals(partial.scope())
                    || partial.scope().equals(sub ? "secondary" : "main");
            if (requested && trend != null && trend.enabled() && !view.getIsExcelExport() && includes(trend, metric, options.mode())) {
                var config = sub ? secondary : trend;
                if (config.timeFieldId() != null) {
                    var key = config.time();
                    require(PERIODS.containsKey(key.grain()));
                    if ("recent".equals(config.resultMode())) {
                        require(key.recent() != null && key.recent() >= 1 && key.recent() <= 1_000_000);
                    }
                    var group = trends.computeIfAbsent(key, k ->
                            new TrendBatch(resolve(allowed, k.fieldId(), true), new LinkedHashMap<>()));
                    group.metrics().put(metric.uid(), metrics.get(i));
                }
            }
            if (partial != null) {
                continue;
            }
            var comparison = metric.comparison();
            if (comparison == null) {
                continue;
            }
            // 更换数据集后未找到唯一日期字段时，保留对比配置，等待编辑者重选
            var date = comparison.timeFieldId() == null ? null : resolve(allowed, comparison.timeFieldId(), true);
            var types = new HashSet<String>();
            require(comparison.grain() != null && comparison.items() != null && !comparison.items().isEmpty() && comparison.items().size() <= 2);
            for (var item : comparison.items()) {
                require(item != null && item.type() != null && item.resultData() != null && PERIODS.getOrDefault(comparison.grain(), Set.of()).contains(item.type()) && types.add(item.type())
                        && Set.of("percent", "sub", "pre").contains(item.resultData()));
                var unit = item.type().startsWith("year") ? ChronoUnit.YEARS
                        : item.type().startsWith("month") ? ChronoUnit.MONTHS : ChronoUnit.DAYS;
                var output = column(metrics.get(i), metric, item);
                if (date == null || "time".equalsIgnoreCase(date.getType()) || "year".equalsIgnoreCase(date.getType())) {
                    reasons.computeIfAbsent("all", k -> new HashMap<>()).put(output.getDataeaseName(), "reselectDate");
                    continue;
                }
                var period = new Period(comparison.timeFieldId(), unit);
                var batch = batches.computeIfAbsent(period, key -> {
                    var shift = new MetricWindow(key.fieldId(), key.unit());
                    return new Batch(shift, shift.copyFilters(filters), shift.copyTree(tree), new ArrayList<>());
                });
                // 日期并集不能整体平移，仅跳过该字段的对比，本期仍使用完整的原始过滤树
                if (batch.window().ambiguous() || !batch.window().matched()) {
                    reasons.computeIfAbsent("all", k -> new HashMap<>()).put(output.getDataeaseName(),
                            batch.window().ambiguous() ? "ambiguousDate" : "noDate");
                    continue;
                }
                batch.columns().add(new Column(i, item, columns.size()));
                columns.add(output);
            }
        }
        require(mainIds.containsAll(parents));
        Function<List<ChartExtFilterDTO>, SQLMeta> trendMeta = batch -> meta.apply(batch, tree);
        if (partial != null) {
            // 只接收当前卡片的维度值，字段表达式由服务端生成，成员限制与行权限取交集
            var index = new LinkedHashMap<String, Integer>();
            String members = null;
            if (dimensions.isEmpty()) {
                index.put(null, 0);
            } else {
                for (var member : partial.members()) {
                    require(member != null && !member.isEmpty() && !index.containsKey(member));
                    index.put(member, index.size());
                }
                var memberMeta = trendMeta.apply(filters);
                var sources = (Map<Long, DatasourceSchemaDTO>) sqlMap.get("dsMap");
                var dataset = (DatasetGroupInfoDTO) axes.getContext().get("dataset");
                var fields = FieldUtil.transFields((List<ChartViewFieldDTO>) axes.getContext().get("allFields"));
                Dimension2SQLObj.dimension2sqlObj(memberMeta, dimensions, fields, dataset.getIsCross(), sources,
                        Utils.getParams(fields), view.getCalParams(), pluginManage);
                members = memberFilter(axes, sqlMap, memberMeta.getXFields().getFirst().getFieldName(),
                        dimensions.getFirst(), index.keySet());
            }
            var patch = new HashMap<String, Object>();
            patch.put("sourceFields", List.of());
            patch.put("metricBoardTrendOnly", true);
            appendTrends(view, axes, filters, sqlMap, provider, trendMeta,
                    new TrendPlan(dimensions, trend, trends, index, members), patch);
            view.setData(patch);
            return view;
        }
        var baseMeta = meta.apply(filters, tree);
        var base = aggregate(view, axes, dimensions, metrics, filters, baseMeta, sqlMap, provider, columns.size(), true)
                .checkedRows("metric_board.limit.current");
        var rows = new ArrayList<String[]>();
        var byKey = new HashMap<String, Integer>();
        int offset = x.size();
        for (var raw : base) {
            var row = Arrays.copyOf(raw, columns.size());
            Arrays.fill(row, offset, row.length, null);
            for (int i = 0; i < metrics.size(); i++) {
                row[current[i]] = raw[offset + i];
            }
            byKey.put(offset == 0 ? null : raw[0], rows.size());
            rows.add(row);
        }
        // 趋势与本期筛选一致，未截取结果且没有聚合过滤时无需再枚举全部成员
        boolean limitTrend = !trends.isEmpty() && (!baseMeta.getYWheres().isEmpty()
                || ChartConstants.VIEW_RESULT_MODE.CUSTOM.equals(view.getResultMode()) && Objects.equals(view.getResultCount(), rows.size()));
        var dimension = offset == 0 ? null : dimensions.getFirst();
        var expression = dimension == null ? null : baseMeta.getXFields().getFirst().getFieldName();
        String members = null;
        if (dimension != null && !rows.isEmpty() && (limitTrend || batches.values().stream()
                .anyMatch(b -> !b.columns().isEmpty() && !b.window().groupsByDate(dimension.getId())))) {
            members = memberFilter(axes, sqlMap, expression, dimension, byKey.keySet());
        }
        var boundaries = new HashMap<Long, Optional<String>>();
        var details = new HashMap<String, Detail>();
        for (var entryBatch : batches.entrySet()) {
            var batch = entryBatch.getValue();
            if (rows.isEmpty() || batch.columns().isEmpty()) {
                continue;
            }
            // 同一字段、同一筛选范围只查询一次边界，所有维度成员和对比类型共用
            Long fieldId = entryBatch.getKey().fieldId();
            var range = batch.window().prepare(minimum -> {
                var value = boundaries.computeIfAbsent(fieldId, id ->
                        Optional.ofNullable(boundary(view, axes, resolve(allowed, id, true), minimum,
                                meta.apply(filters, tree), sqlMap, provider))).orElse(null);
                if (value != null && !value.isBlank() && calendarDate(value) == null) {
                    var common = reasons.computeIfAbsent("all", k -> new HashMap<>());
                    batch.columns().forEach(col -> common.put(columns.get(col.output()).getDataeaseName(), "reselectDate"));
                    return null;
                }
                return value;
            });
            boolean dateGroup = dimension != null && batch.window().groupsByDate(dimension.getId());
            var matchedMembers = dateGroup && !view.getIsExcelExport() ? new String[rows.size()] : null;
            if (!view.getIsExcelExport()) {
                for (var col : batch.columns()) {
                    details.put(columns.get(col.output()).getDataeaseName(), new Detail(range, new String[rows.size()][], matchedMembers));
                }
            }
            if (batch.window().missing()) {
                continue;
            }
            var matches = byKey;
            String priorMembers = members;
            if (dateGroup) {
                if (!batch.window().supportsGrouping(dimension.getDateStyle())) {
                    var common = reasons.computeIfAbsent("all", k -> new HashMap<>());
                    for (var col : batch.columns()) {
                        common.put(columns.get(col.output()).getDataeaseName(), "dateGrain");
                    }
                    continue;
                }
                // 日期分组的成员过滤和结果关联必须同时平移，趋势仍按本期取数
                matches = new HashMap<>();
                for (var entry : byKey.entrySet()) {
                    var priorKey = batch.window().previousMember(entry.getKey(), dimension.getDateStyle());
                    if (priorKey != null) {
                        matches.put(priorKey, entry.getValue());
                    }
                }
                if (matches.isEmpty()) {
                    continue;
                }
                priorMembers = memberFilter(axes, sqlMap, expression, dimension, matches.keySet());
            }
            var fields = batch.columns().stream().map(c -> metrics.get(c.metric())).toList();
            var priorMeta = withMembers(meta.apply(batch.filters(), batch.tree()), priorMembers);
            var prior = aggregate(view, axes, dimensions, fields, batch.filters(), priorMeta, sqlMap, provider, fields.size(), false)
                    .checkedRows("metric_board.limit.comparison");
            for (var raw : prior) {
                var rowIndex = matches.get(offset == 0 ? null : raw[0]);
                if (rowIndex == null) {
                    continue;
                }
                if (matchedMembers != null) {
                    matchedMembers[rowIndex] = raw[0];
                }
                var row = rows.get(rowIndex);
                int index = offset;
                for (var col : batch.columns()) {
                    String value = row[current[col.metric()]];
                    String baseline = raw[index++];
                    var values = comparisonValues(value, baseline);
                    row[col.output()] = result(values, col.item().resultData());
                    if (!view.getIsExcelExport()) {
                        details.get(columns.get(col.output()).getDataeaseName()).values()[rowIndex] = values;
                    }
                    if (!view.getIsExcelExport() && row[col.output()] == null && baseline != null && !baseline.isBlank()) {
                        reasons.computeIfAbsent(rowIndex.toString(), k -> new HashMap<>())
                                .put(columns.get(col.output()).getDataeaseName(), value == null || value.isBlank() ? "noCurrent" : "zeroBase");
                    }
                }
            }
        }
        var data = ChartDataBuild.transTableNormal(columns, view, rows, Map.of());
        data.put("sourceFields", List.of());
        if (!view.getIsExcelExport() && dimension != null) {
            // 每个维度成员只有一行，保留原始 NULL 的位置，避免从展示空串反推成员
            data.put("metricBoardNullRow", byKey.getOrDefault(null, -1));
        }
        if (!details.isEmpty()) {
            data.put("metricBoardComparisonDetails", details);
        }
        if (!view.getIsExcelExport() && !reasons.isEmpty()) {
            data.put("metricBoardComparisonReasons", reasons);
        }
        if (view.getIsExcelExport()) {
            // 缺基期和零分母不能被 Excel 的空值补零策略改为零增长
            for (var row : rows) {
                for (int i = offset; i < columns.size(); i++) {
                    if (row[i] == null && Arrays.binarySearch(current, i) < 0) {
                        row[i] = "";
                    }
                }
            }
            data.put("sourceData", rows);
        }
        if (!rows.isEmpty()) {
            appendTrends(view, axes, filters, sqlMap, provider, trendMeta,
                    new TrendPlan(dimensions, trend, trends, byKey, limitTrend ? members : null), data);
        }
        view.setData(data);
        view.setDrillFilters(List.of());
        return view;
    }

    /**
     * 整板和局部请求共用时间边界、聚合和按卡片顺序回填的逻辑
     */
    private void appendTrends(ChartViewDTO view, AxisFormatResult axes, List<ChartExtFilterDTO> filters,
                              Map<String, Object> sqlMap, Provider provider, Function<List<ChartExtFilterDTO>, SQLMeta> meta,
                              TrendPlan plan, Map<String, Object> data) {
        int offset = plan.dimensions().size();
        var latestDates = new HashMap<Long, Optional<String>>();
        for (var entry : plan.batches().entrySet()) {
            var key = entry.getKey();
            var time = entry.getValue().field();
            var selected = entry.getValue().metrics();
            String grain = key.grain();
            var trendFilters = new ArrayList<>(filters);
            boolean year = "year".equalsIgnoreCase(time.getType());
            if ("time".equalsIgnoreCase(time.getType()) || year && !"y".equals(grain)) {
                data.put("metricBoardInvalidDate", true);
                continue;
            }
            boolean hasDates = true;
            if (key.recent() != null) {
                // 相同时间字段即使统计粒度不同，也共用筛选后可见成员的最新日期
                var latest = latestDates.computeIfAbsent(key.fieldId(), id -> Optional.ofNullable(
                        boundary(view, axes, time, false, withMembers(meta.apply(filters), plan.members()),
                                sqlMap, provider))).orElse(null);
                var range = trendRange(time, latest, grain, key.recent());
                hasDates = range != null;
                if (hasDates) {
                    trendFilters.add(range);
                } else if (latest != null && !latest.isBlank()) {
                    data.put("metricBoardInvalidDate", true);
                }
            }
            time.setDateStyle(grain);
            time.setDatePattern("date_split");
            time.setSort("asc");
            var trendAxes = new ArrayList<>(plan.dimensions());
            trendAxes.add(time);
            var series = hasDates ? aggregate(view, axes, trendAxes, new ArrayList<>(selected.values()), trendFilters,
                    withMembers(meta.apply(trendFilters), plan.members()), sqlMap, provider, selected.size(), false)
                    : new Aggregate(List.of(), selected.size());
            if (series.exceeded()) {
                data.put("metricBoardWarning", Translator.get("metric_board.limit.trend", series.counts()));
                data.put("metricBoardTrendLimit", Map.of(
                        "grain", grain, "groupCount", series.rows().size(), "metricCount", series.width(),
                        "cellCount", series.cellCount(), "limit", MAX_CELLS));
            } else {
                var points = new HashMap<Integer, List<String[]>>();
                for (var raw : series.rows()) {
                    var row = plan.index().get(offset == 0 ? null : raw[0]);
                    if (row != null && raw[offset] != null) {
                        points.computeIfAbsent(row, k -> new ArrayList<>()).add(Arrays.copyOfRange(raw, offset, raw.length));
                    }
                }
                points.values().forEach(list -> list.sort(Comparator.comparing(a -> a[0])));
                // 只有时间配置不同且两组都有数据请求时才拆分序列，单组沿用原格式
                String seriesKey = plan.batches().size() > 1 && !key.equals(plan.trend().time())
                        ? "metricBoardSecondary" : "metricBoard";
                data.put(seriesKey, Map.of("uids", selected.keySet(), "series",
                        IntStream.range(0, plan.index().size()).mapToObj(i -> points.getOrDefault(i, List.of())).toList()));
            }
        }
    }

    /**
     * 以最新数据所在的自然周期为第一个周期，仅给趋势查询追加时间交集
     */
    private static ChartExtFilterDTO trendRange(ChartViewFieldDTO time, String latest, String grain, int count) {
        if (latest == null) {
            return null;
        }
        var range = new ChartExtFilterDTO();
        range.setFieldId(time.getId().toString());
        range.setDatasetTableField(FieldUtil.transFields(List.of(time)).getFirst());
        range.setOperator("between");
        if ("year".equalsIgnoreCase(time.getType())) {
            // 原生 YEAR 使用年份范围，不经过日期时间戳转换
            if (!latest.matches("[0-9]{4}") || "0000".equals(latest)) {
                return null;
            }
            range.getDatasetTableField().setDeType(0);
            range.setValue(List.of(String.format(Locale.ROOT, "%04d", Math.max(1, Integer.parseInt(latest) - count + 1)), latest));
            return range;
        }
        var last = calendarDate(latest);
        if (last == null) {
            return null;
        }
        var start = switch (grain) {
            case "y" -> last.withDayOfYear(1).minusYears(count - 1L);
            case "y_M" -> last.withDayOfMonth(1).minusMonths(count - 1L);
            default -> last.minusDays(count - 1L);
        };
        var zone = ZoneId.systemDefault();
        // 超出公历范围的起点不能传给数据源的日期格式化函数
        if (start.getYear() < 1) {
            start = LocalDate.of(1, 1, 1);
        }
        range.setValue(List.of(String.valueOf(start.atStartOfDay(zone).toInstant().toEpochMilli()),
                String.valueOf(last.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1)));
        return range;
    }

    private static LocalDate calendarDate(String value) {
        if (value == null || value.length() < 10) {
            return null;
        }
        try {
            var date = LocalDate.parse(value.substring(0, 10));
            return date.getYear() > 0 ? date : null;
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }

    private static boolean includes(Trend trend, Metric metric, String mode) {
        require(trend.scope() != null);
        boolean main = "independent".equals(mode) || metric.parentUid() == null;
        return switch (trend.scope()) {
            case "all" -> true;
            case "main" -> main;
            case "sub" -> !main;
            case "chosen" -> trend.uids() != null && trend.uids().contains(metric.uid());
            default -> throw error("metric_board.invalid");
        };
    }

    private static String memberFilter(AxisFormatResult axes, Map<String, Object> sqlMap, String expression,
                                       ChartViewFieldDTO dimension, Set<String> keys) {
        var dataset = (DatasetGroupInfoDTO) axes.getContext().get("dataset");
        var sources = (Map<Long, DatasourceSchemaDTO>) sqlMap.get("dsMap");
        return ExtWhere2Str.dimensionMembers(expression, dimension, keys, dataset.getIsCross(), sources);
    }

    private static SQLMeta withMembers(SQLMeta meta, String members) {
        if (members != null) {
            var filters = meta.getExtWheres();
            meta.setExtWheres(filters == null ? members : "(" + filters + ") AND " + members);
        }
        return meta;
    }

    private Aggregate aggregate(ChartViewDTO view, AxisFormatResult axes, List<ChartViewFieldDTO> dimensions,
                                List<ChartViewFieldDTO> metrics, List<ChartExtFilterDTO> filters, SQLMeta meta,
                                Map<String, Object> sqlMap, Provider provider, int width, boolean primary) {
        var work = BeanUtils.copyBean(new ChartViewDTO(), view);
        work.setXAxis(dimensions.stream().map(f -> BeanUtils.copyBean(new ChartViewFieldDTO(), f)).toList());
        work.setYAxis(metrics.stream().map(f -> BeanUtils.copyBean(new ChartViewFieldDTO(), f)).toList());
        int limit = MAX_CELLS / width;
        if (!primary) {
            // 聚合条件只筛选本期卡片，基期和趋势按已展示成员独立聚合
            work.getYAxis().forEach(field -> field.setFilter(List.of()));
            work.setSortPriority(List.of());
        }
        if (!primary || !ChartConstants.VIEW_RESULT_MODE.CUSTOM.equals(work.getResultMode())
                || work.getResultCount() == null || work.getResultCount() > limit) {
            work.setResultMode(ChartConstants.VIEW_RESULT_MODE.CUSTOM);
            work.setResultCount(limit + 1);
        }
        var batch = new AxisFormatResult(Map.of(ChartAxis.xAxis, work.getXAxis(), ChartAxis.yAxis, work.getYAxis()), axes.getContext());
        var result = super.calcChartResult(work, batch, new CustomFilterResult(filters, axes.getContext()), sqlMap, meta, provider);
        return new Aggregate(result.getOriginData(), width);
    }

    /**
     * 复用维度的时间格式和方言转换，先归一化日期再取最值，不受展示条数、排序和维度分组影响
     */
    private String boundary(ChartViewDTO view, AxisFormatResult axes, ChartViewFieldDTO date, boolean minimum,
                            SQLMeta meta, Map<String, Object> sqlMap, Provider provider) {
        var dsMap = (Map<Long, DatasourceSchemaDTO>) sqlMap.get("dsMap");
        boolean cross = ((DatasetGroupInfoDTO) axes.getContext().get("dataset")).getIsCross();
        var fields = FieldUtil.transFields((List<ChartViewFieldDTO>) axes.getContext().get("allFields"));
        date.setDateStyle("y_M_d_H_m_s");
        date.setDatePattern("date_sub");
        date.setSort("none");
        Dimension2SQLObj.dimension2sqlObj(meta, List.of(date), fields, cross, dsMap, Utils.getParams(fields),
                view.getCalParams(), pluginManage);
        var expression = meta.getXFields().getFirst();
        expression.setFieldName((minimum ? "MIN(" : "MAX(") + expression.getFieldName() + ")");
        var request = new DatasourceRequest();
        fillDatasourceRequest(request, cross, dsMap, sqlMap);
        request.setQuery(provider.rebuildSQL(SQLProvider.createQuerySQL(meta, false, false, false), meta, cross, dsMap));
        var rows = (List<String[]>) provider.fetchResultField(request).get("data");
        return rows.isEmpty() ? null : rows.getFirst()[0];
    }

    /**
     * 展示值与悬浮明细共享同一次十进制计算，依次返回基期值、差值、差值比例
     */
    static String[] comparisonValues(String current, String prior) {
        if (prior == null || prior.isBlank()) {
            return null;
        }
        if (current == null || current.isBlank()) {
            return new String[]{prior, null, null};
        }
        var base = new BigDecimal(prior);
        var delta = new BigDecimal(current).subtract(base);
        var rate = comparisonRate(delta, base);
        return new String[]{prior, delta.toPlainString(), rate == null ? null : rate.toPlainString()};
    }

    private static String result(String[] values, String type) {
        return values == null ? null : values["pre".equals(type) ? 0 : "sub".equals(type) ? 1 : 2];
    }
}

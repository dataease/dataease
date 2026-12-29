package io.dataease.chart.charts.impl.table;
import io.dataease.utils.LogUtil;

import com.fasterxml.jackson.core.type.TypeReference;
import io.dataease.api.chart.dto.PageInfo;
import io.dataease.api.dataset.union.DatasetGroupInfoDTO;
import io.dataease.chart.charts.impl.DefaultChartHandler;
import io.dataease.chart.constant.ChartConstants;
import io.dataease.constant.DeTypeConstants;
import io.dataease.engine.constant.ExtFieldConstant;
import io.dataease.engine.sql.SQLProvider;
import io.dataease.engine.trans.CustomWhere2Str;
import io.dataease.engine.trans.Dimension2SQLObj;
import io.dataease.engine.trans.ExtWhere2Str;
import io.dataease.engine.trans.Quota2SQLObj;
import io.dataease.engine.utils.Utils;
import io.dataease.extensions.datasource.dto.DatasetTableFieldDTO;
import io.dataease.extensions.datasource.dto.DatasourceRequest;
import io.dataease.extensions.datasource.dto.DatasourceSchemaDTO;
import io.dataease.extensions.datasource.model.SQLMeta;
import io.dataease.extensions.datasource.provider.Provider;
import io.dataease.extensions.view.dto.*;
import io.dataease.extensions.view.filter.FilterTreeObj;
import io.dataease.extensions.view.util.ChartDataUtil;
import io.dataease.extensions.view.util.FieldUtil;
import io.dataease.utils.IDUtils;
import io.dataease.utils.JsonUtil;
import lombok.Getter;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.BooleanUtils;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

/**
 * @author jianneng
 * @date 2024/9/11 11:37
 **/
@Component
public class TableNormalHandler extends DefaultChartHandler {
    @Getter
    private final String type = "table-normal";

    @Override
    public <T extends CustomFilterResult> T customFilter(ChartViewDTO view, List<ChartExtFilterDTO> filterList, AxisFormatResult formatResult) {
        var chartExtRequest = view.getChartExtRequest();
        Map<String, Object> mapAttr = view.getCustomAttr();
        Map<String, Object> basicStyle = (Map<String, Object>) mapAttr.get("basicStyle");
        var tablePageMode = (String) basicStyle.get("tablePageMode");
        formatResult.getContext().put("tablePageMode", tablePageMode);
        if (StringUtils.equalsIgnoreCase(tablePageMode, "page")) {
            if (chartExtRequest.getGoPage() == null) {
                chartExtRequest.setGoPage(1L);
            }
            if (chartExtRequest.getPageSize() == null) {
                int pageSize = (int) basicStyle.get("tablePageSize");
                if (StringUtils.equalsIgnoreCase(view.getResultMode(), "custom")) {
                    chartExtRequest.setPageSize(Math.min(pageSize, view.getResultCount().longValue()));
                } else {
                    chartExtRequest.setPageSize((long) pageSize);
                }
            }
        } else {
            if (StringUtils.equalsIgnoreCase(view.getResultMode(), "custom")) {
                chartExtRequest.setGoPage(1L);
                chartExtRequest.setPageSize(view.getResultCount().longValue());
            } else if (!view.getIsExcelExport()) {
                chartExtRequest.setGoPage(null);
                chartExtRequest.setPageSize(null);
            }
        }
        var yAxis = formatResult.getAxisMap().get(ChartAxis.yAxis);
        String originFilterJson = (String) JsonUtil.toJSONString(filterList);
        List<ChartExtFilterDTO> originFilter = JsonUtil.parseList(originFilterJson, new TypeReference<>() {
        });
        // 检查仪表板外部过滤组件条件
        boolean yoyFiltered = checkYoyFilter(originFilter, yAxis);
        if (yoyFiltered) {
            formatResult.getContext().put("expandedFilter", originFilter);
            formatResult.getContext().put("yoyFiltered", true);
        }

        // 检查汇总表自身配置的过滤器 (customFilter)
        if (ObjectUtils.isNotEmpty(view.getCustomFilter())) {
            FilterTreeObj expandedCustomFilter = getExpandedCustomFilter(view.getCustomFilter(), yAxis);
            if (expandedCustomFilter != null) {
                formatResult.getContext().put("expandedCustomFilter", expandedCustomFilter);
                formatResult.getContext().put("yoyFiltered", true);
            }
        }
        return (T) new CustomFilterResult(filterList, formatResult.getContext());
    }

    @Override
    public <T extends ChartCalcDataResult> T calcChartResult(ChartViewDTO view, AxisFormatResult formatResult, CustomFilterResult filterResult, Map<String, Object> sqlMap, SQLMeta sqlMeta, Provider provider) {
        var chartExtRequest = view.getChartExtRequest();
        var dsMap = (Map<Long, DatasourceSchemaDTO>) sqlMap.get("dsMap");
        List<String> dsList = new ArrayList<>();
        for (Map.Entry<Long, DatasourceSchemaDTO> next : dsMap.entrySet()) {
            dsList.add(next.getValue().getType());
        }
        boolean crossDs = ((DatasetGroupInfoDTO) formatResult.getContext().get("dataset")).getIsCross();
        DatasourceRequest datasourceRequest = new DatasourceRequest();
        fillDatasourceRequest(datasourceRequest, crossDs, dsMap, sqlMap);
        datasourceRequest.setIsCross(crossDs);
        datasourceRequest.setDsList(dsMap);
        var xAxis = formatResult.getAxisMap().get(ChartAxis.xAxis);
        var yAxis = formatResult.getAxisMap().get(ChartAxis.yAxis);

        var allFields = (List<ChartViewFieldDTO>) filterResult.getContext().get("allFields");
        PageInfo pageInfo = new PageInfo();
        pageInfo.setGoPage(chartExtRequest.getGoPage());
        if (StringUtils.equalsIgnoreCase(view.getResultMode(), "custom")) {
            pageInfo.setPageSize(Math.min(view.getResultCount() - (chartExtRequest.getGoPage() - 1) * chartExtRequest.getPageSize(), chartExtRequest.getPageSize()));
        } else {
            pageInfo.setPageSize(chartExtRequest.getPageSize());
        }
        Dimension2SQLObj.dimension2sqlObj(sqlMeta, xAxis, FieldUtil.transFields(allFields), crossDs, dsMap, Utils.getParams(FieldUtil.transFields(allFields)), view.getCalParams(), pluginManage);
        Quota2SQLObj.quota2sqlObj(sqlMeta, yAxis, FieldUtil.transFields(allFields), crossDs, dsMap, Utils.getParams(FieldUtil.transFields(allFields)), view.getCalParams(), pluginManage);
        String originSql = SQLProvider.createQuerySQL(sqlMeta, true, !StringUtils.equalsIgnoreCase(dsMap.values().iterator().next().getType(), "es"), view);// 分页强制加排序
        var tablePageMode = (String) filterResult.getContext().get("tablePageMode");
        // 原逻辑先按页查询再执行 quickCalc，跨月或跨年的对比行可能不在当前页，无法匹配时结果会被置空
        // 分页汇总表存在同环比指标时取消 SQL 分页，保留完整时间序列参与计算
        boolean periodComparePaged = StringUtils.equalsIgnoreCase(tablePageMode, "page") && yAxis.stream().anyMatch(axis -> {
            var compareCalc = axis.getCompareCalc();
            return ObjectUtils.isNotEmpty(compareCalc) && Arrays.asList(ChartConstants.M_Y).contains(compareCalc.getType());
        });
        String limit = ((pageInfo.getGoPage() != null && pageInfo.getPageSize() != null && !periodComparePaged) ? " LIMIT " + pageInfo.getPageSize() + " OFFSET " + (pageInfo.getGoPage() - 1) * chartExtRequest.getPageSize() : "");
        var querySql = originSql + limit;

        var totalPageSql = "SELECT COUNT(*) FROM (" + SQLProvider.createQuerySQLNoSort(sqlMeta, true, view) + ") COUNT_TEMP";
        if (StringUtils.isNotEmpty(totalPageSql) && StringUtils.equalsIgnoreCase(tablePageMode, "page")
                && !Boolean.TRUE.equals(filterResult.getContext().get("reuseExportCount"))) {
            totalPageSql = provider.rebuildSQL(totalPageSql, sqlMeta, crossDs, dsMap);
            datasourceRequest.setQuery(totalPageSql);
            datasourceRequest.setTotalPageFlag(true);
            logger.debug("calcite total sql: " + totalPageSql);
            List<String[]> tmpData = (List<String[]>) provider.fetchResultField(datasourceRequest).get("data");
            var totalItems = ObjectUtils.isEmpty(tmpData) ? 0 : Long.valueOf(tmpData.get(0)[0]);
            if (StringUtils.equalsIgnoreCase(view.getResultMode(), "custom")) {
                totalItems = totalItems <= view.getResultCount() ? totalItems : view.getResultCount();
            }
            var totalPage = (totalItems / pageInfo.getPageSize()) + (totalItems % pageInfo.getPageSize() > 0 ? 1 : 0);
            view.setTotalItems(totalItems);
            view.setTotalPage(totalPage);
        }

        querySql = provider.rebuildSQL(querySql, sqlMeta, crossDs, dsMap);
        datasourceRequest.setQuery(querySql);
        logger.debug("calcite chart sql: " + querySql);
        List<String[]> data = (List<String[]>) provider.fetchResultField(datasourceRequest).get("data");
        //自定义排序
        data = ChartDataUtil.resultCustomSort(xAxis, yAxis, view.getSortPriority(), data);

        var yoyFiltered = filterResult.getContext().get("yoyFiltered") != null;
        if (yoyFiltered) {
            // 这里没加分页，因为加了分页参数可能会把原始数据挤出去
            String originCustomWheres = sqlMeta.getCustomWheres();
            Map<String, String> originCustomWheresDialect = sqlMeta.getCustomWheresDialect();
            String originExtWheres = sqlMeta.getExtWheres();
            Map<String, String> originExtWheresDialect = sqlMeta.getExtWheresDialect();

            var expandedFilter = (List<ChartExtFilterDTO>) filterResult.getContext().get("expandedFilter");
            if (expandedFilter != null) {
                ExtWhere2Str.extWhere2sqlOjb(sqlMeta, expandedFilter, FieldUtil.transFields(allFields), crossDs, dsMap, Utils.getParams(FieldUtil.transFields(allFields)), view.getCalParams(), pluginManage);
            }
            var expandedCustomFilter = (FilterTreeObj) filterResult.getContext().get("expandedCustomFilter");
            if (expandedCustomFilter != null) {
                CustomWhere2Str.customWhere2sqlObj(sqlMeta, expandedCustomFilter, FieldUtil.transFields(allFields), crossDs, dsMap, Utils.getParams(FieldUtil.transFields(allFields)), view.getCalParams(), pluginManage);
            }
            var expandedSql = SQLProvider.createQuerySQL(sqlMeta, true, !StringUtils.equalsIgnoreCase(dsMap.values().iterator().next().getType(), "es"), view);
            expandedSql = provider.rebuildSQL(expandedSql, sqlMeta, crossDs, dsMap);

            // 还原 sqlMeta 的原始过滤条件，避免影响后续辅助线或自定义汇总计算
            sqlMeta.setCustomWheres(originCustomWheres);
            sqlMeta.setCustomWheresDialect(originCustomWheresDialect);
            sqlMeta.setExtWheres(originExtWheres);
            sqlMeta.setExtWheresDialect(originExtWheresDialect);
            var expandedReq = new DatasourceRequest();
            expandedReq.setIsCross(crossDs);
            expandedReq.setDsList(dsMap);
            expandedReq.setQuery(expandedSql);
            logger.debug("expanded sql: " + expandedSql);
            var expandedData = (List<String[]>) provider.fetchResultField(expandedReq).get("data");
            logger.debug("expanded data: " + expandedData);
            var tmpAxis = (String) JsonUtil.toJSONString(yAxis);
            var yoyAxis = JsonUtil.parseList(tmpAxis, new TypeReference<List<ChartViewFieldDTO>>() {
            });
            // 只计算同环比
            yoyAxis.forEach(axis -> {
                var calc = axis.getCompareCalc();
                if (ObjectUtils.isEmpty(calc)) {
                    return;
                }
                if (Arrays.asList("accumulate", "percent").contains(calc.getType())){
                    calc.setType("none");
                }
            });
            quickCalc(xAxis, yoyAxis, Collections.emptyList(), Collections.emptyList(), view.getType(), expandedData);
            var resultData = new ArrayList<String[]>();
            var expendedDataCache = new HashMap<String, String[]>();
            for (String[] originDataLine : data) {
                var originDim = new StringBuilder();
                for (int i = 0; i < xAxis.size(); i++) {
                    originDim.append(originDataLine[i]);
                }
                var targetData = expendedDataCache.get(originDim.toString());
                if (targetData != null) {
                    resultData.add(targetData);
                    continue;
                }
                for (String[] expandedDataLine : expandedData) {
                    var expandedDim = new StringBuilder();
                    for (int i = 0; i < xAxis.size(); i++) {
                        expandedDim.append(expandedDataLine[i]);
                    }
                    expendedDataCache.putIfAbsent(expandedDim.toString(), expandedDataLine);
                    if (StringUtils.equals(originDim, expandedDim)) {
                        resultData.add(expandedDataLine);
                        break;
                    }
                }
            }
            data = resultData;
            // 只计算其他快速计算
            var quickCalcAxis = JsonUtil.parseList(tmpAxis, new TypeReference<List<ChartViewFieldDTO>>() {
            });
            quickCalcAxis.forEach(axis -> {
                var calc = axis.getCompareCalc();
                if (ObjectUtils.isEmpty(calc)) {
                    return;
                }
                if (Arrays.asList(ChartConstants.M_Y).contains(calc.getType())) {
                    calc.setType("none");
                }
            });
            quickCalc(xAxis, quickCalcAxis, Collections.emptyList(), Collections.emptyList(), view.getType(), data);
        } else {
            quickCalc(xAxis, yAxis, Collections.emptyList(), Collections.emptyList(), view.getType(), data);
        }
        // 完整序列完成同环比计算后再按原页码截取，保证计算正确且保持分页返回条数
        if (periodComparePaged) {
            long fromIndex = (pageInfo.getGoPage() - 1) * chartExtRequest.getPageSize();
            long toIndex = Math.min(fromIndex + pageInfo.getPageSize(), data.size());
            data = fromIndex < data.size()
                    ? new ArrayList<>(data.subList(Math.toIntExact(fromIndex), Math.toIntExact(toIndex)))
                    : new ArrayList<>();
        }
        //数据重组逻辑可重载
        var result = this.buildResult(view, formatResult, filterResult, data);
        T calcResult = (T) new ChartCalcDataResult();
        calcResult.setData(result);
        calcResult.setContext(filterResult.getContext());
        calcResult.setQuerySql(querySql);
        calcResult.setOriginData(data);
        try {
            var dynamicAssistFields = getDynamicThresholdFields(view);
            var assistFields = getAssistFields(dynamicAssistFields, yAxis, xAxis);
            if (CollectionUtils.isNotEmpty(assistFields)) {
                var req = new DatasourceRequest();
                req.setIsCross(crossDs);
                req.setDsList(dsMap);

                List<ChartSeniorAssistDTO> assists = dynamicAssistFields.stream().filter(ele -> !StringUtils.equalsIgnoreCase(ele.getSummary(), "last_item")).toList();
                if (ObjectUtils.isNotEmpty(assists)) {
                    var assistSql = assistSQL(originSql, assistFields, dsMap, crossDs);
                    var tmpSql = provider.rebuildSQL(assistSql, sqlMeta, crossDs, dsMap);
                    req.setQuery(tmpSql);
                    logger.debug("calcite assistSql sql: " + tmpSql);
                    var assistData = (List<String[]>) provider.fetchResultField(req).get("data");
                    calcResult.setAssistData(assistData);
                    calcResult.setDynamicAssistFields(assists);
                }

                List<ChartSeniorAssistDTO> assistsOriginList = dynamicAssistFields.stream().filter(ele -> StringUtils.equalsIgnoreCase(ele.getSummary(), "last_item")).toList();
                if (ObjectUtils.isNotEmpty(assistsOriginList)) {
                    var assistSqlOriginList = assistSQLOriginList(originSql, assistFields, dsMap, crossDs);
                    var tmpSql = provider.rebuildSQL(assistSqlOriginList, sqlMeta, crossDs, dsMap);
                    req.setQuery(tmpSql);
                    logger.debug("calcite assistSql sql origin list: " + tmpSql);
                    var assistDataOriginList = (List<String[]>) provider.fetchResultField(req).get("data");
                    calcResult.setAssistDataOriginList(assistDataOriginList);
                    calcResult.setDynamicAssistFieldsOriginList(assistsOriginList);
                }
            }
        } catch (Exception e) {
            LogUtil.error(e);
        }
        // 自定义汇总公式需要脱离当前维度单独聚合
        var basicStyle = (Map<String, Object>) view.getCustomAttr().get("basicStyle");
        var showSummary = BooleanUtils.isTrue((Boolean) basicStyle.get("showSummary"));
        if (showSummary) {
            var fieldList = (List) basicStyle.get("seriesSummary");
            if (CollectionUtils.isNotEmpty(fieldList)) {
                var customCalcFields = new ArrayList<ChartViewFieldDTO>();
                var seriesList = JsonUtil.parseList(JsonUtil.toJSONString(fieldList).toString(), new TypeReference<List<ChartViewFieldDTO>>() {
                });
                var quotaIds = allFields.stream().map(DatasetTableFieldDTO::getDataeaseName).collect(Collectors.toSet());
                seriesList.forEach(field -> {
                    if (!BooleanUtils.isTrue(field.getShow()) || !"custom".equalsIgnoreCase(field.getSummary())) {
                        return;
                    }
                    if (StringUtils.isBlank(field.getOriginName()) || !quotaIds.contains(field.getField())) {
                        return;
                    }
                    field.setSummary("");
                    field.setDeType(DeTypeConstants.DE_FLOAT);
                    field.setId(IDUtils.snowID());
                    field.setExtField(ExtFieldConstant.EXT_CALC);
                    customCalcFields.add(field);
                });
                if (CollectionUtils.isNotEmpty(customCalcFields)) {
                    var xFields = sqlMeta.getXFields();
                    var xOrders = sqlMeta.getXOrders();
                    sqlMeta.setXFields(Collections.emptyList());
                    sqlMeta.setXOrders(Collections.emptyList());
                    List<DatasetTableFieldDTO> tmpList = FieldUtil.transFields(allFields);
                    tmpList.addAll(customCalcFields);
                    Quota2SQLObj.quota2sqlObj(sqlMeta, customCalcFields, tmpList, crossDs, dsMap, Utils.getParams(FieldUtil.transFields(allFields)), view.getCalParams(), pluginManage);
                    String customSumSql = SQLProvider.createQuerySQL(sqlMeta, false, !StringUtils.equalsIgnoreCase(dsMap.values().iterator().next().getType(), "es"), view);
                    customSumSql = provider.rebuildSQL(customSumSql, sqlMeta, crossDs, dsMap);
                    var customSumReq = new DatasourceRequest();
                    fillDatasourceRequest(customSumReq, crossDs, dsMap, sqlMap);
                    customSumReq.setQuery(customSumSql);
                    var customSumData = (List<String[]>) provider.fetchResultField(customSumReq).get("data");
                    if (CollectionUtils.isNotEmpty(customSumData)) {
                        var customSumResult = new HashMap<String, BigDecimal>();
                        var customSumArr = customSumData.getFirst();
                        for (int i = 0; i < customSumArr.length; i++) {
                            if (customCalcFields.get(i) != null && customSumArr[i] != null) {
                                try {
                                    customSumResult.put(customCalcFields.get(i).getField(), new BigDecimal(customSumArr[i]));
                                } catch (Exception e) {
                                    customSumResult.put(customCalcFields.get(i).getField(), BigDecimal.ZERO);
                                }
                            }
                        }
                        result.put("customSumResult", customSumResult);
                    }
                    sqlMeta.setXFields(xFields);
                    sqlMeta.setXOrders(xOrders);
                }
            }
        }
        return calcResult;
    }
}

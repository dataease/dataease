package io.dataease.chart.manage;

import io.dataease.api.chart.request.ChartCalcFieldValidateRequest;
import io.dataease.api.dataset.union.DatasetGroupInfoDTO;
import io.dataease.api.permissions.auth.dto.BusiPerCheckDTO;
import io.dataease.api.permissions.dataset.dto.DataSetRowPermissionsTreeDTO;
import io.dataease.chart.charts.ChartHandlerManager;
import io.dataease.chart.charts.impl.numeric.MetricBoardHandler;
import io.dataease.chart.charts.impl.table.TableInfoHandler;
import io.dataease.chart.constant.ChartConstants;
import io.dataease.constant.AuthEnum;
import io.dataease.constant.BusiResourceEnum;
import io.dataease.constant.DeTypeConstants;
import io.dataease.dataset.manage.DatasetGroupManage;
import io.dataease.dataset.manage.DatasetSQLManage;
import io.dataease.dataset.manage.DatasetTableFieldManage;
import io.dataease.dataset.manage.PermissionManage;
import io.dataease.dataset.utils.DatasetUtils;
import io.dataease.datasource.utils.DatasourceUtils;
import io.dataease.engine.calc.CalcFieldValidator;
import io.dataease.engine.constant.ExtFieldConstant;
import io.dataease.engine.sql.SQLProvider;
import io.dataease.engine.trans.*;
import io.dataease.engine.utils.Utils;
import io.dataease.exception.DEException;
import io.dataease.extensions.datasource.api.PluginManageApi;
import io.dataease.extensions.datasource.dto.CalParam;
import io.dataease.extensions.datasource.dto.DatasetTableFieldDTO;
import io.dataease.extensions.datasource.dto.DatasourceRequest;
import io.dataease.extensions.datasource.dto.DatasourceSchemaDTO;
import io.dataease.extensions.datasource.dto.TableFieldWithValue;
import io.dataease.extensions.datasource.factory.ProviderFactory;
import io.dataease.extensions.datasource.model.SQLMeta;
import io.dataease.extensions.datasource.provider.Provider;
import io.dataease.extensions.view.dto.*;
import io.dataease.extensions.view.factory.PluginsChartFactory;
import io.dataease.extensions.view.filter.FilterTreeItem;
import io.dataease.extensions.view.filter.FilterTreeObj;
import io.dataease.extensions.view.plugin.AbstractChartPlugin;
import io.dataease.extensions.view.util.FieldUtil;
import io.dataease.i18n.Translator;
import io.dataease.permission.util.V3UserUtil;
import io.dataease.result.ResultCode;
import io.dataease.system.manage.CorePermissionManage;
import io.dataease.utils.BeanUtils;
import io.dataease.utils.IDUtils;
import jakarta.annotation.Resource;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.collections4.MapUtils;
import org.apache.commons.lang3.BooleanUtils;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * @Author Junjun
 */
@Component
public class ChartDataManage {
    @Resource
    private DatasetTableFieldManage datasetTableFieldManage;
    @Resource
    private DatasetGroupManage datasetGroupManage;
    @Resource
    private DatasetSQLManage datasetSQLManage;
    @Resource
    private ChartViewQueryManage chartViewQueryManage;
    @Resource
    private PermissionManage permissionManage;
    @Resource
    private ChartFilterTreeService chartFilterTreeService;
    @Resource
    private ChartHandlerManager chartHandlerManager;

    @Resource
    private CorePermissionManage corePermissionManage;
    @Autowired(required = false)
    private PluginManageApi pluginManage;

    public static final String START_END_SEPARATOR = "_START_END_SPLIT";

    private static final Logger logger = LoggerFactory.getLogger(ChartDataManage.class);

    public void validateCalcField(ChartCalcFieldValidateRequest request) throws Exception {
        if (request.getDatasetId() == null || request.getChartId() == null) {
            DEException.throwException(Translator.get("i18n_no_id"));
        }
        if (StringUtils.isBlank(request.getOriginName())) {
            DEException.throwException(Translator.get("i18n_sql_not_empty"));
        }
        BusiPerCheckDTO permission = new BusiPerCheckDTO(request.getDatasetId(), BusiResourceEnum.DATASET, AuthEnum.READ);
        if (!corePermissionManage.checkAuth(permission)) {
            DEException.throwException(Translator.get("i18n_no_dataset_permission"));
        }
        DatasetGroupInfoDTO dataset = datasetGroupManage.getDatasetGroupInfoDTO(request.getDatasetId(), null);
        if (dataset == null || CollectionUtils.isEmpty(dataset.getAllFields())) {
            DEException.throwException(Translator.get("i18n_no_ds"));
        }

        Long userId = V3UserUtil.getUid();
        List<DatasetTableFieldDTO> allFields = new ArrayList<>(dataset.getAllFields());
        allFields.addAll(datasetTableFieldManage.getChartCalcFields(request.getChartId()));
        List<DatasetTableFieldDTO> fields = permissionManage.filterColumnPermissions(allFields, new HashMap<>(), dataset.getId(), userId);
        List<DataSetRowPermissionsTreeDTO> rowPermissionsTree = permissionManage.getRowPermissionsTree(dataset.getId(), userId);

        // 临时字段不保存，只投影当前公式；其他字段用于解析引用和计算参数。
        Set<String> fieldIds = fields.stream().map(f -> String.valueOf(f.getId())).collect(Collectors.toSet());
        Set<String> paramIds = CollectionUtils.emptyIfNull(request.getParams()).stream()
                .map(CalParam::getId).filter(StringUtils::isNotBlank).collect(Collectors.toSet());
        Utils.validateCalcParams(request.getParams());
        validateCalcFieldExpression(request.getOriginName(), fieldIds, paramIds);
        ChartViewFieldDTO field = new ChartViewFieldDTO();
        field.setId(IDUtils.snowID());
        field.setOriginName(request.getOriginName());
        field.setExtField(ExtFieldConstant.EXT_CALC);
        field.setDeType(DeTypeConstants.DE_FLOAT);
        field.setParams(request.getParams());
        fields.add(field);

        ChartExtRequest chartExtRequest = new ChartExtRequest();
        chartExtRequest.setUser(userId);
        Map<String, Object> sqlMap = datasetSQLManage.getUnionSQLForEdit(dataset, chartExtRequest);
        Map<Long, DatasourceSchemaDTO> dsMap = (Map<Long, DatasourceSchemaDTO>) sqlMap.get("dsMap");
        DatasourceUtils.checkDsStatus(dsMap);
        boolean crossDs = dataset.getIsCross();
        String sql = (String) sqlMap.get("sql");
        Provider provider;
        if (crossDs) {
            provider = ProviderFactory.getDefaultProvider();
        } else {
            sql = Utils.replaceSchemaAlias(sql, dsMap);
            provider = ProviderFactory.getProvider(dsMap.values().iterator().next().getType());
        }

        SQLMeta sqlMeta = new SQLMeta();
        Table2SQLObj.datasetTable(sqlMeta, sql, crossDs, sqlMap);
        // 行权限条件可能引用隐藏列，使用完整字段解析；公式仅能引用经过列权限过滤的字段。
        WhereTree2Str.transFilterTrees(sqlMeta, rowPermissionsTree, allFields, crossDs, dsMap, Utils.getParams(allFields), request.getParams(), pluginManage);
        Quota2SQLObj.quota2sqlObj(sqlMeta, Collections.singletonList(field), fields, crossDs, dsMap, Utils.getParams(fields), request.getParams(), pluginManage);
        boolean needOrder = Utils.isNeedOrder(dsMap.values().stream().map(DatasourceSchemaDTO::getType).toList());
        ChartViewDTO view = new ChartViewDTO();
        view.setResultMode(ChartConstants.VIEW_RESULT_MODE.CUSTOM);
        view.setResultCount(1);
        String querySql = SQLProvider.createQuerySQL(sqlMeta, false, needOrder, view);
        querySql = provider.rebuildSQL(querySql, sqlMeta, crossDs, dsMap);

        DatasourceRequest datasourceRequest = new DatasourceRequest();
        datasourceRequest.setQuery(querySql);
        datasourceRequest.setDsList(dsMap);
        datasourceRequest.setIsCross(crossDs);
        // SQL 数据集的预编译参数必须随查询传递。
        List<TableFieldWithValue> tableFieldWithValues = (List<TableFieldWithValue>) sqlMap.get("tableFieldWithValues");
        if (CollectionUtils.isNotEmpty(tableFieldWithValues)) {
            datasourceRequest.setTableFieldWithValues(tableFieldWithValues.stream().map(TableFieldWithValue::copy).toList());
        }
        provider.fetchResultField(datasourceRequest);
    }

    private void validateCalcFieldExpression(String expression, Set<String> fieldIds, Set<String> paramIds) {
        if (StringUtils.isBlank(expression)) {
            return;
        }
        // 按可见字段和参数核对表达式边界与危险调用，函数和类型由后续查询验证。
        CalcFieldValidator.validate(expression, fieldIds, paramIds);
    }

    private record ChartQuery(AbstractChartPlugin handler, DatasetAccess dataset, AxisFormatResult axes,
                              List<ChartExtFilterDTO> filters, CustomFilterResult filterResult,
                              FilterTreeObj customFilter, QuerySource source) {
    }

    private ChartQuery prepareChartQuery(ChartViewDTO view) throws Exception {
        ChartExtRequest request = prepareChartRequest(view);
        AbstractChartPlugin handler = resolveChartHandler(view);
        DatasetAccess dataset = loadDatasetAccess(view, request.getUser());
        AxisFormatResult axes = formatPermittedAxes(view, handler, dataset);
        var xAxis = axes.getAxisMap().get(ChartAxis.xAxis);
        var yAxis = axes.getAxisMap().get(ChartAxis.yAxis);

        // Resolve time-bound metrics before request filters acquire SQL variables and other handler state.
        boolean noAxes = ObjectUtils.isEmpty(xAxis) && ObjectUtils.isEmpty(yAxis);
        var snapshot = noAxes ? null : DailySnapshot.resolve(view, dataset.allFields(), dataset.permittedFieldIds(),
                dataset.desensitizationList().keySet(), chartViewQueryManage, this::calcData);
        var annual = noAxes || snapshot != null ? null
                : AnnualSnapshotResolver.resolve(view, dataset.allFields(), dataset.permittedFieldIds(),
                dataset.desensitizationList().keySet(), chartViewQueryManage, this::calcData);
        List<SqlVariableDetails> sqlVariables = datasetGroupManage.getSqlParams(Collections.singletonList(view.getTableId()));
        List<ChartExtFilterDTO> filters = collectComponentFilters(view, request, sqlVariables, dataset.permittedFieldIds());
        List<FilterTreeObj> linkageTrees = collectLinkageAndParamFilters(view, request, sqlVariables, filters);
        applyDrill(request.getDrill(), axes, filters);
        preserveOriginalFilterValues(filters);

        // Handler 可能剔除脱敏轴或展开同环比时间条件，因此在它返回后再判空、取过滤树。
        CustomFilterResult filterResult = handler.customFilter(view, filters, axes);
        if (ObjectUtils.isEmpty(xAxis) && ObjectUtils.isEmpty(yAxis)) {
            return null;
        }
        // A metric linkage replaces ordinary chart filters. The selected report year
        // must still apply within that linked population or cards can mix periods.
        var scope = annual == null ? view.getCustomFilter() : annual.filter();
        if (snapshot != null) scope = snapshot.conditions();
        if ((annual != null || snapshot != null) && !linkageTrees.isEmpty()) linkageTrees.add(scope);
        FilterTreeObj customFilter = resolveCustomFilter(scope, linkageTrees);
        chartFilterTreeService.searchFieldAndSet(customFilter);
        customFilter = chartFilterTreeService.charReplace(customFilter);

        QuerySource source = prepareQuerySource(dataset.table(), request);
        return new ChartQuery(handler, dataset, axes, filters, filterResult, customFilter, source);
    }

    /** Use precisely the same permission, drill, filter and SQL preparation as a normal chart query. */
    public TableInfoHandler.DetailQuery prepareDetailExport(ChartViewDTO view) throws Exception {
        ChartQuery query = prepareChartQuery(view);
        if (query == null || !(query.handler() instanceof TableInfoHandler table) || query.source().crossDs()
                || query.source().dsMap().size() != 1 || !Boolean.TRUE.equals(view.getIsExcelExport())) {
            return null;
        }
        SQLMeta sqlMeta = buildChartSqlMeta(view, query.source(), query.dataset(), query.filters(), query.customFilter());
        return table.prepareDetailExport(view, query.axes(), query.filterResult(), query.source().sqlMap(),
                sqlMeta, query.source().provider());
    }

    public ChartViewDTO calcData(ChartViewDTO view) throws Exception {
        return calcData(view, false);
    }

    public ChartViewDTO calcData(ChartViewDTO view, boolean reuseExportCount) throws Exception {
        ChartQuery query = prepareChartQuery(view);
        if (query == null) {
            return emptyChartViewDTO(view);
        }
        var handler = query.handler();
        var axes = query.axes();
        var dataset = query.dataset();
        var filters = query.filters();
        var filterResult = query.filterResult();
        var customFilter = query.customFilter();
        var source = query.source();
        if (reuseExportCount && Boolean.TRUE.equals(view.getIsExcelExport())) {
            filterResult.getContext().put("reuseExportCount", true);
        }
        if (handler instanceof MetricBoardHandler board) {
            // 各时间窗口独立构造查询，始终叠加同一份服务端行权限
            return board.query(view, axes, filters, customFilter, dataset.permittedFieldIds(), source.sqlMap(),
                    source.provider(), (batch, tree) -> buildChartSqlMeta(view, source, dataset, batch, tree));
        }
        SQLMeta sqlMeta = buildChartSqlMeta(view, source, dataset, filters, customFilter);
        if (BooleanUtils.isTrue(view.getIsPlugin())) {
            String querySql = buildPluginQuerySql(view, source, sqlMeta, dataset.allFields(),
                    axes.getAxisMap().get(ChartAxis.xAxis), axes.getAxisMap().get(ChartAxis.yAxis));
            filterResult.getContext().put("querySql", querySql);
        }
        ChartCalcDataResult result = handler.calcChartResult(view, axes, filterResult, source.sqlMap(), sqlMeta, source.provider());
        var chart = handler.buildChart(view, result, axes, filterResult);
        if ((annual != null || snapshot != null) && chart != null && chart.getData() != null) {
            var data = new HashMap<>(chart.getData());
            if (annual != null) data.put("resolvedReportYear", annual.year());
            if (snapshot != null) data.put("resolvedSnapshotDate", snapshot.date());
            chart.setData(data);
        }
        return chart;
    }

    private ChartExtRequest prepareChartRequest(ChartViewDTO view) {
        if (view == null) {
            DEException.throwException(ResultCode.DATA_IS_WRONG.code(), Translator.get("i18n_chart_delete"));
        }
        ChartExtRequest request = view.getChartExtRequest();
        if (request == null) {
            request = new ChartExtRequest();
            view.setChartExtRequest(request);
        }
        Long userId = V3UserUtil.getUid();
        if (userId != null) {
            request.setUser(userId);
        }
        chartViewQueryManage.checkLinkChart(view);

        // Excel 导出使用导出入口设置的条数，仪表板自定义查询使用请求中的条数。
        if (view.getIsExcelExport()) {
            view.setResultMode(ChartConstants.VIEW_RESULT_MODE.CUSTOM);
        } else if (ChartConstants.VIEW_RESULT_MODE.CUSTOM.equals(request.getResultMode())) {
            view.setResultMode(request.getResultMode());
            view.setResultCount(request.getResultCount());
        }
        return request;
    }

    private AbstractChartPlugin resolveChartHandler(ChartViewDTO view) {
        AbstractChartPlugin handler;
        if (BooleanUtils.isTrue(view.getIsPlugin())) {
            handler = PluginsChartFactory.getInstance(view.getRender(), view.getType());
        } else {
            handler = chartHandlerManager.getChartHandler(view.getRender(), view.getType());
        }
        if (handler == null) {
            DEException.throwException(ResultCode.DATA_IS_WRONG.code(), Translator.get("i18n_chart_not_handler") + ": " + view.getRender() + "," + view.getType());
        }
        return handler;
    }

    private record DatasetAccess(DatasetGroupInfoDTO table, List<ChartViewFieldDTO> allFields,
                                 Set<String> permittedNames, Set<Long> permittedFieldIds,
                                 Map<String, ColumnPermissionItem> desensitizationList,
                                 List<DataSetRowPermissionsTreeDTO> rowPermissions) {
    }

    private DatasetAccess loadDatasetAccess(ChartViewDTO view, Long userId) throws Exception {
        DatasetGroupInfoDTO table = datasetGroupManage.getDatasetGroupInfoDTO(view.getTableId(), null);
        if (table == null) {
            DEException.throwException(ResultCode.DATA_IS_WRONG.code(), Translator.get("i18n_no_ds"));
        }
        BusiPerCheckDTO permission = new BusiPerCheckDTO(table.getId(), BusiResourceEnum.DATASET, AuthEnum.READ);
        if (!corePermissionManage.checkAuth(permission)) {
            DEException.throwException(Translator.get("i18n_no_dataset_permission"));
        }
        List<ChartViewFieldDTO> allFields = getAllChartFields(view);
        Map<String, ColumnPermissionItem> desensitizationList = new HashMap<>();
        var permittedFields = permissionManage.filterColumnPermissions(transFields(allFields), desensitizationList, table.getId(), userId);
        var rowPermissions = permissionManage.getRowPermissionsTree(table.getId(), userId);
        Set<String> names = permittedFields.stream().map(DatasetTableFieldDTO::getDataeaseName).collect(Collectors.toSet());
        Set<Long> ids = permittedFields.stream().map(DatasetTableFieldDTO::getId).collect(Collectors.toSet());
        // 记录数是虚拟指标，不在数据集字段列表中。
        names.add("*");
        return new DatasetAccess(table, allFields, names, ids, desensitizationList, rowPermissions);
    }

    private AxisFormatResult formatPermittedAxes(ChartViewDTO view, AbstractChartPlugin handler, DatasetAccess dataset) {
        AxisFormatResult axes = handler.formatAxis(view);
        axes.getContext().put("dataset", dataset.table());
        axes.getContext().put("desensitizationList", dataset.desensitizationList());
        axes.getContext().put("allFields", dataset.allFields());
        for (var fields : axes.getAxisMap().values()) {
            fields.removeIf(field -> !dataset.permittedNames().contains(field.getDataeaseName()));
        }
        return axes;
    }

    private List<ChartExtFilterDTO> collectComponentFilters(ChartViewDTO view, ChartExtRequest chartExtRequest,
                                                            List<SqlVariableDetails> sqlVariables, Set<Long> permittedFieldIds) {
        List<ChartExtFilterDTO> filters = new ArrayList<>();
        for (ChartExtFilterDTO request : CollectionUtils.emptyIfNull(chartExtRequest.getFilter())) {
            String fieldId = request.getFieldId();
            if (request.getIsTree() == null) {
                request.setIsTree(false);
            }
            boolean structuredTree = request.getTreePaths() != null;
            if (structuredTree && (!request.getIsTree() || StringUtils.isBlank(fieldId))) {
                DEException.throwException("Invalid tree filter fields");
            }
            // 数据集 SQL 参数单独绑定，不能作为树形路径的字段。
            if (isComponentSqlParameter(request, sqlVariables)) {
                if (structuredTree) {
                    DEException.throwException("Invalid tree filter fields");
                }
                continue;
            }
            if (StringUtils.isEmpty(fieldId)) {
                continue;
            }

            List<Long> fieldIds = Arrays.stream(fieldId.split(",", structuredTree ? -1 : 0)).map(Long::valueOf).toList();
            if (request.getIsTree()) {
                collectTreeFilter(view, request, fieldIds, permittedFieldIds, filters);
                continue;
            }

            for (Long id : fieldIds) {
                ChartExtFilterDTO filter = new ChartExtFilterDTO();
                BeanUtils.copyBean(filter, request);
                filter.setFilterType(0);
                filter.setFieldId(id.toString());
                DatasetTableFieldDTO field = datasetTableFieldManage.selectById(id);
                if (field == null) {
                    continue;
                }
                filter.setDatasetTableField(field);
                if (Objects.equals(field.getDatasetGroupId(), view.getTableId()) && appliesToView(filter, view.getId())) {
                    filters.add(filter);
                }
            }
        }
        return filters;
    }

    private void collectTreeFilter(ChartViewDTO view, ChartExtFilterDTO request, List<Long> fieldIds,
                                   Set<Long> permittedFieldIds, List<ChartExtFilterDTO> filters) {
        if (!appliesToView(request, view.getId())) {
            return;
        }
        ChartExtFilterDTO filter = new ChartExtFilterDTO();
        BeanUtils.copyBean(filter, request);
        filter.setFilterType(0);
        List<DatasetTableFieldDTO> fields = new ArrayList<>();
        filter.setDatasetTableFieldList(fields);
        for (Long id : fieldIds) {
            DatasetTableFieldDTO field = datasetTableFieldManage.selectById(id);
            if (field != null && Objects.equals(field.getDatasetGroupId(), view.getTableId())) {
                fields.add(field);
            }
        }
        // 结构化树要求每一级字段都属于当前数据集且有权限，旧树保留可用字段即可。
        if (request.getTreePaths() != null && (fields.size() != fieldIds.size() || !permittedFieldIds.containsAll(fieldIds))) {
            DEException.throwException("Invalid tree filter fields");
        }
        if (!fields.isEmpty()) {
            filters.add(filter);
        }
    }

    private boolean isComponentSqlParameter(ChartExtFilterDTO request, List<SqlVariableDetails> sqlVariables) {
        if (CollectionUtils.isEmpty(sqlVariables)) {
            return false;
        }
        if (StringUtils.contains(request.getFieldId(), "|DE|")) {
            return true;
        }
        if (CollectionUtils.isEmpty(request.getParameters())) {
            return false;
        }
        Set<String> variableIds = sqlVariables.stream().map(SqlVariableDetails::getId).collect(Collectors.toSet());
        boolean hasParameter = false;
        for (SqlVariableDetails parameter : request.getParameters()) {
            String parameterId = parameter.getId();
            if (StringUtils.endsWith(parameterId, START_END_SEPARATOR)) {
                parameterId = parameterId.split(START_END_SEPARATOR)[0];
            }
            if (variableIds.contains(parameterId)) {
                hasParameter = true;
            }
        }
        return hasParameter;
    }

    private boolean appliesToView(ChartExtFilterDTO filter, Long viewId) {
        return CollectionUtils.isEmpty(filter.getViewIds()) || filter.getViewIds().contains(viewId);
    }

    private List<FilterTreeObj> collectLinkageAndParamFilters(ChartViewDTO view, ChartExtRequest chartExtRequest,
                                                              List<SqlVariableDetails> sqlVariables, List<ChartExtFilterDTO> extFilters) {
        List<FilterTreeObj> customLinkageFilters = new ArrayList<>();
        List<ChartExtFilterDTO> filters = new ArrayList<>();
        for (ChartExtFilterDTO linkage : CollectionUtils.emptyIfNull(chartExtRequest.getLinkageFilters())) {
            if (linkage == null) {
                continue;
            }
            if (linkage.getFilterType() == 3) {
                if (linkage.getCustomFilter() != null) {
                    customLinkageFilters.add(linkage.getCustomFilter());
                }
            } else {
                filters.add(linkage);
            }
        }
        // 普通条件按联动、外部参数、Web 参数的顺序生效，联动树单独合并。
        filters.addAll(CollectionUtils.emptyIfNull(chartExtRequest.getOuterParamsFilters()));
        filters.addAll(CollectionUtils.emptyIfNull(chartExtRequest.getWebParamsFilters()));
        for (ChartExtFilterDTO request : filters) {
            if (request.getFieldId().contains("DE")) {
                // SQL 编译从原请求读取参数，保留匹配到的参数及其顺序。
                for (SqlVariableDetails variable : CollectionUtils.emptyIfNull(sqlVariables)) {
                    if (!variable.getId().equals(request.getFieldId())) {
                        continue;
                    }
                    if (CollectionUtils.isEmpty(request.getParameters())) {
                        request.setParameters(new ArrayList<>());
                    }
                    request.getParameters().add(variable);
                }
                continue;
            }
            DatasetTableFieldDTO field = datasetTableFieldManage.selectById(Long.valueOf(request.getFieldId()));
            request.setDatasetTableField(field);
            request.setFilterType(2);
            if (Objects.equals(field.getDatasetGroupId(), view.getTableId()) && appliesToView(request, view.getId())) {
                extFilters.add(request);
            }
        }
        return customLinkageFilters;
    }

    private void applyDrill(List<ChartDrillRequest> drillRequests, AxisFormatResult formatResult, List<ChartExtFilterDTO> extFilters) {
        List<ChartViewFieldDTO> drillAxis = new ArrayList<>();
        formatResult.getContext().put("drillAxis", drillAxis);
        List<ChartViewFieldDTO> drillFields = formatResult.getAxisMap().get(ChartAxis.drill);
        if (CollectionUtils.isEmpty(drillRequests) || drillFields.size() <= drillRequests.size()) {
            return;
        }
        List<ChartViewFieldDTO> xAxis = formatResult.getAxisMap().get(ChartAxis.xAxis);
        Map<Long, ChartViewFieldDTO> xFieldsById = new HashMap<>();
        for (ChartViewFieldDTO field : xAxis) {
            xFieldsById.putIfAbsent(field.getId(), field);
        }
        for (int level = 0; level < drillRequests.size(); level++) {
            ChartViewFieldDTO field = drillFields.get(level);
            for (ChartDimensionDTO dimension : drillRequests.get(level).getDimensionList()) {
                if (!Objects.equals(dimension.getId(), field.getId())) {
                    continue;
                }
                extFilters.add(buildDrillFilter(field, dimension));
                if (xFieldsById.putIfAbsent(field.getId(), field) == null) {
                    field.setSource(FieldSource.DRILL);
                    xAxis.add(field);
                    drillAxis.add(field);
                }
                if (level + 1 < drillRequests.size()) {
                    continue;
                }
                // 最后一层展示下一钻取字段，横轴已有该字段时沿用钻取配置的排序。
                ChartViewFieldDTO next = drillFields.get(level + 1);
                ChartViewFieldDTO existing = xFieldsById.putIfAbsent(next.getId(), next);
                if (existing == null) {
                    next.setSource(FieldSource.DRILL);
                    xAxis.add(next);
                } else {
                    existing.setSort(next.getSort());
                    existing.setCustomSort(next.getCustomSort());
                }
                drillAxis.add(next);
            }
        }
    }

    private ChartExtFilterDTO buildDrillFilter(ChartViewFieldDTO field, ChartDimensionDTO dimension) {
        DatasetTableFieldDTO datasetField = datasetTableFieldManage.selectById(dimension.getId());
        if (datasetField == null) {
            DEException.throwException(Translator.get("i18n_no_field"));
        }
        ChartExtFilterDTO filter = new ChartExtFilterDTO();
        filter.setFieldId(String.valueOf(dimension.getId()));
        filter.setDatasetTableField(datasetField);
        filter.setDatePattern(field.getDatePattern());
        filter.setDateStyle(field.getDateStyle());
        filter.setFilterType(1);
        List<String> values = Collections.singletonList(dimension.getValue());
        if (datasetField.getDeType() == 1) {
            // 日期按当前粒度展开为起止区间，响应仍使用用户选中的原值。
            filter.setOperator("between");
            filter.setOriginValue(values);
            Map<String, Long> range = Utils.parseDateTimeValue(dimension.getValue());
            filter.setValue(Arrays.asList(String.valueOf(range.get("startTime")), String.valueOf(range.get("endTime"))));
        } else {
            filter.setOperator("in");
            filter.setValue(values);
        }
        return filter;
    }

    private void preserveOriginalFilterValues(List<ChartExtFilterDTO> filters) {
        // SQL 构造器处理转义，Handler 仍需读取原始筛选值。
        for (ChartExtFilterDTO filter : filters) {
            if (CollectionUtils.isEmpty(filter.getValue())) {
                continue;
            }
            if (CollectionUtils.isEmpty(filter.getOriginValue())) {
                filter.setOriginValue(filter.getValue());
            }
            filter.setValue(new ArrayList<>(filter.getValue()));
        }
    }

    private record QuerySource(Map<String, Object> sqlMap, String sql, Map<Long, DatasourceSchemaDTO> dsMap,
                               boolean crossDs, Provider provider) {
    }

    private QuerySource prepareQuerySource(DatasetGroupInfoDTO table, ChartExtRequest request) throws Exception {
        Map<String, Object> sqlMap = datasetSQLManage.getUnionSQLForEdit(table, request);
        String sql = (String) sqlMap.get("sql");
        Map<Long, DatasourceSchemaDTO> dsMap = (Map<Long, DatasourceSchemaDTO>) sqlMap.get("dsMap");
        boolean crossDs = table.getIsCross();
        if (!crossDs) {
            sql = Utils.replaceSchemaAlias(sql, dsMap);
        }
        return new QuerySource(sqlMap, sql, dsMap, crossDs, resolveChartProvider(dsMap, crossDs));
    }

    private Provider resolveChartProvider(Map<Long, DatasourceSchemaDTO> dsMap, boolean crossDs) {
        if (ObjectUtils.isEmpty(dsMap)) {
            DEException.throwException(ResultCode.DATA_IS_WRONG.code(), Translator.get("i18n_datasource_delete"));
        }
        for (DatasourceSchemaDTO ds : dsMap.values()) {
            if ("Error".equalsIgnoreCase(ds.getStatus())) {
                DEException.throwException(ResultCode.DATA_IS_WRONG.code(), Translator.get("i18n_invalid_ds"));
            }
        }
        if (crossDs) {
            return ProviderFactory.getDefaultProvider();
        }
        return ProviderFactory.getProvider(dsMap.values().iterator().next().getType());
    }

    private SQLMeta buildChartSqlMeta(ChartViewDTO view, QuerySource source, DatasetAccess dataset,
                                      List<ChartExtFilterDTO> filters, FilterTreeObj customFilter) {
        var fields = transFields(dataset.allFields());
        if (ObjectUtils.isEmpty(view.getCalParams())) {
            view.setCalParams(Utils.getParams(fields));
        }
        var fieldParams = Utils.getParams(fields);
        var dsMap = source.dsMap();
        boolean crossDs = source.crossDs();
        SQLMeta sqlMeta = new SQLMeta();
        Table2SQLObj.datasetTable(sqlMeta, source.sql(), crossDs, source.sqlMap());
        CustomWhere2Str.customWhere2sqlObj(sqlMeta, customFilter, fields, crossDs, dsMap, fieldParams, view.getCalParams(), pluginManage);
        ExtWhere2Str.extWhere2sqlOjb(sqlMeta, filters, fields, crossDs, dsMap, fieldParams, view.getCalParams(), pluginManage);
        WhereTree2Str.transFilterTrees(sqlMeta, dataset.rowPermissions(), fields, crossDs, dsMap, fieldParams, view.getCalParams(), pluginManage);
        return sqlMeta;
    }

    private String buildPluginQuerySql(ChartViewDTO view, QuerySource source, SQLMeta sqlMeta,
                                       List<ChartViewFieldDTO> allFields, List<ChartViewFieldDTO> xAxis,
                                       List<ChartViewFieldDTO> yAxis) {
        var dsMap = source.dsMap();
        boolean crossDs = source.crossDs();
        List<String> dsTypes = dsMap.values().stream().map(DatasourceSchemaDTO::getType).toList();
        boolean needOrder = Utils.isNeedOrder(dsTypes);
        var fields = FieldUtil.transFields(allFields);
        var fieldParams = Utils.getParams(fields);
        Dimension2SQLObj.dimension2sqlObj(sqlMeta, xAxis, fields, crossDs, dsMap, fieldParams, view.getCalParams(), pluginManage);
        Quota2SQLObj.quota2sqlObj(sqlMeta, yAxis, fields, crossDs, dsMap, fieldParams, view.getCalParams(), pluginManage);
        String querySql = SQLProvider.createQuerySQL(sqlMeta, true, needOrder, view);
        return source.provider().rebuildSQL(querySql, sqlMeta, crossDs, dsMap);
    }

    private List<ChartViewFieldDTO> getSizeField(ChartViewDTO view) throws Exception {
        List<ChartViewFieldDTO> list = new ArrayList<>();
        Map<String, Object> customAttr = view.getCustomAttr();

        Map<String, Object> size = (Map<String, Object>) customAttr.get("misc");

        ChartViewFieldDTO gaugeMinViewField = getDynamicField(size, "gaugeMinType", "gaugeMinField");
        if (gaugeMinViewField != null) {
            list.add(gaugeMinViewField);
        }
        ChartViewFieldDTO gaugeMaxViewField = getDynamicField(size, "gaugeMaxType", "gaugeMaxField");
        if (gaugeMaxViewField != null) {
            list.add(gaugeMaxViewField);
        }
        ChartViewFieldDTO liquidMaxViewField = getDynamicField(size, "liquidMaxType", "liquidMaxField");
        if (liquidMaxViewField != null) {
            list.add(liquidMaxViewField);
        }

        return list;
    }

    private ChartViewFieldDTO getDynamicField(Map<String, Object> sizeObj, String type, String field) {
        String maxType = (String) sizeObj.get(type);
        if (StringUtils.equalsIgnoreCase("dynamic", maxType)) {
            Map<String, Object> maxField = (Map<String, Object>) sizeObj.get(field);
            if (maxField == null || maxField.get("id") == null || StringUtils.isBlank(maxField.get("id").toString())) {
                resetDynamicField(sizeObj, type, field);
                return null;
            }
            long id;
            try {
                id = Long.parseLong(maxField.get("id").toString());
            } catch (NumberFormatException e) {
                resetDynamicField(sizeObj, type, field);
                return null;
            }
            String summary = (String) maxField.get("summary");
            DatasetTableFieldDTO datasetTableField = datasetTableFieldManage.selectById(id);
            if (ObjectUtils.isNotEmpty(datasetTableField)) {
                boolean isText = datasetTableField.getDeType() == 0 || datasetTableField.getDeType() == 1 || datasetTableField.getDeType() == 5;
                if (isText && !StringUtils.containsIgnoreCase(summary, "count")) {
                    DEException.throwException(Translator.get("i18n_gauge_field_change"));
                }
                ChartViewFieldDTO dto = new ChartViewFieldDTO();
                BeanUtils.copyBean(dto, datasetTableField);
                // 文本类型的计算字段避免后续 SQL 再套一层 count
                if (isText) {
                    String textSummary = (dto.getExtField() == 2 && StringUtils.isNotEmpty(dto.getOriginName()) &&
                            Pattern.compile("^(.*?)\\(\\[").matcher(dto.getOriginName()).find()) ? "" : "count";
                    dto.setSummary(textSummary);
                } else {
                    dto.setSummary(summary);
                }
                return dto;
            } else {
                resetDynamicField(sizeObj, type, field);
            }
        }
        return null;
    }

    private void resetDynamicField(Map<String, Object> sizeObj, String type, String field) {
        sizeObj.put(type, "fix");
        sizeObj.put(field, Map.of("id", "", "summary", ""));
        switch (type) {
            case "gaugeMinType":
                sizeObj.putIfAbsent("gaugeMin", 0);
                sizeObj.putIfAbsent("gaugeMin", 0);
                break;
            case "gaugeMaxType":
                sizeObj.putIfAbsent("gaugeMax", 100);
                sizeObj.putIfAbsent("gaugeMax", 100);
                break;
            case "liquidMaxType":
                sizeObj.putIfAbsent("liquidMax", 100);
                sizeObj.putIfAbsent("liquidMax", 100);
                break;
            default:
                break;
        }
    }

    private ChartViewDTO emptyChartViewDTO(ChartViewDTO view) {
        ChartViewDTO dto = new ChartViewDTO();
        BeanUtils.copyBean(dto, view);
        return dto;
    }

    private String getDrillSort(List<ChartViewFieldDTO> xAxis, ChartViewFieldDTO field) {
        String res = "";
        for (ChartViewFieldDTO f : xAxis) {
            if (Objects.equals(f.getId(), field.getId())) {
                if (StringUtils.equalsIgnoreCase(f.getSort(), "asc") || StringUtils.equalsIgnoreCase(f.getSort(), "desc")) {
                    res = f.getSort();
                    break;
                }
            }
        }
        return res;
    }

    private List<DatasetTableFieldDTO> transFields(List<? extends ChartViewFieldBaseDTO> list) {
        return list.stream().map(ele -> {
            DatasetTableFieldDTO dto = new DatasetTableFieldDTO();
            BeanUtils.copyBean(dto, ele);
            return dto;
        }).collect(Collectors.toList());
    }

    private static FilterTreeObj resolveCustomFilter(FilterTreeObj chartFilter, List<FilterTreeObj> linkageFilters) {
        if (linkageFilters.isEmpty()) {
            return chartFilter;
        }
        if (linkageFilters.size() == 1) {
            return linkageFilters.getFirst();
        }
        // 指标联动继续替换目标的自定义过滤，多个来源取交集并保留各自树内的逻辑。
        FilterTreeObj combined = new FilterTreeObj();
        combined.setLogic("and");
        combined.setItems(linkageFilters.stream().map(filter -> {
            FilterTreeItem item = new FilterTreeItem();
            item.setType("tree");
            item.setSubTree(filter);
            return item;
        }).toList());
        return combined;
    }

    // 对结果排序
    public List<String[]> resultCustomSort(List<ChartViewFieldDTO> xAxis, List<String[]> data) {
        List<String[]> res = new ArrayList<>(data);
        if (xAxis.size() > 0) {
            // 找到对应维度
            for (int i = 0; i < xAxis.size(); i++) {
                ChartViewFieldDTO item = xAxis.get(i);
                if (StringUtils.equalsIgnoreCase(item.getSort(), "custom_sort")) {
                    // 获取自定义值与data对应列的结果
                    if (i > 0) {
                        // 首先根据优先级高的字段分类，在每个前置字段相同的组里排序
                        Map<String, List<String[]>> map = new LinkedHashMap<>();
                        for (String[] d : res) {
                            StringBuilder stringBuilder = new StringBuilder();
                            for (int j = 0; j < i; j++) {
                                if (StringUtils.equalsIgnoreCase(xAxis.get(j).getSort(), "none")) {
                                    continue;
                                }
                                stringBuilder.append(d[j]);
                            }
                            if (ObjectUtils.isEmpty(map.get(stringBuilder.toString()))) {
                                map.put(stringBuilder.toString(), new ArrayList<>());
                            }
                            map.get(stringBuilder.toString()).add(d);
                        }
                        Iterator<Map.Entry<String, List<String[]>>> iterator = map.entrySet().iterator();
                        List<String[]> list = new ArrayList<>();
                        while (iterator.hasNext()) {
                            Map.Entry<String, List<String[]>> next = iterator.next();
                            list.addAll(customSort(Optional.ofNullable(item.getCustomSort()).orElse(new ArrayList<>()), next.getValue(), i));
                        }
                        res.clear();
                        res.addAll(list);
                    } else {
                        res = customSort(Optional.ofNullable(item.getCustomSort()).orElse(new ArrayList<>()), res, i);
                    }
                }
            }
        }
        return res;
    }

    public List<String[]> customSort(List<String> custom, List<String[]> data, int index) {
        List<String[]> res = new ArrayList<>();

        List<Integer> indexArr = new ArrayList<>();
        List<String[]> joinArr = new ArrayList<>();
        for (int i = 0; i < custom.size(); i++) {
            String ele = custom.get(i);
            for (int j = 0; j < data.size(); j++) {
                String[] d = data.get(j);
                if (StringUtils.equalsIgnoreCase(ele, d[index])) {
                    joinArr.add(d);
                    indexArr.add(j);
                }
            }
        }
        // 取得 joinArr 就是两者的交集
        List<Integer> indexArrData = new ArrayList<>();
        for (int i = 0; i < data.size(); i++) {
            indexArrData.add(i);
        }
        List<Integer> indexResult = new ArrayList<>();
        for (int i = 0; i < indexArrData.size(); i++) {
            if (!indexArr.contains(indexArrData.get(i))) {
                indexResult.add(indexArrData.get(i));
            }
        }

        List<String[]> subArr = new ArrayList<>();
        for (int i = 0; i < indexResult.size(); i++) {
            subArr.add(data.get(indexResult.get(i)));
        }
        res.addAll(joinArr);
        res.addAll(subArr);
        return res;
    }

    public List<String> getFieldData(ChartViewDTO view, Long fieldId, String fieldType) throws Exception {
        ChartExtRequest requestList = view.getChartExtRequest();
        List<String[]> sqlData = sqlData(view, requestList, fieldId);
        List<ChartViewFieldDTO> fieldList = new ArrayList<>();
        switch (fieldType) {
            case "xAxis" -> fieldList = view.getXAxis();
            case "xAxisExt" -> fieldList = view.getXAxisExt();
            case "extStack" -> fieldList = view.getExtStack();
        }
        DatasetTableFieldDTO field = datasetTableFieldManage.selectById(fieldId);

        List<String> res = new ArrayList<>();
        if (ObjectUtils.isNotEmpty(field) && CollectionUtils.isNotEmpty(fieldList)) {
            // 找到对应维度
            ChartViewFieldDTO chartViewFieldDTO = null;
            int index = 0;
            int getIndex = 0;
            boolean fieldMatched = false;
            for (int i = 0; i < fieldList.size(); i++) {
                ChartViewFieldDTO item = fieldList.get(i);
                if (StringUtils.equalsIgnoreCase(item.getSort(), "custom_sort")) {// 此处与已有的自定义字段对比
                    chartViewFieldDTO = item;
                    index = i;
                }
                if (Objects.equals(item.getId(), field.getId())) {// 获得当前自定义的字段
                    getIndex = i;
                    fieldMatched = true;
                }
            }
            if (!fieldMatched) {
                return Collections.emptyList();
            }
            if (StringUtils.equalsIgnoreCase(fieldType, "xAxisExt")) {
                List<ChartViewFieldDTO> xAxis = view.getXAxis();
                index += xAxis.size();
                getIndex += xAxis.size();
            }
            if (StringUtils.equalsIgnoreCase(fieldType, "extStack")) {
                int xAxisSize = CollectionUtils.size(view.getXAxis());
                int extSize = CollectionUtils.size(view.getXAxisExt());
                index += xAxisSize + extSize;
                getIndex += xAxisSize + extSize;
            }

            List<String[]> sortResult = resultCustomSort(fieldList, sqlData);
            if (ObjectUtils.isNotEmpty(chartViewFieldDTO) && (getIndex >= index)) {
                // 获取自定义值与data对应列的结果
                List<String[]> strings = customSort(Optional.ofNullable(chartViewFieldDTO.getCustomSort()).orElse(new ArrayList<>()), sortResult, index);
                for (int i = 0; i < strings.size(); i++) {
                    res.add(strings.get(i)[getIndex]);
                }
            } else {
                // 返回请求结果
                for (int i = 0; i < sortResult.size(); i++) {
                    res.add(sortResult.get(i)[getIndex]);
                }
            }
        }
        return res.stream().distinct().collect(Collectors.toList());
    }

    public List<String[]> sqlData(ChartViewDTO view, ChartExtRequest requestList, Long fieldId) throws Exception {
        if (ObjectUtils.isEmpty(view)) {
            DEException.throwException(Translator.get("i18n_chart_delete"));
        }

        ChartExtRequest chartExtRequest = view.getChartExtRequest();
        if (chartExtRequest == null) {
            chartExtRequest = new ChartExtRequest();
            view.setChartExtRequest(chartExtRequest);
        }
        if (ObjectUtils.isNotEmpty(V3UserUtil.getUid())) {
            chartExtRequest.setUser(V3UserUtil.getUid());
        }

        // 获取数据集,需校验权限
        DatasetGroupInfoDTO table = datasetGroupManage.getDatasetGroupInfoDTO(view.getTableId(), null);
        if (table == null) {
            DEException.throwException(Translator.get("i18n_no_ds"));
        }
        BusiPerCheckDTO permission = new BusiPerCheckDTO(table.getId(), BusiResourceEnum.DATASET, AuthEnum.READ);
        if (!corePermissionManage.checkAuth(permission)) {
            DEException.throwException(Translator.get("i18n_no_dataset_permission"));
        }

        // get all fields
        List<ChartViewFieldDTO> allFields = getAllChartFields(view);
        List<DatasetTableFieldDTO> columnPermissionFields = permissionManage.filterColumnPermissions(transFields(allFields), new HashMap<>(), table.getId(), chartExtRequest.getUser());
        Set<Long> permittedFieldIds = columnPermissionFields.stream().map(DatasetTableFieldDTO::getId).collect(Collectors.toSet());
        Map<Long, ChartViewFieldDTO> datasetFields = datasetFieldMap(allFields.stream()
                .filter(field -> permittedFieldIds.contains(field.getId()))
                .collect(Collectors.toList()));

        // 针对分组切换堆叠时会遇到的问题
        if (StringUtils.equalsIgnoreCase(view.getType(), "bar-stack") || StringUtils.equalsIgnoreCase(view.getType(), "chart-mix-stack")) {
            view.setXAxisExt(new ArrayList<>());
        }

        List<ChartViewFieldDTO> xAxisBase = bindDatasetFields(view.getXAxis(), datasetFields);
        view.setXAxis(xAxisBase);
        List<ChartViewFieldDTO> xAxis = new ArrayList<>(xAxisBase);
        List<ChartViewFieldDTO> xAxisExt = bindDatasetFields(view.getXAxisExt(), datasetFields);
        view.setXAxisExt(xAxisExt);
        if (StringUtils.equalsIgnoreCase(view.getType(), "table-pivot")
                || StringUtils.containsIgnoreCase(view.getType(), "group")
                || ("antv".equalsIgnoreCase(view.getRender()) && "line".equalsIgnoreCase(view.getType()))
                || StringUtils.equalsIgnoreCase(view.getType(), "flow-map")
                || StringUtils.equalsIgnoreCase(view.getType(), "t-heatmap")
                || StringUtils.equalsIgnoreCase(view.getType(), "sankey")
                || StringUtils.equalsIgnoreCase(view.getType(), "box-plot")
        ) {
            xAxis.addAll(xAxisExt);
        }
        List<ChartViewFieldDTO> yAxis = bindDatasetFields(view.getYAxis(), datasetFields);
        if (StringUtils.containsIgnoreCase(view.getType(), "chart-mix")) {
            List<ChartViewFieldDTO> yAxisExt = bindDatasetFields(view.getYAxisExt(), datasetFields);
            yAxis.addAll(yAxisExt);
        }
        if (StringUtils.equalsIgnoreCase(view.getRender(), "antv") && StringUtils.equalsAnyIgnoreCase(view.getType(), "gauge", "liquid")) {
            List<ChartViewFieldDTO> sizeField = bindDatasetFields(getSizeField(view), datasetFields);
            yAxis.addAll(sizeField);
        }
        List<ChartViewFieldDTO> extStack = bindDatasetFields(view.getExtStack(), datasetFields);
        view.setExtStack(extStack);
        List<ChartViewFieldDTO> extBubble = bindDatasetFields(view.getExtBubble(), datasetFields);
        view.setExtBubble(extBubble);
        FilterTreeObj fieldCustomFilter = view.getCustomFilter();
        List<ChartViewFieldDTO> drill = new ArrayList<>(view.getDrillFields());

        List<DataSetRowPermissionsTreeDTO> rowPermissionsTree = permissionManage.getRowPermissionsTree(table.getId(), chartExtRequest.getUser());

        chartFilterTreeService.searchFieldAndSet(fieldCustomFilter);

        if (ObjectUtils.isEmpty(xAxis) && ObjectUtils.isEmpty(yAxis)) {
            return new ArrayList<String[]>();
        }

        switch (view.getType()) {
            case "label":
                yAxis = new ArrayList<>();
                if (ObjectUtils.isEmpty(xAxis)) {
                    return new ArrayList<String[]>();
                }
                break;
            case "indicator":
            case "gauge":
            case "liquid":
                xAxis = new ArrayList<>();
                if (ObjectUtils.isEmpty(yAxis)) {
                    return new ArrayList<String[]>();
                }
                break;
            case "table-info":
                yAxis = new ArrayList<>();
                if (ObjectUtils.isEmpty(xAxis)) {
                    return new ArrayList<String[]>();
                }
                break;
            case "table-normal":
                break;
            case "bar-group":
            case "bar-group-stack":
            case "flow-map":
                break;
            default:
        }

        // 获取dsMap,union sql
        Map<String, Object> sqlMap = datasetSQLManage.getUnionSQLForEdit(table, null);
        String sql = (String) sqlMap.get("sql");
        Map<Long, DatasourceSchemaDTO> dsMap = (Map<Long, DatasourceSchemaDTO>) sqlMap.get("dsMap");
        List<String> dsList = new ArrayList<>();
        for (Map.Entry<Long, DatasourceSchemaDTO> next : dsMap.entrySet()) {
            dsList.add(next.getValue().getType());
        }
        boolean needOrder = Utils.isNeedOrder(dsList);
        boolean crossDs = table.getIsCross();
        if (!crossDs) {
            sql = Utils.replaceSchemaAlias(sql, dsMap);
        }

        // 调用数据源的calcite获得data
        DatasourceRequest datasourceRequest = new DatasourceRequest();
        datasourceRequest.setDsList(dsMap);
        datasourceRequest.setIsCross(crossDs);
        List<TableFieldWithValue> tableFieldWithValues = (List<TableFieldWithValue>) sqlMap.get("tableFieldWithValues");
        if (CollectionUtils.isNotEmpty(tableFieldWithValues)) {
            datasourceRequest.setTableFieldWithValues(tableFieldWithValues.stream().map(TableFieldWithValue::copy).toList());
        }

        Provider provider;
        if (crossDs) {
            provider = ProviderFactory.getDefaultProvider();
        } else {
            provider = ProviderFactory.getProvider(dsMap.entrySet().iterator().next().getValue().getType());
        }

        List<String[]> data = new ArrayList<>();

        String querySql = null;
        if (ObjectUtils.isEmpty(dsMap)) {
            DEException.throwException(Translator.get("i18n_datasource_delete"));
        }
        for (Map.Entry<Long, DatasourceSchemaDTO> next : dsMap.entrySet()) {
            DatasourceSchemaDTO ds = next.getValue();
            if (StringUtils.isNotEmpty(ds.getStatus()) && "Error".equalsIgnoreCase(ds.getStatus())) {
                DEException.throwException(Translator.get("i18n_invalid_ds"));
            }
        }

        SQLMeta sqlMeta = new SQLMeta();
        Table2SQLObj.datasetTable(sqlMeta, sql, crossDs, sqlMap);
        WhereTree2Str.transFilterTrees(sqlMeta, rowPermissionsTree, transFields(allFields), crossDs, dsMap, Utils.getParams(transFields(allFields)), view.getCalParams(), pluginManage);

        if (StringUtils.equalsAnyIgnoreCase(view.getType(), "indicator", "gauge", "liquid")) {
            Quota2SQLObj.quota2sqlObj(sqlMeta, yAxis, transFields(allFields), crossDs, dsMap, Utils.getParams(transFields(allFields)), view.getCalParams(), pluginManage);
            querySql = SQLProvider.createQuerySQL(sqlMeta, true, needOrder, view);
        } else if (StringUtils.containsIgnoreCase(view.getType(), "stack")) {
            List<ChartViewFieldDTO> xFields = new ArrayList<>();
            xFields.addAll(xAxis);
            xFields.addAll(extStack);
            Dimension2SQLObj.dimension2sqlObj(sqlMeta, xFields, transFields(allFields), crossDs, dsMap, Utils.getParams(transFields(allFields)), view.getCalParams(), pluginManage);
            Quota2SQLObj.quota2sqlObj(sqlMeta, yAxis, transFields(allFields), crossDs, dsMap, Utils.getParams(transFields(allFields)), view.getCalParams(), pluginManage);
            querySql = SQLProvider.createQuerySQL(sqlMeta, true, needOrder, view);
        } else if (StringUtils.containsIgnoreCase(view.getType(), "scatter")) {
            List<ChartViewFieldDTO> yFields = new ArrayList<>();
            yFields.addAll(yAxis);
            yFields.addAll(extBubble);
            Dimension2SQLObj.dimension2sqlObj(sqlMeta, xAxis, transFields(allFields), crossDs, dsMap, Utils.getParams(transFields(allFields)), view.getCalParams(), pluginManage);
            Quota2SQLObj.quota2sqlObj(sqlMeta, yFields, transFields(allFields), crossDs, dsMap, Utils.getParams(transFields(allFields)), view.getCalParams(), pluginManage);
            querySql = SQLProvider.createQuerySQL(sqlMeta, true, needOrder, view);
        } else if (StringUtils.equalsIgnoreCase("table-info", view.getType())) {
            Dimension2SQLObj.dimension2sqlObj(sqlMeta, xAxis, transFields(allFields), crossDs, dsMap, Utils.getParams(transFields(allFields)), view.getCalParams(), pluginManage);
            querySql = SQLProvider.createQuerySQL(sqlMeta, false, true, view);
        } else {
            Dimension2SQLObj.dimension2sqlObj(sqlMeta, xAxis, transFields(allFields), crossDs, dsMap, Utils.getParams(transFields(allFields)), view.getCalParams(), pluginManage);
            Quota2SQLObj.quota2sqlObj(sqlMeta, yAxis, transFields(allFields), crossDs, dsMap, Utils.getParams(transFields(allFields)), view.getCalParams(), pluginManage);
            querySql = SQLProvider.createQuerySQL(sqlMeta, true, needOrder, view);
        }

        querySql = provider.rebuildSQL(querySql, sqlMeta, crossDs, dsMap);
        datasourceRequest.setQuery(querySql);
        logger.debug("calcite chart get field enum sql: " + querySql);

        data = (List<String[]>) provider.fetchResultField(datasourceRequest).get("data");
        return data;
    }

    private List<ChartViewFieldDTO> getAllChartFields(ChartViewDTO view) {
        // get all fields
        Map<String, List<ChartViewFieldDTO>> stringListMap = chartViewQueryManage.listByDQ(view.getTableId(), view.getId(), view);
        List<ChartViewFieldDTO> dimensionList = stringListMap.get("dimensionList");
        List<ChartViewFieldDTO> quotaList = stringListMap.get("quotaList");
        List<ChartViewFieldDTO> allFields = new ArrayList<>();
        allFields.addAll(dimensionList);
        allFields.addAll(quotaList);
        return allFields.stream().filter(ele -> ele.getId() != -1L).collect(Collectors.toList());
    }

    private Map<Long, ChartViewFieldDTO> datasetFieldMap(List<ChartViewFieldDTO> allFields) {
        if (CollectionUtils.isEmpty(allFields)) {
            return Collections.emptyMap();
        }
        return allFields.stream().collect(Collectors.toMap(ChartViewFieldDTO::getId, field -> field, (a, b) -> a));
    }

    /**
     * 将请求体中的字段绑定到数据集元数据白名单：仅允许使用白名单字段的 dataeaseName / originName，
     * 其余展示属性仍保留请求值（如 customSort）。未命中白名单时返回 null。
     */
    private ChartViewFieldDTO bindDatasetField(ChartViewFieldDTO field, Map<Long, ChartViewFieldDTO> datasetFields) {
        if (field == null || field.getId() == null || datasetFields == null) {
            return null;
        }
        ChartViewFieldDTO trusted = datasetFields.get(field.getId());
        if (trusted == null) {
            return null;
        }
        ChartViewFieldDTO bound = new ChartViewFieldDTO();
        BeanUtils.copyBean(bound, field);
        bound.setOriginName(trusted.getOriginName());
        bound.setDataeaseName(trusted.getDataeaseName());
        return bound;
    }

    private List<ChartViewFieldDTO> bindDatasetFields(List<ChartViewFieldDTO> fields, Map<Long, ChartViewFieldDTO> datasetFields) {
        if (CollectionUtils.isEmpty(fields) || datasetFields == null) {
            return new ArrayList<>();
        }
        return fields.stream()
                .map(field -> bindDatasetField(field, datasetFields))
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
    }

    public void saveChartViewFromVisualization(Set<Long> activeViewIds, Long sceneId, Map<Long, ChartViewDTO> chartViewsInfo) {
        if (MapUtils.isEmpty(chartViewsInfo)) {
            return;
        }
        for (ChartViewDTO view : chartViewsInfo.values()) {
            if (activeViewIds.contains(view.getId())) {
                try {
                    view.setSceneId(sceneId);
                    chartViewQueryManage.save(view);
                } catch (DEException e) {
                    // 保留配置校验的分类和图表定位，不能包装成内部错误使前端只看到保存失败
                    throw e;
                } catch (Exception e) {
                    DEException.throwException(e);
                }
            }
        }
    }

    public List<String> getDrillFieldData(ChartViewDTO view, Long fieldId) throws Exception {
        List<ChartViewFieldDTO> drillField = view.getDrillFields();
        if (CollectionUtils.isEmpty(drillField)) {
            return Collections.emptyList();
        }
        Map<Long, ChartViewFieldDTO> datasetFields = datasetFieldMap(getAllChartFields(view));
        ChartViewFieldDTO targetField = null;
        for (int i = 0; i < drillField.size(); i++) {
            ChartViewFieldDTO tmp = drillField.get(i);
            if (tmp != null && tmp.getId() != null && tmp.getId().equals(fieldId)) {
                targetField = tmp;
                break;
            }
        }
        ChartViewFieldDTO boundField = bindDatasetField(targetField, datasetFields);
        if (boundField == null) {
            return Collections.emptyList();
        }
        view.setXAxis(Collections.singletonList(boundField));

        List<String[]> sqlData = sqlData(view, view.getChartExtRequest(), fieldId);
        List<String[]> result = customSort(Optional.ofNullable(boundField.getCustomSort()).orElse(new ArrayList<>()), sqlData, 0);
        return result.stream().map(i -> i[0]).distinct().collect(Collectors.toList());
    }

    public void encodeData(ChartViewDTO chartViewDTO) {
        if (chartViewDTO.getData() != null) {
            if (chartViewDTO.getType().startsWith("chart-mix")) {
                DatasetUtils.listEncode((List<ChartViewFieldDTO>) ((Map<String, Object>) chartViewDTO.getData().get("left")).get("sourceFields"));
                DatasetUtils.listEncode((List<ChartViewFieldDTO>) ((Map<String, Object>) chartViewDTO.getData().get("right")).get("sourceFields"));
            } else {
                DatasetUtils.listEncode((List<ChartViewFieldDTO>) chartViewDTO.getData().get("sourceFields"));
            }
        }
    }
}

package io.dataease.dataset.manage;

import io.dataease.engine.utils.SQLUtils;
import io.dataease.extensions.datasource.constant.SqlPlaceholderConstants;
import io.dataease.utils.LogUtil;
import io.dataease.dataset.utils.FieldUtils;
import static io.dataease.dataset.utils.TableUtils.format;
import io.dataease.api.dataset.union.*;
import io.dataease.api.permissions.auth.dto.BusiPerCheckDTO;
import io.dataease.api.permissions.dataset.api.RowPermissionsApi;
import io.dataease.api.permissions.user.vo.UserFormVO;
import io.dataease.commons.utils.SqlVariableHandleResult;
import io.dataease.commons.utils.SqlparserUtils;
import io.dataease.constant.AuthEnum;
import io.dataease.constant.BusiResourceEnum;
import io.dataease.constant.SQLConstants;
import io.dataease.dao.auto.entity.CoreDatasource;
import io.dataease.dataset.constant.DatasetTableType;
import io.dataease.dataset.utils.DatasetTableTypeConstants;
import io.dataease.dataset.utils.SqlUtils;
import io.dataease.extensions.datasource.utils.SqlUtil;
import io.dataease.dataset.utils.TableUtils;
import io.dataease.datasource.manage.DataSourceManage;
import io.dataease.datasource.manage.EngineConfigManage;
import io.dataease.engine.constant.ExtFieldConstant;
import io.dataease.engine.utils.Utils;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.extensions.datasource.api.PluginManageApi;
import io.dataease.extensions.datasource.dto.*;
import io.dataease.extensions.datasource.factory.ProviderFactory;
import io.dataease.extensions.datasource.model.SQLObj;
import io.dataease.extensions.datasource.provider.Provider;
import io.dataease.extensions.datasource.vo.DatasourceConfiguration;
import io.dataease.extensions.datasource.vo.XpackPluginsDatasourceVO;
import io.dataease.extensions.view.dto.ChartExtFilterDTO;
import io.dataease.extensions.view.dto.ChartExtRequest;
import io.dataease.extensions.view.dto.SqlVariableDetails;
import io.dataease.i18n.Translator;
import io.dataease.license.utils.LicenseUtil;
import io.dataease.permission.util.V3UserUtil;
import io.dataease.system.manage.CorePermissionManage;
import io.dataease.system.manage.SysParameterManage;
import io.dataease.utils.BeanUtils;
import io.dataease.utils.JsonUtil;
import jakarta.annotation.Resource;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.text.MessageFormat;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 只读查询编译服务：把 union 数据集编译为可执行 SQL 及字段/关联元数据。
 * 不依赖任何 *Server / Controller / 上层编排器。
 */
@Component
public class DatasetSqlCompiler {
    @Resource
    private EngineConfigManage engineConfigManage;
    @Resource
    private CorePermissionManage corePermissionManage;
    @Autowired(required = false)
    private PluginManageApi pluginManage;
    @Autowired(required = false)
    private RowPermissionsApi rowPermissionsApi;
    @Resource
    private DataSourceManage dataSourceManage;
    @Resource
    private DatasetCacheManage datasetCacheManage;
    @Resource
    private SysParameterManage sysParameterManage;

    private RowPermissionsApi getRowPermissionsApi() {
        return rowPermissionsApi;
    }

    private static Logger logger = LoggerFactory.getLogger(DatasetSqlCompiler.class);

    public List<DatasetTableFieldDTO> getTableFields(DatasetTableDTO datasetTableDTO) throws Exception {
        List<TableField> tableFields = null;
        String type = datasetTableDTO.getType();
        DatasetTableInfoDTO tableInfoDTO = JsonUtil.parseObject(datasetTableDTO.getInfo(), DatasetTableInfoDTO.class);
        if (StringUtils.equalsIgnoreCase(type, DatasetTableType.DB) || StringUtils.equalsIgnoreCase(type, DatasetTableType.SQL)) {
            if (StringUtils.equalsIgnoreCase(type, DatasetTableType.DB)) {
                // check table name
                datasetCacheManage.validateTable(datasetTableDTO.getDatasourceId(), tableInfoDTO.getTable());
            }
            CoreDatasource coreDatasource = dataSourceManage.getCoreDatasource(datasetTableDTO.getDatasourceId());
            DatasourceSchemaDTO datasourceSchemaDTO = new DatasourceSchemaDTO();
            if (coreDatasource.getType().contains(DatasourceConfiguration.DatasourceType.Excel.name()) || coreDatasource.getType().contains(DatasourceConfiguration.DatasourceType.API.name())) {
                coreDatasource = engineConfigManage.getDeEngine();
            }
            if (StringUtils.isNotEmpty(coreDatasource.getStatus()) && "Error".equalsIgnoreCase(coreDatasource.getStatus())) {
                DEException.throwException(Translator.get("i18n_invalid_ds"));
            }
            BeanUtils.copyBean(datasourceSchemaDTO, coreDatasource);
            datasourceSchemaDTO.setSchemaAlias(String.format(SQLConstants.SCHEMA, datasourceSchemaDTO.getId()));
            Provider provider = ProviderFactory.getProvider(coreDatasource.getType());

            DatasourceRequest datasourceRequest = new DatasourceRequest();
            datasourceRequest.setIsCross(datasetTableDTO.getIsCross());
            datasourceRequest.setDsList(Map.of(datasourceSchemaDTO.getId(), datasourceSchemaDTO));
            String sql;
            if (StringUtils.equalsIgnoreCase(type, DatasetTableType.DB)) {
                // add table schema
                sql = TableUtils.tableName2Sql(datasourceSchemaDTO, tableInfoDTO.getTable()) + " LIMIT 0 OFFSET 0";
                // replace schema alias, trans dialect
                Map map = JsonUtil.parseObject(datasourceSchemaDTO.getConfiguration(), Map.class);
                if (!datasourceRequest.getIsCross()) {
                    if (ObjectUtils.isNotEmpty(map.get("schema"))) {
                        sql = sql.replaceAll(SqlPlaceholderConstants.KEYWORD_PREFIX_REGEX + datasourceSchemaDTO.getSchemaAlias() + SqlPlaceholderConstants.KEYWORD_SUFFIX_REGEX, String.format(format, map.get("schema").toString()));
                    } else {
                        sql = sql.replaceAll(SqlPlaceholderConstants.KEYWORD_PREFIX_REGEX + datasourceSchemaDTO.getSchemaAlias() + SqlPlaceholderConstants.KEYWORD_SUFFIX_REGEX + "\\.", "");
                    }
                    sql = provider.transSqlDialect(sql, datasourceRequest.getDsList());
                } else {
                    sql = sql.replaceAll(SqlPlaceholderConstants.KEYWORD_PREFIX_REGEX + datasourceSchemaDTO.getSchemaAlias() + SqlPlaceholderConstants.KEYWORD_SUFFIX_REGEX + "\\.", "");
                    String tableSchema = putObj2Map(datasourceRequest.getDsList(), datasetTableDTO, datasourceRequest.getIsCross());
                    sql = SqlUtils.addSchema(sql, tableSchema);
                }
            } else {
                // parser sql params and replace default value
                String s = new String(Base64.getDecoder().decode(tableInfoDTO.getSql()));
                boolean postgres = !Boolean.TRUE.equals(datasourceRequest.getIsCross()) && "pg".equalsIgnoreCase(datasourceSchemaDTO.getType());
                s = postgres ? provider.replaceComment(s) : SqlUtil.removeSqlComments(s, false);
                SqlVariableHandleResult sqlResult = new SqlparserUtils().handleVariableDefaultValueWithPreparedParams(s, datasetTableDTO.getSqlVariableDetails(), true, false, null, datasourceRequest.getIsCross(), datasourceRequest.getDsList(), pluginManage, getUserEntity());
                String originSql = sqlResult.getSql();
                try {
                    SqlUtil.checkSql(originSql, postgres);
                } catch (Exception e) {
                    LogUtil.error(e);
                    DEException.throwException(Translator.get("i18n_sql_invalid"));
                }
                datasourceRequest.setTableFieldWithValues(sqlResult.getTableFieldWithValues());
                // add sql table schema

                if (!datasourceRequest.getIsCross()) {
                    sql = SQLUtils.buildOriginPreviewSql(SqlPlaceholderConstants.TABLE_PLACEHOLDER, 0, 0);
                    sql = provider.transSqlDialect(sql, datasourceRequest.getDsList());
                    // replace placeholder
                    sql = provider.replaceTablePlaceHolder(sql, originSql);
                } else {
                    String tableSchema = putObj2Map(datasourceRequest.getDsList(), datasetTableDTO, datasourceRequest.getIsCross());
                    sql = SqlUtils.addSchema(originSql, tableSchema);
                }
            }
            datasourceRequest.setQuery(sql.replaceAll("\r\n", " ").replaceAll("\n", " "));
            logger.debug("calcite data table field sql: " + datasourceRequest.getQuery());
            // 获取数据源表的原始字段
            if (StringUtils.equalsIgnoreCase(type, DatasetTableType.DB)) {
                datasourceRequest.setTable(tableInfoDTO.getTable());
            }

            tableFields = StringUtils.equalsIgnoreCase(type, DatasetTableType.SQL)
                    ? fetchSqlResultFields(datasourceRequest, provider::fetchTableField)
                    : provider.fetchTableField(datasourceRequest);
        } else if (StringUtils.equalsIgnoreCase(type, DatasetTableType.Es)) {
            CoreDatasource coreDatasource = dataSourceManage.getCoreDatasource(datasetTableDTO.getDatasourceId());
            Provider provider = ProviderFactory.getProvider(type);
            DatasourceRequest datasourceRequest = new DatasourceRequest();
            DatasourceSchemaDTO datasourceSchemaDTO = new DatasourceSchemaDTO();
            BeanUtils.copyBean(datasourceSchemaDTO, coreDatasource);
            datasourceRequest.setDatasource(datasourceSchemaDTO);
            datasourceRequest.setTable(datasetTableDTO.getTableName());
            tableFields = provider.fetchTableField(datasourceRequest);
        } else {
            // check table name
            datasetCacheManage.validateTable(datasetTableDTO.getDatasourceId(), tableInfoDTO.getTable());
            // excel,api
            CoreDatasource coreDatasource = engineConfigManage.getDeEngine();
            DatasourceSchemaDTO datasourceSchemaDTO = new DatasourceSchemaDTO();
            BeanUtils.copyBean(datasourceSchemaDTO, coreDatasource);
            datasourceSchemaDTO.setSchemaAlias(String.format(SQLConstants.SCHEMA, datasourceSchemaDTO.getId()));
            Provider provider = ProviderFactory.getProvider(datasourceSchemaDTO.getType());

            DatasourceRequest datasourceRequest = new DatasourceRequest();
            datasourceRequest.setDsList(Map.of(datasourceSchemaDTO.getId(), datasourceSchemaDTO));
            String sql = TableUtils.tableName2Sql(datasourceSchemaDTO, tableInfoDTO.getTable()) + " LIMIT 0 OFFSET 0";
            // replace schema alias, trans dialect
            sql = Utils.replaceSchemaAlias(sql, datasourceRequest.getDsList());

            Map map = JsonUtil.parseObject(datasourceSchemaDTO.getConfiguration(), Map.class);
            if (ObjectUtils.isNotEmpty(map.get("schema"))) {
                sql = sql.replaceAll(SqlPlaceholderConstants.KEYWORD_PREFIX_REGEX + datasourceSchemaDTO.getSchemaAlias() + SqlPlaceholderConstants.KEYWORD_SUFFIX_REGEX, String.format(format, map.get("schema").toString()));
            }
            sql = provider.transSqlDialect(sql, datasourceRequest.getDsList());
            datasourceRequest.setQuery(sql);
            logger.debug("calcite data table field sql: " + datasourceRequest.getQuery());
            tableFields = provider.fetchTableField(datasourceRequest);
        }
        var result = transFields(tableFields, true);
        if (!StringUtils.equalsIgnoreCase(type, DatasetTableType.SQL)) {
            CoreDatasource source = dataSourceManage.getCoreDatasource(datasetTableDTO.getDatasourceId());
            String version = org.apache.commons.codec.digest.DigestUtils.sha256Hex(source.getType() + ":" + source.getConfiguration());
            datasetCacheManage.cacheFieldsByTable(datasetTableDTO.getDatasourceId(),
                    version + ":" + tableInfoDTO.getTable(), result);
        }
        return result;
    }

    @FunctionalInterface
    interface SqlMetadataLoader {
        List<TableField> load(DatasourceRequest request) throws Exception;
    }

    List<TableField> fetchSqlResultFields(DatasourceRequest request, SqlMetadataLoader loader) throws Exception {
        // Hash the resolved query, bound values and datasource configuration, never the client field list.
        String key = org.apache.commons.codec.digest.DigestUtils.sha256Hex(JsonUtil.toJSONString(request).toString());
        List<TableField> cached = datasetCacheManage.getSqlResultFields(key);
        if (cached != null) return cached;
        List<TableField> fields = loader.load(request);
        datasetCacheManage.cacheSqlResultFields(key, fields);
        return fields;
    }

    public List<DatasetTableFieldDTO> transFields(List<TableField> tableFields, boolean defaultStatus) {
        return tableFields.stream().map(ele -> {
            DatasetTableFieldDTO dto = new DatasetTableFieldDTO();
            dto.setName(StringUtils.isNotEmpty(ele.getName()) ? ele.getName() : ele.getOriginName());
            dto.setOriginName(ele.getOriginName());
            dto.setChecked(defaultStatus);
            dto.setType(ele.getType());
            int deType = FieldUtils.transType2DeType(ele.getType());
            dto.setDeExtractType(ObjectUtils.isEmpty(ele.getDeExtractType()) ? deType : ele.getDeExtractType());
            dto.setDeType(ObjectUtils.isEmpty(ele.getDeType()) ? deType : ele.getDeType());
            dto.setGroupType(FieldUtils.transDeType2DQ(dto.getDeType()));
            dto.setExtField(0);
            dto.setDescription(StringUtils.isNotEmpty(ele.getName()) ? ele.getName() : null);
            return dto;
        }).collect(Collectors.toList());
    }

    private static boolean isPhysicalField(DatasetTableFieldDTO field) {
        return field.getExtField() == null
                || Objects.equals(field.getExtField(), ExtFieldConstant.EXT_NORMAL)
                || Objects.equals(field.getExtField(), ExtFieldConstant.EXT_COPY);
    }

    private void collectFieldTables(List<UnionDTO> nodes, Map<Long, DatasetTableDTO> tables) {
        if (nodes == null) return;
        for (UnionDTO node : nodes) {
            DatasetTableDTO table = node.getCurrentDs();
            if (table == null || table.getId() == null || tables.putIfAbsent(table.getId(), table) != null) {
                DEException.throwException(Translator.get("i18n_sql_invalid"));
            }
            collectFieldTables(node.getChildrenDs(), tables);
        }
    }

    /** Validate all physical fields, including unselected fields, against their own table metadata. */
    private void validateAllFieldOriginNames(DatasetGroupInfoDTO dataset,
                                              Map<Long, DatasourceSchemaDTO> sources) throws Exception {
        Map<Long, DatasetTableDTO> tables = new LinkedHashMap<>();
        collectFieldTables(dataset.getUnion(), tables);
        Map<Long, List<DatasetTableFieldDTO>> fieldsByTable = new LinkedHashMap<>();
        if (dataset.getAllFields() == null) return;
        for (DatasetTableFieldDTO field : dataset.getAllFields()) {
            if (field == null) DEException.throwException(Translator.get("i18n_sql_invalid"));
            Utils.validateFieldAlias(field.getDataeaseName());
            if (!isPhysicalField(field)) continue;
            if (!tables.containsKey(field.getDatasetTableId())) {
                DEException.throwException(Translator.get("i18n_sql_invalid"));
            }
            fieldsByTable.computeIfAbsent(field.getDatasetTableId(), key -> new ArrayList<>()).add(field);
        }
        for (Map.Entry<Long, List<DatasetTableFieldDTO>> entry : fieldsByTable.entrySet()) {
            DatasetTableDTO table = tables.get(entry.getKey());
            // Resolve permission before a metadata cache hit as well as before a cache miss.
            putObj2Map(sources, table, dataset.getIsCross());
            validateOriginNames(table, entry.getValue());
        }
    }

    private void validateOriginNames(DatasetTableDTO table, List<DatasetTableFieldDTO> fields) throws Exception {
        DatasetTableInfoDTO info = JsonUtil.parseObject(table.getInfo(), DatasetTableInfoDTO.class);
        // Metadata is loaded independently of the client field list, before any identifier is rendered.
        List<DatasetTableFieldDTO> physicalFields = fields.stream()
                .filter(DatasetSqlCompiler::isPhysicalField).toList();
        if (!physicalFields.isEmpty()) {
            boolean sqlTable = StringUtils.equalsIgnoreCase(table.getType(), DatasetTableType.SQL);
            CoreDatasource source = dataSourceManage.getCoreDatasource(table.getDatasourceId());
            if (source == null) {
                DEException.throwException(Translator.get("i18n_invalid_ds"));
            }
            String version = org.apache.commons.codec.digest.DigestUtils.sha256Hex(source.getType() + ":" + source.getConfiguration());
            String cacheTable = version + ":" + info.getTable();
            List<String> names = sqlTable ? null
                    : datasetCacheManage.getCachedFieldsByTable(table.getDatasourceId(), cacheTable);
            if (names == null) {
                // Use a metadata-only request; never include submitted originName values.
                DatasetTableDTO metadataTable = new DatasetTableDTO();
                BeanUtils.copyBean(metadataTable, table);
                metadataTable.setIsCross(false);
                List<DatasetTableFieldDTO> metadata = getTableFields(metadataTable);
                names = metadata.stream().map(DatasetTableFieldDTO::getOriginName).toList();
                if (!sqlTable) {
                    datasetCacheManage.cacheFieldsByTable(table.getDatasourceId(), cacheTable, metadata);
                }
            }
            for (DatasetTableFieldDTO field : physicalFields) {
                if (StringUtils.isBlank(field.getOriginName()) || !names.contains(field.getOriginName())) {
                    DEException.throwException(Translator.get("i18n_sql_invalid"));
                }
            }
        }
    }

    private List<SqlVariableDetails> filterParameters(ChartExtRequest chartExtRequest, Long datasetTableId) {
        List<SqlVariableDetails> parameters = new ArrayList<>();
        if (chartExtRequest != null && ObjectUtils.isNotEmpty(chartExtRequest.getOuterParamsFilters())) {
            for (ChartExtFilterDTO filterDTO : chartExtRequest.getOuterParamsFilters()) {
                if (CollectionUtils.isEmpty(filterDTO.getValue())) {
                    continue;
                }
                filterParametersAdaptor(parameters, filterDTO, datasetTableId);
            }
        }
        if (chartExtRequest != null && ObjectUtils.isNotEmpty(chartExtRequest.getWebParamsFilters())) {
            for (ChartExtFilterDTO filterDTO : chartExtRequest.getWebParamsFilters()) {
                if (CollectionUtils.isEmpty(filterDTO.getValue())) {
                    continue;
                }
                filterParametersAdaptor(parameters, filterDTO, datasetTableId);
            }
        }
        if (chartExtRequest != null && ObjectUtils.isNotEmpty(chartExtRequest.getFilter())) {
            for (ChartExtFilterDTO filterDTO : chartExtRequest.getFilter()) {
                if (CollectionUtils.isEmpty(filterDTO.getValue())) {
                    continue;
                }
                filterParametersAdaptor(parameters, filterDTO, datasetTableId);
            }
        }
        return parameters;
    }

    private void filterParametersAdaptor(List<SqlVariableDetails> parameters, ChartExtFilterDTO filterDTO, Long datasetTableId) {
        if (ObjectUtils.isNotEmpty(filterDTO.getParameters())) {
            for (SqlVariableDetails parameter : filterDTO.getParameters()) {
                if (parameter.getDatasetTableId().equals(datasetTableId)) {
                    parameter.setValue(filterDTO.getValue());
                    parameter.setOperator(filterDTO.getOperator());
                    parameter.setTimeZone(filterDTO.getTimeZone());
                    parameters.add(parameter);
                }
            }
        }
    }

    public Map<String, Object> getUnionSQLForEdit(DatasetGroupInfoDTO dataTableInfoDTO, ChartExtRequest chartExtRequest) throws Exception {
        return getUnionSQLForEdit(dataTableInfoDTO, chartExtRequest, null, chartExtRequest == null);
    }

    public Map<String, Object> getUnionSQLForEdit(DatasetGroupInfoDTO dataTableInfoDTO, ChartExtRequest chartExtRequest, CoreDatasource coreDatasource, boolean isFromDataSet) throws Exception {
        return compile(dataTableInfoDTO, chartExtRequest, coreDatasource, isFromDataSet, new LinkedHashMap<>());
    }

    Map<String, Object> compileCrossPreview(DatasetGroupInfoDTO dataset) throws Exception {
        // Resolve authorized sources before compiling SQL or looking up remote index names.
        Map<Long, DatasourceSchemaDTO> sources = new LinkedHashMap<>();
        collectPreviewSources(dataset.getUnion(), sources);
        for (var source : sources.values()) {
            checkCrossSource(source, sources.size() > 1);
        }
        return compile(dataset, null, null, true, sources);
    }

    private void collectPreviewSources(List<UnionDTO> nodes, Map<Long, DatasourceSchemaDTO> sources) {
        for (var node : nodes) {
            var table = node.getCurrentDs();
            if (!sources.containsKey(table.getDatasourceId())) putObj2Map(sources, table, true);
            if (node.getChildrenDs() != null) collectPreviewSources(node.getChildrenDs(), sources);
        }
    }

    static void checkCrossSource(DatasourceSchemaDTO source, boolean multiple) {
        if (!ProviderFactory.isCalciteDatasource(source.getType())) {
            throw DEException.of(ErrorCategory.VALIDATION, multiple ? "i18n_ds_cross_error_multiple" : "i18n_ds_cross_error",
                    source.getName());
        }
    }

    private static String fieldAlias(DatasetTableFieldDTO field) {
        String alias = field.getDataeaseName();
        if (StringUtils.isEmpty(alias)) {
            return TableUtils.fieldNameShort(field.getDatasetTableId() + "_" + field.getOriginName());
        }
        Utils.validateFieldAlias(alias);
        return alias;
    }

    // A root SELECT may expose the physical name directly. Joined children always emit AS.
    private static boolean usesPhysicalName(String sourceType, boolean root) {
        return root && StringUtils.equalsIgnoreCase(sourceType, "es");
    }

    /** Use the compiler's naming rules before a restricted column is removed from a preview. */
    public static String projectedName(DatasetTableFieldDTO field, String sourceType, boolean root) {
        return usesPhysicalName(sourceType, root) ? field.getOriginName() : fieldAlias(field);
    }

    private Map<String, Object> compile(DatasetGroupInfoDTO dataTableInfoDTO, ChartExtRequest chartExtRequest, CoreDatasource coreDatasource,
                                        boolean isFromDataSet, Map<Long, DatasourceSchemaDTO> dsMap) throws Exception {
        // 获取所有字段，将dataeaseName赋值给currentField中的dataeaseName
        List<DatasetTableFieldDTO> allFields = dataTableInfoDTO.getAllFields();
        List<UnionDTO> union = dataTableInfoDTO.getUnion();
        validateAllFieldOriginNames(dataTableInfoDTO, dsMap);
        // 所有选中的字段，即select后的查询字段
        Map<String, String[]> checkedInfo = new LinkedHashMap<>();
        List<UnionParamDTO> unionList = new ArrayList<>();
        List<DatasetTableFieldDTO> checkedFields = new ArrayList<>();
        // Capture the name emitted by each SELECT item before permission filtering or alias updates.
        List<String> projectedColumns = new ArrayList<>();
        List<TableFieldWithValue> tableFieldWithValues = new ArrayList<>();
        String sql = "";
        if (ObjectUtils.isEmpty(union)) {
            return null;
        }
        boolean isCross = dataTableInfoDTO.getIsCross();
        DatasetTableDTO currentDs = union.get(0).getCurrentDs();
        SQLObj tableName = null;
        for (int i = 0; i < union.size(); i++) {
            UnionDTO unionDTO = union.get(i);
            DatasetTableDTO datasetTable = unionDTO.getCurrentDs();
            DatasetTableInfoDTO tableInfo = JsonUtil.parseObject(datasetTable.getInfo(), DatasetTableInfoDTO.class);
            // 共享引擎场景：无论客户端 type 如何声明，凡底层数据源为 Excel/API 的表预览都必须校验表归属
            if (tableInfo != null && !StringUtils.equalsIgnoreCase(datasetTable.getType(), DatasetTableType.SQL)) {
                CoreDatasource dsRecord = dataSourceManage.getCoreDatasource(datasetTable.getDatasourceId());
                if (dsRecord != null && (StringUtils.contains(dsRecord.getType(), DatasourceConfiguration.DatasourceType.API.name())
                        || StringUtils.contains(dsRecord.getType(), DatasourceConfiguration.DatasourceType.Excel.name()))) {
                    datasetCacheManage.validateTable(datasetTable.getDatasourceId(), tableInfo.getTable());
                }
            }

            String schema;
            if (dsMap.containsKey(datasetTable.getDatasourceId())) {
                schema = dsMap.get(datasetTable.getDatasourceId()).getSchemaAlias();
            } else {
                schema = putObj2Map(dsMap, datasetTable, isCross, coreDatasource);
            }
            SQLObj table = getUnionTable(datasetTable, tableInfo, schema, i, filterParameters(chartExtRequest, currentDs.getId()), isFromDataSet, isCross, dsMap, tableFieldWithValues);
            if (i == 0) {
                tableName = table;
            }
            // 获取前端传过来选中的字段
            List<DatasetTableFieldDTO> fields = unionDTO.getCurrentDsFields();
            fields = fields.stream().filter(DatasetTableFieldDTO::getChecked).collect(Collectors.toList());
            validateOriginNames(datasetTable, fields);

            String[] array = fields.stream()
                    .map(f -> {
                        // 赋值dataeaseName
                        for (DatasetTableFieldDTO a_f : allFields) {
                            if (Objects.equals(a_f.getId(), f.getId())) {
                                f.setDataeaseName(a_f.getDataeaseName());
                            }
                        }
                        if (f.getDeType() == 1 && f.getDeExtractType() == 0 && StringUtils.equalsIgnoreCase("custom", f.getDateFormatType())) {
                            Utils.validateSqlInjectionRisk(f.getDateFormat());
                        }

                        String alias = fieldAlias(f);
                        f.setFieldShortName(alias);
                        f.setDataeaseName(f.getFieldShortName());
                        f.setDatasetTableId(datasetTable.getId());
                        String prefix = "";
                        String suffix = "";

                        DsTypeDTO datasourceType = getDatasourceType(dsMap, datasetTable.getDatasourceId());
                        if (Objects.equals(f.getExtField(), ExtFieldConstant.EXT_NORMAL)) {
                            if (isCross) {
                                prefix = "`";
                                suffix = "`";
                            } else {
                                prefix = datasourceType.getPrefix();
                                suffix = datasourceType.getSuffix();
                            }
                        }
                        projectedColumns.add(projectedName(f, datasourceType.getType(), true));
                        if (usesPhysicalName(datasourceType.getType(), true)) {
                            return table.getTableAlias() + "." + prefix + f.getOriginName() + suffix;
                        } else {
                            return table.getTableAlias() + "." + prefix + f.getOriginName() + suffix + " AS " + Utils.quoteFieldAlias(alias, prefix, suffix);
                        }
                    })
                    .toArray(String[]::new);
            checkedInfo.put(table.getTableAlias(), array);
            checkedFields.addAll(fields);
            // 获取child的fields和union
            if (!CollectionUtils.isEmpty(unionDTO.getChildrenDs())) {
                getUnionForEdit(datasetTable, table, unionDTO.getChildrenDs(), checkedInfo, unionList, checkedFields, projectedColumns, dsMap, chartExtRequest, isCross, allFields, tableFieldWithValues);
            }
        }
        // build sql
        boolean isFullJoin = false;
        if (!CollectionUtils.isEmpty(unionList)) {
            // field
            StringBuilder field = new StringBuilder();
            for (Map.Entry<String, String[]> next : checkedInfo.entrySet()) {
                if (next.getValue().length > 0) {
                    field.append(StringUtils.join(next.getValue(), ",")).append(",");
                }
            }
            String f = subPrefixSuffixChar(field.toString());
            // join
            StringBuilder join = new StringBuilder();
            for (UnionParamDTO unionParamDTO : unionList) {
                // get join type
                String joinType = convertUnionTypeToSQL(unionParamDTO.getUnionType());
                // 如果不是全连接则需要校验连接方式
                if (!isFullJoin) {
                    if (StringUtils.equalsIgnoreCase(unionParamDTO.getUnionType(), "full")) {
                        isFullJoin = true;
                    }
                }

                SQLObj parentSQLObj = unionParamDTO.getParentSQLObj();
                SQLObj currentSQLObj = unionParamDTO.getCurrentSQLObj();
                DatasetTableDTO parentDs = unionParamDTO.getParentDs();
                DatasetTableDTO currentDs1 = unionParamDTO.getCurrentDs();

                String ts = "";
                String tablePrefix = "";
                String tableSuffix = "";
                if (ObjectUtils.isNotEmpty(currentSQLObj.getTableSchema())) {
                    if (isCross) {
                        tablePrefix = "`";
                        tableSuffix = "`";
                    } else {
                        DsTypeDTO datasourceType = getDatasourceType(dsMap, currentDs1.getDatasourceId());
                        tablePrefix = datasourceType.getPrefix();
                        tableSuffix = datasourceType.getSuffix();
                    }

                    ts = tablePrefix + currentSQLObj.getTableSchema() + tableSuffix + ".";
                }
                // build join
                join.append(" ").append(joinType).append(" ")
                        .append(ts)
                        .append(tablePrefix + currentSQLObj.getTableName() + tableSuffix)
                        .append(" ").append(currentSQLObj.getTableAlias()).append(" ")
                        .append(" ON ");
                if (unionParamDTO.getUnionFields().size() == 0) {
                    DEException.throwException(Translator.get("i18n_union_field_can_not_empty"));
                }
                for (int i = 0; i < unionParamDTO.getUnionFields().size(); i++) {
                    UnionItemDTO unionItemDTO = unionParamDTO.getUnionFields().get(i);
                    // 通过field id取得field详情，并且以第一组为准，寻找dataset table
                    DatasetTableFieldDTO parentField = unionItemDTO.getParentField();
                    DatasetTableFieldDTO currentField = unionItemDTO.getCurrentField();
                    validateOriginNames(parentDs, List.of(parentField));
                    validateOriginNames(currentDs1, List.of(currentField));
                    String pPrefix = "";
                    String pSuffix = "";
                    if (Objects.equals(parentField.getExtField(), ExtFieldConstant.EXT_NORMAL)) {
                        if (isCross) {
                            pPrefix = "`";
                            pSuffix = "`";
                        } else {
                            DsTypeDTO datasourceType = getDatasourceType(dsMap, parentDs.getDatasourceId());
                            pPrefix = datasourceType.getPrefix();
                            pSuffix = datasourceType.getSuffix();
                        }
                    }
                    String cPrefix = "";
                    String cSuffix = "";
                    if (Objects.equals(currentField.getExtField(), ExtFieldConstant.EXT_NORMAL)) {
                        if (isCross) {
                            cPrefix = "`";
                            cSuffix = "`";
                        } else {
                            DsTypeDTO datasourceType = getDatasourceType(dsMap, currentDs1.getDatasourceId());
                            cPrefix = datasourceType.getPrefix();
                            cSuffix = datasourceType.getSuffix();
                        }
                    }
                    join.append(parentSQLObj.getTableAlias()).append(".")
                            .append(pPrefix + parentField.getOriginName() + pSuffix)
                            .append(" = ")
                            .append(currentSQLObj.getTableAlias()).append(".")
                            .append(cPrefix + currentField.getOriginName() + cSuffix);
                    if (i < unionParamDTO.getUnionFields().size() - 1) {
                        join.append(" AND ");
                    }
                }
            }
            if (StringUtils.isEmpty(f)) {
                DEException.throwException(Translator.get("i18n_union_ds_no_checked"));
            }
            sql = MessageFormat.format("SELECT {0} FROM {1}", f, TableUtils.getTableAndAlias(tableName, getDatasourceType(dsMap, currentDs.getDatasourceId()), isCross)) + join.toString();
        } else {
            String f = StringUtils.join(checkedInfo.get(tableName.getTableAlias()), ",");
            if (StringUtils.isEmpty(f)) {
                DEException.throwException(Translator.get("i18n_union_ds_no_checked"));
            }
            sql = MessageFormat.format("SELECT {0} FROM {1}", f, TableUtils.getTableAndAlias(tableName, getDatasourceType(dsMap, currentDs.getDatasourceId()), isCross));
        }
        logger.debug("calcite origin sql: " + sql);
        // 校验系统设置是否允许跨源，如果禁用跨源，则校验dsMap是否是同一数据源
        String key = "basic.disableCrossDs";
        String val = sysParameterManage.singleVal(key);
        if (StringUtils.isEmpty(val) || StringUtils.equalsIgnoreCase(val, "true")) {
            if (dsMap.size() > 1) {
                DEException.throwException(Translator.get("i18n_sys_disable_cross_ds"));
            }
        }
        Map<String, Object> map = new HashMap<>();
        map.put("sql", sql);
        map.put("field", checkedFields);
        map.put("projectedColumns", projectedColumns);
        map.put("join", unionList);
        map.put("dsMap", dsMap);
        map.put("isFullJoin", isFullJoin);
        map.put("tableFieldWithValues", tableFieldWithValues);
        return map;
    }

    // 递归计算出所有子级的checkedFields和unionParam
    private void getUnionForEdit(DatasetTableDTO parentTable, SQLObj parentSQLObj,
                                 List<UnionDTO> childrenDs, Map<String, String[]> checkedInfo,
                                 List<UnionParamDTO> unionList, List<DatasetTableFieldDTO> checkedFields, List<String> projectedColumns,
                                 Map<Long, DatasourceSchemaDTO> dsMap, ChartExtRequest chartExtRequest,
                                 boolean isCross, List<DatasetTableFieldDTO> allFields,
                                 List<TableFieldWithValue> tableFieldWithValues) throws Exception {
        for (int i = 0; i < childrenDs.size(); i++) {
            int index = unionList.size() + 1;

            UnionDTO unionDTO = childrenDs.get(i);
            DatasetTableDTO datasetTable = unionDTO.getCurrentDs();
            DatasetTableInfoDTO tableInfo = JsonUtil.parseObject(datasetTable.getInfo(), DatasetTableInfoDTO.class);

            String schema;
            if (dsMap.containsKey(datasetTable.getDatasourceId())) {
                schema = dsMap.get(datasetTable.getDatasourceId()).getSchemaAlias();
            } else {
                schema = putObj2Map(dsMap, datasetTable, isCross);
            }
            SQLObj table = getUnionTable(datasetTable, tableInfo, schema, index, filterParameters(chartExtRequest, datasetTable.getId()), chartExtRequest == null, isCross, dsMap, tableFieldWithValues);

            List<DatasetTableFieldDTO> fields = unionDTO.getCurrentDsFields();
            fields = fields.stream().filter(DatasetTableFieldDTO::getChecked).collect(Collectors.toList());
            validateOriginNames(datasetTable, fields);

            String[] array = fields.stream()
                    .map(f -> {
                        // 赋值dataeaseName
                        for (DatasetTableFieldDTO a_f : allFields) {
                            if (Objects.equals(a_f.getId(), f.getId())) {
                                f.setDataeaseName(a_f.getDataeaseName());
                            }
                        }

                        String alias = fieldAlias(f);

                        f.setFieldShortName(alias);
                        f.setDataeaseName(f.getFieldShortName());
                        f.setDatasetTableId(datasetTable.getId());
                        String prefix = "";
                        String suffix = "";
                        if (Objects.equals(f.getExtField(), ExtFieldConstant.EXT_NORMAL)) {
                            if (isCross) {
                                prefix = "`";
                                suffix = "`";
                            } else {
                                DsTypeDTO datasourceType = getDatasourceType(dsMap, datasetTable.getDatasourceId());
                                prefix = datasourceType.getPrefix();
                                suffix = datasourceType.getSuffix();
                            }
                        }
                        projectedColumns.add(alias);
                        return table.getTableAlias() + "." + prefix + f.getOriginName() + suffix + " AS " + Utils.quoteFieldAlias(alias, prefix, suffix);
                    })
                    .toArray(String[]::new);
            checkedInfo.put(table.getTableAlias(), array);
            checkedFields.addAll(fields);

            UnionParamDTO unionToParent = unionDTO.getUnionToParent();
            // 设置关联关系中，两个table信息
            unionToParent.setParentDs(parentTable);
            unionToParent.setParentSQLObj(parentSQLObj);
            unionToParent.setCurrentDs(datasetTable);
            unionToParent.setCurrentSQLObj(table);
            unionList.add(unionToParent);
            if (!CollectionUtils.isEmpty(unionDTO.getChildrenDs())) {
                getUnionForEdit(datasetTable, table, unionDTO.getChildrenDs(), checkedInfo, unionList, checkedFields, projectedColumns, dsMap, chartExtRequest, isCross, allFields, tableFieldWithValues);
            }
        }
    }

    private Set<Long> getAllDs(List<UnionDTO> union) {
        Set<Long> set = new HashSet<>();
        for (UnionDTO unionDTO : union) {
            Long datasourceId = unionDTO.getCurrentDs().getDatasourceId();
            set.add(datasourceId);
            getChildrenDs(unionDTO.getChildrenDs(), set);
        }
        return set;
    }

    private void getChildrenDs(List<UnionDTO> childrenDs, Set<Long> set) {
        for (UnionDTO unionDTO : childrenDs) {
            set.add(unionDTO.getCurrentDs().getDatasourceId());
            if (!CollectionUtils.isEmpty(unionDTO.getChildrenDs())) {
                getChildrenDs(unionDTO.getChildrenDs(), set);
            }
        }
    }

    public DsTypeDTO getDatasourceType(Map<Long, DatasourceSchemaDTO> dsMap, Long datasourceId) {
        DatasourceSchemaDTO datasourceSchemaDTO = dsMap.get(datasourceId);
        String type;
        if (datasourceSchemaDTO == null) {
            CoreDatasource coreDatasource = dataSourceManage.getCoreDatasource(datasourceId);
            if (coreDatasource == null) {
                DEException.throwException(Translator.get("i18n_dataset_ds_error") + ",ID:" + datasourceId);
            }
            type = engineConfigManage.getDeEngine().getType();
        } else {
            type = datasourceSchemaDTO.getType();
        }

        if (Arrays.stream(DatasourceConfiguration.DatasourceType.values()).map(DatasourceConfiguration.DatasourceType::getType).toList().contains(type)) {
            DatasourceConfiguration.DatasourceType datasourceType = DatasourceConfiguration.DatasourceType.valueOf(type);
            DsTypeDTO dto = new DsTypeDTO();
            BeanUtils.copyBean(dto, datasourceType);
            return dto;
        } else {
            if (LicenseUtil.licenseValid()) {
                List<XpackPluginsDatasourceVO> xpackPluginsDatasourceVOS = pluginManage.queryPluginDs();
                List<XpackPluginsDatasourceVO> list = xpackPluginsDatasourceVOS.stream().filter(ele -> StringUtils.equals(ele.getType(), type)).toList();
                if (ObjectUtils.isNotEmpty(list)) {
                    XpackPluginsDatasourceVO first = list.getFirst();
                    DsTypeDTO dto = new DsTypeDTO();
                    dto.setName(first.getName());
                    dto.setCatalog(first.getCategory());
                    dto.setType(first.getType());
                    dto.setPrefix(first.getPrefix());
                    dto.setSuffix(first.getSuffix());
                    return dto;
                } else {
                    DEException.throwException(Translator.get("i18n_dataset_plugin_error"));
                }
            }
            return null;
        }
    }

    public String subPrefixSuffixChar(String str) {
        while (StringUtils.startsWith(str, ",")) {
            str = str.substring(1, str.length());
        }
        while (StringUtils.endsWith(str, ",")) {
            str = str.substring(0, str.length() - 1);
        }
        return str;
    }

    private String convertUnionTypeToSQL(String unionType) {
        switch (unionType) {
            case "1:1":
            case "inner":
                return " INNER JOIN ";
            case "1:N":
            case "left":
                return " LEFT JOIN ";
            case "N:1":
            case "right":
                return " RIGHT JOIN ";
            case "N:N":
            case "full":
                return " FULL JOIN ";
            default:
                return " INNER JOIN ";
        }
    }

    private UserFormVO getUserEntity() {
        if (!io.dataease.license.utils.LicenseUtil.licenseValid() || getRowPermissionsApi() == null) {
            return null;
        }
        return getRowPermissionsApi().getUserById(V3UserUtil.getUid());
    }

    private SQLObj getUnionTable(DatasetTableDTO currentDs, DatasetTableInfoDTO infoDTO, String tableSchema, int index, List<SqlVariableDetails> parameters, boolean isFromDataSet, boolean isCross, Map<Long, DatasourceSchemaDTO> dsMap, List<TableFieldWithValue> tableFieldWithValues) {
        SQLObj tableObj;
        String tableAlias = String.format(SQLConstants.TABLE_ALIAS_PREFIX, index);
        if (StringUtils.equalsIgnoreCase(currentDs.getType(), DatasetTableTypeConstants.DATASET_TABLE_DB)) {
            // 与 Excel/API 分支一致：物理表必须存在于当前数据源，防止客户端传入非法表名造成 SQL 注入。
            datasetCacheManage.validateTable(currentDs.getDatasourceId(), infoDTO.getTable());
            tableObj = SQLObj.builder().tableSchema(tableSchema).tableName(infoDTO.getTable()).tableAlias(tableAlias).build();
        } else if (StringUtils.equalsIgnoreCase(currentDs.getType(), DatasetTableTypeConstants.DATASET_TABLE_SQL)) {
            Provider provider = ProviderFactory.getProvider(dsMap.entrySet().iterator().next().getValue().getType());
            // parser sql params and replace default value
            String s = new String(Base64.getDecoder().decode(infoDTO.getSql()));
            boolean postgres = !isCross && dsMap.size() == 1
                    && "pg".equalsIgnoreCase(dsMap.values().iterator().next().getType());
            s = postgres ? provider.replaceComment(s) : SqlUtil.removeSqlComments(s, false);
            SqlVariableHandleResult sqlResult = new SqlparserUtils().handleVariableDefaultValueWithPreparedParams(s, currentDs.getSqlVariableDetails(), false, isFromDataSet, parameters, isCross, dsMap, pluginManage, getUserEntity());
            String sql = sqlResult.getSql();
            try {
                SqlUtil.checkSql(sql, postgres);
            } catch (Exception e) {
                DEException.throwException(Translator.get("i18n_sql_invalid"));
            }
            tableFieldWithValues.addAll(sqlResult.getTableFieldWithValues());
            // add table schema
            if (isCross) {
                sql = SqlUtils.addSchema(sql, tableSchema);
            }
            tableObj = SQLObj.builder().tableSchema("").tableName("(" + sql + ")").tableAlias(tableAlias).build();
        } else {
            // excel,api：实际物理表必须属于当前已授权数据源
            datasetCacheManage.validateTable(currentDs.getDatasourceId(), infoDTO.getTable());
            tableObj = SQLObj.builder().tableSchema(tableSchema).tableName(infoDTO.getTable()).tableAlias(tableAlias).build();
        }
        return tableObj;
    }

    public String putObj2Map(Map<Long, DatasourceSchemaDTO> dsMap, DatasetTableDTO ds, boolean isCross) {
        return putObj2Map(dsMap, ds, isCross, null);
    }

    public String putObj2Map(Map<Long, DatasourceSchemaDTO> dsMap, DatasetTableDTO ds, boolean isCross, CoreDatasource coreDatasource) {
        // 通过datasource id校验数据源权限
        BusiPerCheckDTO dto = new BusiPerCheckDTO(ds.getDatasourceId(), BusiResourceEnum.DATASOURCE, AuthEnum.READ);
        boolean checked = corePermissionManage.checkAuth(dto);
        int retry = 0;
        while (!checked && retry < 3) {
            // 权限缓存尚未刷新时可能短暂误判：等待 1 秒后重试，最多 5 次，仍失败再拒绝。
            try {
                Thread.sleep(1000L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
            checked = corePermissionManage.checkAuth(dto);
            retry++;
        }
        if (!checked) {
            DEException.throwException(Translator.get("i18n_no_datasource_permission"));
        }


        String schemaAlias;
        if (StringUtils.equalsIgnoreCase(ds.getType(), DatasetTableType.DB) || StringUtils.equalsIgnoreCase(ds.getType(), DatasetTableType.SQL)) {
            coreDatasource = dataSourceManage.getCoreDatasource(ds.getDatasourceId());
            if (coreDatasource == null) {
                DEException.throwException(Translator.get("i18n_dataset_ds_error") + ",ID:" + ds.getDatasourceId());
            }
            if (coreDatasource.getType().contains(DatasourceConfiguration.DatasourceType.Excel.name()) || coreDatasource.getType().contains(DatasourceConfiguration.DatasourceType.API.name())) {
                coreDatasource = engineConfigManage.getDeEngine();
            }

            Map map = JsonUtil.parseObject(coreDatasource.getConfiguration(), Map.class);
            if (!isCross && ObjectUtils.isNotEmpty(map.get("schema"))) {
                schemaAlias = (String) map.get("schema");
            } else {
                schemaAlias = String.format(SQLConstants.SCHEMA, coreDatasource.getId());
            }

            if (!dsMap.containsKey(coreDatasource.getId())) {
                DatasourceSchemaDTO datasourceSchemaDTO = new DatasourceSchemaDTO();
                BeanUtils.copyBean(datasourceSchemaDTO, coreDatasource);
                datasourceSchemaDTO.setSchemaAlias(schemaAlias);
                dsMap.put(coreDatasource.getId(), datasourceSchemaDTO);
            }
        } else if (StringUtils.equalsIgnoreCase(ds.getType(), DatasetTableType.Es)) {
            coreDatasource = dataSourceManage.getCoreDatasource(ds.getDatasourceId());
            schemaAlias = String.format(SQLConstants.SCHEMA, coreDatasource.getId());
            if (!dsMap.containsKey(coreDatasource.getId())) {
                DatasourceSchemaDTO datasourceSchemaDTO = new DatasourceSchemaDTO();
                BeanUtils.copyBean(datasourceSchemaDTO, coreDatasource);
                datasourceSchemaDTO.setSchemaAlias(schemaAlias);
                dsMap.put(coreDatasource.getId(), datasourceSchemaDTO);
            }
        } else {
            coreDatasource = engineConfigManage.getDeEngine();
            Map map = JsonUtil.parseObject(coreDatasource.getConfiguration(), Map.class);
            if (!isCross && ObjectUtils.isNotEmpty(map.get("schema"))) {
                schemaAlias = (String) map.get("schema");
            } else {
                schemaAlias = String.format(SQLConstants.SCHEMA, coreDatasource.getId());
            }
            if (!dsMap.containsKey(coreDatasource.getId())) {
                DatasourceSchemaDTO datasourceSchemaDTO = new DatasourceSchemaDTO();
                BeanUtils.copyBean(datasourceSchemaDTO, coreDatasource);
                datasourceSchemaDTO.setSchemaAlias(schemaAlias);
                dsMap.put(coreDatasource.getId(), datasourceSchemaDTO);
            }
        }
        return schemaAlias;
    }
}

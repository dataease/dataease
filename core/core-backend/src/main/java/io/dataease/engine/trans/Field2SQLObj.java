package io.dataease.engine.trans;

import io.dataease.constant.DeTypeConstants;
import io.dataease.engine.constant.ExtFieldConstant;
import io.dataease.constant.SQLConstants;
import io.dataease.engine.func.FunctionConstant;
import io.dataease.engine.utils.Utils;
import io.dataease.extensions.datasource.api.PluginManageApi;
import io.dataease.extensions.datasource.constant.SqlPlaceholderConstants;
import io.dataease.extensions.datasource.dto.CalParam;
import io.dataease.extensions.datasource.dto.DatasetTableFieldDTO;
import io.dataease.extensions.datasource.dto.DatasourceSchemaDTO;
import io.dataease.extensions.datasource.model.SQLMeta;
import io.dataease.extensions.datasource.model.SQLObj;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;

import java.util.*;
import java.util.regex.Pattern;

import static io.dataease.constant.SQLConstants.FIELD_DOT_FIX;

/**
 * @Author Junjun
 */
public class Field2SQLObj {

    // 助手必须实际执行 BIT_COUNT、bitCount 等标量函数，不能把函数名后缀当作聚合调用。
    private static final Pattern ASSISTANT_AGGREGATE = Pattern.compile(
            "\\b(?:" + String.join("|", FunctionConstant.AGG_FUNC) + ")\\s*\\(", Pattern.CASE_INSENSITIVE);

    public static void field2sqlObj(SQLMeta meta, List<DatasetTableFieldDTO> fields, List<DatasetTableFieldDTO> originFields, boolean isCross, Map<Long, DatasourceSchemaDTO> dsMap, List<CalParam> fieldParam, List<CalParam> chartParam, PluginManageApi pluginManage, boolean forSqlbot) {
        field2sqlObj(meta, fields, originFields, isCross, dsMap, fieldParam, chartParam, pluginManage, forSqlbot, null);
    }

    /** Returns whether this projection replaced the requested field's expanded aggregate with a placeholder. */
    public static boolean field2sqlObj(SQLMeta meta, List<DatasetTableFieldDTO> fields, List<DatasetTableFieldDTO> originFields,
                                       boolean isCross, Map<Long, DatasourceSchemaDTO> dsMap, List<CalParam> fieldParam,
                                       List<CalParam> chartParam, PluginManageApi pluginManage, boolean forSqlbot, Long previewFieldId) {
        return field2sqlObj(meta, fields, originFields, isCross, dsMap, fieldParam, chartParam, pluginManage,
                forSqlbot, previewFieldId, false);
    }

    public static boolean field2sqlObj(SQLMeta meta, List<DatasetTableFieldDTO> fields, List<DatasetTableFieldDTO> originFields,
                                       boolean isCross, Map<Long, DatasourceSchemaDTO> dsMap, List<CalParam> fieldParam,
                                       List<CalParam> chartParam, PluginManageApi pluginManage, boolean forSqlbot, Long previewFieldId,
                                       boolean assistantPreview) {
        boolean aggregatePlaceholder = false;
        SQLObj tableObj = meta.getTable();
        if (ObjectUtils.isEmpty(tableObj)) {
            return false;
        }
        Map<String, String> paramMap = Utils.mergeParam(fieldParam, chartParam);
        List<SQLObj> xFields = new ArrayList<>();
        Map<String, String> fieldsDialect = new HashMap<>();

        String dsType = null;
        if (dsMap != null && dsMap.entrySet().iterator().hasNext()) {
            Map.Entry<Long, DatasourceSchemaDTO> next = dsMap.entrySet().iterator().next();
            dsType = next.getValue().getType();
        }

        if (ObjectUtils.isNotEmpty(fields)) {
            Set<String> aliasSet = new HashSet<>();
            for (int i = 0; i < fields.size(); i++) {
                DatasetTableFieldDTO x = fields.get(i);
                String originField;
                if (ObjectUtils.isNotEmpty(x.getExtField()) && Objects.equals(x.getExtField(), ExtFieldConstant.EXT_CALC)) {
                    // 解析origin name中有关联的字段生成sql表达式
                    String calcFieldExp = Utils.calcFieldRegex(x, tableObj, originFields, isCross, dsMap, paramMap, pluginManage);
                    // 给计算字段处加一个占位符，后续SQL方言转换后再替换
                    originField = String.format(SqlPlaceholderConstants.CALC_FIELD_PLACEHOLDER, x.getId());
                    fieldsDialect.put(originField, calcFieldExp);
                    if (isCross) {
                        originField = calcFieldExp;
                    }
                    // 此处是数据集预览，获取数据库原始字段枚举值等操作使用，如果遇到聚合函数则将originField设置为null
                    if (containsAggregate(calcFieldExp, assistantPreview)) {
                        if (previewFieldId != null && previewFieldId.equals(x.getId())) aggregatePlaceholder = true;
                        originField = null;
                    }
                } else if (ObjectUtils.isNotEmpty(x.getExtField()) && Objects.equals(x.getExtField(), ExtFieldConstant.EXT_COPY)) {
                    if (StringUtils.equalsIgnoreCase(dsType, "es")) {
                        originField = String.format(SQLConstants.FIELD_NAME, tableObj.getTableAlias(), x.getOriginName());
                    } else {
                        originField = String.format(SQLConstants.FIELD_NAME, tableObj.getTableAlias(), x.getDataeaseName());
                    }
                } else if (ObjectUtils.isNotEmpty(x.getExtField()) && Objects.equals(x.getExtField(), ExtFieldConstant.EXT_GROUP)) {
                    String groupFieldExp = Utils.transGroupFieldToSql(x, originFields, isCross, dsMap, pluginManage);
                    // 给计算字段处加一个占位符，后续SQL方言转换后再替换
                    originField = String.format(SqlPlaceholderConstants.CALC_FIELD_PLACEHOLDER, x.getId());
                    fieldsDialect.put(originField, groupFieldExp);
                    if (isCross) {
                        originField = groupFieldExp;
                    }
                } else {
                    if (StringUtils.equalsIgnoreCase(dsType, "es")) {
                        originField = String.format(SQLConstants.FIELD_NAME, tableObj.getTableAlias(), x.getOriginName());
                    } else {
                        originField = String.format(SQLConstants.FIELD_NAME, tableObj.getTableAlias(), x.getDataeaseName());
                    }
                }
                String fieldAlias = String.format(SQLConstants.FIELD_ALIAS_X_PREFIX, i);
                if (forSqlbot) {
                    fieldAlias = x.getOriginName();
                    if (ObjectUtils.isNotEmpty(x.getExtField()) && !x.getExtField().equals(ExtFieldConstant.EXT_NORMAL) && StringUtils.isNotBlank(x.getName())) {
                        fieldAlias = x.getName();
                    }
                    if (aliasSet.contains(fieldAlias)) {
                        fieldAlias += ('_' + String.valueOf(i));
                    }
                    aliasSet.add(fieldAlias);
                    fieldAlias = String.format(FIELD_DOT_FIX, fieldAlias);
                }
                // 处理横轴字段
                xFields.add(getXFields(x, originField, fieldAlias, isCross, dsType));
            }
        }
        meta.setXFields(xFields);
        meta.setXFieldsDialect(fieldsDialect);
        return aggregatePlaceholder;
    }

    private static boolean containsAggregate(String expression, boolean assistantPreview) {
        if (assistantPreview) return ASSISTANT_AGGREGATE.matcher(expression).find();
        for (String func : FunctionConstant.AGG_FUNC) {
            if (Utils.matchFunction(func, expression)) return true;
        }
        return false;
    }

    public static void field2sqlObj(SQLMeta meta, List<DatasetTableFieldDTO> fields, List<DatasetTableFieldDTO> originFields, boolean isCross, Map<Long, DatasourceSchemaDTO> dsMap, List<CalParam> fieldParam, List<CalParam> chartParam, PluginManageApi pluginManage) {
        field2sqlObj(meta, fields, originFields, isCross, dsMap, fieldParam, chartParam, pluginManage, false);
    }

    public static SQLObj getXFields(DatasetTableFieldDTO f, String originField, String fieldAlias, boolean isCross) {
        return getXFields(f, originField, fieldAlias, isCross, null);
    }

    private static SQLObj getXFields(DatasetTableFieldDTO f, String originField, String fieldAlias, boolean isCross, String dsType) {
        String fieldName = "";
        if (originField != null) {
            // 处理横轴字段
            if (Objects.equals(f.getDeExtractType(), DeTypeConstants.DE_TIME)) {
                if (Objects.equals(f.getDeType(), DeTypeConstants.DE_INT) || Objects.equals(f.getDeType(), DeTypeConstants.DE_FLOAT)) {
                    fieldName = String.format(SQLConstants.UNIX_TIMESTAMP, originField);
                } else {
                    // 如果都是时间类型，把date和time类型进行字符串拼接
                    if (isCross) {
                        if (StringUtils.equalsIgnoreCase(f.getType(), "date")) {
                            originField = String.format(SQLConstants.DE_STR_TO_DATE, String.format(SQLConstants.CONCAT, originField, "' 00:00:00'"), SQLConstants.DEFAULT_DATE_FORMAT);
                        } else if (StringUtils.equalsIgnoreCase(f.getType(), "time")) {
                            originField = String.format(SQLConstants.DE_STR_TO_DATE, String.format(SQLConstants.CONCAT, "'1970-01-01 '", originField), SQLConstants.DEFAULT_DATE_FORMAT);
                        }
                    }
                    fieldName = originField;
                }
            } else if (EsNumericField.applies(f, isCross, dsType)) {
                fieldName = EsNumericField.expression(f, originField);
            } else if (Objects.equals(f.getDeExtractType(), DeTypeConstants.DE_STRING)) {
                if (Objects.equals(f.getDeType(), DeTypeConstants.DE_INT)) {
                    fieldName = skipNumericCast(f.getType()) ? originField : String.format(SQLConstants.CAST, originField, SQLConstants.DEFAULT_INT_FORMAT);
                } else if (Objects.equals(f.getDeType(), DeTypeConstants.DE_FLOAT)) {
                    fieldName = skipNumericCast(f.getType()) ? originField : String.format(SQLConstants.CAST, originField, SQLConstants.DEFAULT_FLOAT_FORMAT);
                } else if (Objects.equals(f.getDeType(), DeTypeConstants.DE_TIME)) {
                    fieldName = StringUtils.isEmpty(f.getDateFormat()) ? String.format(SQLConstants.DE_STR_TO_DATE, originField, SQLConstants.DEFAULT_DATE_FORMAT) :
                        String.format(SQLConstants.DE_STR_TO_DATE, originField, Utils.isValidDateFormat(f.getDateFormat()) ? Utils.transValue(f.getDateFormat()) : SQLConstants.DEFAULT_DATE_FORMAT);
                } else {
                    fieldName = originField;
                }
            } else {
                if (Objects.equals(f.getDeType(), DeTypeConstants.DE_TIME)) {
                    String cast = String.format(SQLConstants.CAST, originField, SQLConstants.DEFAULT_INT_FORMAT);
                    fieldName = String.format(SQLConstants.FROM_UNIXTIME, cast, SQLConstants.DEFAULT_DATE_FORMAT);
                } else if (Objects.equals(f.getDeType(), DeTypeConstants.DE_INT)) {
                    fieldName = skipNumericCast(f.getType()) ? originField : String.format(SQLConstants.CAST, originField, SQLConstants.DEFAULT_INT_FORMAT);
                } else if (Objects.equals(f.getDeType(), DeTypeConstants.DE_FLOAT)) {
                    fieldName = skipNumericCast(f.getType()) ? originField : String.format(SQLConstants.CAST, originField, SQLConstants.DEFAULT_FLOAT_FORMAT);
                } else {
                    fieldName = originField;
                }
            }
        } else {
            fieldName = "'-'";
        }
        return SQLObj.builder()
            .fieldName(fieldName)
            .fieldAlias(fieldAlias)
            .build();
    }

    /**
     * 浮点/超大范围数值类型（Oracle NUMBER/FLOAT、DB2 DECFLOAT/REAL/DOUBLE、MySQL/PG FLOAT/DOUBLE、Doris LARGEINT 等）
     * 转成固定精度 DECIMAL 会溢出（ORA-01438 / DB2 SQLCODE=-413 / Doris Arithmetic overflow 等），这类类型直接返回原始值。
     */
    private static boolean skipNumericCast(String type) {
        return "NUMBER".equalsIgnoreCase(type) || "FLOAT".equalsIgnoreCase(type) || "DOUBLE".equalsIgnoreCase(type)
            || "REAL".equalsIgnoreCase(type) || "DECFLOAT".equalsIgnoreCase(type) || "LARGEINT".equalsIgnoreCase(type) || "BIGINT UNSIGNED".equalsIgnoreCase(type);
    }

}

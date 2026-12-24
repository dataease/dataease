package io.dataease.engine.trans;

import io.dataease.constant.DeTypeConstants;
import io.dataease.engine.constant.ExtFieldConstant;
import io.dataease.constant.SQLConstants;
import io.dataease.engine.utils.Utils;
import io.dataease.extensions.datasource.api.PluginManageApi;
import io.dataease.extensions.datasource.constant.SqlPlaceholderConstants;
import io.dataease.extensions.datasource.dto.CalParam;
import io.dataease.extensions.datasource.dto.DatasetTableFieldDTO;
import io.dataease.extensions.datasource.dto.DatasourceSchemaDTO;
import io.dataease.extensions.datasource.model.SQLMeta;
import io.dataease.extensions.datasource.model.SQLObj;
import io.dataease.extensions.view.dto.ChartViewFieldDTO;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.util.CollectionUtils;

import java.util.*;

/**
 * @Author Junjun
 */
public class Dimension2SQLObj {

    public static void dimension2sqlObj(SQLMeta meta, List<ChartViewFieldDTO> fields, List<DatasetTableFieldDTO> originFields,
                                        boolean isCross, Map<Long, DatasourceSchemaDTO> dsMap, List<CalParam> fieldParam, List<CalParam> chartParam, PluginManageApi pluginManage) {
        SQLObj tableObj = meta.getTable();
        if (ObjectUtils.isEmpty(tableObj)) {
            return;
        }
        Map<String, String> paramMap = Utils.mergeParam(fieldParam, chartParam);
        List<SQLObj> xFields = new ArrayList<>();
        List<SQLObj> xOrders = new ArrayList<>();
        Map<String, String> fieldsDialect = new HashMap<>();

        String dsType = null;
        if (dsMap != null && dsMap.entrySet().iterator().hasNext()) {
            Map.Entry<Long, DatasourceSchemaDTO> next = dsMap.entrySet().iterator().next();
            dsType = next.getValue().getType();
        }

        if (!CollectionUtils.isEmpty(fields)) {
            for (int i = 0; i < fields.size(); i++) {
                ChartViewFieldDTO x = fields.get(i);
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
                } else if (ObjectUtils.isNotEmpty(x.getExtField()) && Objects.equals(x.getExtField(), ExtFieldConstant.EXT_COPY)) {
                    if (StringUtils.equalsIgnoreCase(dsType, "es")) {
                        originField = String.format(SQLConstants.FIELD_NAME, tableObj.getTableAlias(), io.dataease.engine.utils.FieldIdentifier.physical(x.getOriginName()));
                    } else {
                        originField = String.format(SQLConstants.FIELD_NAME, tableObj.getTableAlias(), io.dataease.engine.utils.FieldIdentifier.alias(x.getDataeaseName()));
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
                        originField = String.format(SQLConstants.FIELD_NAME, tableObj.getTableAlias(), io.dataease.engine.utils.FieldIdentifier.physical(x.getOriginName()));
                    } else {
                        originField = String.format(SQLConstants.FIELD_NAME, tableObj.getTableAlias(), io.dataease.engine.utils.FieldIdentifier.alias(x.getDataeaseName()));
                    }
                }
                String fieldAlias = String.format(SQLConstants.FIELD_ALIAS_X_PREFIX, i);
                // 处理横轴字段
                xFields.add(getXFields(x, originField, fieldAlias, isCross, dsType));

                // 处理横轴排序
                if (StringUtils.isNotEmpty(x.getSort()) && Utils.joinSort(x.getSort())) {
                    xOrders.add(SQLObj.builder()
                        .orderField(originField)
                        .orderAlias(fieldAlias)
                        .orderDirection(x.getSort())
                        .id(x.getId())
                        .build());
                }
            }
        }
        meta.setXFields(xFields);
        meta.setXOrders(xOrders);
        meta.setXFieldsDialect(fieldsDialect);
    }

    public static SQLObj getXFields(ChartViewFieldDTO x, String originField, String fieldAlias, boolean isCross) {
        return getXFields(x, originField, fieldAlias, isCross, null);
    }

    public static SQLObj getXFields(ChartViewFieldDTO x, String originField, String fieldAlias, boolean isCross, String dsType) {
        String fieldName = "";
        boolean partialDate = "H_m_s".equals(x.getDateStyle()) || "M_d".equals(x.getDateStyle());
        if (isCross && partialDate && Objects.equals(x.getDeExtractType(), DeTypeConstants.DE_TIME)
            && Objects.equals(x.getDeType(), DeTypeConstants.DE_TIME)
            && !StringUtils.equalsAnyIgnoreCase(x.getType(), "date", "time", "year")) {
            // 直接截取跨源日期的日历部分，保持部分日期在不同时区下的一致性。
            String dateText = String.format(SQLConstants.CAST, originField, "VARCHAR");
            if ("H_m_s".equals(x.getDateStyle())) {
                fieldName = String.format("SUBSTRING(%s, 12, 8)", dateText);
            } else {
                fieldName = String.format("SUBSTRING(%s, 6, 5)", dateText);
                if (StringUtils.equalsIgnoreCase(x.getDatePattern(), "date_split")) {
                    fieldName = String.format("REPLACE(%s, '-', '/')", fieldName);
                }
            }
        } else if (Objects.equals(x.getDeExtractType(), DeTypeConstants.DE_TIME)) {
            if (Objects.equals(x.getDeType(), DeTypeConstants.DE_INT) || Objects.equals(x.getDeType(), DeTypeConstants.DE_FLOAT)) {
                fieldName = String.format(SQLConstants.UNIX_TIMESTAMP, originField);
            } else if (Objects.equals(x.getDeType(), DeTypeConstants.DE_TIME) && !StringUtils.equalsIgnoreCase(x.getType(), "year")) {
                // 如果都是时间类型，Kingbase 需要把 date/time 先转成 TIMESTAMP 再格式化；
                // 但 Kingbase 的 TIMESTAMP 可能是 rowversion，且 CONCAT 会忽略 NULL，所以用 CASE WHEN 保留 NULL。
                String sourceField = originField;
                if (isKingbase(dsType)) {
                    if (StringUtils.equalsAnyIgnoreCase(x.getType(), "date", "time")) {
                        originField = wrapTimeText(x.getType(), originField);
                    }
                }
                String format = Utils.transDateFormat(x.getDateStyle(), x.getDatePattern());
                if (StringUtils.equalsIgnoreCase(x.getDateStyle(), "y_Q")) {
                    fieldName = String.format(format,
                        String.format(SQLConstants.DE_DATE_FORMAT, originField, "yyyy"),
                        String.format(SQLConstants.QUARTER, originField));
                } else {
                    fieldName = String.format(SQLConstants.DE_CAST_DATE_FORMAT, originField,
                        SQLConstants.DEFAULT_DATE_FORMAT,
                        format);
                }
                if (isKingbase(dsType) && StringUtils.equalsAnyIgnoreCase(x.getType(), "date", "time")) {
                    fieldName = nullSafe(sourceField, fieldName);
                }
            } else {
                fieldName = originField;
            }
        } else {
            if (Objects.equals(x.getDeType(), DeTypeConstants.DE_TIME)) {
                String format = Utils.transDateFormat(x.getDateStyle(), x.getDatePattern());
                if (Objects.equals(x.getDeExtractType(), DeTypeConstants.DE_STRING) || Objects.equals(x.getDeExtractType(), DeTypeConstants.DE_LOCATION)) {
                    if (StringUtils.equalsIgnoreCase(x.getDateStyle(), "y_Q")) {
                        fieldName = String.format(format,
                            String.format(SQLConstants.DE_DATE_FORMAT, String.format(SQLConstants.DE_STR_TO_DATE, originField, SQLConstants.DEFAULT_DATE_FORMAT), "yyyy"),
                            String.format(SQLConstants.QUARTER, String.format(SQLConstants.DE_STR_TO_DATE, originField, SQLConstants.DEFAULT_DATE_FORMAT)));
                    } else {
                        String dateValue = partialDate ? String.format("NULLIF(%s, '')", originField) : originField;
                        String s = String.format(SQLConstants.DE_STR_TO_DATE, dateValue, StringUtils.isEmpty(x.getDateFormat()) ? SQLConstants.DEFAULT_DATE_FORMAT : (Utils.isValidDateFormat(x.getDateFormat()) ? Utils.transValue(x.getDateFormat()) : SQLConstants.DEFAULT_DATE_FORMAT));
                        fieldName = String.format(SQLConstants.DE_CAST_DATE_FORMAT, s, SQLConstants.DEFAULT_DATE_FORMAT, format);
                    }
                } else if (Objects.equals(x.getDeExtractType(), DeTypeConstants.DE_INT) || Objects.equals(x.getDeExtractType(), DeTypeConstants.DE_FLOAT) || Objects.equals(x.getDeExtractType(), DeTypeConstants.DE_BOOL)) {
                    String castType = isCross && partialDate ? "BIGINT" : SQLConstants.DEFAULT_INT_FORMAT;
                    String cast = String.format(SQLConstants.CAST, originField, castType);
                    String from_unixtime = String.format(SQLConstants.FROM_UNIXTIME, cast, SQLConstants.DEFAULT_DATE_FORMAT);
                    if (StringUtils.equalsIgnoreCase(x.getDateStyle(), "y_Q")) {
                        fieldName = String.format(format,
                            String.format(SQLConstants.DE_DATE_FORMAT, from_unixtime, "yyyy"),
                            String.format(SQLConstants.QUARTER, from_unixtime));
                    } else {
                        fieldName = String.format(SQLConstants.DE_CAST_DATE_FORMAT, from_unixtime, SQLConstants.DEFAULT_DATE_FORMAT, format);
                    }
                } else {
                    if (isKingbase(dsType)) {
                        String sourceField = originField;
                        originField = wrapTimeText(x.getType(), originField);
                        fieldName = String.format(SQLConstants.DE_CAST_DATE_FORMAT, originField,
                            SQLConstants.DEFAULT_DATE_FORMAT, format);
                        fieldName = nullSafe(sourceField, fieldName);
                    } else {
                        fieldName = String.format(SQLConstants.DE_DATE_FORMAT, originField, format);
                    }
                }
            } else if (Objects.equals(x.getDeType(), DeTypeConstants.DE_STRING) && Objects.equals(x.getDeExtractType(), DeTypeConstants.DE_STRING)) {
                fieldName = originField;
            } else {
                if (Objects.equals(x.getDeType(), DeTypeConstants.DE_INT)) {
                    fieldName = String.format(SQLConstants.CAST, originField, SQLConstants.DEFAULT_INT_FORMAT);
                } else if (Objects.equals(x.getDeType(), DeTypeConstants.DE_FLOAT)) {
                    fieldName = String.format(SQLConstants.CAST, originField, SQLConstants.DEFAULT_FLOAT_FORMAT);
                } else {
                    fieldName = originField;
                }
            }
        }
        return SQLObj.builder()
            .fieldName(fieldName)
            .fieldAlias(fieldAlias)
            .build();
    }

    /**
     * Kingbase 下把 date/time 列转成可格式化的时间文本。
     * Kingbase 的 TIMESTAMP 可能是 rowversion，不能用 CAST AS TIMESTAMP；
     * CONCAT 会忽略 NULL，所以调用方会再用 nullSafe 包裹一层 CASE WHEN 保留 NULL。
     */
    private static String wrapTimeText(String type, String originField) {
        if (StringUtils.equalsIgnoreCase(type, "date")) {
            return String.format(SQLConstants.DE_STR_TO_DATE,
                String.format(SQLConstants.CONCAT, originField, "' 00:00:00'"),
                SQLConstants.DEFAULT_DATE_FORMAT);
        }
        if (StringUtils.equalsIgnoreCase(type, "time")) {
            return String.format(SQLConstants.DE_STR_TO_DATE,
                String.format(SQLConstants.CONCAT, "'1970-01-01 '", originField),
                SQLConstants.DEFAULT_DATE_FORMAT);
        }
        return originField;
    }

    private static String nullSafe(String sourceField, String expression) {
        return String.format("CASE WHEN %s IS NULL THEN NULL ELSE %s END", sourceField, expression);
    }

    private static boolean isKingbase(String dsType) {
        return StringUtils.equalsAnyIgnoreCase(dsType, "kingbase");
    }

}

package io.dataease.engine.trans;

import io.dataease.constant.SQLConstants;
import io.dataease.engine.utils.Utils;
import io.dataease.exception.DEException;
import io.dataease.extensions.datasource.api.PluginManageApi;
import io.dataease.extensions.datasource.constant.SqlPlaceholderConstants;
import io.dataease.extensions.datasource.dto.CalParam;
import io.dataease.extensions.datasource.dto.DatasetTableFieldDTO;
import io.dataease.extensions.datasource.dto.DatasourceSchemaDTO;
import io.dataease.extensions.datasource.model.SQLMeta;
import io.dataease.extensions.datasource.model.SQLObj;
import io.dataease.extensions.datasource.vo.DatasourceConfiguration;
import io.dataease.extensions.view.dto.ChartExtFilterDTO;
import io.dataease.extensions.view.dto.ChartViewFieldDTO;
import io.dataease.utils.BeanUtils;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * @Author Junjun
 */
public class ExtWhere2Str {
    private static final Pattern COMPOUND_OPERATOR_PATTERN = Pattern.compile("(eq|like)-(?i:and|or)-(eq|like)");
    private static final Pattern NUMBER_PATTERN = Pattern.compile("^[-+]?\\d+(\\.\\d+)?([eE][-+]?\\d+)?$");

    public static void extWhere2sqlOjb(SQLMeta meta, List<ChartExtFilterDTO> fields, List<DatasetTableFieldDTO> originFields, boolean isCross, Map<Long, DatasourceSchemaDTO> dsMap, List<CalParam> fieldParam, List<CalParam> chartParam, PluginManageApi pluginManage) {
        SQLObj tableObj = meta.getTable();
        if (ObjectUtils.isEmpty(tableObj)) {
            return;
        }
        Map<String, String> paramMap = Utils.mergeParam(fieldParam, chartParam);
        List<List<String>> predicateGroups = new ArrayList<>();
        Map<String, List<String>> treeFilterGroups = new HashMap<>();
        Map<String, String> fieldsDialect = new HashMap<>();

        String dsType = null;
        if (dsMap != null && dsMap.entrySet().iterator().hasNext()) {
            Map.Entry<Long, DatasourceSchemaDTO> next = dsMap.entrySet().iterator().next();
            dsType = next.getValue().getType();
        }

        // 单源 Oracle 的字符串字面量不使用反斜杠转义，跨源仍由 Calcite 执行。
        boolean backslashEscapes = isCross || !StringUtils.equalsIgnoreCase(dsType, DatasourceConfiguration.DatasourceType.oracle.getType());

        if (ObjectUtils.isNotEmpty(fields)) {
            for (ChartExtFilterDTO request : fields) {
                List<String> value = request.getValue();
                String operator = request.getOperator();
                List<List<String>> treePaths = request.getTreePaths();
                boolean tree = Boolean.TRUE.equals(request.getIsTree());
                if (treePaths != null && (!tree || !"in".equals(operator))) {
                    DEException.throwException("Invalid tree filter operator");
                }
                boolean compoundCondition = StringUtils.contains(operator, "-");
                // 复合条件仅支持两个文本匹配项，必须在 SQL 拼接前校验完整格式及值数量。
                if (compoundCondition) {
                    if (!COMPOUND_OPERATOR_PATTERN.matcher(operator).matches()) {
                        DEException.throwException("Illegal filter operator");
                    }
                    if (value == null || value.size() != 2) {
                        DEException.throwException("Illegal compound filter value");
                    }
                } else if (StringUtils.isEmpty(operator) || StringUtils.isEmpty(Utils.transFilterTerm(operator))) {
                    DEException.throwException("Illegal filter operator");
                }
                boolean nullCondition = "null".equals(request.getOperator());

                List<String> whereNameList = new ArrayList<>();
                List<DatasetTableFieldDTO> fieldList = new ArrayList<>();
                if (tree) {
                    if (treePaths != null && ObjectUtils.isEmpty(request.getDatasetTableFieldList())) {
                        DEException.throwException("Invalid tree filter fields");
                    }
                    fieldList.addAll(request.getDatasetTableFieldList());
                } else {
                    fieldList.add(request.getDatasetTableField());
                }

                for (DatasetTableFieldDTO field : fieldList) {
                    if ((treePaths == null && !nullCondition && ObjectUtils.isEmpty(value)) || ObjectUtils.isEmpty(field)) {
                        continue;
                    }
                    String whereName = "";

                    String originName;
                    if (ObjectUtils.isNotEmpty(field.getExtField()) && field.getExtField() == 2) {
                        // 解析origin name中有关联的字段生成sql表达式
                        String calcFieldExp = Utils.calcFieldRegex(field, tableObj, originFields, isCross, dsMap, paramMap, pluginManage);
                        // 方言转换会移除占位符外的括号，须在替换值中保留整条公式的分组。
                        String grouped = "(" + calcFieldExp + ")";
                        String placeholder = String.format(SqlPlaceholderConstants.CALC_FIELD_PLACEHOLDER, field.getId());
                        fieldsDialect.put(placeholder, grouped);
                        originName = isCross ? grouped : placeholder;
                    } else if (ObjectUtils.isNotEmpty(field.getExtField()) && field.getExtField() == 1) {
                        if (StringUtils.equalsIgnoreCase(dsType, "es")) {
                            originName = String.format(SQLConstants.FIELD_NAME, tableObj.getTableAlias(), io.dataease.engine.utils.FieldIdentifier.physical(field.getOriginName()));
                        } else {
                            originName = String.format(SQLConstants.FIELD_NAME, tableObj.getTableAlias(), io.dataease.engine.utils.FieldIdentifier.alias(field.getDataeaseName()));
                        }
                    } else if (ObjectUtils.isNotEmpty(field.getExtField()) && field.getExtField() == 3) {
                        String groupFieldExp = Utils.transGroupFieldToSql(field, originFields, isCross, dsMap, pluginManage);
                        // 给计算字段处加一个占位符，后续SQL方言转换后再替换
                        originName = String.format(SqlPlaceholderConstants.CALC_FIELD_PLACEHOLDER, field.getId());
                        fieldsDialect.put(originName, groupFieldExp);
                        if (isCross) {
                            originName = groupFieldExp;
                        }
                    } else {
                        if (StringUtils.equalsIgnoreCase(dsType, "es")) {
                            originName = String.format(SQLConstants.FIELD_NAME, tableObj.getTableAlias(), io.dataease.engine.utils.FieldIdentifier.physical(field.getOriginName()));
                        } else {
                            originName = String.format(SQLConstants.FIELD_NAME, tableObj.getTableAlias(), io.dataease.engine.utils.FieldIdentifier.alias(field.getDataeaseName()));
                        }
                    }

                    if (request.getFilterType() == 2 && !Boolean.TRUE.equals(request.getIsTree())
                            && field.getDeType() == 1
                            && ("H_m_s".equals(request.getDateStyle()) || "M_d".equals(request.getDateStyle()))
                            && ("eq".equals(operator) || "in".equals(operator))) {
                        // 时分秒和月日不补入日期或年份，按源展示粒度匹配目标日期字段。
                        ChartViewFieldDTO timeField = new ChartViewFieldDTO();
                        BeanUtils.copyBean(timeField, field);
                        timeField.setDateStyle(request.getDateStyle());
                        timeField.setDatePattern(request.getDatePattern());
                        whereName = Dimension2SQLObj.getXFields(timeField, originName, null, isCross).getFieldName();
                    } else if (field.getDeType() == 1) {
                        if (field.getDeExtractType() == 0 || field.getDeExtractType() == 5) {
                            // 此处获取标准格式的日期
                            whereName = String.format(SQLConstants.DE_STR_TO_DATE_T, originName, StringUtils.isEmpty(field.getDateFormat()) ? SQLConstants.DEFAULT_DATE_FORMAT : (Utils.isValidDateFormat(field.getDateFormat()) ? Utils.transValue(field.getDateFormat()) : SQLConstants.DEFAULT_DATE_FORMAT));
                        }
                        if (field.getDeExtractType() == 2 || field.getDeExtractType() == 3 || field.getDeExtractType() == 4) {
                            String cast = String.format(SQLConstants.CAST, originName, SQLConstants.DEFAULT_INT_FORMAT);
                            // 此处获取标准格式的日期
                            whereName = String.format(SQLConstants.FROM_UNIXTIME, cast, SQLConstants.DEFAULT_DATE_FORMAT);
                            if (isCross) {
                                whereName = String.format(SQLConstants.UNIX_TIMESTAMP, whereName);
                            }
                        }
                        if (field.getDeExtractType() == 1) {
                            // 如果都是时间类型，把date和time类型进行字符串拼接
                            if (isCross) {
                                if (StringUtils.equalsIgnoreCase(field.getType(), "date")) {
                                    originName = String.format(SQLConstants.DE_STR_TO_DATE, String.format(SQLConstants.CONCAT, originName, "' 00:00:00'"), SQLConstants.DEFAULT_DATE_FORMAT);
                                } else if (StringUtils.equalsIgnoreCase(field.getType(), "time")) {
                                    originName = String.format(SQLConstants.DE_STR_TO_DATE, String.format(SQLConstants.CONCAT, "'1970-01-01 '", originName), SQLConstants.DEFAULT_DATE_FORMAT);
                                }
                            }
                            // 此处获取标准格式的日期，同时此处是仪表板过滤，仪表板中图表的日期均已经格式化，所以要强制加上日期转换
                            whereName = String.format(SQLConstants.DE_CAST_DATE_FORMAT, originName,
                                    SQLConstants.DEFAULT_DATE_FORMAT,
                                    SQLConstants.DEFAULT_DATE_FORMAT);
                        }
                    } else if (field.getDeType() == 2 || field.getDeType() == 3) {
                        if (field.getDeExtractType() == 0 || field.getDeExtractType() == 5) {
                            whereName = String.format(SQLConstants.CAST, originName, SQLConstants.DEFAULT_FLOAT_FORMAT);
                        }
                        if (field.getDeExtractType() == 1) {
                            whereName = String.format(SQLConstants.UNIX_TIMESTAMP, originName);
                        }
                        if (field.getDeExtractType() == 2 || field.getDeExtractType() == 4) {
                            whereName = String.format(SQLConstants.CAST, originName, SQLConstants.DEFAULT_INT_FORMAT);
                        }
                        if (field.getDeExtractType() == 3) {
                            whereName = String.format(SQLConstants.CAST, originName, SQLConstants.DEFAULT_FLOAT_FORMAT);
                        }
                    } else {
                        whereName = originName;
                    }
                    whereNameList.add(whereName);
                }

                if (treePaths != null) {
                    if (whereNameList.size() != fieldList.size()
                            || (StringUtils.isNotBlank(request.getFieldId())
                            && whereNameList.size() != request.getFieldId().split(",", -1).length)) {
                        DEException.throwException("Invalid tree filter fields");
                    }
                    boolean sqlServer = !isCross && StringUtils.equalsIgnoreCase(dsType, DatasourceConfiguration.DatasourceType.sqlServer.getType());
                    String predicate = renderTreePaths(treePaths, fieldList, whereNameList, sqlServer, backslashEscapes);
                    if (StringUtils.isBlank(request.getTreeFilterGroup())) {
                        predicateGroups.add(List.of(predicate));
                    } else {
                        String groupKey = request.getComponentId() + ":" + request.getTreeFilterGroup();
                        treeFilterGroups.computeIfAbsent(groupKey, key -> {
                            List<String> group = new ArrayList<>();
                            predicateGroups.add(group);
                            return group;
                        }).add(predicate);
                    }
                    continue;
                }

                String whereName = "";
                if (request.getIsTree()) {
                    if (StringUtils.equalsIgnoreCase(dsType, DatasourceConfiguration.DatasourceType.sqlServer.getType()) && whereNameList.size() == 1) {
                        whereName = whereNameList.get(0);
                    } else {
                        whereName = "CONCAT(" + StringUtils.join(whereNameList, ",',',") + ")";
                    }
                } else {
                    whereName = whereNameList.get(0);
                }
                String whereTerm = Utils.transFilterTerm(request.getOperator());
                String whereValue = "";

                if (nullCondition) {
                    whereValue = "";
                } else if (compoundCondition) {
                    String[] split = operator.split("-", -1);
                    String term1 = split[0];
                    // 逻辑连接符使用固定 SQL 关键字，禁止直接拼接请求中的原始内容。
                    String logic = " AND ";
                    if ("or".equalsIgnoreCase(split[1])) {
                        logic = " OR ";
                    }
                    String term2 = split[2];
                    whereValue = Utils.transFilterTerm(term1) + getValue(term1, value.get(0), backslashEscapes) + logic + whereName + Utils.transFilterTerm(term2) + getValue(term2, value.get(1), backslashEscapes);
                } else if (StringUtils.containsIgnoreCase(request.getOperator(), "in")) {
                    // 过滤空数据
                    if (value.contains(SQLConstants.EMPTY_SIGN)) {
                        String joined = value.stream().map(item -> sanitizeSqlLiteral(item, backslashEscapes)).collect(Collectors.joining("','"));
                        whereValue = "('" + joined + "', '')" + " or " + whereName + " is null ";
                    } else {
                        // tree的情况需额外处理
                        if (request.getIsTree()) {
                            List<DatasetTableFieldDTO> datasetTableFieldList = request.getDatasetTableFieldList();
                            boolean hasN = false;
                            for (DatasetTableFieldDTO dto : datasetTableFieldList) {
                                if (StringUtils.containsIgnoreCase(dto.getType(), "NVARCHAR")
                                        || StringUtils.containsIgnoreCase(dto.getType(), "NCHAR")) {
                                    hasN = true;
                                    break;
                                }
                            }
                            if (hasN && !isCross && StringUtils.equalsIgnoreCase(dsType, DatasourceConfiguration.DatasourceType.sqlServer.getType())) {
                                whereValue = "(" + value.stream().map(item -> toSqlServerNQuotedValue(item, backslashEscapes)).collect(Collectors.joining(",")) + ")";
                            } else {
                                whereValue = "(" + value.stream().map(item -> toQuotedValue(item, backslashEscapes)).collect(Collectors.joining(",")) + ")";
                            }
                        } else {
                            if ((StringUtils.containsIgnoreCase(request.getDatasetTableField().getType(), "NVARCHAR")
                                    || StringUtils.containsIgnoreCase(request.getDatasetTableField().getType(), "NCHAR"))
                                    && !isCross
                                    && StringUtils.equalsIgnoreCase(dsType, DatasourceConfiguration.DatasourceType.sqlServer.getType())) {
                                whereValue = "(" + value.stream().map(item -> toSqlServerNQuotedValue(item, backslashEscapes)).collect(Collectors.joining(",")) + ")";
                            } else {
                                if (request.getDatasetTableField().getDeType() == 2 || request.getDatasetTableField().getDeType() == 3) {
                                    whereValue = "(" + value.stream().map(ExtWhere2Str::sanitizeNumberLiteral).collect(Collectors.joining(",")) + ")";
                                } else {
                                    whereValue = "(" + value.stream().map(item -> toQuotedValue(item, backslashEscapes)).collect(Collectors.joining(",")) + ")";
                                }
                            }
                        }
                    }
                } else if (StringUtils.containsIgnoreCase(request.getOperator(), "like")) {
                    // tree的情况需额外处理
                    if (request.getIsTree()) {
                        List<DatasetTableFieldDTO> datasetTableFieldList = request.getDatasetTableFieldList();
                        boolean hasN = false;
                        for (DatasetTableFieldDTO dto : datasetTableFieldList) {
                            if (StringUtils.containsIgnoreCase(dto.getType(), "NVARCHAR")
                                    || StringUtils.containsIgnoreCase(dto.getType(), "NCHAR")) {
                                hasN = true;
                                break;
                            }
                        }
                        if (hasN && !isCross && StringUtils.equalsIgnoreCase(dsType, DatasourceConfiguration.DatasourceType.sqlServer.getType())) {
                            whereValue = toSqlServerNLikeValue(value.get(0), backslashEscapes);
                        } else {
                            whereValue = toLikeValue(value.get(0), backslashEscapes);
                        }
                    } else {
                        if ((StringUtils.containsIgnoreCase(request.getDatasetTableField().getType(), "NVARCHAR")
                                || StringUtils.containsIgnoreCase(request.getDatasetTableField().getType(), "NCHAR"))
                                && !isCross
                                && StringUtils.equalsIgnoreCase(dsType, DatasourceConfiguration.DatasourceType.sqlServer.getType())) {
                            whereValue = toSqlServerNLikeValue(value.get(0), backslashEscapes);
                        } else {
                            whereValue = toLikeValue(value.get(0), backslashEscapes);
                        }
                    }
                } else if (StringUtils.containsIgnoreCase(request.getOperator(), "start_with")) {
                    // tree的情况需额外处理
                    if (request.getIsTree()) {
                        List<DatasetTableFieldDTO> datasetTableFieldList = request.getDatasetTableFieldList();
                        boolean hasN = false;
                        for (DatasetTableFieldDTO dto : datasetTableFieldList) {
                            if (StringUtils.containsIgnoreCase(dto.getType(), "NVARCHAR")
                                    || StringUtils.containsIgnoreCase(dto.getType(), "NCHAR")) {
                                hasN = true;
                                break;
                            }
                        }
                        if (hasN && !isCross && StringUtils.equalsIgnoreCase(dsType, DatasourceConfiguration.DatasourceType.sqlServer.getType())) {
                            whereValue = toSqlServerNStartValue(value.get(0), backslashEscapes);
                        } else {
                            whereValue = toStartValue(value.get(0), backslashEscapes);
                        }
                    } else {
                        if ((StringUtils.containsIgnoreCase(request.getDatasetTableField().getType(), "NVARCHAR")
                                || StringUtils.containsIgnoreCase(request.getDatasetTableField().getType(), "NCHAR"))
                                && !isCross
                                && StringUtils.equalsIgnoreCase(dsType, DatasourceConfiguration.DatasourceType.sqlServer.getType())) {
                            whereValue = toSqlServerNStartValue(value.get(0), backslashEscapes);
                        } else {
                            whereValue = toStartValue(value.get(0), backslashEscapes);
                        }
                    }
                } else if (StringUtils.containsIgnoreCase(request.getOperator(), "end_with")) {
                    // tree的情况需额外处理
                    if (request.getIsTree()) {
                        List<DatasetTableFieldDTO> datasetTableFieldList = request.getDatasetTableFieldList();
                        boolean hasN = false;
                        for (DatasetTableFieldDTO dto : datasetTableFieldList) {
                            if (StringUtils.containsIgnoreCase(dto.getType(), "NVARCHAR")
                                    || StringUtils.containsIgnoreCase(dto.getType(), "NCHAR")) {
                                hasN = true;
                                break;
                            }
                        }
                        if (hasN && !isCross && StringUtils.equalsIgnoreCase(dsType, DatasourceConfiguration.DatasourceType.sqlServer.getType())) {
                            whereValue = toSqlServerNEndValue(value.get(0), backslashEscapes);
                        } else {
                            whereValue = toEndValue(value.get(0), backslashEscapes);
                        }
                    } else {
                        if ((StringUtils.containsIgnoreCase(request.getDatasetTableField().getType(), "NVARCHAR")
                                || StringUtils.containsIgnoreCase(request.getDatasetTableField().getType(), "NCHAR"))
                                && !isCross
                                && StringUtils.equalsIgnoreCase(dsType, DatasourceConfiguration.DatasourceType.sqlServer.getType())) {
                            whereValue = toSqlServerNEndValue(value.get(0), backslashEscapes);
                        } else {
                            whereValue = toEndValue(value.get(0), backslashEscapes);
                        }
                    }
                } else if (StringUtils.containsIgnoreCase(request.getOperator(), "between")) {
                    if (request.getDatasetTableField().getDeType() == 1) {
                        if (request.getDatasetTableField().getDeExtractType() == 2
                                || request.getDatasetTableField().getDeExtractType() == 3
                                || request.getDatasetTableField().getDeExtractType() == 4) {
                            if (isCross) {
                                whereValue = String.format(SQLConstants.WHERE_VALUE_BETWEEN, sanitizeNumberLiteral(value.get(0)), sanitizeNumberLiteral(value.get(1)));
                            } else {
                                whereValue = String.format(SQLConstants.WHERE_BETWEEN, Utils.transLong2Str(Long.parseLong(value.get(0))), Utils.transLong2Str(Long.parseLong(value.get(1))));
                            }
                        } else {
                            if (isCross) {
                                whereName = String.format(SQLConstants.UNIX_TIMESTAMP, whereName);
                                whereValue = String.format(SQLConstants.WHERE_BETWEEN, Long.parseLong(value.get(0)), Long.parseLong(value.get(1)));
                            } else {
                                if (StringUtils.equalsIgnoreCase(request.getDatasetTableField().getType(), "date")) {
                                    whereValue = String.format(SQLConstants.WHERE_BETWEEN, Utils.transLong2StrShort(Long.parseLong(value.get(0))), Utils.transLong2StrShort(Long.parseLong(value.get(1))) + " 23:59:59");
                                } else {
                                    whereValue = String.format(SQLConstants.WHERE_BETWEEN, Utils.transLong2Str(Long.parseLong(value.get(0))), Utils.transLong2Str(Long.parseLong(value.get(1))));
                                }
                            }
                        }
                    } else if (request.getDatasetTableField().getDeType() == 2
                            || request.getDatasetTableField().getDeType() == 3
                            || request.getDatasetTableField().getDeType() == 4) {
                        whereValue = String.format(SQLConstants.WHERE_VALUE_BETWEEN, sanitizeNumberLiteral(value.get(0)), sanitizeNumberLiteral(value.get(1)));
                    } else {
                        whereValue = String.format(SQLConstants.WHERE_BETWEEN, sanitizeSqlLiteral(value.get(0), backslashEscapes), sanitizeSqlLiteral(value.get(1), backslashEscapes));
                    }
                } else {
                    // 过滤空数据
                    if (StringUtils.equals(value.get(0), SQLConstants.EMPTY_SIGN)) {
                        whereValue = String.format(SQLConstants.WHERE_VALUE_VALUE, "") + " or " + whereName + " is null ";
                    } else {
                        // tree的情况需额外处理
                        if (request.getIsTree()) {
                            List<DatasetTableFieldDTO> datasetTableFieldList = request.getDatasetTableFieldList();
                            boolean hasN = false;
                            for (DatasetTableFieldDTO dto : datasetTableFieldList) {
                                if ((StringUtils.containsIgnoreCase(dto.getType(), "NVARCHAR")
                                        || StringUtils.containsIgnoreCase(dto.getType(), "NCHAR"))
                                        && StringUtils.equalsIgnoreCase(dsType, DatasourceConfiguration.DatasourceType.sqlServer.getType())) {
                                    hasN = true;
                                    break;
                                }
                            }
                            if (hasN && !isCross) {
                                whereValue = String.format(SQLConstants.WHERE_VALUE_VALUE_CH, sanitizeSqlLiteral(value.get(0), backslashEscapes));
                            } else {
                                whereValue = String.format(SQLConstants.WHERE_VALUE_VALUE, sanitizeSqlLiteral(value.get(0), backslashEscapes));
                            }
                        } else {
                            if ((StringUtils.containsIgnoreCase(request.getDatasetTableField().getType(), "NVARCHAR")
                                    || StringUtils.containsIgnoreCase(request.getDatasetTableField().getType(), "NCHAR"))
                                    && !isCross
                                    && StringUtils.equalsIgnoreCase(dsType, DatasourceConfiguration.DatasourceType.sqlServer.getType())) {
                                whereValue = String.format(SQLConstants.WHERE_VALUE_VALUE_CH, sanitizeSqlLiteral(value.get(0), backslashEscapes));
                            } else {
                                if (request.getDatasetTableField().getDeType() == 2
                                        || request.getDatasetTableField().getDeType() == 3
                                        || request.getDatasetTableField().getDeType() == 4) {
                                    whereValue = String.format(SQLConstants.WHERE_NUMBER_VALUE, sanitizeNumberLiteral(value.get(0)));
                                } else {
                                    whereValue = String.format(SQLConstants.WHERE_VALUE_VALUE, sanitizeSqlLiteral(value.get(0), backslashEscapes));
                                }
                            }
                        }
                    }
                }
                predicateGroups.add(List.of("(" + whereName + " " + whereTerm + whereValue + ")"));
            }
            List<String> predicates = predicateGroups.stream()
                    .map(group -> group.size() == 1 ? group.getFirst() : "(" + String.join(" OR ", group) + ")")
                    .toList();
            meta.setExtWheres(predicates.isEmpty() ? null : "(" + String.join(" AND ", predicates) + ")");
        }
        meta.setExtWheresDialect(fieldsDialect);
    }

    /**
     * 对已按展示粒度分组的维度限定成员，保留空值与空字符串的区别
     */
    public static String dimensionMembers(String expression, ChartViewFieldDTO field, Set<String> members,
                                          boolean cross, Map<Long, DatasourceSchemaDTO> sources) {
        String type = sources.values().iterator().next().getType();
        boolean escapes = cross || !DatasourceConfiguration.DatasourceType.oracle.getType().equalsIgnoreCase(type);
        boolean unicode = !cross && DatasourceConfiguration.DatasourceType.sqlServer.getType().equalsIgnoreCase(type)
                && StringUtils.containsAnyIgnoreCase(field.getType(), "NVARCHAR", "NCHAR");
        boolean numeric = field.getDeType() == 2 || field.getDeType() == 3;
        List<String> clauses = new ArrayList<>();
        List<String> values = new ArrayList<>();
        for (String member : members) {
            if (member == null) {
                clauses.add(expression + " IS NULL");
                continue;
            }
            values.add(numeric ? sanitizeNumberLiteral(member)
                    : unicode ? toSqlServerNQuotedValue(member, escapes) : toQuotedValue(member, escapes));
            // 兼容单个 IN 最多接收 1000 项的数据源
            if (values.size() == 1000) {
                clauses.add(expression + " IN (" + String.join(",", values) + ")");
                values.clear();
            }
        }
        if (!values.isEmpty()) {
            clauses.add(expression + " IN (" + String.join(",", values) + ")");
        }
        return "(" + String.join(" OR ", clauses) + ")";
    }

    private static String renderTreePaths(List<List<String>> paths, List<DatasetTableFieldDTO> fields,
                                          List<String> fieldNames, boolean sqlServer, boolean backslashEscapes) {
        if (paths.isEmpty() || fieldNames.stream().anyMatch(StringUtils::isBlank)) {
            DEException.throwException("Invalid tree filter paths");
        }
        List<String> alternatives = new ArrayList<>();
        for (List<String> path : paths) {
            if (path == null || path.size() != fieldNames.size() || path.stream().anyMatch(StringUtils::isEmpty)) {
                DEException.throwException("Invalid tree filter path");
            }
            List<String> comparisons = new ArrayList<>();
            for (int i = 0; i < path.size(); i++) {
                comparisons.add(treePathComparison(fieldNames.get(i), fields.get(i), path.get(i), sqlServer, backslashEscapes));
            }
            alternatives.add("(" + String.join(" AND ", comparisons) + ")");
        }
        return "(" + String.join(" OR ", alternatives) + ")";
    }

    private static String treePathComparison(String fieldName, DatasetTableFieldDTO field, String value,
                                             boolean sqlServer, boolean backslashEscapes) {
        if (field.getDeType() == 2 || field.getDeType() == 3) {
            String number = value.trim();
            // A tree label may map to a numeric field whose values do not include that label.
            return NUMBER_PATTERN.matcher(number).matches() ? fieldName + " = " + number : "1 = 0";
        }
        boolean unicode = sqlServer && (StringUtils.containsIgnoreCase(field.getType(), "NVARCHAR")
                || StringUtils.containsIgnoreCase(field.getType(), "NCHAR"));
        String literal = unicode ? toSqlServerNQuotedValue(value, backslashEscapes) : toQuotedValue(value, backslashEscapes);
        return fieldName + " = " + literal;
    }

    private static String getValue(String term, String value, boolean backslashEscapes) {
        switch (term) {
            case "like":
                return toLikeValue(value, backslashEscapes);
            case "eq":
                return toQuotedValue(value, backslashEscapes);
        }
        return null;
    }

    private static String sanitizeSqlLiteral(String value, boolean backslashEscapes) {
        String normalized = StringUtils.defaultString(value);
        return Utils.transValue(normalized, backslashEscapes);
    }

    private static String toQuotedValue(String value, boolean backslashEscapes) {
        return "'" + sanitizeSqlLiteral(value, backslashEscapes) + "'";
    }

    private static String toLikeValue(String value, boolean backslashEscapes) {
        return "'%" + sanitizeSqlLiteral(value, backslashEscapes) + "%'";
    }

    private static String toStartValue(String value, boolean backslashEscapes) {
        return "'" + sanitizeSqlLiteral(value, backslashEscapes) + "%'";
    }

    private static String toEndValue(String value, boolean backslashEscapes) {
        return "'%" + sanitizeSqlLiteral(value, backslashEscapes) + "'";
    }

    private static String toSqlServerNQuotedValue(String value, boolean backslashEscapes) {
        return "'" + SQLConstants.MSSQL_N_PREFIX + sanitizeSqlLiteral(value, backslashEscapes) + "'";
    }

    private static String toSqlServerNLikeValue(String value, boolean backslashEscapes) {
        return "'" + SQLConstants.MSSQL_N_PREFIX + "%" + sanitizeSqlLiteral(value, backslashEscapes) + "%'";
    }

    private static String toSqlServerNStartValue(String value, boolean backslashEscapes) {
        return "'" + SQLConstants.MSSQL_N_PREFIX + sanitizeSqlLiteral(value, backslashEscapes) + "%'";
    }

    private static String toSqlServerNEndValue(String value, boolean backslashEscapes) {
        return "'" + SQLConstants.MSSQL_N_PREFIX + "%" + sanitizeSqlLiteral(value, backslashEscapes) + "'";
    }

    private static String sanitizeNumberLiteral(String value) {
        String normalized = StringUtils.trimToEmpty(value);
        if (!NUMBER_PATTERN.matcher(normalized).matches()) {
            DEException.throwException("Illegal number filter value");
        }
        return normalized;
    }

}

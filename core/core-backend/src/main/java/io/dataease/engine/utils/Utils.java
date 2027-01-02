package io.dataease.engine.utils;

import io.dataease.constant.SQLConstants;
import io.dataease.engine.calc.CalcFieldValidator;
import io.dataease.engine.constant.ExtFieldConstant;
import io.dataease.engine.func.FunctionConstant;
import io.dataease.engine.trans.Table2SQLObj;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.extensions.datasource.api.PluginManageApi;
import io.dataease.extensions.datasource.constant.SqlPlaceholderConstants;
import io.dataease.extensions.datasource.dto.*;
import io.dataease.extensions.datasource.model.SQLObj;
import io.dataease.extensions.datasource.vo.DatasourceConfiguration;
import io.dataease.extensions.datasource.vo.XpackPluginsDatasourceVO;
import io.dataease.i18n.Translator;
import io.dataease.utils.JsonUtil;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.util.CollectionUtils;

import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.function.BiConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public class Utils {
    private static final int MAX_CALC_DEPTH = 100;
    private static final Pattern FIELD_ALIAS = Pattern.compile("[\\p{L}\\p{M}\\p{N}_]+");
    private static final Pattern QUOTED_FIELD_ALIAS = Pattern.compile(FIELD_ALIAS.pattern() + "(?:(?: +| *- *)" + FIELD_ALIAS.pattern() + ")*");
    private static final Pattern CALC_PARAM_VALUE = Pattern.compile(
            "^-?\\d+(\\.\\d+)?([eE][+-]?\\d+)?$|^\\d{4}-\\d{2}-\\d{2}([ T]\\d{2}:\\d{2}(:\\d{2})?)?$");

    public static final List<Pattern> SQL_INJECTION_PATTERNS = Arrays.asList(
        Pattern.compile("[\\'\";`]"),
        Pattern.compile("--\\s*|#"),
        Pattern.compile("\\b(or|and|union|select|insert|delete|update|drop|alter|exec|xp_cmdshell)\\b", Pattern.CASE_INSENSITIVE),
        Pattern.compile("\\b\\d+\\s*=\\s*\\d+\\b", Pattern.CASE_INSENSITIVE),
        Pattern.compile("\\b1'\\s*=\\s*'1\\b", Pattern.CASE_INSENSITIVE)
    );

    // 类似 Arkhangel'sk、O'Brien 等包含引号的合法数据应允通过
    public static final List<Pattern> SQL_INJECTION_PATTERNS_FOR_VALUES =
        Arrays.asList(
            Pattern.compile("[\";`]"),
            Pattern.compile("--\\s*"),
            Pattern.compile(
                "\\b(or|and|union|select|insert|delete|update|drop|alter|exec|xp_cmdshell|xor|sleep|benchmark|if|substr)\\b",
                Pattern.CASE_INSENSITIVE),
            Pattern.compile("'\\s*(xor|or|and|union|select|insert|delete|update|drop|alter|exec|sleep|benchmark|if|substr)\\b",
                Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\b\\d+\\s*=\\s*\\d+\\b", Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\b1'\\s*=\\s*'1\\b", Pattern.CASE_INSENSITIVE));

    // 分组字段数值边界只允许数值字面量，避免黑名单绕过导致的 SQL 注入。
    private static final Pattern NUMERIC_GROUP_BOUND = Pattern.compile("^-?\\d+(\\.\\d+)?([eE][+-]?\\d+)?$");
    // 分组字段时间边界统一为 yyyy-MM-dd HH:mm:ss。
    private static final Pattern DATE_GROUP_BOUND = Pattern.compile("^\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}$");

    public static boolean joinSort(String sort) {
        return (StringUtils.equalsIgnoreCase(sort, "asc") || StringUtils.equalsIgnoreCase(sort, "desc"));
    }

    // Internal aliases only. Physical column names are matched against datasource metadata.
    public static void validateFieldAlias(String alias) {
        if (StringUtils.isNotEmpty(alias)) {
            validateFieldAlias(alias, QUOTED_FIELD_ALIAS);
        }
    }

    private static void validateFieldAlias(String alias, Pattern allowed) {
        if (StringUtils.isEmpty(alias) || alias.length() > 255 || !allowed.matcher(alias).matches()) {
            throw DEException.of(ErrorCategory.VALIDATION, "i18n_sql_invalid");
        }
    }

    public static String quoteFieldAlias(String alias, String prefix, String suffix) {
        // Legacy aliases with spaces or hyphens require identifier delimiters on both sides.
        boolean quoted = StringUtils.isNotBlank(prefix) && StringUtils.isNotBlank(suffix);
        validateFieldAlias(alias, quoted ? QUOTED_FIELD_ALIAS : FIELD_ALIAS);
        return prefix + alias + suffix;
    }

    // Enum and sort requests select an existing field. Its SQL definition belongs to the dataset.
    public static DatasetTableFieldDTO requireDatasetField(Long id, List<DatasetTableFieldDTO> fields) {
        int index = requireDatasetFieldIndex(id, fields);
        return fields.get(index);
    }

    public static int requireDatasetFieldIndex(Long id, List<DatasetTableFieldDTO> fields) {
        if (id != null && !CollectionUtils.isEmpty(fields)) {
            for (int i = 0; i < fields.size(); i++) {
                DatasetTableFieldDTO field = fields.get(i);
                if (field != null && id.equals(field.getId())) {
                    return i;
                }
            }
        }
        throw DEException.of(ErrorCategory.VALIDATION, "i18n_no_field");
    }

    // 解析计算字段
    public static String calcFieldRegex(DatasetTableFieldDTO chartField, SQLObj tableObj, List<DatasetTableFieldDTO> originFields, boolean isCross, Map<Long, DatasourceSchemaDTO> dsMap, Map<String, String> paramMap, PluginManageApi pluginManage) {
        try {
            int i = 0;
            DsTypeDTO datasourceType = null;
            if (dsMap != null && dsMap.entrySet().iterator().hasNext()) {
                Map.Entry<Long, DatasourceSchemaDTO> next = dsMap.entrySet().iterator().next();
                datasourceType = getDs(pluginManage, next.getValue().getType());
            }
            return buildCalcField(chartField, tableObj, originFields, i, isCross, datasourceType, paramMap, true, chartField.getOriginName());
        } catch (DEException e) {
            throw e;
        } catch (Exception e) {
            DEException.throwException(Translator.get("i18n_field_circular_ref"));
        }
        return null;
    }

    public static String calcSimpleFieldRegex(DatasetTableFieldDTO chartField, SQLObj tableObj, List<DatasetTableFieldDTO> originFields, boolean isCross, Map<Long, String> dsTypeMap, PluginManageApi pluginManage) {
        try {
            int i = 0;
            DsTypeDTO datasourceType = null;
            if (dsTypeMap != null && dsTypeMap.entrySet().iterator().hasNext()) {
                Map.Entry<Long, String> next = dsTypeMap.entrySet().iterator().next();
                datasourceType = getDs(pluginManage, next.getValue());
            }
            return buildCalcField(chartField, tableObj, originFields, i, isCross, datasourceType, null, true, chartField.getOriginName());
        } catch (DEException e) {
            throw e;
        } catch (Exception e) {
            DEException.throwException(Translator.get("i18n_field_circular_ref"));
        }
        return null;
    }

    // Validate a chart draft against the same fields and parameter owners as query expansion.
    // Visit each dependency once without expanding repeated references into a SQL string.
    public static Set<String> collectCalcArguments(DatasetTableFieldDTO candidate, List<DatasetTableFieldDTO> fields) {
        Map<String, DatasetTableFieldDTO> byId = new HashMap<>();
        for (var field : fields) byId.put(field.getId().toString(), field);
        byId.put(candidate.getId().toString(), candidate);
        var params = mergeParam(getParams(new ArrayList<>(byId.values())), null);
        Set<String> arguments = new HashSet<>();
        collectCalcArguments(candidate, byId, params, new HashSet<>(), new HashSet<>(), arguments);
        return arguments;
    }

    private static void collectCalcArguments(DatasetTableFieldDTO field, Map<String, DatasetTableFieldDTO> fields,
                                             Map<String, String> params, Set<Long> path, Set<Long> done, Set<String> arguments) {
        if (done.contains(field.getId())) return;
        if (path.size() >= MAX_CALC_DEPTH || !path.add(field.getId())) {
            DEException.throwException(Translator.get("i18n_field_circular_error"));
        }
        validateCalcParams(field.getParams());
        String expression = field.getOriginName();
        if (StringUtils.isBlank(expression)) DEException.throwException(Translator.get("i18n_sql_invalid"));
        validateCalcFieldExpression(field.getId(), expression, fields.values(), params, (owner, names) -> arguments.addAll(names));
        var matcher = CalcFieldValidator.BOUND_REFERENCE.matcher(expression);
        while (matcher.find()) {
            var dependency = fields.get(matcher.group(1));
            if (dependency != null && !Objects.equals(dependency.getExtField(), ExtFieldConstant.EXT_NORMAL)) {
                collectCalcArguments(dependency, fields, params, path, done, arguments);
            }
        }
        path.remove(field.getId());
        done.add(field.getId());
    }

    // Field lists only need an aggregate flag. Do not return executable SQL without a projection.
    public static boolean isAggregateCalcField(DatasetTableFieldDTO field, List<DatasetTableFieldDTO> fields) {
        if (!Objects.equals(field.getExtField(), ExtFieldConstant.EXT_CALC)) return false;
        SQLObj table = SQLObj.builder().tableAlias("").build();
        String expression = expandCalcField(field, table, fields, 0, true, null, mergeParam(getParams(fields), null),
                true, field.getOriginName(), (owner, names) -> {});
        for (String function : FunctionConstant.AGG_FUNC) {
            if (matchFunction(function, expression)) return true;
        }
        return false;
    }

    public static String buildCalcField(DatasetTableFieldDTO chartField, SQLObj tableObj, List<DatasetTableFieldDTO> originFields, int i, boolean isCross, DsTypeDTO datasourceType, Map<String, String> paramMap, boolean isFirst, String fieldExpression) throws Exception {
        return expandCalcField(chartField, tableObj, originFields, i, isCross, datasourceType, paramMap,
                isFirst, fieldExpression, (owner, names) -> Table2SQLObj.validateArguments(tableObj, owner, names));
    }

    private static String expandCalcField(DatasetTableFieldDTO chartField, SQLObj tableObj, List<DatasetTableFieldDTO> originFields,
                                          int i, boolean isCross, DsTypeDTO datasourceType, Map<String, String> paramMap,
                                          boolean isFirst, String fieldExpression, BiConsumer<Long, Set<String>> checkArguments) {
        try {
            i++;
            if (i > MAX_CALC_DEPTH) {
                DEException.throwException(Translator.get("i18n_field_circular_error"));
            }
            String originField = getCalcField(chartField, originFields, isFirst, fieldExpression);
            // Validate the actual stored formula, before substituting any SQL identifiers.
            if (isFirst) validateCalcFieldExpression(chartField.getId(), originField, originFields, paramMap, checkArguments);
            if (!CalcFieldValidator.BOUND_REFERENCE.matcher(originField).find()) {
                return originField;
            }
            // 替换参数：仅接受已声明的参数，按字面量替换并严格校验数值/日期格式。
            if (ObjectUtils.isNotEmpty(paramMap)) {
                for (Map.Entry<String, String> ele : paramMap.entrySet()) {
                    String value = validateCalcParamValue(ele.getValue());
                    // A negative value adjacent to subtraction must not form a SQL comment.
                    originField = originField.replace("[" + ele.getKey() + "]", value.startsWith("-") ? "(" + value + ")" : value);
                }
            }
            // 替换字段引用
            for (DatasetTableFieldDTO ele : originFields) {
                if (originField.contains("[" + ele.getId() + "]")) {
                    // 计算字段允许二次引用，这里递归查询完整引用链
                    if (Objects.equals(ele.getExtField(), ExtFieldConstant.EXT_NORMAL)) {
                        if (isCross) {
                            originField = originField.replace("[" + ele.getId() + "]", String.format(SQLConstants.FIELD_NAME, tableObj.getTableAlias(), ele.getDataeaseName()));
                        } else if ("es".equalsIgnoreCase(datasourceType.getType())) {
                            // The ES inner projection exports the index column name without a DataEase alias.
                            String column = ele.getOriginName().replace("\"", "\"\"");
                            originField = originField.replace("[" + ele.getId() + "]", "\"" + tableObj.getTableAlias() + "\".\"" + column + "\"");
                        } else {
                            originField = originField.replace("[" + ele.getId() + "]", datasourceType.getPrefix() + tableObj.getTableAlias() + datasourceType.getSuffix() + "." + quoteFieldAlias(ele.getDataeaseName(), datasourceType.getPrefix(), datasourceType.getSuffix()));
                        }
                    } else {
                        validateCalcFieldExpression(ele.getId(), ele.getOriginName(), originFields, paramMap, checkArguments);
                        originField = originField.replace("[" + ele.getId() + "]", "(" + ele.getOriginName() + ")");
                        originField = expandCalcField(chartField, tableObj, originFields, i, isCross, datasourceType,
                                paramMap, false, originField, checkArguments);
                    }
                }
            }
            return originField;
        } catch (DEException e) {
            throw e;
        } catch (Exception e) {
            DEException.throwException(Translator.get("i18n_field_circular_error"));
        }
        return null;
    }

    public static String getCalcField(DatasetTableFieldDTO ele, List<DatasetTableFieldDTO> originFields, boolean isFirst, String fieldExpression) {
        if (isFirst) {
            for (DatasetTableFieldDTO field : originFields) {
                if (Objects.equals(ele.getId(), field.getId())) {
                    return field.getOriginName();
                }
            }
            return "";
        } else {
            return fieldExpression;
        }
    }

    public static String getLogic(String logic) {
        if (logic != null) {
            switch (logic) {
                case "and":
                    return "AND";
                case "or":
                    return "OR";
            }
        }
        return "AND";
    }

    /**
     * 过滤树逻辑连接符白名单校验，仅允许 and/or，输出固定 SQL 关键字。
     * 防止 customFilter.logic 等外部输入被直接拼接进 SQL。
     */
    public static String transLogic(String logic) {
        if (StringUtils.isBlank(logic)) {
            return "AND";
        }
        switch (logic.trim().toLowerCase(Locale.ROOT)) {
            case "and":
                return "AND";
            case "or":
                return "OR";
            default:
                DEException.throwException("Illegal filter logic");
        }
        return "AND";
    }

    public static String transDateFormat(String dateStyle, String datePattern) {
        String split = "-";
        if (StringUtils.equalsIgnoreCase(datePattern, "date_sub")) {
            split = "-";
        } else if (StringUtils.equalsIgnoreCase(datePattern, "date_split")) {
            split = "/";
        } else {
            split = "-";
        }

        if (StringUtils.isEmpty(dateStyle)) {
            return "yyyy-MM-dd HH:mm:ss";
        }

        switch (dateStyle) {
            case "y":
                return "yyyy";
            case "y_Q":
                return "CONCAT(%s,'" + split + "',%s)";
            case "y_M":
                return "yyyy" + split + "MM";
            case "y_W":
                return "%Y" + split + "%u";
            case "y_M_d":
                return "yyyy" + split + "MM" + split + "dd";
            case "M_d":
                return "MM" + split + "dd";
            case "H_m_s":
                return "HH:mm:ss";
            case "y_M_d_H":
                return "yyyy" + split + "MM" + split + "dd" + " HH";
            case "y_M_d_H_m":
                return "yyyy" + split + "MM" + split + "dd" + " HH:mm";
            case "y_M_d_H_m_s":
                return "yyyy" + split + "MM" + split + "dd" + " HH:mm:ss";
            default:
                return "yyyy-MM-dd HH:mm:ss";
        }
    }

    public static String transFilterTerm(String term) {
        switch (term) {
            case "eq":
                return " = ";
            case "not_eq":
                return " <> ";
            case "lt":
                return " < ";
            case "le":
                return " <= ";
            case "gt":
                return " > ";
            case "ge":
                return " >= ";
            case "in":
                return " IN ";
            case "not in":
                return " NOT IN ";
            case "like":
            case "start_with":
            case "end_with":
                return " LIKE ";
            case "not like":
                return " NOT LIKE ";
            case "null":
                return " IS NULL ";
            case "not_null":
                return " IS NOT NULL ";
            case "empty":
                return " = ";
            case "not_empty":
                return " <> ";
            case "between":
                return " BETWEEN ";
            default:
                return "";
        }
    }

    public static void checkCircularReference(String originField, List<DatasetTableFieldDTO> fields) {
        originField = originField.replaceAll("[\\t\\n\\r]]", "");
        // 正则提取[xxx]
        String regex = "\\[(.*?)]";
        Pattern pattern = Pattern.compile(regex);
        Matcher matcher = pattern.matcher(originField);
        while (matcher.find()) {
            Set<String> ids = new HashSet<>();
            String id = matcher.group(1);
            for (DatasetTableFieldDTO ele : fields) {
                if (StringUtils.containsIgnoreCase(id, ele.getId() + "")) {
                    if (ids.contains(id)) {
                        DEException.throwException(Translator.get("i18n_field_circular_ref"));
                    }
                    ids.add(id);
                    if (Objects.equals(ele.getExtField(), ExtFieldConstant.EXT_CALC)) {
                        originField = originField.replaceAll("\\[" + ele.getId() + "]", ele.getOriginName());
                        checkField(ids, originField, fields);
                    }
                }
            }
        }
    }

    public static void checkField(Set<String> ids, String originField, List<DatasetTableFieldDTO> fields) {
        originField = originField.replaceAll("[\\t\\n\\r]]", "");
        // 正则提取[xxx]
        String regex = "\\[(.*?)]";
        Pattern pattern = Pattern.compile(regex);
        Matcher matcher = pattern.matcher(originField);
        while (matcher.find()) {
            String id = matcher.group(1);
            for (DatasetTableFieldDTO ele : fields) {
                if (StringUtils.containsIgnoreCase(id, ele.getId() + "")) {
                    if (ids.contains(id)) {
                        DEException.throwException(Translator.get("i18n_field_circular_ref"));
                    }
                    ids.add(id);
                    if (Objects.equals(ele.getExtField(), ExtFieldConstant.EXT_CALC)) {
                        originField = originField.replaceAll("\\[" + ele.getId() + "]", ele.getOriginName());
                        checkField(ids, originField, fields);
                    }
                }
            }
        }
    }

    public static boolean matchFunction(String func, String originField) {
        String pattern = func + "\\s*\\((.*?)\\)";
        Pattern r = Pattern.compile(pattern, Pattern.CASE_INSENSITIVE);
        Matcher m = r.matcher(originField.replaceAll("[\\t\\n\\r]", ""));
        while (m.find()) {
            return true;
        }
        return false;
    }

    public static boolean isNeedOrder(List<String> dsList) {
        String[] list = {"sqlServer", "db2", "impala", "doris"};
        List<String> strings = Arrays.asList(list);
        List<String> collect = strings.stream().filter(dsList::contains).collect(Collectors.toList());
        return ObjectUtils.isNotEmpty(collect);
    }

    public static boolean isCrossDs(Map<Long, DatasourceSchemaDTO> dsMap) {
        return dsMap.size() != 1;
    }

    public static String replaceSchemaAlias(String sql, Map<Long, DatasourceSchemaDTO> dsMap) {
        DatasourceSchemaDTO value = dsMap.entrySet().iterator().next().getValue();
        Map map = JsonUtil.parseObject(value.getConfiguration(), Map.class);
        if (ObjectUtils.isNotEmpty(map.get("schema"))) {
            return sql;
        }
        return sql.replaceAll(SqlPlaceholderConstants.KEYWORD_PREFIX_REGEX + value.getSchemaAlias() + SqlPlaceholderConstants.KEYWORD_SUFFIX_REGEX + "\\.", "");
    }

    public static long allDateFormat2Long(String value) {
        String split = "-";
        if (value != null && value.contains("/")) {
            split = "/";
        }
        try {
            SimpleDateFormat simpleDateFormat = new SimpleDateFormat("yyyy" + split + "MM" + split + "dd HH:mm:ss");
            return simpleDateFormat.parse(value).getTime();
        } catch (Exception e) {
        }
        try {
            SimpleDateFormat simpleDateFormat = new SimpleDateFormat("yyyy" + split + "MM" + split + "dd HH:mm");
            return simpleDateFormat.parse(value).getTime();
        } catch (Exception e) {
        }
        try {
            SimpleDateFormat simpleDateFormat = new SimpleDateFormat("yyyy" + split + "MM" + split + "dd HH");
            return simpleDateFormat.parse(value).getTime();
        } catch (Exception e) {
        }
        try {
            SimpleDateFormat simpleDateFormat = new SimpleDateFormat("HH:mm:ss");
            return simpleDateFormat.parse(value).getTime();
        } catch (Exception e) {
        }
        try {
            SimpleDateFormat simpleDateFormat = new SimpleDateFormat("yyyy" + split + "MM" + split + "dd");
            return simpleDateFormat.parse(value).getTime();
        } catch (Exception e) {
        }
        try {
            SimpleDateFormat simpleDateFormat = new SimpleDateFormat("yyyy" + split + "MM");
            return simpleDateFormat.parse(value).getTime();
        } catch (Exception e) {
        }
        try {
            SimpleDateFormat simpleDateFormat = new SimpleDateFormat("yyyy");
            return simpleDateFormat.parse(value).getTime();
        } catch (Exception e) {
        }
        return 0;
    }

    public static String parseTime(String time, String sourceFormat, String targetFormat) {
        if (StringUtils.equalsIgnoreCase(sourceFormat, targetFormat)) {
            String[] s = time.split(" ");
            if (s.length > 1) {
                time = s[1];
            } else {
                time = s[0];
            }
        }
        return time;
    }

    public static Map<String, Long> parseDateTimeValue(String value) {
        Map<String, Long> map = new LinkedHashMap<>();
        long startTime = 0;
        long endTime = 0;

        String split = "-";
        if (value != null && value.contains("/")) {
            split = "/";
        }
        try {
            SimpleDateFormat simpleDateFormat = new SimpleDateFormat("yyyy" + split + "MM" + split + "dd HH:mm:ss");
            startTime = simpleDateFormat.parse(value).getTime();
            endTime = startTime + 999;

            map.put("startTime", startTime);
            map.put("endTime", endTime);
            return map;
        } catch (Exception e) {
        }
        try {
            SimpleDateFormat simpleDateFormat = new SimpleDateFormat("yyyy" + split + "MM" + split + "dd HH:mm");
            startTime = simpleDateFormat.parse(value).getTime();
            endTime = startTime + (60 * 1000 - 1);

            map.put("startTime", startTime);
            map.put("endTime", endTime);
            return map;
        } catch (Exception e) {
        }
        try {
            SimpleDateFormat simpleDateFormat = new SimpleDateFormat("yyyy" + split + "MM" + split + "dd HH");
            startTime = simpleDateFormat.parse(value).getTime();
            endTime = startTime + (60 * 60 * 1000 - 1);

            map.put("startTime", startTime);
            map.put("endTime", endTime);
            return map;
        } catch (Exception e) {
        }
        try {
            SimpleDateFormat simpleDateFormat = new SimpleDateFormat("HH:mm:ss");
            startTime = simpleDateFormat.parse(value).getTime();
            endTime = startTime + 999;

            map.put("startTime", startTime);
            map.put("endTime", endTime);
            return map;
        } catch (Exception e) {
        }
        try {
            SimpleDateFormat simpleDateFormat = new SimpleDateFormat("yyyy" + split + "MM" + split + "dd");
            startTime = simpleDateFormat.parse(value).getTime();
            endTime = startTime + (24 * 60 * 60 * 1000 - 1);

            map.put("startTime", startTime);
            map.put("endTime", endTime);
            return map;
        } catch (Exception e) {
        }
        try {
            SimpleDateFormat simpleDateFormat = new SimpleDateFormat("yyyy" + split + "MM");
            Date parse = simpleDateFormat.parse(value);
            startTime = parse.getTime();
            Calendar calendar = Calendar.getInstance();
            calendar.setTime(parse);
            calendar.add(Calendar.MONTH, 1);
            endTime = calendar.getTime().getTime() - 1;

            map.put("startTime", startTime);
            map.put("endTime", endTime);
            return map;
        } catch (Exception e) {
        }
        try {
            SimpleDateFormat simpleDateFormat = new SimpleDateFormat("yyyy");
            Date parse = simpleDateFormat.parse(value);
            startTime = parse.getTime();
            Calendar calendar = Calendar.getInstance();
            calendar.setTime(parse);
            calendar.add(Calendar.YEAR, 1);
            endTime = calendar.getTime().getTime() - 1;

            map.put("startTime", startTime);
            map.put("endTime", endTime);
            return map;
        } catch (Exception e) {
        }

        map.put("startTime", startTime);
        map.put("endTime", endTime);
        return map;
    }

    public static String transLong2Str(Long ts) {
        Date date = new Date(ts);
        SimpleDateFormat simpleDateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        return simpleDateFormat.format(date);
    }

    public static String transLong2StrShort(Long ts) {
        Date date = new Date(ts);
        SimpleDateFormat simpleDateFormat = new SimpleDateFormat("yyyy-MM-dd");
        return simpleDateFormat.format(date);
    }

    public static List<CalParam> getParams(List<DatasetTableFieldDTO> list) {
        if (ObjectUtils.isEmpty(list)) return Collections.emptyList();
        List<CalParam> param = new ArrayList<>();
        for (DatasetTableFieldDTO dto : list) {
            if (Objects.equals(dto.getExtField(), ExtFieldConstant.EXT_CALC) && ObjectUtils.isNotEmpty(dto.getParams())) {
                param.addAll(dto.getParams());
            }
        }
        return param;
    }

    public static Map<String, String> mergeParam(List<CalParam> fieldParam, List<CalParam> chartParam) {
        Map<String, String> map = new HashMap<>();
        if (ObjectUtils.isNotEmpty(fieldParam)) {
            for (CalParam param : fieldParam) {
                if (param != null && StringUtils.isNotBlank(param.getId())) {
                    map.put(param.getId(), param.getValue());
                }
            }
        }
        if (ObjectUtils.isNotEmpty(chartParam) && !map.isEmpty()) {
            for (CalParam param : chartParam) {
                if (param != null && map.containsKey(param.getId())) {
                    map.put(param.getId(), param.getValue());
                }
            }
        }
        return map;
    }

    private static String validateCalcParamValue(String value) {
        if (!CALC_PARAM_VALUE.matcher(StringUtils.defaultString(value)).matches()) {
            DEException.throwException("Illegal calc param value");
        }
        // Dates keep their existing representation; numeric literals use a canonical form.
        if (value.matches("-?[0-9]+(\\.[0-9]+)?([eE][+-]?[0-9]+)?")) {
            try {
                return new BigDecimal(value).toString();
            } catch (NumberFormatException e) {
                DEException.throwException("Illegal calc param value");
            }
        }
        return value;
    }

    /**
     * 校验计算字段参数：参数 id 只允许数字（可带 params_ 前缀），值只允许数值或日期字面量。
     * 用于保存/校验入口在参数进入 SQL 前统一拦截。
     */
    public static void validateCalcParams(List<CalParam> params) {
        if (CollectionUtils.isEmpty(params)) {
            return;
        }
        for (CalParam param : params) {
            if (param == null || StringUtils.isBlank(param.getId())
                    || !param.getId().matches("(?:params_)?-?[0-9]{1,20}")) {
                DEException.throwException("Illegal calc param id");
            }
            validateCalcParamValue(param.getValue());
        }
    }

    /**
     * 构建期兜底校验：在公式展开进 SQL 前核对表达式边界、危险调用和引用范围，
     * 防止修复前已持久化的恶意 originName 继续被执行。
     */
    private static void validateCalcFieldExpression(Long ownerId, String expression, Collection<DatasetTableFieldDTO> originFields,
                                                    Map<String, String> paramMap, BiConsumer<Long, Set<String>> checkArguments) {
        if (StringUtils.isBlank(expression)) return;
        Set<String> fieldIds = new HashSet<>();
        Set<String> paramIds = new HashSet<>();
        // 参数值可由图表覆盖，但每层公式只能引用自己声明的参数。
        for (DatasetTableFieldDTO field : originFields) {
            fieldIds.add(String.valueOf(field.getId()));
            if (Objects.equals(ownerId, field.getId()) && paramMap != null && field.getParams() != null) {
                for (CalParam param : field.getParams()) {
                    if (param != null && param.getId() != null && paramMap.containsKey(param.getId())) paramIds.add(param.getId());
                }
            }
        }
        // 参数先于字段替换，碰到同名 ID 时不能把它当成可用的字段或参数。
        paramIds.removeAll(fieldIds);
        if (paramMap != null) fieldIds.removeAll(paramMap.keySet());
        checkArguments.accept(ownerId, CalcFieldValidator.validateAndCollectArguments(expression, fieldIds, paramIds));
    }

    private static DsTypeDTO getDs(PluginManageApi pluginManage, String type) {
        DsTypeDTO dto = new DsTypeDTO();
        try {
            DatasourceConfiguration.DatasourceType datasourceType = DatasourceConfiguration.DatasourceType.valueOf(type);
            dto.setType(type);
            dto.setName(datasourceType.getName());
            dto.setCatalog(datasourceType.getCatalog());
            dto.setPrefix(datasourceType.getPrefix());
            dto.setSuffix(datasourceType.getSuffix());
            return dto;
        } catch (Exception e) {
            List<XpackPluginsDatasourceVO> xpackPluginsDatasourceVOS = pluginManage.queryPluginDs();
            for (XpackPluginsDatasourceVO vo : xpackPluginsDatasourceVOS) {
                if (StringUtils.equalsIgnoreCase(vo.getType(), type)) {
                    dto.setType(type);
                    dto.setName(vo.getName());
                    dto.setCatalog(vo.getCategory());
                    dto.setPrefix(vo.getPrefix());
                    dto.setSuffix(vo.getSuffix());
                    return dto;
                }
            }
        }
        return null;
    }

    public static String transGroupFieldToSql(DatasetTableFieldDTO dto, List<DatasetTableFieldDTO> fields, boolean isCross, Map<Long, DatasourceSchemaDTO> dsMap, PluginManageApi pluginManage) {
        // 从fields里取最新的dto
        for (DatasetTableFieldDTO fieldDTO : fields) {
            if (Objects.equals(dto.getId(), fieldDTO.getId())) {
                dto.setGroupList(fieldDTO.getGroupList());
                dto.setOtherGroup(fieldDTO.getOtherGroup());
                break;
            }
        }
        // get origin field
        DatasetTableFieldDTO originField = null;
        for (DatasetTableFieldDTO ele : fields) {
            if (Objects.equals(ele.getId(), Long.valueOf(dto.getOriginName()))) {
                originField = ele;
                break;
            }
        }
        if (originField == null) {
            DEException.throwException("Field not exists");
        }

        DsTypeDTO datasourceType = null;
        if (dsMap != null && dsMap.entrySet().iterator().hasNext()) {
            Map.Entry<Long, DatasourceSchemaDTO> next = dsMap.entrySet().iterator().next();
            datasourceType = getDs(pluginManage, next.getValue().getType());
        }
        if (datasourceType == null) {
            DEException.throwException("Datasource not exists");
        }

        String fieldName;
        if (isCross) {
            fieldName = quoteFieldAlias(originField.getDataeaseName(), "", "");
        } else {
            fieldName = quoteFieldAlias(originField.getDataeaseName(), datasourceType.getPrefix(), datasourceType.getSuffix());
        }

        String nPrefix = "";
        if (!isCross && StringUtils.equalsIgnoreCase(datasourceType.getType(), "sqlServer")) {
            nPrefix = SQLConstants.MSSQL_N_PREFIX;
        }

        StringBuilder exp = new StringBuilder();
        exp.append(" (CASE ");
        if (originField.getDeType() == 0) {
            for (FieldGroupDTO fieldGroupDTO : dto.getGroupList()) {
                exp.append(" WHEN ");
                for (int i = 0; i < fieldGroupDTO.getText().size(); i++) {
                    String value = fieldGroupDTO.getText().get(i);
                    exp.append(fieldName).append(" = '").append(nPrefix).append(transValue(value)).append("'");
                    if (i < fieldGroupDTO.getText().size() - 1) {
                        exp.append(" OR ");
                    }
                }
                exp.append(" THEN '").append(nPrefix).append(transValue(fieldGroupDTO.getName())).append("'");
            }
        } else if (originField.getDeType() == 1) {
            for (FieldGroupDTO fieldGroupDTO : dto.getGroupList()) {
                validateDateGroupBound(fieldGroupDTO.getStartTime());
                validateDateGroupBound(fieldGroupDTO.getEndTime());

                exp.append(" WHEN ");
                if (StringUtils.equalsIgnoreCase(datasourceType.getType(), "oracle")) {
                    exp.append(fieldName).append(" >= ").append("TO_TIMESTAMP('").append(fieldGroupDTO.getStartTime()).append("', 'YYYY-MM-DD HH24:MI:SS')");
                } else {
                    exp.append(fieldName).append(" >= ").append("'").append(fieldGroupDTO.getStartTime()).append("'");
                }
                exp.append(" AND ");
                if (StringUtils.equalsIgnoreCase(datasourceType.getType(), "oracle")) {
                    exp.append(fieldName).append(" <= ").append("TO_TIMESTAMP('").append(fieldGroupDTO.getEndTime()).append("', 'YYYY-MM-DD HH24:MI:SS')");
                } else {
                    exp.append(fieldName).append(" <= ").append("'").append(fieldGroupDTO.getEndTime()).append("'");
                }
                exp.append(" THEN '").append(nPrefix).append(transValue(fieldGroupDTO.getName())).append("'");
            }
        } else if (originField.getDeType() == 2 || originField.getDeType() == 3 || originField.getDeType() == 4) {
            for (FieldGroupDTO fieldGroupDTO : dto.getGroupList()) {
                validateNumericGroupBound(fieldGroupDTO.getMin());
                validateNumericGroupBound(fieldGroupDTO.getMax());

                exp.append(" WHEN ");
                exp.append(fieldName).append(StringUtils.equalsIgnoreCase(fieldGroupDTO.getMinTerm(), "le") ? " >= " : " > ").append(fieldGroupDTO.getMin());
                exp.append(" AND ");
                exp.append(fieldName).append(StringUtils.equalsIgnoreCase(fieldGroupDTO.getMaxTerm(), "le") ? " <= " : " < ").append(fieldGroupDTO.getMax());
                exp.append(" THEN '").append(nPrefix).append(transValue(fieldGroupDTO.getName())).append("'");
            }
        }
        exp.append(" ELSE ").append("'").append(nPrefix).append(transValue(dto.getOtherGroup())).append("'").append(" END) ");
        return exp.toString();
    }

    public static String transValue(String value) {
        return transValue(value, true);
    }

    public static String transValue(String value, boolean backslashEscapes) {
        if (backslashEscapes) {
            return value.replace("\\", "\\\\").replace("'", "''").replace("\n", "\\n");
        }
        return value.replace("'", "''");
    }

    /**
     * 该方法检测 SQL 注入风险时不检测单引号
     * 类似 Arkhangel'sk、O'Brien 等包含引号的合法数据应允通过
     * 使用注意！！
     * 使用该方法，必须在后续调用 transValue 方法进行转义处理
     */
    public static void validateSqlInjectionRisk(String value) {
        String normalized = StringUtils.defaultString(value);
        if (StringUtils.isEmpty(normalized)) {
            return;
        }
        for (Pattern pattern : SQL_INJECTION_PATTERNS_FOR_VALUES) {
            if (pattern.matcher(normalized).find()) {
                DEException.throwException("Illegal value");
            }
        }
    }

    /**
     * 分组字段数值边界必须是数值字面量，直接拒绝任何非数值内容，
     * 避免黑名单校验被 CASE 表达式注入绕过。
     */
    private static void validateNumericGroupBound(String value) {
        String normalized = StringUtils.defaultString(value);
        if (StringUtils.isBlank(normalized) || !NUMERIC_GROUP_BOUND.matcher(normalized).matches()) {
            DEException.throwException("Illegal group bound value");
        }
    }

    /**
     * 分组字段时间边界必须是 yyyy-MM-dd HH:mm:ss，避免时间字符串中夹带 SQL 片段。
     */
    private static void validateDateGroupBound(String value) {
        String normalized = StringUtils.defaultString(value);
        if (StringUtils.isBlank(normalized) || !DATE_GROUP_BOUND.matcher(normalized).matches()) {
            DEException.throwException("Illegal group date bound value");
        }
    }

    // 校验自定义日期格式，仅允许日期格式相关字符（任意语言字母、数字、空白及常见分隔符），拒绝可造成 SQL 注入的字符
    public static boolean isValidDateFormat(String value) {
        String normalized = StringUtils.defaultString(value);
        if (StringUtils.isEmpty(normalized)) {
            return true;
        }
        return normalized.matches("[\\p{L}\\p{N}\\s%\\-/:._]+");
    }
}

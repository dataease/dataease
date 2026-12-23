package io.dataease.engine.utils;

import io.dataease.constant.SQLConstants;
import io.dataease.engine.calc.CalcFieldValidator;
import io.dataease.engine.constant.ExtFieldConstant;
import io.dataease.engine.func.FunctionConstant;
import io.dataease.exception.DEException;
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

import java.text.SimpleDateFormat;
import java.util.*;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public class Utils {
    private static final Pattern CALC_PARAM_VALUE = Pattern.compile(
            "^-?\\d+(\\.\\d+)?$|^\\d{4}-\\d{2}-\\d{2}([ T]\\d{2}:\\d{2}(:\\d{2})?)?$");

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

    // 解析计算字段
    public static String calcFieldRegex(DatasetTableFieldDTO chartField, SQLObj tableObj, List<DatasetTableFieldDTO> originFields, boolean isCross, Map<Long, DatasourceSchemaDTO> dsMap, Map<String, String> paramMap, PluginManageApi pluginManage) {
        try {
            int i = 0;
            DsTypeDTO datasourceType = null;
            if (dsMap != null && dsMap.entrySet().iterator().hasNext()) {
                Map.Entry<Long, DatasourceSchemaDTO> next = dsMap.entrySet().iterator().next();
                datasourceType = getDs(pluginManage, next.getValue().getType());
            }
            return expandCalcField(chartField, tableObj, originFields, i, isCross, datasourceType, paramMap, true,
                    chartField.getOriginName(), isDirectDoris(isCross, dsMap, datasourceType));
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
            return expandCalcField(chartField, tableObj, originFields, i, isCross, datasourceType, null, true,
                    chartField.getOriginName(), isDirectDoris(isCross, dsTypeMap, datasourceType));
        } catch (DEException e) {
            throw e;
        } catch (Exception e) {
            DEException.throwException(Translator.get("i18n_field_circular_ref"));
        }
        return null;
    }

    private static boolean isDirectDoris(boolean isCross, Map<Long, ?> sources, DsTypeDTO type) {
        return !isCross && sources != null && sources.size() == 1 && type != null && "doris".equalsIgnoreCase(type.getType());
    }

    public static String buildCalcField(DatasetTableFieldDTO chartField, SQLObj tableObj, List<DatasetTableFieldDTO> originFields, int i, boolean isCross, DsTypeDTO datasourceType, Map<String, String> paramMap, boolean isFirst, String fieldExpression) throws Exception {
        return expandCalcField(chartField, tableObj, originFields, i, isCross, datasourceType, paramMap, isFirst,
                fieldExpression, !isCross && datasourceType != null && "doris".equalsIgnoreCase(datasourceType.getType()));
    }

    private static String expandCalcField(DatasetTableFieldDTO chartField, SQLObj tableObj, List<DatasetTableFieldDTO> originFields,
                                          int i, boolean isCross, DsTypeDTO datasourceType, Map<String, String> paramMap,
                                          boolean isFirst, String fieldExpression, boolean directDoris) throws Exception {
        try {
            i++;
            if (i > 100) {
                DEException.throwException(Translator.get("i18n_field_circular_error"));
            }
            String originField = getCalcField(chartField, originFields, isFirst, fieldExpression);
            // Validate the actual stored formula, before substituting any SQL identifiers.
            if (isFirst) {
                originField = prepareCalcFieldExpression(chartField.getId(), originField, originFields, paramMap, directDoris);
            }
            // 正则提取[xxx]
            String regex = "\\[(.*?)]";
            Pattern pattern = Pattern.compile(regex);
            Matcher matcher = pattern.matcher(originField);
            Set<String> ids = new HashSet<>();
            while (matcher.find()) {
                String id = matcher.group(1);
                ids.add(id);
            }
            if (CollectionUtils.isEmpty(ids)) {
                return originField;
            }
            // 替换参数：仅接受已声明的参数，按字面量替换并严格校验数值/日期格式。
            if (ObjectUtils.isNotEmpty(paramMap)) {
                for (Map.Entry<String, String> ele : paramMap.entrySet()) {
                    validateCalcParamValue(ele.getValue());
                    String value = ele.getValue();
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
                            originField = originField.replace("[" + ele.getId() + "]", datasourceType.getPrefix() + tableObj.getTableAlias() + datasourceType.getSuffix() + "." + datasourceType.getPrefix() + ele.getDataeaseName() + datasourceType.getSuffix());
                        }
                    } else {
                        String nested = prepareCalcFieldExpression(ele.getId(), ele.getOriginName(), originFields, paramMap, directDoris);
                        originField = originField.replace("[" + ele.getId() + "]", "(" + nested + ")");
                        originField = expandCalcField(chartField, tableObj, originFields, i, isCross, datasourceType,
                                paramMap, false, originField, directDoris);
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

    // 只在当前字段列表内复用解析结果，不查数据源，不跨权限范围缓存。
    public static Predicate<DatasetTableFieldDTO> aggregateCalcFieldFilter(List<DatasetTableFieldDTO> fields) {
        var params = mergeParam(getParams(fields), null);
        Map<Long, Aggregation> checked = new HashMap<>();
        return field -> Objects.equals(field.getExtField(), ExtFieldConstant.EXT_CALC)
                && checkAggregation(field, fields, params, new HashSet<>(), checked).aggregate();
    }

    private record Aggregation(boolean aggregate, int depth) {}

    private static Aggregation checkAggregation(DatasetTableFieldDTO field, List<DatasetTableFieldDTO> fields,
                                                Map<String, String> params, Set<Long> path, Map<Long, Aggregation> checked) {
        // 命中已解析的子链时，仍须计算从当前根字段起的完整深度。
        Aggregation known = checked.get(field.getId());
        if (path.size() + (known == null ? 1 : known.depth()) > 100 || path.contains(field.getId())) {
            throw DEException.getException(Translator.get("i18n_field_circular_error"));
        }
        if (known != null) return known;
        String expression = field.getOriginName();
        if (expression == null) {
            throw DEException.getException(Translator.get("i18n_field_circular_error"));
        }
        if (expression.isBlank()) return new Aggregation(false, 1);
        path.add(field.getId());
        var scope = calcFieldScope(field.getId(), fields, params);
        var refs = CalcFieldValidator.referencesForAggregation(expression, scope.fieldIds(), scope.paramIds());
        if (expression.contains("[")) params.values().forEach(Utils::validateCalcParamValue);
        boolean aggregate = false;
        for (String func : FunctionConstant.AGG_FUNC) {
            if (matchFunction(func, expression)) {
                aggregate = true;
                break;
            }
        }
        // 即使已找到聚合函数，仍须检查其他引用的权限、参数及循环依赖。
        int depth = 1;
        for (DatasetTableFieldDTO nested : fields) {
            if (!refs.contains(String.valueOf(nested.getId()))
                    || Objects.equals(nested.getExtField(), ExtFieldConstant.EXT_NORMAL)) continue;
            Aggregation child = checkAggregation(nested, fields, params, path, checked);
            aggregate |= child.aggregate();
            depth = Math.max(depth, 1 + child.depth());
        }
        path.remove(field.getId());
        Aggregation result = new Aggregation(aggregate, depth);
        checked.put(field.getId(), result);
        return result;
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

    private static void validateCalcParamValue(String value) {
        if (!CALC_PARAM_VALUE.matcher(StringUtils.defaultString(value)).matches()) {
            DEException.throwException("Illegal calc param value");
        }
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
    private static String prepareCalcFieldExpression(Long ownerId, String expression, List<DatasetTableFieldDTO> originFields,
                                                     Map<String, String> paramMap, boolean directDoris) {
        if (StringUtils.isBlank(expression)) return expression;
        var scope = calcFieldScope(ownerId, originFields, paramMap);
        return CalcFieldValidator.prepare(expression, scope.fieldIds(), scope.paramIds(), directDoris);
    }

    private record CalcFieldScope(Set<String> fieldIds, Set<String> paramIds) {}

    private static CalcFieldScope calcFieldScope(Long ownerId, List<DatasetTableFieldDTO> originFields, Map<String, String> paramMap) {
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
        return new CalcFieldScope(fieldIds, paramIds);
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
            fieldName = originField.getDataeaseName();
        } else {
            fieldName = datasourceType.getPrefix() + originField.getDataeaseName() + datasourceType.getSuffix();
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

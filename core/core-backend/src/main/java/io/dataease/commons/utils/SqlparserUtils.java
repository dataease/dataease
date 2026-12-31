package io.dataease.commons.utils;

import com.fasterxml.jackson.core.type.TypeReference;
import io.dataease.api.permissions.user.vo.UserFormVO;
import io.dataease.api.permissions.variable.dto.SysVariableValueDto;
import io.dataease.api.permissions.variable.dto.SysVariableValueItem;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.extensions.datasource.api.PluginManageApi;
import io.dataease.extensions.datasource.dto.DatasourceSchemaDTO;
import io.dataease.extensions.datasource.dto.TableFieldWithValue;
import io.dataease.extensions.datasource.vo.DatasourceConfiguration;
import io.dataease.extensions.datasource.vo.XpackPluginsDatasourceVO;
import io.dataease.extensions.view.dto.SqlVariableDetails;
import io.dataease.i18n.Translator;
import io.dataease.license.utils.LicenseUtil;
import io.dataease.utils.JsonUtil;
import io.dataease.utils.LogUtil;
import net.sf.jsqlparser.expression.*;
import net.sf.jsqlparser.expression.operators.conditional.AndExpression;
import net.sf.jsqlparser.expression.operators.conditional.OrExpression;
import net.sf.jsqlparser.expression.operators.relational.*;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.select.*;
import net.sf.jsqlparser.util.deparser.ExpressionDeParser;
import org.apache.calcite.sql.*;
import org.apache.calcite.sql.parser.SqlParser;
import org.apache.calcite.sql.util.SqlShuttle;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.checkerframework.checker.nullness.qual.Nullable;

import java.math.BigDecimal;
import java.sql.Types;
import java.text.SimpleDateFormat;
import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static io.dataease.chart.manage.ChartDataManage.START_END_SEPARATOR;
import static org.apache.calcite.sql.SqlKind.*;

public class SqlparserUtils {
    /**
     * 仅保留兼容；内部变量解析改用 {@link #findVariableNames(String)} 线性扫描。
     */
    public static final String regex = "\\$\\{(.*?)\\}";
    public static final String regex2 = "\\$f2cde\\[(.{0,30}?)\\]";
    private static final String SubstitutedParams = "DATAEASE_PATAMS_BI";
    private static final String SysParamsSubstitutedParams = "DeSysParams_";
    private static final String PREPARED_BINDING_TOKEN_PREFIX = "DE_BIND_";
    private static final String SubstitutedSql = " 'DE-BI' = 'DE-BI' ";
    private boolean removeSysParams;
    private boolean parametersSkipped;
    private final boolean skipIncompletePredicates;
    boolean hasVariables = false;
    private UserFormVO userEntity;
    private final List<Map<String, String>> sysParams = new ArrayList<>();
    private final Map<String, TableFieldWithValue> preparedBindings = new LinkedHashMap<>();
    private int preparedBindingIndex;
    static final String DE_PARAM_OPEN = "$DE_PARAM{";
    private List<SqlVariableDetails> defaultsSqlVariableDetails = new ArrayList<>();

    public SqlparserUtils() { this(false); }

    public SqlparserUtils(boolean skipIncompletePredicates) {
        this.skipIncompletePredicates = skipIncompletePredicates;
    }

    public String handleVariableDefaultValue(String sql, String sqlVariableDetails, boolean isEdit, boolean isFromDataSet, List<SqlVariableDetails> parameters, boolean isCross, Map<Long, DatasourceSchemaDTO> dsMap, PluginManageApi pluginManage, UserFormVO userEntity) {
        return handleVariableDefaultValueWithPreparedParams(sql, sqlVariableDetails, isEdit, isFromDataSet, parameters, isCross, dsMap, pluginManage, userEntity).getSql();
    }

    public SqlVariableHandleResult handleVariableDefaultValueWithPreparedParams(String sql, String sqlVariableDetails, boolean isEdit, boolean isFromDataSet, List<SqlVariableDetails> parameters, boolean isCross, Map<Long, DatasourceSchemaDTO> dsMap, PluginManageApi pluginManage, UserFormVO userEntity) {
        if (StringUtils.isEmpty(sql)) {
            DEException.throwException(Translator.get("i18n_sql_not_empty"));
        }
        validateVariableNames(sql);
        if (!findBraceSegments(sql, DE_PARAM_OPEN).isEmpty()) {
            var parser = new DeSqlparserUtils();
            parser.skipIncompletePredicates = skipIncompletePredicates;
            return parser.handleVariableDefaultValueWithPreparedParams(sql, sqlVariableDetails, isEdit, isFromDataSet, parameters, isCross, dsMap, pluginManage, userEntity);
        }

        DatasourceSchemaDTO ds = dsMap.entrySet().iterator().next().getValue();
        this.userEntity = userEntity;
        this.preparedBindings.clear();
        this.preparedBindingIndex = 0;
        hasVariables = false;
        parametersSkipped = false;
        sql = sql.trim();
        if (sql.endsWith(";")) {
            sql = sql.substring(0, sql.length() - 1);
        }
        List<TableFieldWithValue> tableFieldWithValues = new ArrayList<>();
        defaultsSqlVariableDetails = new ArrayList<>();
        if (StringUtils.isNotEmpty(sqlVariableDetails)) {
            TypeReference<List<SqlVariableDetails>> listTypeReference = new TypeReference<List<SqlVariableDetails>>() {
            };
            defaultsSqlVariableDetails = JsonUtil.parseList(sqlVariableDetails, listTypeReference);
            List<DelimitedSegment> variableSegments = findVariableSegments(sql);
            StringBuilder sqlBuilder = new StringBuilder();
            int lastIndex = 0;
            for (DelimitedSegment segment : variableSegments) {
                if (segment.start() < lastIndex) {
                    continue;
                }
                String variableName = segment.content();
                QuotedLiteralContext quotedLiteralContext = findQuotedLiteralContext(sql, segment.start(), segment.end());
                int appendEnd = quotedLiteralContext == null ? segment.start() : quotedLiteralContext.start();
                if (appendEnd < lastIndex) {
                    continue;
                }
                sqlBuilder.append(sql, lastIndex, appendEnd);
                boolean replaced = false;
                PreparedSqlFragment preparedSqlFragment;
                if (quotedLiteralContext != null) {
                    preparedSqlFragment = buildPreparedSqlFragmentForQuotedLiteral(quotedLiteralContext, parameters, isEdit, isFromDataSet);
                    if (preparedSqlFragment != null) {
                        sqlBuilder.append(preparedSqlFragment.replacement());
                        lastIndex = quotedLiteralContext.end() + 1;
                        tableFieldWithValues.addAll(preparedSqlFragment.tableFieldWithValues());
                        replaced = true;
                    }
                } else {
                    boolean inOperator = isInExpression(sql, segment.start());
                    preparedSqlFragment = resolvePreparedSqlFragment(variableName, parameters, isEdit, isFromDataSet, inOperator);
                    if (preparedSqlFragment != null) {
                        sqlBuilder.append(preparedSqlFragment.replacement());
                        lastIndex = segment.end();
                        tableFieldWithValues.addAll(preparedSqlFragment.tableFieldWithValues());
                        replaced = true;
                    }
                }
                if (!replaced) {
                    if (quotedLiteralContext != null) {
                        sqlBuilder.append(sql, appendEnd, quotedLiteralContext.end() + 1);
                        lastIndex = quotedLiteralContext.end() + 1;
                    } else {
                        sqlBuilder.append(sql, segment.start(), segment.end());
                        lastIndex = segment.end();
                    }
                }
            }
            sqlBuilder.append(sql.substring(lastIndex));
            sql = sqlBuilder.toString();
        }

        try {
            this.removeSysParams = false;
            sql = removeVariables(sql, ds.getType());
            // replace keyword '`'
            if (!isCross) {
                Map.Entry<Long, DatasourceSchemaDTO> next = dsMap.entrySet().iterator().next();
                DatasourceSchemaDTO value = next.getValue();

                String prefix = "";
                String suffix = "";
                if (Arrays.stream(DatasourceConfiguration.DatasourceType.values()).map(DatasourceConfiguration.DatasourceType::getType).toList().contains(value.getType())) {
                    DatasourceConfiguration.DatasourceType datasourceType = DatasourceConfiguration.DatasourceType.valueOf(value.getType());
                    prefix = datasourceType.getPrefix();
                    suffix = datasourceType.getSuffix();
                } else {
                    if (LicenseUtil.licenseValid()) {
                        List<XpackPluginsDatasourceVO> xpackPluginsDatasourceVOS = pluginManage.queryPluginDs();
                        List<XpackPluginsDatasourceVO> list = xpackPluginsDatasourceVOS.stream().filter(ele -> StringUtils.equals(ele.getType(), value.getType())).toList();
                        if (ObjectUtils.isNotEmpty(list)) {
                            XpackPluginsDatasourceVO first = list.getFirst();
                            prefix = first.getPrefix();
                            suffix = first.getSuffix();
                        } else {
                            DEException.throwException("当前数据源插件不存在");
                        }
                    }
                }

                sql = replaceQuotedIdentifiers(sql, prefix, suffix);
            }
            this.removeSysParams = true;
            sql = removeVariables(sql, ds.getType());
        } catch (Exception e) {
            LogUtil.error(e);
        }
        return finalizePreparedSql(sql);
    }

    public static List<String> findVariableNames(String sql) {
        return findVariableSegments(sql).stream().map(DelimitedSegment::content).toList();
    }

    private static List<DelimitedSegment> findVariableSegments(String content) {
        return findBraceSegments(content, "${");
    }

    static List<DelimitedSegment> findBraceSegments(String content, String opening) {
        List<DelimitedSegment> segments = new ArrayList<>();
        if (content == null || content.isEmpty()) {
            return segments;
        }
        int searchFrom = 0;
        while (searchFrom < content.length()) {
            int start = content.indexOf(opening, searchFrom);
            if (start < 0) {
                break;
            }
            int end = -1;
            int index = start + opening.length();
            while (index < content.length()) {
                char current = content.charAt(index);
                if (current == '}') {
                    end = index;
                    break;
                }
                if (isRegexLineTerminator(current)) {
                    break;
                }
                index++;
            }
            if (end < 0) {
                if (index >= content.length()) {
                    break;
                }
                // 未闭合的占位符不会跨行匹配，直接跳过当前行，避免重复扫描。
                searchFrom = index + 1;
                continue;
            }
            segments.add(new DelimitedSegment(start, end + 1, content.substring(start + opening.length(), end)));
            searchFrom = end + 1;
        }
        return segments;
    }

    private static boolean isRegexLineTerminator(char c) {
        return c == '\n' || c == '\r' || c == '\u0085' || c == '\u2028' || c == '\u2029';
    }

    private static void validateVariableNames(String sql) {
        for (DelimitedSegment segment : findVariableSegments(sql)) {
            if (StringUtils.isBlank(segment.content())) {
                DEException.throwException(Translator.get("i18n_sql_variable_name_empty"));
            }
        }
    }

    static void validateParameterNames(String sql, String parameterPattern) {
        Matcher matcher = Pattern.compile(parameterPattern).matcher(sql);
        while (matcher.find()) {
            if (StringUtils.isBlank(matcher.group(1))) {
                DEException.throwException(Translator.get("i18n_sql_variable_name_empty"));
            }
        }
    }

    public static boolean isSystemVariableId(String paramId) {
        if (paramId == null) return false;
        if (Arrays.asList("sysParams.userId", "sysParams.userEmail", "sysParams.userName", "sysParams.userPhone", "sysParams.orgName").contains(paramId)) {
            return true;
        }
        boolean isLong = false;
        try {
            Long.valueOf(paramId);
            isLong = true;
        } catch (Exception e) {
            isLong = false;
        }
        if (paramId.length() >= 18 && isLong) {
            return true;
        }
        return false;
    }

    private String removeVariables(final String sql, String dsType) throws Exception {
        String tmpSql = sql.replaceAll("(?m)^\\s*$[\n\r]{0,}", "");
        List<DelimitedSegment> variableSegments = findVariableSegments(tmpSql);
        if (!variableSegments.isEmpty()) {
            hasVariables = true;
            StringBuilder builder = new StringBuilder(tmpSql.length());
            int lastIndex = 0;
            for (DelimitedSegment segment : variableSegments) {
                builder.append(tmpSql, lastIndex, segment.start()).append(SubstitutedParams);
                lastIndex = segment.end();
            }
            builder.append(tmpSql, lastIndex, tmpSql.length());
            tmpSql = builder.toString();
        }
        if (removeSysParams) {
            for (Map<String, String> sysParam : sysParams) {
                tmpSql = tmpSql.replace(sysParam.get("replace"), sysParam.get("origin"));
            }
            Pattern pattern = Pattern.compile(regex2);
            Matcher matcher = pattern.matcher(tmpSql);
            while (matcher.find()) {
                String paramId = matcher.group().substring(7, matcher.group().length() - 1);
                if (!isSystemVariableId(paramId)) {
                    continue;
                }
                hasVariables = true;
                tmpSql = tmpSql.replace(matcher.group(), SubstitutedParams);
            }
        } else {
            Pattern pattern = Pattern.compile(regex2);
            Matcher matcher = pattern.matcher(tmpSql);
            StringBuilder sysBuilder = new StringBuilder();
            int sysLastIndex = 0;
            while (matcher.find()) {
                if (matcher.start() < sysLastIndex) {
                    continue;
                }
                String paramId = matcher.group().substring(7, matcher.group().length() - 1);
                if (!isSystemVariableId(paramId)) {
                    continue;
                }
                QuotedLiteralContext quotedLiteralContext = findQuotedLiteralContext(tmpSql, matcher.start(), matcher.end());
                int appendEnd = quotedLiteralContext == null ? matcher.start() : quotedLiteralContext.start();
                if (appendEnd < sysLastIndex) {
                    continue;
                }
                sysBuilder.append(tmpSql, sysLastIndex, appendEnd);
                if (quotedLiteralContext != null) {
                    hasVariables = true;
                    PreparedSqlFragment preparedSqlFragment = buildPreparedSqlFragmentForQuotedSysLiteral(quotedLiteralContext);
                    if (preparedSqlFragment != null) {
                        sysBuilder.append(preparedSqlFragment.replacement());
                        sysLastIndex = quotedLiteralContext.end() + 1;
                    } else {
                        sysBuilder.append(tmpSql, appendEnd, quotedLiteralContext.end() + 1);
                        sysLastIndex = quotedLiteralContext.end() + 1;
                    }
                } else {
                    hasVariables = true;
                    String replacement = SysParamsSubstitutedParams + paramId;
                    sysBuilder.append(replacement);
                    sysLastIndex = matcher.end();
                    Map<String, String> sysParam = new HashMap<>();
                    sysParam.put("origin", matcher.group());
                    sysParam.put("replace", replacement);
                    sysParams.add(sysParam);
                }
            }
            if (sysLastIndex > 0) {
                sysBuilder.append(tmpSql.substring(sysLastIndex));
                tmpSql = sysBuilder.toString();
            }
        }
        if (!hasVariables && !sql.contains(SubstitutedParams)) {
            return sql;
        }
        Statement statement = CCJSqlParserUtil.parse(tmpSql);
        Select select = (Select) statement;
        if (CollectionUtils.isNotEmpty(select.getWithItemsList())) {
            for (Iterator<WithItem> iter = select.getWithItemsList().iterator(); iter.hasNext(); ) {
                WithItem withItem = iter.next();
                ParenthesedSelect parenthesizedSelect = (ParenthesedSelect) withItem.getSelect();
                parenthesizedSelect.setSelect((Select) CCJSqlParserUtil.parse(removeVariables(parenthesizedSelect.getSelect().toString(), dsType)));
            }
        }

        if (select.getSelectBody() instanceof PlainSelect) {
            return handlePlainSelect((PlainSelect) select.getSelectBody(), select, dsType);
        } else {
            StringBuilder result = new StringBuilder();
            SetOperationList setOperationList = (SetOperationList) select.getSelectBody();
            for (int i = 0; i < setOperationList.getSelects().size(); i++) {
                result.append(handlePlainSelect((PlainSelect) setOperationList.getSelects().get(i), null, dsType));
                if (i < setOperationList.getSelects().size() - 1) {
                    result.append(" ").append(setOperationList.getOperations().get(i).toString()).append(" ");
                }
            }
            return select.toString();
        }
    }

    private String handlePlainSelect(PlainSelect plainSelect, Select statementSelect, String dsType) throws Exception {
        handleSelectItems(plainSelect, dsType);
        handleFromItems(plainSelect, dsType);
        handleJoins(plainSelect, dsType);
        handleHaving(plainSelect);
        return handleWhere(plainSelect, statementSelect, dsType);
    }

    private void handleSelectItems(PlainSelect plainSelect, String dsType) throws Exception {
        List<SelectItem<?>> selectItems = new ArrayList<>();
        for (SelectItem selectItem : plainSelect.getSelectItems()) {
            try {
                if (selectItem.getExpression() instanceof ParenthesedSelect) {
                    ParenthesedSelect parenthesizedSelect = (ParenthesedSelect) selectItem.getExpression();
                    parenthesizedSelect.setSelect((Select) CCJSqlParserUtil.parse(removeVariables(((Select) selectItem.getExpression()).getPlainSelect().toString(), dsType)));
                    selectItem.setExpression(parenthesizedSelect);
                }
            } catch (Exception e) {
                LogUtil.error(e);
            }
            selectItems.add(selectItem);
        }
        plainSelect.setSelectItems(selectItems);
    }

    private void handleFromItems(PlainSelect plainSelect, String dsType) throws Exception {
        FromItem fromItem = plainSelect.getFromItem();
        if (fromItem instanceof ParenthesedSelect) {
            handleParenthesizedSelect(fromItem, dsType);
            plainSelect.setFromItem(fromItem);
        } else {
            if (fromItem instanceof ParenthesedFromItem) {
                fromItem = ((ParenthesedFromItem) fromItem).getFromItem();
                while (fromItem instanceof ParenthesedFromItem) {
                    fromItem = ((ParenthesedFromItem) fromItem).getFromItem();
                }
                handleParenthesizedSelect(fromItem, dsType);
            }
            plainSelect.setFromItem(fromItem);
        }
    }

    private void handleParenthesizedSelect(FromItem fromItem, String dsType) throws Exception {
        if (((ParenthesedSelect) fromItem).getSelect() instanceof SetOperationList) {
            StringBuilder result = new StringBuilder();
            SetOperationList setOperationList = (SetOperationList) ((ParenthesedSelect) fromItem).getSelect().getSelectBody();
            for (int i = 0; i < setOperationList.getSelects().size(); i++) {
                result.append(handlePlainSelect((PlainSelect) setOperationList.getSelects().get(i), null, dsType));
                if (i < setOperationList.getSelects().size() - 1) {
                    result.append(" ").append(setOperationList.getOperations().get(i).toString()).append(" ");
                }
            }
        } else {
            PlainSelect selectBody = ((ParenthesedSelect) fromItem).getSelect().getPlainSelect();
            Select subSelectTmp = (Select) CCJSqlParserUtil.parse(removeVariables(selectBody.toString(), dsType));
            ((ParenthesedSelect) fromItem).setSelect(subSelectTmp.getSelectBody());
            if (dsType.equals(DatasourceConfiguration.DatasourceType.oracle.getType())) {
                if (fromItem.getAlias() != null) {
                    fromItem.setAlias(new Alias(fromItem.getAlias().toString(), false));
                }
            } else {
                if (fromItem.getAlias() == null) {
                    throw new Exception("Failed to parse sql, Every derived table must have its own alias！");
                }
                fromItem.setAlias(new Alias(fromItem.getAlias().toString(), false));
            }
        }
    }

    private void handleJoins(PlainSelect plainSelect, String dsType) throws Exception {
        List<Join> joins = plainSelect.getJoins();
        if (joins != null) {
            List<Join> joinsList = new ArrayList<>();
            for (Join join : joins) {
                FromItem rightItem = join.getRightItem();
                Collection<Expression> exprs = join.getOnExpressions();
                Collection<Expression> exprs2 = new ArrayList<>();
                for (Expression expr : exprs) {
                    StringBuilder stringBuilder = new StringBuilder();
                    BinaryExpression binaryExpression = null;
                    try {
                        binaryExpression = (BinaryExpression) expr;
                    } catch (Exception e) {
                    }
                    if (binaryExpression != null) {
                        boolean hasSubBinaryExpression = binaryExpression instanceof AndExpression || binaryExpression instanceof OrExpression;
                        if (!hasSubBinaryExpression && !(binaryExpression.getLeftExpression() instanceof BinaryExpression) && !(binaryExpression.getLeftExpression() instanceof InExpression) && (hasVariable(binaryExpression.getLeftExpression().toString()) || hasVariable(binaryExpression.getRightExpression().toString()))) {
                            stringBuilder.append(handleSubstitutedSql(binaryExpression.toString()));
                        } else {
                            expr.accept(getExpressionDeParser(stringBuilder));
                        }
                    } else {
                        expr.accept(getExpressionDeParser(stringBuilder));
                    }
                    exprs2.add(CCJSqlParserUtil.parseCondExpression(stringBuilder.toString()));
                }
                join.setOnExpressions(exprs2);
                if (rightItem instanceof ParenthesedSelect) {
                    try {
                        PlainSelect selectBody = ((ParenthesedSelect) rightItem).getPlainSelect();
                        Select subSelectTmp = (Select) CCJSqlParserUtil.parse(removeVariables(selectBody.toString(), dsType));
                        PlainSelect subPlainSelect = ((PlainSelect) subSelectTmp.getSelectBody());
                        ((ParenthesedSelect) rightItem).setSelect(subPlainSelect);
                    } catch (Exception e) {
                        SetOperationList select = ((ParenthesedSelect) rightItem).getSetOperationList();
                        SetOperationList setOperationList = new SetOperationList();
                        setOperationList.setSelects(new ArrayList<>());
                        setOperationList.setOperations(select.getOperations());
                        for (Select selectSelect : select.getSelects()) {
                            Select subSelectTmp = (Select) CCJSqlParserUtil.parse(removeVariables(selectSelect.toString(), dsType));
                            setOperationList.getSelects().add(subSelectTmp);
                        }
                        ((ParenthesedSelect) rightItem).setSelect(setOperationList);
                    }
                    if (dsType.equals(DatasourceConfiguration.DatasourceType.oracle.getType())) {
                        rightItem.setAlias(new Alias(rightItem.getAlias().toString(), false));
                    } else {
                        if (rightItem.getAlias() == null) {
                            throw new Exception("Failed to parse sql, Every derived table must have its own alias！");
                        }
                        rightItem.setAlias(new Alias(rightItem.getAlias().toString(), false));
                    }
                    join.setRightItem(rightItem);
                }
                joinsList.add(join);
            }
            plainSelect.setJoins(joinsList);
        }
    }

    private void handleHaving(PlainSelect plainSelect) throws Exception {
        Expression expr = plainSelect.getHaving();
        if (expr == null) {
            return;
        }
        StringBuilder stringBuilder = new StringBuilder();
        BinaryExpression binaryExpression = null;
        try {
            binaryExpression = (BinaryExpression) expr;
        } catch (Exception e) {
        }
        if (binaryExpression != null) {
            boolean hasSubBinaryExpression = binaryExpression instanceof AndExpression || binaryExpression instanceof OrExpression;
            if (!hasSubBinaryExpression && !(binaryExpression.getLeftExpression() instanceof BinaryExpression) && !(binaryExpression.getLeftExpression() instanceof InExpression) && (hasVariable(binaryExpression.getLeftExpression().toString()) || hasVariable(binaryExpression.getRightExpression().toString()))) {
                stringBuilder.append(handleSubstitutedSql(binaryExpression.toString()));
            } else {
                expr.accept(getExpressionDeParser(stringBuilder));
            }
        } else {
            expr.accept(getExpressionDeParser(stringBuilder));
        }
        plainSelect.setHaving(CCJSqlParserUtil.parseCondExpression(stringBuilder.toString()));
    }

    private String handleWhere(PlainSelect plainSelect, Select statementSelect, String dsType) throws Exception {
        Expression expr = plainSelect.getWhere();
        if (expr == null) {
            return handleWith(plainSelect, statementSelect, dsType);
        }
        StringBuilder stringBuilder = new StringBuilder();
        BinaryExpression binaryExpression = null;
        try {
            binaryExpression = (BinaryExpression) expr;
        } catch (Exception e) {
        }
        if (binaryExpression != null) {
            boolean hasSubBinaryExpression = binaryExpression instanceof AndExpression || binaryExpression instanceof OrExpression;
            if (!hasSubBinaryExpression && !(binaryExpression.getLeftExpression() instanceof BinaryExpression) && !(binaryExpression.getLeftExpression() instanceof InExpression) && (hasVariable(binaryExpression.getLeftExpression().toString()) || hasVariable(binaryExpression.getRightExpression().toString()))) {
                stringBuilder.append(handleSubstitutedSql(binaryExpression.toString()));
            } else {
                expr.accept(getExpressionDeParser(stringBuilder));
            }
        } else {
            expr.accept(getExpressionDeParser(stringBuilder));
        }
        plainSelect.setWhere(CCJSqlParserUtil.parseCondExpression(stringBuilder.toString()));
        return handleWith(plainSelect, statementSelect, dsType);
    }

    private String handleWith(PlainSelect plainSelect, Select select, String dsType) throws Exception {
        if (select != null && CollectionUtils.isNotEmpty(select.getWithItemsList())) {
            for (Iterator<WithItem> iter = select.getWithItemsList().iterator(); iter.hasNext(); ) {
                WithItem withItem = iter.next();
                ParenthesedSelect parenthesizedSelect = (ParenthesedSelect) withItem.getSelect();
                parenthesizedSelect.setSelect((Select) CCJSqlParserUtil.parse(removeVariables(parenthesizedSelect.getSelect().toString(), dsType)));
            }
        }
        return plainSelect.toString();
    }

    private ExpressionDeParser getExpressionDeParser(StringBuilder stringBuilder) {
        ExpressionDeParser expressionDeParser = new ExpressionDeParser(null, stringBuilder) {
            @Override
            public void visit(Parenthesis parenthesis) {
                getBuffer().append("(");
                parenthesis.getExpression().accept(this);
                getBuffer().append(")");
            }

            @Override
            public void visit(OrExpression orExpression) {
                visitBinaryExpr(orExpression, "OR");
            }

            @Override
            public void visit(AndExpression andExpression) {
                visitBinaryExpr(andExpression, andExpression.isUseOperator() ? " && " : " AND ");
            }

            @Override
            public void visit(Between between) {
                if (hasVariable(between.getBetweenExpressionStart().toString()) || hasVariable(between.getBetweenExpressionEnd().toString())) {
                    getBuffer().append(handleSubstitutedSql(between.toString()));
                } else {
                    getBuffer().append(between.getLeftExpression()).append(" BETWEEN ").append(between.getBetweenExpressionStart()).append(" AND ").append(between.getBetweenExpressionEnd());
                }
            }

            @Override
            public void visit(MinorThan minorThan) {
                if (hasVariable(minorThan.getLeftExpression().toString()) || hasVariable(minorThan.getRightExpression().toString())) {
                    getBuffer().append(handleSubstitutedSql(minorThan.toString()));
                    return;
                }
                getBuffer().append(minorThan.getLeftExpression());
                getBuffer().append(" < ");
                getBuffer().append(minorThan.getRightExpression());
            }

            @Override
            public void visit(MinorThanEquals minorThan) {
                if (hasVariable(minorThan.getLeftExpression().toString()) || hasVariable(minorThan.getRightExpression().toString())) {
                    getBuffer().append(handleSubstitutedSql(minorThan.toString()));
                    return;
                }
                getBuffer().append(minorThan.getLeftExpression());
                getBuffer().append(" <= ");
                getBuffer().append(minorThan.getRightExpression());
            }

            @Override
            public void visit(GreaterThanEquals minorThan) {
                if (hasVariable(minorThan.getLeftExpression().toString()) || hasVariable(minorThan.getRightExpression().toString())) {
                    getBuffer().append(handleSubstitutedSql(minorThan.toString()));
                    return;
                }
                getBuffer().append(minorThan.getLeftExpression());
                getBuffer().append(" >= ");
                getBuffer().append(minorThan.getRightExpression());
            }

            @Override
            public void visit(GreaterThan greaterThan) {
                if (hasVariable(greaterThan.getLeftExpression().toString()) || hasVariable(greaterThan.getRightExpression().toString())) {
                    getBuffer().append(handleSubstitutedSql(greaterThan.toString()));
                    return;
                }
                getBuffer().append(greaterThan.getLeftExpression());
                getBuffer().append(" > ");
                getBuffer().append(greaterThan.getRightExpression());
            }

            @Override
            public void visit(ExpressionList expressionList) {
                for (Iterator<Expression> iter = expressionList.getExpressions().iterator(); iter.hasNext(); ) {
                    Expression expression = iter.next();
                    expression.accept(this);
                    if (iter.hasNext()) {
                        buffer.append(", ");
                    }
                }
            }

            @Override
            public void visit(LikeExpression likeExpression) {
                if (hasVariable(likeExpression.toString())) {
                    getBuffer().append(handleSubstitutedSql(likeExpression.toString()));
                    return;
                }
                visitBinaryExpression(likeExpression, (likeExpression.isNot() ? " NOT" : "") + (likeExpression.isCaseInsensitive() ? " ILIKE " : " LIKE "));
                if (likeExpression.getEscape() != null) {
                    buffer.append(" ESCAPE '").append(likeExpression.getEscape()).append('\'');
                }
            }

            @Override
            public void visit(InExpression inExpression) {
                if (inExpression.getRightExpression() != null && hasVariable(inExpression.getRightExpression().toString()) && !(inExpression.getRightExpression() instanceof ParenthesedSelect)) {
                    stringBuilder.append(handleSubstitutedSqlForIn(inExpression.toString()));
                    return;
                }
                inExpression.getLeftExpression().accept(this);
                if (inExpression.isNot()) {
                    getBuffer().append(" " + " NOT IN " + " ");
                } else {
                    getBuffer().append(" IN ");
                }
                if (inExpression.getRightExpression() != null && inExpression.getRightExpression() instanceof ParenthesedSelect) {
                    try {
                        ParenthesedSelect subSelect = (ParenthesedSelect) inExpression.getRightExpression();
                        Select select = (Select) CCJSqlParserUtil.parse(removeVariables(subSelect.getPlainSelect().toString(), ""));
                        subSelect.setSelect(select);
                        inExpression.setRightExpression(subSelect);
                    } catch (Exception e) {
                        LogUtil.error(e);
                    }
                    inExpression.getRightExpression().accept(this);
                }
                if (inExpression.getRightExpression() instanceof ParenthesedExpressionList) {
                    buffer.append(inExpression.getRightExpression());
                }
            }

            @Override
            public void visit(ParenthesedSelect subSelect) {
                StringBuilder stringBuilder = new StringBuilder();
                Expression in = ((PlainSelect) subSelect.getSelectBody()).getWhere();
                if (in instanceof BinaryExpression && hasVariable(in.toString())) {
                    stringBuilder.append(SubstitutedParams);
                } else {
                    in.accept(getExpressionDeParser(stringBuilder));
                }

                try {
                    Expression where = CCJSqlParserUtil.parseCondExpression(stringBuilder.toString());
                    ((PlainSelect) subSelect.getSelectBody()).setWhere(where);
                    getBuffer().append(subSelect.getSelectBody());
                } catch (Exception e) {
                    LogUtil.error(e);
                }
            }

            @Override
            public void visit(Select selectBody) {
                getBuffer().append(selectBody.toString());
            }


            private void visitBinaryExpr(BinaryExpression expr, String operator) {
                boolean hasSubBinaryExpression = false;
                if (expr.getLeftExpression() instanceof Parenthesis) {
                    try {
                        Parenthesis parenthesis = (Parenthesis) expr.getLeftExpression();
                        BinaryExpression leftBinaryExpression = (BinaryExpression) parenthesis.getExpression();
                        hasSubBinaryExpression = leftBinaryExpression instanceof AndExpression || leftBinaryExpression instanceof OrExpression;
                    } catch (Exception e) {
                        LogUtil.error(e);
                    }
                }
                if (expr.getLeftExpression() instanceof BinaryExpression) {
                    try {
                        BinaryExpression leftBinaryExpression = (BinaryExpression) expr.getLeftExpression();
                        hasSubBinaryExpression = leftBinaryExpression instanceof AndExpression || leftBinaryExpression instanceof OrExpression;
                    } catch (Exception e) {
                        LogUtil.error(e);
                    }
                }
                if ((expr.getLeftExpression() instanceof BinaryExpression || expr.getLeftExpression() instanceof Parenthesis) && !hasSubBinaryExpression && hasVariable(expr.getLeftExpression().toString())) {
                    getBuffer().append(handleSubstitutedSql(expr.getLeftExpression().toString()));
                } else {
                    expr.getLeftExpression().accept(this);
                }
                getBuffer().append(" " + operator + " ");
                hasSubBinaryExpression = false;
                if (expr.getRightExpression() instanceof Parenthesis) {
                    try {
                        Parenthesis parenthesis = (Parenthesis) expr.getRightExpression();
                        BinaryExpression rightBinaryExpression = (BinaryExpression) parenthesis.getExpression();
                        hasSubBinaryExpression = rightBinaryExpression instanceof AndExpression || rightBinaryExpression instanceof OrExpression;
                    } catch (Exception e) {
                        LogUtil.error("Failed parse sql", e);
                    }
                }
                if (expr.getRightExpression() instanceof BinaryExpression) {
                    try {
                        BinaryExpression rightBinaryExpression = (BinaryExpression) expr.getRightExpression();
                        hasSubBinaryExpression = rightBinaryExpression instanceof AndExpression || rightBinaryExpression instanceof OrExpression;
                    } catch (Exception e) {
                        LogUtil.error(e);
                    }
                }

                if ((expr.getRightExpression() instanceof Parenthesis || expr.getRightExpression() instanceof BinaryExpression || expr.getRightExpression() instanceof Function) && !hasSubBinaryExpression && hasVariable(expr.getRightExpression().toString())) {
                    getBuffer().append(handleSubstitutedSql(expr.getRightExpression().toString()));
                } else {
                    expr.getRightExpression().accept(this);
                }
            }
        };
        return expressionDeParser;
    }

    private boolean hasVariable(String sql) {
        return sql.contains(SubstitutedParams) || (!removeSysParams && sql.contains(SysParamsSubstitutedParams));
    }


    private void getDependencies(SqlNode sqlNode, Boolean fromOrJoin) {
        if (sqlNode == null) {
            return;
        }
        if (sqlNode.getKind() == JOIN) {
            SqlJoin sqlKind = (SqlJoin) sqlNode;

        } else if (sqlNode.getKind() == IDENTIFIER) {
        } else if (sqlNode.getKind() == AS) {
            SqlBasicCall sqlKind = (SqlBasicCall) sqlNode;
        } else if (sqlNode.getKind() == SELECT) {
            SqlSelect sqlKind = (SqlSelect) sqlNode;
            List<SqlNode> list = sqlKind.getSelectList().getList();
            for (SqlNode i : list) {
                getDependencies(i, false);
            }
            SqlNode from = sqlKind.getFrom().accept(getSqlShuttle());
            sqlKind.setFrom(from);
            if (sqlKind.getWhere() != null) {
                SqlNode newWhere = sqlKind.getWhere().accept(getSqlShuttle());
                sqlKind.setWhere(newWhere);
            }
        } else if (sqlNode.getKind() == ORDER_BY) {
            SqlOrderBy sqlKind = (SqlOrderBy) sqlNode;
            List<SqlNode> operandList = sqlKind.getOperandList();
            for (int i = 0; i < operandList.size(); i++) {
                getDependencies(operandList.get(i), false);
            }
        } else if (sqlNode.getKind() == UNION) {
            SqlBasicCall sqlKind = (SqlBasicCall) sqlNode;
            if (sqlKind.getOperandList().size() >= 2) {
                for (int i = 0; i < sqlKind.getOperandList().size(); i++) {
                    getDependencies(sqlKind.getOperandList().get(i), false);
                }
            }
        }
    }

    private SqlShuttle getSqlShuttle() {
        return new SqlShuttle() {

            @Override
            public @Nullable SqlNode visit(final SqlCall call) {
                CallCopyingArgHandler argHandler = new CallCopyingArgHandler(call, false);
                call.getOperator().acceptCall(this, call, false, argHandler);
                if (argHandler.result().toString().contains(SubstitutedParams)) {
                    SqlNode sqlNode1 = null;
                    try {
                        sqlNode1 = SqlParser.create(SubstitutedSql).parseExpression();
                    } catch (Exception e) {

                    }
                    return sqlNode1;
                }
                return argHandler.result();
            }
        };
    }

    private SqlVariableDetails findSqlVariableDetail(List<SqlVariableDetails> sqlVariableDetails, String variableName) {
        if (CollectionUtils.isEmpty(sqlVariableDetails)) {
            return null;
        }
        for (SqlVariableDetails sqlVariableDetail : sqlVariableDetails) {
            if (StringUtils.equalsIgnoreCase(variableName, sqlVariableDetail.getVariableName())) {
                return sqlVariableDetail;
            }
        }
        return null;
    }

    private PreparedSqlFragment resolvePreparedSqlFragment(String variableName, List<SqlVariableDetails> parameters, boolean isEdit, boolean isFromDataSet, boolean inOperator) {
        SqlVariableDetails filterParameter = findSqlVariableDetail(parameters, variableName);
        if (filterParameter != null) {
            return buildPreparedSqlFragment(filterParameter);
        }
        SqlVariableDetails defaultsSqlVariableDetail = findSqlVariableDetail(defaultsSqlVariableDetails, variableName);
        if (shouldUseDefaultValue(defaultsSqlVariableDetail, isEdit, isFromDataSet)) {
            return buildPreparedSqlFragmentForDefaultValue(defaultsSqlVariableDetail, inOperator);
        }
        return null;
    }

    private boolean shouldUseDefaultValue(SqlVariableDetails sqlVariableDetails, boolean isEdit, boolean isFromDataSet) {
        if (sqlVariableDetails == null || StringUtils.isEmpty(sqlVariableDetails.getDefaultValue())) {
            return false;
        }
        return isEdit || isFromDataSet && sqlVariableDetails.getDefaultValueScope() == SqlVariableDetails.DefaultValueScope.ALLSCOPE;
    }

    /**
     * 判断参数是否位于 IN (...) 右侧列表中，用于把默认值拆分为多值绑定。
     * 只检查当前变量最近的外层括号，避免同一变量在标量条件中被误判。
     */
    private boolean isInExpression(String sql, int tokenStart) {
        int parenStart = findEnclosingParenStart(sql, tokenStart);
        if (parenStart < 0) {
            return false;
        }
        int beforeParen = parenStart - 1;
        while (beforeParen >= 0 && Character.isWhitespace(sql.charAt(beforeParen))) {
            beforeParen--;
        }
        if (!endsWithWord(sql, beforeParen, "in")) {
            return false;
        }
        String listPrefix = sql.substring(parenStart + 1, tokenStart).trim();
        // IN 右侧是子查询时，参数不是列表项，不拆分默认值
        return !startsWithWord(listPrefix, "select") && !startsWithWord(listPrefix, "with");
    }

    private int findEnclosingParenStart(String sql, int tokenStart) {
        int depth = 0;
        for (int i = tokenStart - 1; i >= 0; i--) {
            char c = sql.charAt(i);
            if (c == ')') {
                depth++;
            } else if (c == '(') {
                if (depth == 0) {
                    return i;
                }
                depth--;
            }
        }
        return -1;
    }

    private boolean endsWithWord(String s, int end, String word) {
        int start = end - word.length() + 1;
        if (start < 0 || !s.regionMatches(true, start, word, 0, word.length())) {
            return false;
        }
        return start == 0 || (!Character.isLetterOrDigit(s.charAt(start - 1)) && s.charAt(start - 1) != '_');
    }

    private boolean startsWithWord(String s, String word) {
        if (StringUtils.isBlank(s) || !s.regionMatches(true, 0, word, 0, word.length())) {
            return false;
        }
        return s.length() == word.length() || !Character.isLetterOrDigit(s.charAt(word.length()));
    }

    private boolean isQuotedVariable(String sql, int start, int end) {
        return start > 0
                && end < sql.length()
                && sql.charAt(start - 1) == '\''
                && sql.charAt(end) == '\'';
    }

    private QuotedLiteralContext findQuotedLiteralContext(String sql, int start, int end) {
        int literalStart = -1;
        for (int i = 0; i < sql.length(); i++) {
            if (sql.charAt(i) != '\'') {
                continue;
            }
            if (literalStart < 0) {
                literalStart = i;
                continue;
            }
            if (i + 1 < sql.length() && sql.charAt(i + 1) == '\'') {
                i++;
                continue;
            }
            if (start > literalStart && end <= i) {
                return new QuotedLiteralContext(literalStart, i, sql.substring(literalStart + 1, i));
            }
            literalStart = -1;
        }
        return null;
    }

    private PreparedSqlFragment buildPreparedSqlFragmentForQuotedLiteral(QuotedLiteralContext quotedLiteralContext, List<SqlVariableDetails> parameters, boolean isEdit, boolean isFromDataSet) {
        List<LiteralSegment> literalSegments = parseLiteralSegments(quotedLiteralContext.content());
        if (literalSegments.size() == 1 && literalSegments.get(0).variable()) {
            return resolvePreparedSqlFragment(literalSegments.get(0).content(), parameters, isEdit, isFromDataSet, false);
        }
        StringBuilder preparedValueBuilder = new StringBuilder();
        boolean hasVariable = false;
        for (LiteralSegment literalSegment : literalSegments) {
            if (!literalSegment.variable()) {
                preparedValueBuilder.append(unescapeQuotedLiteralText(literalSegment.content()));
                continue;
            }
            hasVariable = true;
            String preparedValue = resolveQuotedLiteralVariableValue(literalSegment.content(), parameters, isEdit, isFromDataSet);
            if (preparedValue == null) {
                return null;
            }
            preparedValueBuilder.append(preparedValue);
        }
        if (!hasVariable) {
            return null;
        }
        TableFieldWithValue tableFieldWithValue = new TableFieldWithValue();
        tableFieldWithValue.setFiledName(firstVariableName(literalSegments));
        tableFieldWithValue.setType(Types.VARCHAR);
        tableFieldWithValue.setColumnTypeName("VARCHAR");
        tableFieldWithValue.setValue(preparedValueBuilder.toString());
        return buildPreparedSqlFragment(Collections.singletonList(tableFieldWithValue));
    }

    private String resolveQuotedLiteralVariableValue(String variableName, List<SqlVariableDetails> parameters, boolean isEdit, boolean isFromDataSet) {
        List<String> preparedValues = resolvePreparedValuesForQuotedLiteral(variableName, parameters, isEdit, isFromDataSet);
        if (CollectionUtils.isEmpty(preparedValues)) {
            return null;
        }
        if (preparedValues.size() != 1) {
            DEException.throwException("SQL模板字符串仅支持单值参数");
        }
        return preparedValues.get(0);
    }

    private List<String> resolvePreparedValuesForQuotedLiteral(String variableName, List<SqlVariableDetails> parameters, boolean isEdit, boolean isFromDataSet) {
        SqlVariableDetails filterParameter = findSqlVariableDetail(parameters, variableName);
        if (filterParameter != null) {
            return resolvePreparedValues(filterParameter);
        }
        SqlVariableDetails defaultsSqlVariableDetail = findSqlVariableDetail(defaultsSqlVariableDetails, variableName);
        if (!shouldUseDefaultValue(defaultsSqlVariableDetail, isEdit, isFromDataSet)) {
            return null;
        }
        SqlVariableDetails defaultValueDetail = new SqlVariableDetails();
        defaultValueDetail.setVariableName(defaultsSqlVariableDetail.getVariableName());
        defaultValueDetail.setType(defaultsSqlVariableDetail.getType());
        defaultValueDetail.setDeType(defaultsSqlVariableDetail.getDeType());
        defaultValueDetail.setId(defaultsSqlVariableDetail.getId());
        defaultValueDetail.setOperator(defaultsSqlVariableDetail.getOperator());
        defaultValueDetail.setValue(Collections.singletonList(defaultsSqlVariableDetail.getDefaultValue()));
        return resolvePreparedValues(defaultValueDetail);
    }

    private List<LiteralSegment> parseLiteralSegments(String literalContent) {
        List<LiteralSegment> literalSegments = new ArrayList<>();
        int lastIndex = 0;
        for (DelimitedSegment segment : findVariableSegments(literalContent)) {
            if (segment.start() > lastIndex) {
                literalSegments.add(new LiteralSegment(false, literalContent.substring(lastIndex, segment.start())));
            }
            literalSegments.add(new LiteralSegment(true, segment.content()));
            lastIndex = segment.end();
        }
        if (lastIndex < literalContent.length()) {
            literalSegments.add(new LiteralSegment(false, literalContent.substring(lastIndex)));
        }
        return literalSegments;
    }

    private PreparedSqlFragment buildPreparedSqlFragmentForQuotedSysLiteral(QuotedLiteralContext quotedLiteralContext) {
        List<LiteralSegment> literalSegments = parseSysLiteralSegments(quotedLiteralContext.content());
        if (literalSegments.isEmpty()) {
            return null;
        }
        if (literalSegments.size() == 1 && literalSegments.get(0).variable()) {
            return buildPreparedSysSqlFragment(literalSegments.get(0).content(), false);
        }
        StringBuilder preparedValueBuilder = new StringBuilder();
        boolean hasVariable = false;
        for (LiteralSegment literalSegment : literalSegments) {
            if (!literalSegment.variable()) {
                preparedValueBuilder.append(unescapeQuotedLiteralText(literalSegment.content()));
                continue;
            }
            if (!isSystemVariableId(literalSegment.content())) {
                return null;
            }
            hasVariable = true;
            String preparedValue = resolveQuotedSysLiteralVariableValue(literalSegment.content());
            if (preparedValue == null) {
                return null;
            }
            preparedValueBuilder.append(preparedValue);
        }
        if (!hasVariable) {
            return null;
        }
        TableFieldWithValue tableFieldWithValue = new TableFieldWithValue();
        tableFieldWithValue.setFiledName(firstVariableName(literalSegments));
        tableFieldWithValue.setType(Types.VARCHAR);
        tableFieldWithValue.setColumnTypeName("VARCHAR");
        tableFieldWithValue.setValue(preparedValueBuilder.toString());
        return buildPreparedSqlFragment(Collections.singletonList(tableFieldWithValue));
    }

    private String resolveQuotedSysLiteralVariableValue(String sysVariableId) {
        SysVariableBinding sysVariableBinding = resolveSysVariableBinding(sysVariableId, false);
        if (sysVariableBinding == null || CollectionUtils.isEmpty(sysVariableBinding.values())) {
            return null;
        }
        if (sysVariableBinding.values().size() != 1) {
            DEException.throwException("SQL模板字符串仅支持单值参数");
        }
        return sysVariableBinding.values().get(0);
    }

    private List<LiteralSegment> parseSysLiteralSegments(String literalContent) {
        List<LiteralSegment> literalSegments = new ArrayList<>();
        Matcher matcher = Pattern.compile(regex2).matcher(literalContent);
        int lastIndex = 0;
        while (matcher.find()) {
            if (matcher.start() > lastIndex) {
                literalSegments.add(new LiteralSegment(false, literalContent.substring(lastIndex, matcher.start())));
            }
            literalSegments.add(new LiteralSegment(true, matcher.group().substring(7, matcher.group().length() - 1)));
            lastIndex = matcher.end();
        }
        if (lastIndex < literalContent.length()) {
            literalSegments.add(new LiteralSegment(false, literalContent.substring(lastIndex)));
        }
        return literalSegments;
    }

    private String unescapeQuotedLiteralText(String text) {
        return StringUtils.replace(text, "''", "'");
    }

    private String firstVariableName(List<LiteralSegment> literalSegments) {
        for (LiteralSegment literalSegment : literalSegments) {
            if (literalSegment.variable()) {
                return literalSegment.content();
            }
        }
        return null;
    }

    private PreparedSqlFragment buildPreparedSqlFragment(SqlVariableDetails sqlVariableDetails) {
        List<TableFieldWithValue> values = new ArrayList<>();
        List<String> preparedValues = resolvePreparedValues(sqlVariableDetails);
        for (String preparedValue : preparedValues) {
            values.add(buildPreparedValue(sqlVariableDetails, preparedValue));
        }
        return buildPreparedSqlFragment(values);
    }

    private PreparedSqlFragment buildPreparedSqlFragmentForDefaultValue(SqlVariableDetails sqlVariableDetails, boolean inOperator) {
        SqlVariableDetails defaultValueDetail = new SqlVariableDetails();
        defaultValueDetail.setVariableName(sqlVariableDetails.getVariableName());
        defaultValueDetail.setType(sqlVariableDetails.getType());
        defaultValueDetail.setDeType(sqlVariableDetails.getDeType());
        defaultValueDetail.setId(sqlVariableDetails.getId());
        defaultValueDetail.setOperator(inOperator ? "in" : sqlVariableDetails.getOperator());
        defaultValueDetail.setValue(splitDefaultValue(sqlVariableDetails.getDefaultValue(), inOperator));
        return buildPreparedSqlFragment(defaultValueDetail);
    }

    private List<String> splitDefaultValue(String defaultValue, boolean inOperator) {
        if (!inOperator || StringUtils.isBlank(defaultValue)) {
            return Collections.singletonList(defaultValue);
        }
        return Arrays.stream(defaultValue.split(","))
                .map(String::trim)
                .map(this::stripQuotes)
                .filter(StringUtils::isNotBlank)
                .toList();
    }

    private String stripQuotes(String value) {
        if (value.length() >= 2) {
            char first = value.charAt(0);
            char last = value.charAt(value.length() - 1);
            if ((first == '\'' && last == '\'') || (first == '"' && last == '"')) {
                return value.substring(1, value.length() - 1);
            }
        }
        return value;
    }

    private List<String> resolvePreparedValues(SqlVariableDetails sqlVariableDetails) {
        if (StringUtils.equals(sqlVariableDetails.getOperator(), "in")) {
            if (sqlVariableDetails.getDeType() == 1) {
                SimpleDateFormat simpleDateFormat = dateParameterFormat(sqlVariableDetails);
                if (StringUtils.endsWith(sqlVariableDetails.getId(), START_END_SEPARATOR)) {
                    return Collections.singletonList(simpleDateFormat.format(new Date(Long.parseLong((String) sqlVariableDetails.getValue().get(1)))));
                }
                return Collections.singletonList(simpleDateFormat.format(new Date(Long.parseLong((String) sqlVariableDetails.getValue().get(0)))));
            }
            return CollectionUtils.isEmpty(sqlVariableDetails.getValue()) ? Collections.emptyList() : sqlVariableDetails.getValue();
        }
        if (StringUtils.equals(sqlVariableDetails.getOperator(), "between") || StringUtils.equals(sqlVariableDetails.getOperator(), "eq")) {
            if (sqlVariableDetails.getDeType() == 1) {
                SimpleDateFormat simpleDateFormat = dateParameterFormat(sqlVariableDetails);
                if (StringUtils.endsWith(sqlVariableDetails.getId(), START_END_SEPARATOR)) {
                    return Collections.singletonList(simpleDateFormat.format(new Date(Long.parseLong((String) sqlVariableDetails.getValue().get(1)))));
                }
                return Collections.singletonList(simpleDateFormat.format(new Date(Long.parseLong((String) sqlVariableDetails.getValue().get(0)))));
            }
            if (StringUtils.endsWith(sqlVariableDetails.getId(), START_END_SEPARATOR)) {
                return Collections.singletonList(sqlVariableDetails.getValue().get(1));
            }
            return Collections.singletonList(sqlVariableDetails.getValue().get(0));
        }
        return CollectionUtils.isEmpty(sqlVariableDetails.getValue()) ? Collections.emptyList() : Collections.singletonList(sqlVariableDetails.getValue().get(0));
    }

    /**
     * 按日期值来源时区恢复用户选择的日期，兼容未携带时区的旧请求
     */
    static SimpleDateFormat dateParameterFormat(SqlVariableDetails sqlVariableDetails) {
        SimpleDateFormat format = new SimpleDateFormat(sqlVariableDetails.getType().size() > 1
                ? sqlVariableDetails.getType().get(1).replace("DD", "dd").replace("YYYY", "yyyy") : "yyyy");
        if (StringUtils.isNotEmpty(sqlVariableDetails.getTimeZone())) {
            try {
                format.setTimeZone(TimeZone.getTimeZone(ZoneId.of(sqlVariableDetails.getTimeZone())));
            } catch (DateTimeException e) {
                throw DEException.of(ErrorCategory.VALIDATION, "i18n_error_invalid_parameter");
            }
        }
        return format;
    }

    public static int resolveDeType(SqlVariableDetails sqlVariableDetails) {
        if (sqlVariableDetails.getDeType() > 0) {
            return sqlVariableDetails.getDeType();
        }
        if (CollectionUtils.isEmpty(sqlVariableDetails.getType())) {
            return 0;
        }
        String typeLabel = sqlVariableDetails.getType().get(0).toUpperCase();
        switch (typeLabel) {
            case "TEXT":
                return 0;
            case "LONG":
                return 2;
            case "DOUBLE":
                return 3;
            default:
                if (typeLabel.startsWith("DATETIME")) {
                    return 1;
                }
                return 0;
        }
    }

    private TableFieldWithValue buildPreparedValue(SqlVariableDetails sqlVariableDetails, String value) {
        TableFieldWithValue tableFieldWithValue = new TableFieldWithValue();
        tableFieldWithValue.setFiledName(sqlVariableDetails.getVariableName());
        tableFieldWithValue.setTerm(sqlVariableDetails.getOperator());
        int deType = resolveDeType(sqlVariableDetails);
        tableFieldWithValue.setDeExtractType(deType);
        if (deType == 2) {
            try {
                tableFieldWithValue.setType(Types.BIGINT);
                tableFieldWithValue.setColumnTypeName("BIGINT");
                tableFieldWithValue.setValue(Long.parseLong(value));
                return tableFieldWithValue;
            } catch (NumberFormatException ignored) {
            }
        }
        if (deType == 3) {
            try {
                tableFieldWithValue.setType(Types.DECIMAL);
                tableFieldWithValue.setColumnTypeName("DECIMAL");
                tableFieldWithValue.setValue(new BigDecimal(value));
                return tableFieldWithValue;
            } catch (NumberFormatException ignored) {
            }
        }
        if (deType == 4) {
            if (StringUtils.equalsAnyIgnoreCase(value, "true", "false")) {
                tableFieldWithValue.setType(Types.BOOLEAN);
                tableFieldWithValue.setColumnTypeName("BOOLEAN");
                tableFieldWithValue.setValue(Boolean.parseBoolean(value));
            } else {
                tableFieldWithValue.setType(Types.INTEGER);
                tableFieldWithValue.setColumnTypeName("INTEGER");
                tableFieldWithValue.setValue(Integer.parseInt(value));
            }
            return tableFieldWithValue;
        }
        tableFieldWithValue.setType(Types.VARCHAR);
        tableFieldWithValue.setColumnTypeName("VARCHAR");
        tableFieldWithValue.setValue(value);
        return tableFieldWithValue;
    }

    private PreparedSqlFragment buildPreparedSqlFragment(List<TableFieldWithValue> tableFieldWithValues) {
        List<String> replacements = new ArrayList<>();
        for (TableFieldWithValue tableFieldWithValue : tableFieldWithValues) {
            replacements.add(registerPreparedBinding(tableFieldWithValue));
        }
        return new PreparedSqlFragment(String.join(",", replacements), tableFieldWithValues);
    }

    private String registerPreparedBinding(TableFieldWithValue tableFieldWithValue) {
        String token = PREPARED_BINDING_TOKEN_PREFIX + preparedBindingIndex++;
        preparedBindings.put(token, tableFieldWithValue);
        return "'" + token + "'";
    }

    private SqlVariableHandleResult finalizePreparedSql(String sql) {
        Pattern tokenPattern = Pattern.compile("'(" + PREPARED_BINDING_TOKEN_PREFIX + "\\d+)'");
        Matcher matcher = tokenPattern.matcher(sql);
        StringBuilder sqlBuilder = new StringBuilder();
        List<TableFieldWithValue> orderedBindings = new ArrayList<>();
        while (matcher.find()) {
            orderedBindings.add(preparedBindings.get(matcher.group(1)));
            matcher.appendReplacement(sqlBuilder, "?");
        }
        matcher.appendTail(sqlBuilder);
        SqlVariableHandleResult result = new SqlVariableHandleResult(sqlBuilder.toString());
        result.setTableFieldWithValues(orderedBindings);
        result.setParametersSkipped(parametersSkipped);
        return result;
    }

    private record PreparedSqlFragment(String replacement, List<TableFieldWithValue> tableFieldWithValues) {
    }

    private record QuotedLiteralContext(int start, int end, String content) {
    }

    private record LiteralSegment(boolean variable, String content) {
    }

    record DelimitedSegment(int start, int end, String content) {
    }

    // Match only the opening delimiter at the current position, never the body of a dollar quote.
    private static final Pattern DOLLAR_QUOTE_START =
            Pattern.compile("(?<![\\p{L}\\p{N}_$])\\$(?:[\\p{L}_][\\p{L}\\p{N}_]*+)?\\$");

    static String replaceQuotedIdentifiers(String sql, String prefix, String suffix) {
        if (sql.indexOf('`') < 0 || ("`".equals(prefix) && "`".equals(suffix))) return sql;
        boolean brackets = "[".equals(prefix);
        StringBuilder result = null;
        int copied = 0;
        Matcher dollar = null;
        Map<String, Integer> lastTags = null;
        for (int i = 0; i < sql.length(); i++) {
            char open = sql.charAt(i);
            if (open == '$') {
                if (dollar == null) dollar = DOLLAR_QUOTE_START.matcher(sql).useTransparentBounds(true);
                if (!dollar.region(i, sql.length()).lookingAt()) continue;
                String tag = dollar.group();
                if (lastTags != null && lastTags.getOrDefault(tag, -1) < dollar.end()) continue;
                int close = sql.indexOf(tag, dollar.end());
                if (close < 0) {
                    // Keep searching after an unmatched opener, without rescanning the tail for every tag.
                    lastTags = lastDollarTags(sql, dollar.end());
                } else {
                    i = close + tag.length() - 1;
                }
                continue;
            }
            if (open != '\'' && open != '"' && open != '`' && !(brackets && open == '[')) continue;
            int end = closingQuote(sql, i + 1, open == '[' ? ']' : open);
            if (end < 0) {
                if (open == '[') brackets = false; // No remaining unescaped closing bracket.
                continue;
            }
            if (open == '`') {
                if (result == null) result = new StringBuilder(sql.length());
                String name = sql.substring(i + 1, end).replace("``", "`");
                if (StringUtils.isNotEmpty(suffix)) name = name.replace(suffix, suffix + suffix);
                result.append(sql, copied, i).append(prefix).append(name).append(suffix);
                copied = end + 1;
            }
            i = end;
        }
        return result == null ? sql : result.append(sql, copied, sql.length()).toString();
    }

    private static int closingQuote(String sql, int from, char quote) {
        int end = sql.indexOf(quote, from);
        while (end >= 0 && end + 1 < sql.length() && sql.charAt(end + 1) == quote) {
            end = sql.indexOf(quote, end + 2);
        }
        return end;
    }

    private static Map<String, Integer> lastDollarTags(String sql, int from) {
        Map<String, Integer> last = new HashMap<>();
        int start = sql.indexOf('$', from);
        while (start >= 0) {
            int end = sql.indexOf('$', start + 1);
            if (end < 0) break;
            last.put(sql.substring(start, end + 1), start);
            start = end;
        }
        return last;
    }

    private String skipPredicate() {
        parametersSkipped = true;
        return SubstitutedSql;
    }

    private String handleSubstitutedSql(String sql) {
        if (sql.contains(SysParamsSubstitutedParams) && userEntity != null) {
            Matcher matcher = Pattern.compile(Pattern.quote(SysParamsSubstitutedParams) + "([A-Za-z0-9_.]+)").matcher(sql);
            StringBuffer sqlBuffer = new StringBuffer();
            while (matcher.find()) {
                PreparedSqlFragment preparedSqlFragment = buildPreparedSysSqlFragment(matcher.group(1), false);
                if (preparedSqlFragment == null) {
                    return skipPredicate();
                }
                matcher.appendReplacement(sqlBuffer, Matcher.quoteReplacement(preparedSqlFragment.replacement()));
            }
            matcher.appendTail(sqlBuffer);
            return sqlBuffer.toString();
        } else {
            return skipPredicate();
        }
    }


    private String handleSubstitutedSqlForIn(String sql) {
        if (sql.contains(SysParamsSubstitutedParams) && userEntity != null) {
            Matcher matcher = Pattern.compile(Pattern.quote(SysParamsSubstitutedParams) + "([A-Za-z0-9_.]+)").matcher(sql);
            StringBuffer sqlBuffer = new StringBuffer();
            while (matcher.find()) {
                PreparedSqlFragment preparedSqlFragment = buildPreparedSysSqlFragment(matcher.group(1), true);
                if (preparedSqlFragment == null) {
                    return skipPredicate();
                }
                matcher.appendReplacement(sqlBuffer, Matcher.quoteReplacement(preparedSqlFragment.replacement()));
            }
            matcher.appendTail(sqlBuffer);
            return sqlBuffer.toString();
        } else {
            return skipPredicate();
        }
    }

    private PreparedSqlFragment buildPreparedSysSqlFragment(String sysVariableId, boolean inOperator) {
        SysVariableBinding sysVariableBinding = resolveSysVariableBinding(sysVariableId, inOperator);
        if (sysVariableBinding == null || CollectionUtils.isEmpty(sysVariableBinding.values())) {
            return null;
        }
        List<TableFieldWithValue> values = new ArrayList<>();
        for (String value : sysVariableBinding.values()) {
            SqlVariableDetails sqlVariableDetails = new SqlVariableDetails();
            sqlVariableDetails.setVariableName(sysVariableId);
            sqlVariableDetails.setOperator(inOperator ? "in" : "eq");
            sqlVariableDetails.setDeType(sysVariableBinding.deType());
            values.add(buildPreparedValue(sqlVariableDetails, value));
        }
        return buildPreparedSqlFragment(values);
    }

    private SysVariableBinding resolveSysVariableBinding(String sysVariableId, boolean inOperator) {
        if (userEntity == null) {
            return null;
        }
        if (sysVariableId.equalsIgnoreCase("sysParams.userId")) {
            return buildSysVariableBinding(0, Collections.singletonList(userEntity.getAccount()));
        }
        if (sysVariableId.equalsIgnoreCase("sysParams.userEmail")) {
            return buildSysVariableBinding(0, Collections.singletonList(userEntity.getEmail()));
        }
        if (sysVariableId.equalsIgnoreCase("sysParams.userName")) {
            return buildSysVariableBinding(0, Collections.singletonList(Translator.get(userEntity.getName())));
        }
        if (sysVariableId.equalsIgnoreCase("sysParams.userPhone")) {
            return buildSysVariableBinding(0, Collections.singletonList(Translator.get(userEntity.getPhone())));
        }
        if (sysVariableId.equalsIgnoreCase("sysParams.orgName")) {
            if (StringUtils.isBlank(userEntity.getOrgName())) {
                return null;
            }
            return buildSysVariableBinding(0, Collections.singletonList(Translator.get(userEntity.getOrgName())));
        }
        if (CollectionUtils.isEmpty(userEntity.getVariables())) {
            return null;
        }
        for (SysVariableValueItem variable : userEntity.getVariables()) {
            if (!variable.isValid() || !sysVariableId.equalsIgnoreCase(String.valueOf(variable.getVariableId()))) {
                continue;
            }
            if (variable.getSysVariableDto().getType().equalsIgnoreCase("text")) {
                List<String> values = new ArrayList<>();
                for (SysVariableValueDto sysVariableValueDto : variable.getValueList()) {
                    if (variable.getVariableValueIds().contains(sysVariableValueDto.getId().toString())) {
                        values.add(sysVariableValueDto.getValue());
                        if (!inOperator) {
                            break;
                        }
                    }
                }
                return buildSysVariableBinding(0, values);
            }
            int deType = variable.getSysVariableDto().getType().equalsIgnoreCase("num") ? 2 : 1;
            return buildSysVariableBinding(deType, Collections.singletonList(variable.getVariableValue()));
        }
        return null;
    }

    private SysVariableBinding buildSysVariableBinding(int deType, List<String> values) {
        List<String> validValues = values == null ? Collections.emptyList() : values.stream().filter(StringUtils::isNotEmpty).toList();
        if (CollectionUtils.isEmpty(validValues)) {
            return null;
        }
        return new SysVariableBinding(deType, validValues);
    }

    private record SysVariableBinding(int deType, List<String> values) {
    }
}

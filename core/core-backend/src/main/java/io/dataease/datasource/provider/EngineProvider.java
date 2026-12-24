package io.dataease.datasource.provider;

import io.dataease.datasource.dao.auto.entity.CoreDeEngine;
import io.dataease.datasource.request.EngineRequest;
import io.dataease.datasource.server.DatasourceServer;
import io.dataease.exception.DEException;
import io.dataease.extensions.datasource.dto.TableField;
import org.apache.commons.lang3.StringUtils;

import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

import static io.dataease.engine.utils.Utils.SQL_INJECTION_PATTERNS;

/**
 * @Author gin
 * @Date 2021/5/17 4:19 下午
 */
public abstract class EngineProvider {
    private static final Pattern ILLEGAL_IDENTIFIER_CHAR = Pattern.compile("[\\u0000-\\u001f\"'`\\[\\];\\\\]");
    private static final int MAX_IDENTIFIER_LENGTH = 64;
    private static final Pattern NUMERIC_LENGTH_PATTERN = Pattern.compile("\\d+");
    private static final int MAX_FIELD_LENGTH = 65535;

    public static boolean isValidIdentifier(String value) {
        return StringUtils.isNotBlank(value) && value.length() <= MAX_IDENTIFIER_LENGTH
                && !ILLEGAL_IDENTIFIER_CHAR.matcher(value).find();
    }

    protected static void validateIdentifier(String raw) {
        if (!isValidIdentifier(raw)) {
            DEException.throwException("Illegal identifier: " + raw);
        }
    }

    protected static String validateLength(String raw) {
        String value = StringUtils.defaultString(raw);
        if (StringUtils.isBlank(value) || !NUMERIC_LENGTH_PATTERN.matcher(value).matches()) {
            DEException.throwException("Illegal field length: " + raw);
        }
        int length;
        try {
            length = Integer.parseInt(value);
        } catch (NumberFormatException e) {
            DEException.throwException("Illegal field length: " + raw);
            return null;
        }
        if (length < 1 || length > MAX_FIELD_LENGTH) {
            DEException.throwException("Illegal field length: " + raw);
        }
        return value;
    }

    protected static String quoteIdentifier(String raw, char quoteChar) {
        validateIdentifier(raw);
        String quote = String.valueOf(quoteChar);
        return quote + StringUtils.defaultString(raw) + quote;
    }

    /** 标准 SQL 文本字面量：单引号写成 ''，不使用反斜杠转义。 */
    protected static String quoteTextLiteral(String value) {
        return "'" + StringUtils.defaultString(value).replace("'", "''") + "'";
    }

    /** SQL Server Unicode 文本字面量。 */
    protected static String quoteUnicodeTextLiteral(String value) {
        return "N" + quoteTextLiteral(value);
    }

    private static final Pattern INTEGER_LITERAL = Pattern.compile("^-?\\d+$");
    private static final Pattern DECIMAL_LITERAL = Pattern.compile("^-?\\d+(\\.\\d+)?([eE][+-]?\\d+)?$");
    private static final Pattern BOOLEAN_LITERAL = Pattern.compile("^(?i)(0|1|true|false)$");

    /** 数值/布尔列不加引号，必须先通过格式校验，非法值直接拒绝。 */
    protected static String numericLiteral(String value, TableField field) {
        Integer deExtractType = field.getDeExtractType();
        boolean valid;
        if (Integer.valueOf(4).equals(deExtractType)) {
            valid = BOOLEAN_LITERAL.matcher(value).matches();
        } else if (Integer.valueOf(3).equals(deExtractType)) {
            valid = DECIMAL_LITERAL.matcher(value).matches();
        } else {
            valid = INTEGER_LITERAL.matcher(value).matches();
        }
        if (!valid) {
            DEException.throwException("Illegal numeric value for field: " + field.getName());
        }
        return value;
    }

    public abstract String createView(String name, String viewSQL);

    public abstract String dropTable(String name, CoreDeEngine engine);

    public abstract boolean needCheckExistTable();

    public abstract String dropView(String name);

    public abstract String replaceTable(String name, CoreDeEngine engine);

    /** 换表的一步；inverse 为空表示该步无法补偿。 */
    public record TableSwitchStep(String forward, String inverse) { }

    /**
     * 返回按顺序执行的换表步骤。默认返回空，调用方回退到 {@link #replaceTable(String, CoreDeEngine)} 的旧路径。
     * 步骤中不应包含对旧表数据的不可逆 DROP；旧表在切换提交成功后由调用方延迟清理。
     */
    public List<TableSwitchStep> switchSteps(String name, CoreDeEngine engine) {
        return Collections.emptyList();
    }

    /**
     * 该方言的 DDL 是否能随 JDBC 事务一起回滚。H2 的 DDL 隐式提交、MySQL/Oracle/DM/StarRocks 同理，
     * rollback 不能撤销已执行的换表步骤，需要在回滚后按 inverse 补偿；PostgreSQL/SQL Server 等
     * 支持事务性 DDL，回滚成功后不应重复补偿。
     */
    public boolean transactionalDdl() {
        return false;
    }

    /** 换表失败后的补偿 SQL；返回 null 表示该方言不提供自动恢复。 */
    public String restoreTable(String name, CoreDeEngine engine) {
        return null;
    }

    public abstract String createTableSql(String name, List<TableField> tableFields, CoreDeEngine engine);

    public abstract String insertSql(String dsType, String tableName, DatasourceServer.UpdateType extractType, List<String[]> dataList, int page, int pageNumber, List<TableField> tableFields, CoreDeEngine engine);

    public static void validateSqlInjectionRisk(String value) {
        String normalized = StringUtils.defaultString(value);
        if (StringUtils.isEmpty(normalized)) {
            return;
        }
        for (Pattern pattern : SQL_INJECTION_PATTERNS) {
            if (pattern.matcher(normalized).find()) {
                DEException.throwException("Illegal table name");
            }
        }
    }
}

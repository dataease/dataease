package io.dataease.engine.utils;

import net.sf.jsqlparser.expression.Function;
import net.sf.jsqlparser.expression.NextValExpression;
import net.sf.jsqlparser.parser.CCJSqlParserConstants;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.parser.SimpleNode;
import net.sf.jsqlparser.schema.Column;

import java.util.Locale;
import java.util.Set;

/** Shared execution boundary for dataset SQL and calculated expressions. */
public final class SqlExpressionGuard {
    private SqlExpressionGuard() {}

    // JSqlParser does not recognize Calcite FLOOR(... TO unit). Only adapt the structural check.
    public static String forScopeParser(String sql) {
        StringBuilder result = null;
        int copied = 0;
        // Each backward scan stops before the previous ')' so the total work is linear.
        for (int close = sql.indexOf(')'); close >= 0; close = sql.indexOf(')', close + 1)) {
            int unitEnd = skipWhitespaceBefore(sql, close);
            int unitStart = unitEnd;
            while (unitStart > 0 && isUnitChar(sql.charAt(unitStart - 1))) unitStart--;
            if (unitStart == unitEnd) continue;

            int toEnd = skipWhitespaceBefore(sql, unitStart);
            if (toEnd == unitStart || toEnd < 3 || !sql.regionMatches(true, toEnd - 2, "TO", 0, 2)) continue;
            int start = skipWhitespaceBefore(sql, toEnd - 2);
            if (start == toEnd - 2) continue;

            if (result == null) result = new StringBuilder(sql.length());
            result.append(sql, copied, start);
            copied = close;
        }
        return result == null ? sql : result.append(sql, copied, sql.length()).toString();
    }

    private static int skipWhitespaceBefore(String sql, int end) {
        while (end > 0) {
            char c = sql.charAt(end - 1);
            if (c != ' ' && (c < '\t' || c > '\r')) break;
            end--;
        }
        return end;
    }

    private static boolean isUnitChar(char c) {
        return c == '_' || (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
    }

    /**
     * 已知危险/敏感函数黑名单。解析器只允许无 schema 限定的单标识符函数名，
     * 因此这里覆盖常见关系型数据库可通过单标识符触发的读文件、延时、锁等待、
     * 命令执行与诊断写入类函数。新增数据源时需评估补充。
     */
    private static final Set<String> DANGEROUS_FUNCTIONS = Set.of(
            // MySQL / MariaDB
            "SLEEP", "BENCHMARK", "LOAD_FILE", "EXTRACTVALUE", "UPDATEXML",
            "GET_LOCK", "RELEASE_LOCK", "IS_FREE_LOCK", "IS_USED_LOCK", "MASTER_POS_WAIT",
            "WAIT_FOR_EXECUTED_GTID_SET", "WAIT_UNTIL_SQL_THREAD_AFTER_GTIDS",
            // PostgreSQL
            "PG_SLEEP", "PG_READ_FILE", "PG_READ_BINARY_FILE", "PG_LS_DIR",
            "PG_TERMINATE_BACKEND", "PG_CANCEL_BACKEND", "LO_IMPORT", "LO_EXPORT",
            // SQL Server
            "OPENROWSET", "OPENDATASOURCE", "OPENQUERY", "XP_CMDSHELL", "XP_REGREAD",
            "XP_REGENUMVALUES", "XP_FILEEXIST", "XP_GETFILEDETAILS",
            // H2 / 其他
            "FILE_READ", "FILE_WRITE", "CSVREAD", "CSVWRITE", "SYSTEM",
            "DBLINK", "LOREAD", "LOWRITE", "NEXTVAL", "SETVAL", "SET_CONFIG", "PG_RELOAD_CONF", "PG_NOTIFY",
            "PG_SLEEP_FOR", "PG_SLEEP_UNTIL", "PG_STAT_FILE", "PG_ROTATE_LOGFILE", "PG_LOG_BACKEND_MEMORY_CONTEXTS",
            "PG_PROMOTE", "PG_SWITCH_WAL", "PG_SWITCH_XLOG", "PG_START_BACKUP", "PG_STOP_BACKUP",
            "PG_CREATE_RESTORE_POINT", "PG_CREATE_PHYSICAL_REPLICATION_SLOT", "PG_CREATE_LOGICAL_REPLICATION_SLOT",
            "PG_DROP_REPLICATION_SLOT", "PG_REPLICATION_SLOT_ADVANCE", "PG_LOGICAL_EMIT_MESSAGE", "PG_STAT_STATEMENTS_RESET",
            "CROSSTAB", "CROSSTAB2", "CROSSTAB3", "CROSSTAB4", "CONNECTBY", "TS_STAT", "TS_REWRITE",
            "RELEASE_ALL_LOCKS", "MASTER_GTID_WAIT", "ABORT_SESSION", "CANCEL_SESSION"
    );

    private static boolean isDangerousFunction(String name) {
        if (name == null) return false;
        String function = name.toUpperCase(Locale.ROOT);
        return DANGEROUS_FUNCTIONS.contains(function)
                || function.startsWith("DBLINK_") || function.startsWith("LO_")
                || function.startsWith("PG_ADVISORY_") || function.startsWith("PG_TRY_ADVISORY_")
                || function.startsWith("PG_LS_") || function.startsWith("PG_FILE_") || function.startsWith("PG_STAT_RESET")
                || function.startsWith("PG_LOGICAL_SLOT_") || function.startsWith("PG_REPLICATION_ORIGIN_")
                || function.startsWith("PG_WAL_REPLAY_") || function.startsWith("PG_BACKUP_")
                || function.startsWith("QUERY_TO_XML") || function.startsWith("CURSOR_TO_XML")
                || function.startsWith("TABLE_TO_XML") || function.startsWith("SCHEMA_TO_XML")
                || function.startsWith("DATABASE_TO_XML");
    }

    public static boolean unsafeNode(SimpleNode node) {
        Object value = node.jjtGetValue();
        if (value instanceof NextValExpression) return true;
        if (value instanceof Column column)
            return column.getTable() != null && "NEXTVAL".equalsIgnoreCase(column.getColumnName());
        if (!(value instanceof Function call)) return false;
        return call.getMultipartName().size() != 1 || call.getName() == null || call.getName().startsWith("\"")
                || isDangerousFunction(call.getName());
    }

    // Some dialect constructs have no Function node. Also inspect tokens, including in saved SQL.
    public static boolean hasDangerousCall(String sql) {
        var parser = CCJSqlParserUtil.newParser(sql);
        for (var token = parser.getNextToken(); token.kind != CCJSqlParserConstants.EOF; token = parser.getNextToken()) {
            if (token.kind == CCJSqlParserConstants.K_NEXTVAL) return true;
            String next = parser.getToken(1).image;
            if (".".equals(token.image) && "NEXTVAL".equalsIgnoreCase(next)) return true;
            if ("NEXT".equalsIgnoreCase(token.image) && "VALUE".equalsIgnoreCase(next)
                    && "FOR".equalsIgnoreCase(parser.getToken(2).image)) return true;
            if (!"(".equals(next)) continue;
            String name = token.kind == CCJSqlParserConstants.S_QUOTED_IDENTIFIER
                    ? token.image.substring(1, token.image.length() - 1) : token.image;
            if (isDangerousFunction(name)) return true;
        }
        return false;
    }
}

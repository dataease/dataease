package io.dataease.engine.calc;

import io.dataease.ai.scene.calc.CalcFieldExpression;
import io.dataease.exception.DEException;
import io.dataease.i18n.Translator;
import org.apache.commons.lang3.StringUtils;

import java.util.Locale;
import java.util.Set;
import java.util.function.Function;

/**
 * 计算字段公式校验器（所有入口共用）。
 * <p>
 * 结构层始终封禁：子查询、SQL 关键字、注释、分号、比较运算和布尔拼接等 SQL 结构。
 * 函数层采用黑名单模式：除 {@link #DANGEROUS_FUNCTIONS} 之外允许任意函数名，
 * 以兼容各数据源差异；同时只允许引用实际存在的字段/参数 id。
 */
public final class CalcFieldValidator {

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
            "FILE_READ", "FILE_WRITE", "CSVREAD", "CSVWRITE", "SYSTEM"
    );

    // 助手还需拦截有副作用、可访问其他资源或能执行嵌套查询的调用。普通编辑器沿用原校验规则。
    private static final Set<String> QUERY_KEYWORDS = Set.of("SELECT", "WITH", "VALUES", "TABLE");
    private static final Set<String> ASSISTANT_BLOCKED_FUNCTIONS = Set.of(
            "DBLINK", "LOREAD", "LOWRITE", "NEXTVAL", "SETVAL", "SET_CONFIG", "PG_RELOAD_CONF", "PG_NOTIFY",
            "PG_SLEEP_FOR", "PG_SLEEP_UNTIL", "PG_STAT_FILE", "PG_ROTATE_LOGFILE", "PG_LOG_BACKEND_MEMORY_CONTEXTS",
            "PG_PROMOTE", "PG_SWITCH_WAL", "PG_SWITCH_XLOG", "PG_START_BACKUP", "PG_STOP_BACKUP",
            "PG_CREATE_RESTORE_POINT", "PG_CREATE_PHYSICAL_REPLICATION_SLOT", "PG_CREATE_LOGICAL_REPLICATION_SLOT",
            "PG_DROP_REPLICATION_SLOT", "PG_REPLICATION_SLOT_ADVANCE", "PG_LOGICAL_EMIT_MESSAGE", "PG_STAT_STATEMENTS_RESET",
            "CROSSTAB", "CROSSTAB2", "CROSSTAB3", "CROSSTAB4", "CONNECTBY", "TS_STAT", "TS_REWRITE",
            "RELEASE_ALL_LOCKS", "MASTER_GTID_WAIT", "ABORT_SESSION", "CANCEL_SESSION"
    );

    private CalcFieldValidator() {
    }

    /** SQL 与计算字段助手共用。传入已解析的单个函数名。 */
    public static boolean isDangerousFunction(String name) {
        if (name == null) return false;
        String function = name.toUpperCase(Locale.ROOT);
        return DANGEROUS_FUNCTIONS.contains(function) || ASSISTANT_BLOCKED_FUNCTIONS.contains(function)
                || function.startsWith("DBLINK_") || function.startsWith("LO_")
                || function.startsWith("PG_ADVISORY_") || function.startsWith("PG_TRY_ADVISORY_")
                || function.startsWith("PG_LS_") || function.startsWith("PG_FILE_") || function.startsWith("PG_STAT_RESET")
                || function.startsWith("PG_LOGICAL_SLOT_") || function.startsWith("PG_REPLICATION_ORIGIN_")
                || function.startsWith("PG_WAL_REPLAY_") || function.startsWith("PG_BACKUP_")
                || function.startsWith("QUERY_TO_XML") || function.startsWith("CURSOR_TO_XML")
                || function.startsWith("TABLE_TO_XML") || function.startsWith("SCHEMA_TO_XML")
                || function.startsWith("DATABASE_TO_XML");
    }

    /** 助手候选与同一预览中的计算字段共用绑定和危险调用检查。 */
    public static CalcFieldExpression.Binding bindAssistant(String expression, Function<String, String> references) {
        return CalcFieldExpression.bind(expression, references, name -> QUERY_KEYWORDS.contains(name) || isDangerousFunction(name));
    }

    public static void validate(String expression, String adapter, Set<String> fieldIds, Set<String> paramIds) {
        validate(expression, fieldIds, paramIds);
    }

    public static void validate(String expression, Set<String> fieldIds, Set<String> paramIds) {
        if (StringUtils.isBlank(expression)) {
            DEException.throwException(Translator.get("i18n_sql_invalid"));
        }
        try {
            CalcFieldExpression.bind(expression, ref -> {
                if (fieldIds != null && fieldIds.contains(ref)) {
                    return ref;
                }
                if (paramIds != null && paramIds.contains(ref)) {
                    return ref;
                }
                return null;
            }, DANGEROUS_FUNCTIONS::contains);
        } catch (IllegalArgumentException e) {
            DEException.throwException(Translator.get("i18n_sql_invalid"));
        }
    }
}

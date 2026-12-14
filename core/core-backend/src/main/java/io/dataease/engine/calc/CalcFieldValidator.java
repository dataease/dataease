package io.dataease.engine.calc;

import io.dataease.ai.scene.calc.CalcFieldExpression;
import io.dataease.exception.DEException;
import io.dataease.i18n.Translator;
import org.apache.commons.lang3.StringUtils;

import java.util.Set;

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

    private CalcFieldValidator() {
    }

    public static void validate(String expression, Set<String> fieldIds, Set<String> paramIds) {
        validate(expression, null, fieldIds, paramIds);
    }

    public static void validate(String expression, String adapter, Set<String> fieldIds, Set<String> paramIds) {
        if (StringUtils.isBlank(expression)) {
            DEException.throwException(Translator.get("i18n_sql_invalid"));
        }
        try {
            CalcFieldExpression.bindLenient(expression, adapter, ref -> {
                if (fieldIds != null && fieldIds.contains(ref)) {
                    return ref;
                }
                if (paramIds != null && paramIds.contains(ref)) {
                    return ref;
                }
                return null;
            }, DANGEROUS_FUNCTIONS);
        } catch (IllegalArgumentException e) {
            DEException.throwException(Translator.get("i18n_sql_invalid"));
        }
    }
}

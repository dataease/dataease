package io.dataease.ai.dialect;

import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.Select;

import java.util.Map;
import java.util.Set;

/** Detects known incompatibilities in supported dataset SQL statement shapes. */
public final class NativeSqlDialect {
    private static final Set<String> MYSQL_INCOMPATIBLE_FUNCTIONS = Set.of(
            "ADD_MONTHS", "DATEADD", "DATENAME", "DATEPART", "DATE_TRUNC", "NVL", "NVL2", "TO_CHAR", "TO_DATE", "TO_TIMESTAMP");
    private static final Map<String, Set<String>> INCOMPATIBLE_FUNCTIONS = Map.of(
            "mysql", MYSQL_INCOMPATIBLE_FUNCTIONS,
            "tidb", MYSQL_INCOMPATIBLE_FUNCTIONS,
            "oracle", Set.of("DATE_FORMAT", "DATE_TRUNC", "IFNULL", "TIMESTAMPADD", "TIMESTAMPDIFF"),
            "pg", Set.of("ADD_MONTHS", "DATEADD", "DATEDIFF", "DATENAME", "DATEPART", "DATE_FORMAT", "DAY", "DAYOFMONTH",
                    "IF", "IFNULL", "MONTH", "NVL", "NVL2", "TIMESTAMPADD", "TIMESTAMPDIFF", "WEEK", "YEAR"),
            "sqlserver", Set.of("DATE_FORMAT", "DATE_TRUNC", "DAYOFMONTH", "IFNULL", "NVL", "NVL2",
                    "TIMESTAMPADD", "TIMESTAMPDIFF", "TO_CHAR", "TO_DATE", "TO_TIMESTAMP"));
    private static final Set<String> NO_TOP = Set.of("oracle", "pg", "mysql", "tidb");
    private static final Set<String> NO_LIMIT = Set.of("oracle", "sqlserver");
    private static final Set<String> NO_DISTINCT_ON = Set.of("mysql", "tidb", "oracle", "sqlserver");
    private static final Set<String> CONDITIONAL_FUNCTIONS = Set.of("IF", "IFNULL", "NVL", "NVL2");

    private NativeSqlDialect() { }

    static boolean rejectsFunction(String adapter, String function, boolean customDates) {
        return adapter != null && (!customDates || CONDITIONAL_FUNCTIONS.contains(function))
                && INCOMPATIBLE_FUNCTIONS.getOrDefault(adapter, Set.of()).contains(function);
    }

    public static boolean rejectsSelect(String adapter, Select select) {
        if (select instanceof PlainSelect plain) {
            if (plain.getTop() != null && NO_TOP.contains(adapter)) return true;
            if (plain.getDistinct() != null && plain.getDistinct().getOnSelectItems() != null
                    && NO_DISTINCT_ON.contains(adapter)) return true;
        }
        var limit = select.getLimit();
        return limit != null && NO_LIMIT.contains(adapter)
                || "pg".equals(adapter) && limit != null && limit.getOffset() != null
                || ("mysql".equals(adapter) || "tidb".equals(adapter))
                        && (select.getFetch() != null || select.getOffset() != null && limit == null);
    }
}

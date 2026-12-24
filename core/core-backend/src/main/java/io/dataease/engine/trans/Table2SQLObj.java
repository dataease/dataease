package io.dataease.engine.trans;

import io.dataease.constant.SQLConstants;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.extensions.datasource.constant.SqlPlaceholderConstants;
import io.dataease.extensions.datasource.model.SQLMeta;
import io.dataease.extensions.datasource.model.SQLObj;
import io.dataease.i18n.Translator;
import io.dataease.result.ResultCode;

import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * @Author Junjun
 */
public class Table2SQLObj {
    // Keep the projection on the table passed to every expression builder. Never accept a
    // caller-supplied field list as proof that an identifier cannot name a hidden column.
    private static final class ProjectedTable extends SQLObj {
        private final transient Set<String> columns;

        private ProjectedTable(Set<String> columns) {
            this.columns = Set.copyOf(columns);
        }
    }

    /** Distinguish a conflict in the candidate itself from one in a stored dependency. */
    public static final class ArgumentConflict extends DEException {
        private final Long ownerId;

        private ArgumentConflict(Long ownerId) {
            super(ResultCode.SYSTEM_INNER_ERROR.code(), Translator.get("i18n_sql_invalid"));
            setCategory(ErrorCategory.VALIDATION);
            setMessageKey("i18n_sql_invalid");
            this.ownerId = ownerId;
        }

        public boolean belongsTo(long fieldId) {
            return ownerId != null && ownerId == fieldId;
        }
    }

    public static void validateArguments(SQLObj table, Long ownerId, Set<String> names) {
        if (names.isEmpty()) return;
        if (table instanceof ProjectedTable projected) {
            if (!Collections.disjoint(projected.columns, names)) throw new ArgumentConflict(ownerId);
        } else {
            DEException.throwException(Translator.get("i18n_sql_invalid"));
        }
    }

    public static void validateArguments(Map<String, Object> sqlMap, Set<String> names) {
        validateArguments(projectedTable(sqlMap), null, names);
    }

    public static void datasetTable(SQLMeta meta, String sql, boolean crossDs, Map<String, Object> sqlMap) {
        SQLObj table = projectedTable(sqlMap);
        setTable(meta, null, "(" + sql + ")", crossDs, table);
    }

    private static SQLObj projectedTable(Map<String, Object> sqlMap) {
        if (sqlMap == null || !(sqlMap.get("field") instanceof List<?> fields) || fields.isEmpty()
                || !(sqlMap.get("projectedColumns") instanceof Collection<?> names)
                || names.size() != fields.size()) return new SQLObj();
        Set<String> columns = new HashSet<>();
        for (Object item : names) {
            if (!(item instanceof String name) || name.isBlank() || name.equals("*")) return new SQLObj();
            columns.add(name.toUpperCase(Locale.ROOT));
        }
        return new ProjectedTable(columns);
    }

    public static void table2sqlobj(SQLMeta meta, String tablePrefix, String table, boolean crossDs) {
        setTable(meta, tablePrefix, table, crossDs, new SQLObj());
    }

    private static void setTable(SQLMeta meta, String tablePrefix, String table, boolean crossDs, SQLObj tableObj) {
        String sql;
        if (table.startsWith("(") && table.endsWith(")") && !crossDs) {// SQL片段和关联
            meta.setTableDialect(table.substring(1, table.length() - 1));
            sql = "(" + SqlPlaceholderConstants.TABLE_PLACEHOLDER + ")";
        } else {
            sql = table;
        }
        tableObj.setTableName((table.startsWith("(") && table.endsWith(")")) ? sql : String.format(SQLConstants.TABLE_NAME, tablePrefix, table));
        tableObj.setTableAlias(String.format(SQLConstants.TABLE_ALIAS_PREFIX, 0));
        meta.setTable(tableObj);
    }
}

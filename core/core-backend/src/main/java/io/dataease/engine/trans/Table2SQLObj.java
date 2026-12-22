package io.dataease.engine.trans;

import io.dataease.constant.SQLConstants;
import io.dataease.exception.DEException;
import io.dataease.extensions.datasource.constant.SqlPlaceholderConstants;
import io.dataease.extensions.datasource.dto.DatasetTableFieldDTO;
import io.dataease.extensions.datasource.dto.DatasourceSchemaDTO;
import io.dataease.extensions.datasource.factory.ProviderFactory;
import io.dataease.extensions.datasource.model.SQLMeta;
import io.dataease.extensions.datasource.model.SQLObj;
import io.dataease.i18n.Translator;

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

    public static void validateArguments(SQLObj table, Set<String> names) {
        if (names.isEmpty()) return;
        if (!(table instanceof ProjectedTable projected) || !Collections.disjoint(projected.columns, names)) {
            DEException.throwException(Translator.get("i18n_sql_invalid"));
        }
    }

    public static void validateArguments(Map<String, Object> sqlMap, Set<String> names) {
        validateArguments(projectedTable(sqlMap), names);
    }

    public static void datasetTable(SQLMeta meta, String sql, boolean crossDs, Map<String, Object> sqlMap) {
        SQLObj table = projectedTable(sqlMap);
        setTable(meta, null, "(" + sql + ")", crossDs, table);
    }

    private static SQLObj projectedTable(Map<String, Object> sqlMap) {
        // ES exposes physical names and plugins control their own projection. Keep the
        // original strict rule whenever the host cannot establish the complete scope.
        if (sqlMap == null || !(sqlMap.get("dsMap") instanceof Map<?, ?> sources) || sources.isEmpty()
                || !(sqlMap.get("field") instanceof List<?> fields) || fields.isEmpty()) return new SQLObj();
        for (Object source : sources.values()) {
            if (!(source instanceof DatasourceSchemaDTO ds) || !ProviderFactory.isCalciteDatasource(ds.getType())) {
                return new SQLObj();
            }
        }
        Set<String> columns = new HashSet<>();
        for (Object item : fields) {
            if (!(item instanceof DatasetTableFieldDTO field) || field.getDataeaseName() == null
                    || field.getDataeaseName().isBlank()) return new SQLObj();
            columns.add(field.getDataeaseName().toUpperCase(Locale.ROOT));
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

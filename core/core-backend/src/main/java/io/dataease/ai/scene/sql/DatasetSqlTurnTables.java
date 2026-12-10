package io.dataease.ai.scene.sql;

import io.dataease.ai.tool.datasource.AiDatasourceTools;
import io.dataease.datasource.provider.PhysicalTableCatalog;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Physical reads may follow the author's reference or an authorized discovery in this turn. */
final class DatasetSqlTurnTables {
    private static final Set<String> GENERAL_TERMS = Set.of("read", "select", "show", "query", "table", "tables",
            "data", "records", "fields", "columns", "id", "查看", "显示", "顯示", "查询", "查詢", "数据", "資料", "表", "字段", "欄位");
    private final AiDatasourceTools metadata;
    private final AiDatasourceTools.Scope scope;
    private final String question;
    private final String basis;
    private Set<String> draftTables;

    DatasetSqlTurnTables(AiDatasourceTools metadata, AiDatasourceTools.Scope scope, String question, String basis) {
        this.metadata = metadata;
        this.scope = scope;
        this.question = question;
        this.basis = basis;
    }

    boolean includes(String reference, DatasetSqlIdentifiers names, long deadline) {
        if (reference == null || reference.isBlank() || reference.length() > 1024) return false;
        if (question == null) return true; // Direct scene callers do not execute an author turn.
        boolean literal = allowed(reference, names, deadline);
        String physical = PhysicalTableCatalog.referenceName(reference);
        if (physical == null || physical.equals(reference)) return literal;
        boolean parsed = allowed(physical, names, deadline);
        // resolveTable prefers a literal catalog name (including dots) over a qualified reference.
        if (literal == parsed) return literal;
        return metadata.hasPhysicalTable(scope, reference) ? literal : parsed;
    }

    private boolean allowed(String name, DatasetSqlIdentifiers names, long deadline) {
        if (scope.isCandidate(name) || mentions(name, 0)) return true;
        if (draftTables == null) draftTables = names == null ? Set.of() : DatasetSqlProposal.draftTables(basis, names, deadline);
        return draftTables.contains(name);
    }

    private boolean mentions(String name, int flags) {
        return !name.isBlank() && name.length() <= 1024
                && Pattern.compile("(?<![A-Za-z0-9_$])" + Pattern.quote(name) + "(?![A-Za-z0-9_$])", flags)
                .matcher(question).find();
    }

    String physicalTerms(String text) {
        if (text == null || question == null) return text;
        return String.join(",", Arrays.stream(text.split("[,，]")).map(String::strip).distinct()
                .filter(term -> !GENERAL_TERMS.contains(term.toLowerCase(Locale.ROOT))
                        && mentions(term, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE)).toList());
    }
}

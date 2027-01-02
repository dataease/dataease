package io.dataease.ai.scene.sql;

import io.dataease.ai.tool.datasource.AiDatasourceTools;
import io.dataease.datasource.provider.PhysicalTableCatalog;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Author references and authorized table names can lead to a fresh physical field read. */
final class DatasetSqlTurnTables {
    private static final Set<String> GENERAL_TERMS = Set.of("read", "select", "show", "query", "table", "tables",
            "data", "records", "fields", "columns", "id", "查看", "显示", "顯示", "查询", "查詢", "数据", "資料", "表", "字段", "欄位");
    private final AiDatasourceTools metadata;
    private final AiDatasourceTools.Scope scope;
    private final String question;
    private final String basis;
    private final Set<String> knownTables;
    private Set<String> draftTables;

    DatasetSqlTurnTables(AiDatasourceTools metadata, AiDatasourceTools.Scope scope, String question, String basis,
                         List<String> previousReadTables, Set<String> registeredTables) {
        this.metadata = metadata;
        this.scope = scope;
        this.question = question;
        this.basis = basis;
        this.knownTables = new HashSet<>(previousReadTables);
        this.knownTables.addAll(registeredTables);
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

    boolean authorizedTable(String name, DatasetSqlIdentifiers names, long deadline) {
        return scope.observedFields(name) != null
                || question != null && allowed(name, names, deadline) && metadata.hasPhysicalTable(scope, name) && !scope.systemNamespace();
    }

    private boolean allowed(String name, DatasetSqlIdentifiers names, long deadline) {
        if (scope.isCandidate(name) || knownTables.contains(name) || mentions(name)) return true;
        if (draftTables == null) draftTables = names == null ? Set.of() : DatasetSqlProposal.draftTables(basis, names, deadline);
        return draftTables.contains(name);
    }

    private boolean mentions(String name) {
        return !name.isBlank() && name.length() <= 1024
                && Pattern.compile("(?<![A-Za-z0-9_$])" + Pattern.quote(name) + "(?![A-Za-z0-9_$])")
                .matcher(question).find();
    }

    String physicalTerms(String text) {
        if (text == null || question == null) return text;
        return String.join(",", Arrays.stream(text.split("[,，]")).map(String::strip).distinct()
                .filter(term -> !term.isEmpty() && !GENERAL_TERMS.contains(term.toLowerCase(Locale.ROOT))).toList());
    }
}

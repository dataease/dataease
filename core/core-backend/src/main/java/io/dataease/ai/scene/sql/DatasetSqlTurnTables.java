package io.dataease.ai.scene.sql;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.datasource.provider.PhysicalTableCatalog;

import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Physical reads may follow the author's reference or an authorized discovery in this turn. */
final class DatasetSqlTurnTables {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Set<String> GENERAL_TERMS = Set.of("read", "select", "show", "query", "table", "tables",
            "data", "records", "fields", "columns", "id", "查看", "显示", "顯示", "查询", "查詢", "数据", "資料", "表", "字段", "欄位");
    private final String question;
    private final String basis;
    private final Set<String> candidates = new HashSet<>();
    private Set<String> draftTables;

    DatasetSqlTurnTables(String question, String basis, Set<String> confirmedTables) {
        this.question = DatasetSqlAuthorIntent.confirmsOutput(question) ? "" : question;
        this.basis = basis;
        candidates.addAll(confirmedTables);
    }

    boolean includes(String reference, DatasetSqlIdentifiers names, long deadline) {
        if (reference == null || reference.isBlank() || reference.length() > 1024) return false;
        if (question == null) return true; // Direct scene callers do not execute an author turn.
        if (contains(reference)) return true;
        String physical = PhysicalTableCatalog.referenceName(reference);
        if (physical != null && contains(physical)) return true;
        if (draftTables == null) draftTables = names == null ? Set.of() : DatasetSqlProposal.draftTables(basis, names, deadline);
        return draftTables.contains(reference) || physical != null && draftTables.contains(physical);
    }

    private boolean contains(String name) {
        return candidates.contains(name) || DatasetSqlAuthorIntent.mentions(question, name, false);
    }

    String groundedTerms(String text) {
        if (text == null || question == null) return text;
        return String.join(",", Arrays.stream(text.split("[,，]")).map(String::strip).distinct()
                .filter(term -> !GENERAL_TERMS.contains(term.toLowerCase(Locale.ROOT))
                        && DatasetSqlAuthorIntent.mentions(question, term)).toList());
    }

    void record(String tool, String result) {
        String entry = switch (tool) {
            case "search_registered_tables" -> "tables";
            case "search_physical_tables" -> "candidates";
            default -> null;
        };
        if (entry == null || question == null) return;
        try {
            var discovery = JSON.readTree(result);
            if (discovery.path("more").asBoolean()) return;
            var matches = new HashMap<String, Set<String>>();
            for (var hit : discovery.path(entry)) {
                var table = hit.path("table");
                if (!table.isTextual() || table.asText().isBlank()) continue;
                for (var term : hit.path("matchedTerms")) {
                    if (term.isTextual() && DatasetSqlAuthorIntent.mentions(question, term.asText()))
                        matches.computeIfAbsent(term.asText(), ignored -> new HashSet<>()).add(table.asText());
                }
            }
            matches.values().stream().filter(tables -> tables.size() == 1).forEach(candidates::addAll);
        } catch (IOException ignored) {
            // An unreadable tool result cannot expand the turn's scope.
        }
    }
}

package io.dataease.ai.scene.sql;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.datasource.provider.PhysicalTableCatalog;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/** Physical reads may follow the author's reference or an authorized discovery in this turn. */
final class DatasetSqlTurnTables {
    private static final ObjectMapper JSON = new ObjectMapper();
    private final String question;
    private final String basis;
    private final Set<String> candidates = new HashSet<>();
    private Set<String> draftTables;

    DatasetSqlTurnTables(String question, String basis) {
        this.question = question;
        this.basis = basis;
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
        if (candidates.contains(name)) return true;
        return Pattern.compile("(?iu)(?<![a-z0-9_$])" + Pattern.quote(name) + "(?![a-z0-9_$])")
                .matcher(question).find();
    }

    void record(String tool, String result) {
        for (var entry : switch (tool) {
            case "search_registered_tables" -> List.of("tables");
            case "search_physical_tables" -> List.of("candidates");
            default -> List.<String>of();
        }) {
            try {
                for (var candidate : JSON.readTree(result).path(entry)) {
                    var table = candidate.path("table");
                    if (table.isTextual() && !table.asText().isBlank()) candidates.add(table.asText());
                }
            } catch (IOException ignored) {
                // An unreadable tool result cannot expand the turn's scope.
            }
        }
    }
}

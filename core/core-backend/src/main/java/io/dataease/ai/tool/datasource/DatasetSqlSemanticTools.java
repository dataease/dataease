package io.dataease.ai.tool.datasource;

import io.dataease.ai.engine.runtime.AiToolProtocol;
import io.dataease.ai.tool.AiTool;
import io.dataease.api.ai.conversation.AiConversationDtos.*;
import io.dataease.api.ds.DatasourceSemanticApi.*;
import io.dataease.datasource.manage.DatasourceSemanticManage;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.TransactionException;

import java.util.*;
import java.util.function.BiFunction;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Search the local registration before inspecting a selected table's current physical structure. */
@Component
public class DatasetSqlSemanticTools {
    private static final int SEARCH_LIMIT = 6;
    private static final int CATALOG_TABLES = 24;
    private static final int CATALOG_CHARS = 4096;
    private static final com.fasterxml.jackson.databind.ObjectMapper JSON = new com.fasterxml.jackson.databind.ObjectMapper();
    private static final String TABLE_NOT_FOUND = AiToolProtocol.result(Map.of(
            "status", "NO_MATCH", "code", "table_not_found", "nextTool", "search_physical_tables"));
    private final AiDatasourceTools metadata;
    private final DatasourceSemanticManage registry;

    public DatasetSqlSemanticTools(AiDatasourceTools metadata, DatasourceSemanticManage registry) {
        this.metadata = metadata;
        this.registry = registry;
    }

    public record Catalog(String prompt, Set<String> tables) {
        public static final Catalog EMPTY = new Catalog("", Set.of());
    }

    /** Open-time hints only. The conversation manager reauthorizes the resolved context after this read. */
    public Catalog catalog(AiDatasourceTools.Scope scope) {
        metadata.authorize(scope);
        var names = new HashSet<String>();
        var catalog = JSON.createObjectNode();
        var entries = catalog.putArray("registeredTables");
        try {
            var tables = registry.availableTables(Long.valueOf(scope.resourceId()), CATALOG_TABLES + 1);
            if (tables.isEmpty() || tables.size() > CATALOG_TABLES) return Catalog.EMPTY;
            for (var table : tables) {
                String name = table.tableName();
                if (name == null || name.isBlank() || !names.add(name)) return Catalog.EMPTY;
                var entry = entries.addObject().put("table", name);
                String description = table.description();
                if (description == null || description.isBlank()) description = table.physicalLabel();
                if (!name.equals(description)) hint(entry, "description", description);
                hint(entry, "grain", table.grain());
            }
        } catch (DataAccessException | TransactionException unavailable) {
            // Optional context only. Explicit searches still report their own failures.
            return Catalog.EMPTY;
        }
        String prompt = catalog.toString();
        return prompt.length() > CATALOG_CHARS ? Catalog.EMPTY : new Catalog(prompt, Set.copyOf(names));
    }

    private static void hint(com.fasterxml.jackson.databind.node.ObjectNode entry, String key, String value) {
        if (value == null || value.isBlank()) return;
        entry.put(key, value.codePointCount(0, value.length()) <= 96 ? value : value.substring(0, value.offsetByCodePoints(0, 95)) + "…");
    }

    public AiTool<AiDatasourceTools.Scope> fields() {
        var definition = AiTool.readOnly("tools/dataset-sql.md", "get_table_fields", "table");
        return new AiTool<>(definition, (scope, args, active, deadline) -> {
            String table = args.get("table");
            var structure = metadata.editorFields(scope, table);
            active.run();
            if (structure == null) return TABLE_NOT_FOUND;
            var evidence = inspect(scope, structure.table(), structure);
            var projection = JSON.<com.fasterxml.jackson.databind.node.ObjectNode>valueToTree(evidence);
            projection.set("namespaceParts", JSON.valueToTree(scope.executionNamespace()));
            String result = AiToolProtocol.result(projection);
            scope.recordChecked(structure, true, List.of());
            return result;
        });
    }

    public AiTool<AiDatasourceTools.Scope> namedFields() {
        return namedFields((table, result) -> result);
    }

    /** Let dataset-sql check the same authorized table labels without exposing them in a named read. */
    public AiTool<AiDatasourceTools.Scope> namedFields(BiFunction<TableEvidence, String, String> finish) {
        var definition = AiTool.readOnly("tools/dataset-sql.md", "get_named_table_fields", "table", "fields");
        return new AiTool<>(definition, (scope, args, active, deadline) -> {
            String table = args.get("table");
            var names = Arrays.stream(args.get("fields").split("[,，]", -1)).map(String::strip).distinct().toList();
            if (names.size() > 32 || names.stream().anyMatch(n -> n.isEmpty() || n.length() > 256))
                return AiToolProtocol.result(Map.of("status", "INVALID", "code", "fields"));
            var physical = metadata.namedFields(scope, table, names);
            active.run();
            if (physical == null) return TABLE_NOT_FOUND;
            var evidence = inspect(scope, physical.table(), physical);
            var selected = evidence.fields();
            var found = selected.stream().map(FieldEvidence::name).collect(Collectors.toSet());
            String result = AiToolProtocol.result(Map.of("source", "CURRENT_READ", "table", physical.table(), "fields", selected,
                    "namespaceParts", scope.executionNamespace(), "absentFields", names.stream().filter(n -> !found.contains(n)).toList()));
            scope.recordChecked(physical, false, names);
            return finish.apply(evidence, result);
        });
    }

    /** The caller supplies the exact authorized, live structure read for this turn. */
    public TableEvidence inspect(AiDatasourceTools.Scope scope, String table, AiDatasourceTools.TableFields physical) {
        metadata.authorize(scope);
        if (!physical.table().equals(table)) throw new IllegalArgumentException("Mismatched table structure");
        var id = Long.valueOf(scope.resourceId());
        var registration = registry.list(id).tables().stream()
                .filter(t -> t.active() && t.available() && table.equals(t.tableName())).findFirst().orElse(null);
        var meanings = new HashMap<String, FieldSemantic>();
        if (registration != null) registry.detail(id, registration.id()).fields().stream()
                .forEach(f -> meanings.put(f.fieldName(), f));
        var fields = physical.fields().stream().map(field -> {
            var meaning = meanings.get(field.name());
            if (meaning != null && (meaning.physicalType() == null || meaning.physicalType().isBlank()
                    || !meaning.physicalType().equalsIgnoreCase(field.type()))) meaning = null;
            var values = meaning == null || meaning.valueReferences() == null ? List.<ValueMeaning>of()
                    : meaning.valueReferences().stream().filter(v -> v.value() != null && v.meaning() != null && !v.meaning().isBlank())
                    .map(v -> new ValueMeaning(v.value(), v.meaning())).toList();
            return new FieldEvidence(field.name(), field.type(), field.comment(),
                    meaning == null ? null : meaning.businessName(), meaning == null ? null : meaning.description(), values);
        }).toList();
        metadata.authorize(scope);
        return new TableEvidence(table, true, registration != null ? registration.description() : null,
                registration != null ? registration.grain() : null, fields);
    }

    private record Match(String table, List<String> matchedTerms, boolean exact) {
        boolean nameContains(String term) {
            return table.toLowerCase(Locale.ROOT).replace('_', ' ').contains(term.toLowerCase(Locale.ROOT).replace('_', ' '));
        }
    }

    public AiTool<AiDatasourceTools.Scope> search() {
        var definition = AiTool.readOnly("tools/dataset-sql.md", "search_registered_tables", "terms");
        return new AiTool<>(definition, (scope, args, active, deadline) -> {
            metadata.authorize(scope);
            var id = Long.valueOf(scope.resourceId());
            var terms = Arrays.stream(args.get("terms").split("[,，]")).map(String::strip)
                    .filter(s -> !s.isEmpty()).distinct().limit(12).toList();
            var search = new AiDatasourceTools.TableSearch(definition.name(), terms);
            var repeated = scope.repeatedSearch(search);
            if (repeated != null && repeated.current(scope)) return repeated.result();
            var fields = registry.registeredFields(id).stream().collect(Collectors.groupingBy(FieldSemantic::tableName));
            var matches = new ArrayList<Match>();
            int matched = 0, previouslyReturned = 0;
            for (var table : registry.list(id).tables()) {
                active.run();
                if (!table.active() || !table.available()) continue;
                var labels = new ArrayList<String>();
                Collections.addAll(labels, table.tableName(), table.tableName().replace('_', ' '), table.physicalLabel());
                Collections.addAll(labels, table.description(), table.grain());
                for (var field : fields.getOrDefault(table.tableName(), List.of())) {
                    Collections.addAll(labels, field.fieldName(), field.physicalComment());
                    Collections.addAll(labels, field.businessName(), field.description(), field.aliases());
                    if (field.valueReferences() != null) field.valueReferences().forEach(value -> labels.add(value.meaning()));
                }
                var found = terms.stream().filter(term -> labels.stream().filter(Objects::nonNull)
                        .anyMatch(label -> label.toLowerCase(Locale.ROOT).contains(term.toLowerCase(Locale.ROOT)))).toList();
                if (found.isEmpty()) continue;
                matched++;
                if (scope.isCandidate(table.tableName())) {
                    previouslyReturned++;
                } else if (repeated == null) {
                    matches.add(new Match(table.tableName(), found, terms.contains(table.tableName())));
                }
            }
            matches.sort(Comparator.comparing(Match::exact).reversed()
                    .thenComparing(Comparator.comparingInt((Match m) -> m.matchedTerms().size()).reversed())
                    .thenComparing(Match::table));
            var selected = candidates(matches, terms);
            boolean more = matched > previouslyReturned + selected.size();
            metadata.authorize(scope);
            String result = result(selected, previouslyReturned, more);
            scope.recordSearch(search, selected.stream().map(Match::table).toList(),
                    result(List.of(), previouslyReturned + selected.size(), more), more);
            return result;
        });
    }

    private static String result(List<Match> tables, int previous, boolean more) {
        return AiToolProtocol.result(Map.of("tables", tables, "previouslyReturned", previous, "more", more));
    }

    private static List<Match> candidates(List<Match> ranked, List<String> terms) {
        if (ranked.size() <= SEARCH_LIMIT) return ranked;
        // A common field can match every spelling. Reserve a table-name hit for each clue when possible.
        var leaders = terms.stream().flatMap(term -> ranked.stream()
                .filter(match -> match.matchedTerms().contains(term))
                .min(Comparator.comparing(match -> !match.nameContains(term))).stream());
        return Stream.concat(leaders, ranked.stream()).distinct().limit(SEARCH_LIMIT).toList();
    }
}

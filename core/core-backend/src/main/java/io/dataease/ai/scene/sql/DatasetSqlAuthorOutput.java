package io.dataease.ai.scene.sql;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.ai.engine.runtime.AiToolProtocol;
import io.dataease.i18n.Translator;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Controlled author-facing facts for the formal SQL editor. Tool transcripts remain available to the model. */
final class DatasetSqlAuthorOutput {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Pattern METADATA_NAME = Pattern.compile("[\\p{L}\\p{M}\\p{N}_$@#,.\\p{Zs}-]{1,256}");
    private static final Pattern NAME_SPACE = Pattern.compile("\\p{Zs}");
    private static final Pattern FIELD_TYPE = Pattern.compile("[A-Z][A-Z0-9_]{0,63}(\\([0-9]{1,9}(,[0-9]{1,9})?\\))?");
    private static final Set<String> STEP_STATES = Set.of("STARTED", "RUNNING", "SUCCEEDED", "FAILED", "CANCELLED");
    private static final Set<String> SEARCH_STATES = Set.of("MATCHED", "NO_MATCH", "EMPTY_CATALOG", "CLARIFY_SEARCH_TERM");
    private static final Set<String> RELATION_STATES = Set.of("REGISTERED", "NO_REGISTERED_PATH", "CLARIFY_ROLE");
    private static final Set<String> HISTORY_STATES = Set.of("FOUND", "MISSING", "AMBIGUOUS");
    private static final Set<String> HISTORICAL_OUTCOMES = Set.of(
            "MATCHED", "NO_MATCH", "EMPTY_CATALOG", "CLARIFY_SEARCH_TERM", "REGISTERED", "NO_REGISTERED_PATH", "CLARIFY_ROLE",
            "INVALID", "NOT_RUN", "UNSUPPORTED_DIALECT");
    private static final Set<String> GUIDANCE = Set.of("projection", "aggregate", "join", "monthly", "parameters");
    private static final Set<String> TABLE_TOOLS = Set.of("search_physical_tables", "get_table_fields", "get_named_table_fields", "read_relations");
    private static final String TABLE_OUTSIDE_TASK = "table_outside_task";
    private static final Set<String> REJECTION_REASONS = Set.of(
            "read_query", "parse", "native_syntax", "preview_failed", "unsupported_shape", "identifier", "namespace", "table_unchecked", "column_unchecked",
            "ambiguous", "wildcard_scope", "parameters_required");

    private DatasetSqlAuthorOutput() { }

    static String toolResult(String name, String result, Locale locale) {
        var data = read(result);
        if (tableOutsideTask(name, data))
            return AiToolProtocol.result(Map.of("status", "INVALID", "code", TABLE_OUTSIDE_TASK, "message", text(locale, TABLE_OUTSIDE_TASK)));
        var visible = new LinkedHashMap<String, Object>();
        switch (name) {
            case "propose_sql" -> proposal(data, visible, locale);
            case "get_table_fields", "get_named_table_fields" -> {
                choice(data, visible, "status", Set.of("NO_MATCH", "INVALID"));
                copyMetadataName(data, visible, "table");
                fields(data, visible);
            }
            case "search_physical_tables" -> {
                choice(data, visible, "status", SEARCH_STATES);
                searchTables(data, "candidates", visible, locale);
            }
            case "search_registered_tables" -> searchTables(data, "tables", visible, locale);
            case "read_relations" -> choice(data, visible, "status", RELATION_STATES);
            case "read_sql_guide" -> {
                String topic = data.path("topic").asText();
                if (GUIDANCE.contains(topic)) visible.put("message", text(locale, "sql_author_guide_" + topic));
            }
            case "find_historical_step" -> historical(data, visible);
            default -> { }
        }
        return visible.isEmpty() ? null : AiToolProtocol.result(visible);
    }

    private static boolean tableOutsideTask(String name, JsonNode data) {
        return TABLE_TOOLS.contains(name) && "INVALID".equals(data.path("status").asText())
                && TABLE_OUTSIDE_TASK.equals(data.path("code").asText());
    }

    private static boolean namespaceCheckFailed(JsonNode data) {
        return "namespace".equals(data.path("code").asText())
                && DatasetSqlValidation.NAMESPACE_FAILURES.contains(data.path("reason").asText());
    }

    static String invalidToolResultCode(String name, String result, String defaultCode) {
        var data = read(result);
        if (tableOutsideTask(name, data)) return TABLE_OUTSIDE_TASK;
        if (!"propose_sql".equals(name)) return defaultCode;
        if (namespaceCheckFailed(data)) return "tool_execution_failed";
        return switch (data.path("code").asText()) {
            case "read_query" -> "sql_read_query_required";
            case "preview_failed" -> "tool_execution_failed";
            case "table_unchecked", "column_unchecked", "ambiguous" -> "sql_references_unverified";
            case "unsupported_shape" -> "sql_unsupported_shape";
            default -> "sql_validation_failed";
        };
    }

    private static void proposal(JsonNode data, Map<String, Object> visible, Locale locale) {
        String status = data.path("status").asText();
        if ("NOT_RUN".equals(status) || DatasetSqlValidation.OUTCOMES.contains(status)) {
            if (data.path("referencesVerified").asBoolean(false)) {
                visible.put("status", status);
                visible.put("referencesVerified", true);
                String reason = DatasetSqlValidation.manualReason(data);
                if (reason != null) visible.put("reason", reason);
            }
            return;
        }
        switch (status) {
            case "UNSUPPORTED_DIALECT" -> {
                visible.put("status", "UNSUPPORTED_DIALECT");
                visible.put("message", text(locale, "sql_author_dialect_unsupported"));
            }
            case "INVALID" -> {
                visible.put("status", "INVALID");
                String code = data.path("code").asText();
                boolean known = REJECTION_REASONS.contains(code);
                if (known) visible.put("code", code);
                if ("preview_failed".equals(code)) {
                    visible.put("message", text(locale, "tool_execution_failed"));
                } else if (namespaceCheckFailed(data)) {
                    String reason = data.path("reason").asText();
                    visible.put("reason", reason);
                    visible.put("message", text(locale, "sql_author_namespace_" + reason.toLowerCase(Locale.ROOT)));
                } else {
                    visible.put("message", text(locale, known ? "sql_author_rejected_" + code : "sql_author_rejected"));
                }
            }
            default -> { }
        }
    }

    private static String text(Locale locale, String key, Object... arguments) {
        Locale language = Locale.US;
        if ("zh".equals(locale.getLanguage())) {
            language = Set.of("TW", "HK", "MO").contains(locale.getCountry()) || "Hant".equals(locale.getScript())
                    ? Locale.TAIWAN : Locale.SIMPLIFIED_CHINESE;
        }
        return Translator.getForLocale(language, "i18n_ai_" + key, arguments);
    }

    private static void historical(JsonNode data, Map<String, Object> visible) {
        choice(data, visible, "lookup", HISTORY_STATES);
        number(data, visible, "answerNumber");
        number(data, visible, "stepNumber");
        choice(data, visible, "status", STEP_STATES);
        copyMetadataName(data, visible, "table");
        var evidence = data.path("evidence");
        choice(evidence, visible, "coverage", Set.of("COMPLETE", "PARTIAL"));
        String outcome = evidence.path("status").asText();
        if (HISTORICAL_OUTCOMES.contains(outcome) || DatasetSqlValidation.OUTCOMES.contains(outcome)) visible.put("outcome", outcome);
        number(evidence, visible, "fieldCount");
        fields(evidence, visible);
        var names = new ArrayList<String>();
        for (var field : evidence.path("fieldNames")) {
            String name = metadataName(field.asText(""));
            if (name != null) names.add(name);
        }
        if (!names.isEmpty()) visible.put("fieldNames", names);
        if ("AMBIGUOUS".equals(visible.get("lookup")) && data.path("candidates").isArray()) {
            var locations = new ArrayList<Map<String, Object>>();
            for (var candidate : data.path("candidates")) {
                var location = new LinkedHashMap<String, Object>();
                number(candidate, location, "answerNumber");
                number(candidate, location, "stepNumber");
                if (!location.isEmpty()) locations.add(location);
            }
            visible.put("candidates", locations);
        }
    }

    private static void fields(JsonNode data, Map<String, Object> visible) {
        var list = data.path("fields");
        if (!list.isArray()) return;
        var fields = new ArrayList<Map<String, Object>>();
        for (var row : list) {
            var field = new LinkedHashMap<String, Object>();
            copyMetadataName(row, field, "name");
            if (field.isEmpty()) continue;
            String type = row.path("type").asText("");
            if (FIELD_TYPE.matcher(type).matches()) field.put("type", type);
            fields.add(field);
        }
        visible.putIfAbsent("fieldCount", list.size());
        if (!fields.isEmpty()) visible.put("fields", fields);
    }

    private static void searchTables(JsonNode data, String key, Map<String, Object> visible, Locale locale) {
        number(data, visible, "previouslyReturned");
        if (visible.get("previouslyReturned") instanceof Integer count && count > 0)
            visible.put("message", text(locale, "sql_author_previously_returned_tables", count));
        var rows = data.path(key);
        if (!rows.isArray()) return;
        var names = new ArrayList<String>();
        for (var row : rows) {
            String table = metadataName(row.path("table").asText(""));
            if (table != null) names.add(table);
        }
        if (!names.isEmpty()) visible.put("tables", names);
    }

    private static String metadataName(String name) {
        if (name.isBlank() || !METADATA_NAME.matcher(name).matches()) return null;
        return NAME_SPACE.matcher(name).replaceAll(space ->
                Matcher.quoteReplacement("\\u%04x".formatted((int) space.group().charAt(0))));
    }

    private static void copyMetadataName(JsonNode source, Map<String, Object> target, String key) {
        String name = metadataName(source.path(key).asText(""));
        if (name != null) target.put(key, name);
    }

    private static void number(JsonNode source, Map<String, Object> target, String key) {
        if (source.path(key).isInt() && source.path(key).intValue() >= 0) target.put(key, source.path(key).intValue());
    }

    private static void choice(JsonNode source, Map<String, Object> target, String key, Set<String> choices) {
        String value = source.path(key).asText("");
        if (choices.contains(value)) target.put(key, value);
    }

    private static JsonNode read(String json) {
        if (json != null) try {
            var node = JSON.readTree(json);
            if (node != null && node.isObject()) return node;
        } catch (IOException ignored) {
            // Some tools return reference prose. The author projection only uses typed facts.
        }
        return JSON.createObjectNode();
    }
}

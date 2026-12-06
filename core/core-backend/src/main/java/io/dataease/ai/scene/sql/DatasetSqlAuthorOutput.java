package io.dataease.ai.scene.sql;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.ai.engine.conversation.AiConversationScene.Context;
import io.dataease.ai.engine.runtime.AiToolProtocol;
import io.dataease.api.ai.conversation.AiConversationDtos.Tool;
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
    private static final Set<String> SEARCH_STATES = Set.of("MATCHED", "NO_MATCH", "EMPTY_CATALOG");
    private static final Set<String> RELATION_STATES = Set.of("REGISTERED", "NO_REGISTERED_PATH", "CLARIFY_ROLE");
    private static final Set<String> HISTORY_STATES = Set.of("FOUND", "MISSING", "AMBIGUOUS");
    private static final Set<String> HISTORICAL_OUTCOMES = Set.of(
            "MATCHED", "NO_MATCH", "EMPTY_CATALOG", "REGISTERED", "NO_REGISTERED_PATH", "CLARIFY_ROLE",
            "INVALID", "NOT_RUN", "UNSUPPORTED_DIALECT");
    private static final Set<String> GUIDANCE = Set.of("projection", "aggregate", "join", "monthly", "parameters");
    private static final Set<String> REJECTION_REASONS = Set.of(
            "read_query", "parse", "native_syntax", "unsupported_shape", "identifier", "namespace", "table_unchecked", "column_unchecked",
            "ambiguous", "wildcard_intent", "wildcard_scope", "output_change", "preview_unconfirmed");

    private DatasetSqlAuthorOutput() { }

    static String explanation(DatasetSqlDraftExplanation explanation, Locale locale) {
        String topic = explanation.topic().name().toLowerCase(Locale.ROOT);
        var lines = new ArrayList<String>();
        lines.add(text(locale, "explain_" + topic));
        if (!explanation.outputNames().isEmpty()) {
            var names = explanation.outputNames().stream().map(DatasetSqlAuthorOutput::displayName).toList();
            lines.add(text(locale, "explain_named_outputs", String.join(", ", names)));
        }
        for (var feature : explanation.features())
            lines.add(text(locale, "explain_feature_" + feature.name().toLowerCase(Locale.ROOT)));
        return String.join(" ", lines);
    }

    static String answer(Context context, AiDatasetSqlScene.PreviewTurn preview, boolean hasSuggestion, List<Tool> tools, Locale locale) {
        if (preview != null) return previewAnswer(preview, hasSuggestion, tools, locale);
        if (hasSuggestion) return text(locale, "verified");
        if (context.resourceId().isBlank()) return text(locale, "unbound");
        for (var tool : tools.reversed()) {
            if ("propose_sql".equals(tool.name())) {
                var proposal = read(toolResult(tool.name(), tool.result(), locale));
                if (proposal.path("message").isTextual()) return proposal.path("message").textValue();
            }
        }
        if (!tools.isEmpty()) {
            var last = tools.getLast();
            var data = read(toolResult(last.name(), last.result(), locale));
            switch (last.name()) {
                case "get_table_fields", "get_named_table_fields" -> {
                    if (data.path("fieldCount").isInt()) {
                        String table = data.path("table").asText();
                        String count = data.path("fieldCount").asText();
                        return table.isEmpty() ? text(locale, "fields", count) : text(locale, "table_fields", table, count);
                    }
                    if ("table_outside_task".equals(data.path("code").asText()))
                        return text(locale, "table_outside_task");
                    if ("NO_MATCH".equals(data.path("status").asText()))
                        return text(locale, "table_not_found");
                }
                case "search_registered_tables", "search_physical_tables" -> {
                    if ("table_outside_task".equals(data.path("code").asText())) return text(locale, "table_outside_task");
                    if ("EMPTY_CATALOG".equals(data.path("status").asText())) return text(locale, "catalog_empty");
                    if ("NO_MATCH".equals(data.path("status").asText())) return text(locale, "search_missing");
                    var names = labels(data.path("tables"));
                    if (!names.isEmpty()) {
                        var options = new ArrayList<String>();
                        for (int index = 0; index < names.size(); index++) options.add((index + 1) + ". " + proseName(names.get(index)));
                        return text(locale, "table_choices") + "\n" + String.join("\n", options);
                    }
                }
                case "read_sql_guide" -> {
                    if (data.path("message").isTextual()) return data.path("message").asText();
                }
                case "read_relations" -> {
                    if ("CLARIFY_ROLE".equals(data.path("status").asText()))
                        return text(locale, "relation_role");
                }
                case "find_historical_step" -> {
                    switch (data.path("lookup").asText()) {
                        case "FOUND" -> { return historicalAnswer(data, locale); }
                        case "MISSING", "AMBIGUOUS" -> { return text(locale, "history_missing"); }
                        default -> { }
                    }
                }
                default -> { }
            }
        }
        return text(locale, "clarify");
    }

    private static String previewAnswer(AiDatasetSqlScene.PreviewTurn preview, boolean hasSuggestion, List<Tool> tools,
                                        Locale locale) {
        var outcome = preview.outcome();
        String answer = text(locale, "preview_" + (outcome == null ? "unverified" : outcome.name().toLowerCase(Locale.ROOT)));
        if (preview.changed()) answer += "\n\n" + text(locale, "preview_historical");
        if (hasSuggestion) return answer + "\n\n" + text(locale, "verified");
        if (!preview.mayCheckObjects()) return answer;
        for (var tool : tools.reversed()) {
            if ("propose_sql".equals(tool.name())) {
                var verdict = read(toolResult(tool.name(), tool.result(), locale));
                if (verdict.path("message").isTextual()) return answer + "\n\n" + verdict.path("message").asText();
            }
        }
        if (tools.stream().filter(tool -> Set.of("get_table_fields", "get_named_table_fields").contains(tool.name()))
                .map(tool -> read(tool.result())).anyMatch(result -> result.path("fields").isArray()
                        && !result.path("fields").isEmpty()))
            return answer + "\n\n" + text(locale, "preview_fields_checked");
        return answer + "\n\n" + text(locale, "preview_confirm_objects");
    }

    static String toolResult(String name, String result, Locale locale) {
        var data = read(result);
        var visible = new LinkedHashMap<String, Object>();
        switch (name) {
            case "propose_sql" -> proposal(data, visible, locale);
            case "get_table_fields", "get_named_table_fields" -> {
                choice(data, visible, "status", Set.of("NO_MATCH", "INVALID"));
                if ("table_outside_task".equals(data.path("code").asText())) visible.put("code", "table_outside_task");
                copyMetadataName(data, visible, "table");
                fields(data, visible);
            }
            case "search_physical_tables" -> {
                choice(data, visible, "status", SEARCH_STATES);
                tableNames(data.path("candidates"), visible);
                if ("table_outside_task".equals(data.path("code").asText())) visible.put("code", "table_outside_task");
            }
            case "search_registered_tables" -> {
                tableNames(data.path("tables"), visible);
                if ("table_outside_task".equals(data.path("code").asText())) visible.put("code", "table_outside_task");
            }
            case "read_relations" -> choice(data, visible, "status", RELATION_STATES);
            case "read_sql_guide" -> {
                String topic = data.path("topic").asText();
                if (GUIDANCE.contains(topic)) visible.put("message", text(locale, "guide_" + topic));
            }
            case "find_historical_step" -> historical(data, visible);
            default -> { }
        }
        return visible.isEmpty() ? null : AiToolProtocol.result(visible);
    }

    private static void proposal(JsonNode data, Map<String, Object> visible, Locale locale) {
        switch (data.path("status").asText()) {
            case "NOT_RUN" -> {
                if (data.path("referencesVerified").asBoolean(false)) {
                    visible.put("status", "NOT_RUN");
                    visible.put("referencesVerified", true);
                }
            }
            case "UNSUPPORTED_DIALECT" -> {
                visible.put("status", "UNSUPPORTED_DIALECT");
                visible.put("message", text(locale, "dialect_unsupported"));
            }
            case "INVALID" -> {
                visible.put("status", "INVALID");
                String code = data.path("code").asText();
                boolean known = REJECTION_REASONS.contains(code);
                String message = text(locale, known ? "rejected_" + code : "rejected");
                if (known) visible.put("code", code);
                if ("output_change".equals(code)) {
                    var previous = labels(data.path("previousOutput"));
                    var proposed = labels(data.path("proposedOutput"));
                    if (!proposed.isEmpty()) {
                        var shownPrevious = previous.stream().map(DatasetSqlAuthorOutput::displayName).toList();
                        var shownProposed = new ArrayList<String>();
                        var fields = data.path("outputFields");
                        for (int index = 0; index < proposed.size(); index++) {
                            String label = displayName(proposed.get(index));
                            var origins = labels(fields.path(index)).stream().map(DatasetSqlAuthorOutput::displayName).toList();
                            shownProposed.add(origins.isEmpty() ? label : label + " (" + String.join(", ", origins) + ")");
                        }
                        visible.put("previousOutput", shownPrevious);
                        visible.put("proposedOutput", shownProposed);
                        message = shownPrevious.isEmpty() || previous.equals(proposed)
                                ? text(locale, "output_confirmation", String.join(", ", shownProposed))
                                : text(locale, "output_change_lists", String.join(", ", shownPrevious), String.join(", ", shownProposed));
                    } else {
                        message = text(locale, "output_change_unavailable");
                    }
                }
                visible.put("message", message);
            }
            default -> { }
        }
    }

    static String pendingConfirmation(String name, String result) {
        if (!"propose_sql".equals(name)) return null;
        var decision = read(result);
        if (!"INVALID".equals(decision.path("status").asText()) || !"output_change".equals(decision.path("code").asText()))
            return null;
        var proposed = labels(decision.path("proposedOutput"));
        String fingerprint = decision.path("outputDecision").asText();
        if (proposed.isEmpty() || !fingerprint.matches("[0-9a-f]{64}")) return null;
        return AiToolProtocol.result(Map.of("status", "INVALID", "code", "output_change",
                "outputDecision", fingerprint, "outputTables", labels(decision.path("outputTables"))));
    }

    record ConfirmedOutput(String fingerprint, Set<String> tables) { }

    static ConfirmedOutput confirmedOutput(String question, List<Tool> previous) {
        if (DatasetSqlAuthorIntent.confirmsOutput(question) && previous.size() == 1) {
            var pending = previous.getFirst();
            if ("propose_sql".equals(pending.name()) && "SUCCEEDED".equals(pending.status())) {
                var data = read(pending.result());
                String fingerprint = data.path("outputDecision").asText();
                if ("output_change".equals(data.path("code").asText()) && fingerprint.matches("[0-9a-f]{64}"))
                    return new ConfirmedOutput(fingerprint, Set.copyOf(labels(data.path("outputTables"))));
            }
        }
        return new ConfirmedOutput("", Set.of());
    }

    private static List<String> labels(JsonNode names) {
        if (!names.isArray()) return List.of();
        var labels = new ArrayList<String>();
        for (var name : names) {
            if (!name.isTextual() || name.textValue().isEmpty()) return List.of();
            labels.add(name.textValue());
        }
        return labels;
    }

    // Aliases are proposed by the model. Encode whitespace and separators so a label cannot itself be a statement.
    private static String displayName(String name) {
        var display = new StringBuilder();
        for (char character : name.toCharArray()) {
            if (Character.isLetterOrDigit(character) || character == '.' || character == '_') display.append(character);
            else display.append("\\u%04x".formatted((int) character));
        }
        return display.toString();
    }

    private static String text(Locale locale, String key, Object... arguments) {
        Locale language = Locale.US;
        if ("zh".equals(locale.getLanguage())) {
            language = Set.of("TW", "HK", "MO").contains(locale.getCountry()) || "Hant".equals(locale.getScript())
                    ? Locale.TAIWAN : Locale.SIMPLIFIED_CHINESE;
        }
        return Translator.getForLocale(language, "i18n_ai_sql_author_" + key, arguments);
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
        if (HISTORICAL_OUTCOMES.contains(outcome)) visible.put("outcome", outcome);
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

    private static String historicalAnswer(JsonNode projected, Locale locale) {
        if (projected.path("outcome").isTextual()) return text(locale, "history_outcome", projected.path("outcome").asText());
        var fields = new ArrayList<String>();
        for (var field : projected.path("fields")) {
            String type = field.path("type").asText();
            fields.add(proseName(field.path("name").asText()) + (type.isEmpty() ? "" : " " + type));
        }
        if (!fields.isEmpty()) return String.join(", ", fields);
        var names = labels(projected.path("fieldNames"));
        if (!names.isEmpty()) return String.join("、", names.stream().map(DatasetSqlAuthorOutput::proseName).toList());
        if (projected.path("fieldCount").isInt())
            return text(locale, "history_field_count", projected.path("fieldCount").asText());
        String status = projected.path("status").asText();
        return STEP_STATES.contains(status) ? text(locale, "history_status", status) : text(locale, "history_found");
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

    private static void tableNames(JsonNode rows, Map<String, Object> visible) {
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

    private static String proseName(String name) {
        return name.indexOf(',') >= 0 ? '"' + name + '"' : name;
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

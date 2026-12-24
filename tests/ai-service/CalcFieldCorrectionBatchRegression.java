package io.dataease.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static io.dataease.ai.ToolConversationRegression.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/** Streamed calculated-field batches from a provider ignoring parallel_tool_calls=false. */
final class CalcFieldCorrectionBatchRegression {
    private static final String TOOL = "propose_calc_field";
    private static final String REJECTED = "[Missing] + 1";
    static final String HOURS = "TIMESTAMPDIFF(HOUR, '2026-02-21 23:00:00', '2026-02-22 01:00:00')";
    enum ProjectionResult { ORIGINAL, CORRECTED, DATASET_FAILED }

    static String respond(String scenario, int step) throws Exception {
        if ("projection-retry".equals(scenario)) {
            if (step == 1) return call("current", "revalidate_current_formula", "{}");
            if (step == 2) return call("conflict", TOOL, arguments(HOURS + " * [Price]"));
            return call("corrected", TOOL, arguments("[Price] * 2"));
        }
        if (scenario.startsWith("projection-")) {
            if (step > 1) return frame(Map.of("content", "The dataset preview failed."), "stop");
            String first = switch (scenario) {
                case "projection-target", "projection-acl" -> "[Price] * " + HOURS;
                case "projection-dependency", "projection-acl-dependency" -> "[Price] * [Hours]";
                default -> "[Price] + [Price]";
            };
            return frame(Map.of("tool_calls", List.of(tool(0, "first", TOOL, arguments(first)),
                    tool(1, "second", TOOL, arguments("[Price] * 2")))), "tool_calls");
        }
        if ("read-topics".equals(scenario)) {
            if (step == 1) {
                var calls = new ArrayList<Map<String, Object>>();
                for (String query : List.of("DATE_FORMAT", "FROM_UNIXTIME")) {
                    calls.add(tool(calls.size(), query, "list_dialect_topics", JSON.writeValueAsString(Map.of("query", query, "offset", "0"))));
                }
                return frame(Map.of("tool_calls", calls), "tool_calls");
            }
            if (step == 2) return frame(Map.of("tool_calls", List.of(
                    tool(0, "read-date", "read_dialect_guide", "{\"topic\":\"date\"}"),
                    tool(1, "read-calendar", "read_dialect_guide", "{\"topic\":\"calendar\"}"))), "tool_calls");
            if (step == 3) return call("candidate", TOOL, arguments("[Price] * 2"));
            return frame(Map.of("content", "The formula is ready."), "stop");
        }
        if (scenario.startsWith("dialect-")) {
            ObjectNode proposal = JSON.valueToTree(tool(0, "early", TOOL, arguments("[Price] * 2")));
            boolean extended = "dialect-extended".equals(scenario);
            if (extended) {
                proposal.put("providerMetadata", "private-extension").putNull("signature");
                proposal.withObject("/function").put("annotation", "private-extension").putNull("extra");
            }
            var batch = step == 1 ? List.of(proposal, tool(1, "dates", "read_dialect_guide", "{\"topic\":\"date\"}"))
                    : List.of(proposal);
            return frame(extended ? Map.of("tool_calls", batch, "reasoning", false, "reasoning_content", List.of("private-extension"))
                    : Map.of("tool_calls", batch), "tool_calls");
        }
        if (step == 1 && !"initial".equals(scenario)) return call("rejected", TOOL, arguments(REJECTED));
        if (step > 2) return frame(Map.of("content", switch (scenario) {
            case "outage" -> "The preview connection failed. Check the data source.";
            case "empty" -> "The preview returned no rows, so there is no sample to inspect.";
            case "clarify" -> "Which Price field do you mean?";
            default -> "Which field contains the price?";
        }), "stop");
        String firstExpression = switch (scenario) {
            case "next" -> "[Unknown]";
            case "reused" -> REJECTED;
            case "invalid", "duplicate-invalid" -> "[Unknown1]";
            default -> "[Price] * 2";
        };
        String secondExpression = switch (scenario) {
            case "duplicate-invalid" -> firstExpression;
            case "invalid" -> "[Unknown2]";
            case "initial", "empty", "outage" -> "[Price] + 2";
            default -> "[Price] * 2";
        };
        var first = tool(0, "first", TOOL, arguments(firstExpression, "empty".equals(scenario)));
        var second = switch (scenario) {
            case "unknown" -> tool(1, "second", "unknown_tool", "{}");
            case "mixed" -> tool(1, "second", "revalidate_current_formula", "{}");
            default -> tool(1, "second", TOOL, arguments(secondExpression));
        };
        if ("over-budget".equals(scenario)) {
            var calls = List.of(first, second, tool(2, "third", TOOL, arguments("[Price] + 3")),
                    tool(3, "fourth", TOOL, arguments("[Price] + 4")), tool(4, "fifth", TOOL, arguments("[Price] + 5")));
            return frame(Map.of("tool_calls", calls), "tool_calls");
        }
        String prefix = frame(Map.of("tool_calls", List.of(first)), "").replace("\"finish_reason\":\"\"", "\"finish_reason\":null");
        return prefix + frame(Map.of("tool_calls", List.of(second)), "truncated".equals(scenario) ? "length" : "tool_calls");
    }

    private static Map<String, Object> tool(int index, String id, String name, String arguments) {
        return Map.of("index", index, "id", id, "type", "function", "function", Map.of("name", name, "arguments", arguments));
    }

    private static String arguments(String expression) throws Exception {
        return arguments(expression, false);
    }

    private static String arguments(String expression, boolean followUp) throws Exception {
        return JSON.writeValueAsString(Map.of("expression", expression, "name", "Result", "groupType", "q", "deType", "2", "followUp", followUp));
    }

    private static List<JsonNode> completedTools(JsonNode page) {
        return page.path("events").findValues("tool").stream()
                .filter(tool -> "SUCCEEDED".equals(tool.path("status").asText())).toList();
    }

    static void verifyProjection(JsonNode page, List<JsonNode> sent, ProjectionResult outcome) throws Exception {
        var completed = completedTools(page);
        var checked = completed.stream().map(tool -> tool.path("callId").asText()).toList();
        var result = page.at("/result/calcField");
        if (outcome == ProjectionResult.DATASET_FAILED) {
            var feedback = sent.getLast().path("messages").toString();
            if (!"PREVIEW_FAILED".equals(result.path("validation").asText()) || !"dataset_preview_failed".equals(result.path("reason").asText())
                    || !checked.equals(List.of("first")) || !page.path("suggestions").isEmpty()
                    || sent.size() != 2 || !feedback.contains("dataset_preview_failed") || !feedback.contains("DEFERRED"))
                throw new AssertionError("A rejected sibling must stop the batch: " + page);
            return;
        }
        boolean conflict = outcome == ProjectionResult.CORRECTED;
        String expected = conflict ? "[Price] * 2" : "[Price] * " + HOURS;
        if (!checked.equals(conflict ? List.of("first", "second") : List.of("first"))
                || !"COMPLETED".equals(page.path("status").asText()) || !"DETAIL_PASS".equals(result.path("validation").asText())
                || !expected.equals(result.path("expression").asText()) || page.path("suggestions").size() != 1
                || sent.size() != 1 || page.at("/recovery/corrections").asInt() != 0)
            throw new AssertionError("Expected " + expected + " to pass in the same batch: " + page);
        if (conflict) {
            var rejection = JSON.readTree(completed.getFirst().path("result").asText());
            if (!"INVALID".equals(rejection.path("status").asText()) || !"invalid_formula".equals(rejection.path("code").asText()))
                throw new AssertionError("A conflicting candidate must be rejected as invalid: " + rejection);
        }
    }

    static void verify(MockMvc mvc, AtomicReference<String> mode, List<JsonNode> sent, CalcFieldRegression fixture) throws Exception {
        var field = Map.of("id", "102", "datasetTableId", "1", "datasourceId", "11", "name", "Price",
                "originName", "ID", "deType", 2, "extField", 0, "checked", true);
        var node = Map.of("id", "1", "datasourceId", "11", "type", "db", "tableName", "AI_PROBE", "info", "{\"table\":\"AI_PROBE\"}");
        for (var scenario : List.of("dialect-proposal", "dialect-extended", "next", "reused", "invalid", "duplicate-invalid", "initial",
                "projection-target", "projection-sibling", "projection-dependency", "projection-retry",
                "clarify", "empty", "outage", "unknown", "mixed", "truncated", "read-topics", "over-budget")) {
            sent.clear();
            int previews = fixture.previews.get();
            mode.set("formula-batch-" + scenario);
            fixture.previewMode = switch (scenario) {
                case "outage" -> "calc-outage";
                case "empty" -> "calc-empty";
                case "projection-target", "projection-sibling", "projection-dependency", "projection-retry" -> "calc-projection";
                default -> "";
            };
            var params = "clarify".equals(scenario) ? List.of(Map.of("id", "params_88", "name", "Price", "value", "10")) : List.of();
            var target = Map.of("id", "301", "name", "", "extField", 2, "deType", 2, "checked", true, "params", params);
            var fields = new ArrayList<>(List.of(field, target));
            if ("projection-sibling".equals(scenario) || "projection-dependency".equals(scenario))
                fields.add(Map.of("id", "302", "name", "Hours", "extField", 2, "deType", 2, "checked", true, "originName", HOURS));
            var dataset = Map.of("pid", "0", "isCross", false, "union", List.of(Map.of("currentDs", node, "currentDsFields", List.of(field))),
                    "allFields", fields);
            String draft = "projection-retry".equals(scenario) ? "[Price] * " + HOURS : "";
            var opening = Map.of("scene", "dataset-calc-field", "resourceId", "11", "editorId", mode.get(), "sql", draft,
                    "isCross", false, "calcField", Map.of("fieldId", "301", "dataset", dataset));
            var session = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                    .content(JSON.writeValueAsBytes(opening))).andReturn().getResponse().getContentAsString());
            try {
                var page = terminal(mvc, start(mvc, session, "empty".equals(scenario)
                        ? "Double the price and explain what the preview tells us." : "Double the price"));
                var result = page.at("/result/calcField");
                var checked = completedTools(page).stream().map(tool -> tool.path("callId").asText()).toList();
                boolean success = List.of("read-topics", "dialect-proposal", "dialect-extended", "next", "reused", "initial",
                        "empty", "projection-target", "projection-retry").contains(scenario);
                if (success) {
                    if ("projection-target".equals(scenario)) verifyProjection(page, sent, ProjectionResult.CORRECTED);
                    if ("projection-retry".equals(scenario)) {
                        String hint = io.dataease.ai.support.AiPromptResources.section("tools/editor.md", "calc_argument_invalid");
                        if (!checked.equals(List.of("current", "conflict", "corrected")) || sent.size() != 3
                                || page.toString().contains(hint) || page.toString().contains("argumentRejected"))
                            throw new AssertionError("Expected model-only guidance for the rejected arguments");
                        for (var request : sent.subList(1, 3)) {
                            var messages = request.path("messages");
                            var feedback = JSON.readTree(messages.get(messages.size() - 1).path("content").asText());
                            if (!feedback.equals(JSON.valueToTree(Map.of("status", "INVALID", "code", "invalid_formula", "message", hint))))
                                throw new AssertionError("Unexpected argument feedback: " + feedback);
                        }
                    }
                    if ("reused".equals(scenario) && checked.contains("first"))
                        throw new AssertionError("Reusing a rejected candidate must not invoke validation again");
                    String verdict = "empty".equals(scenario) ? "NO_PREVIEW_ROWS" : "DETAIL_PASS";
                    if ("empty".equals(scenario) && (!page.at("/result/text").asText().contains("no rows")
                            || !sent.getLast().path("messages").toString().contains("DEFERRED")))
                        throw new AssertionError("Explain the verified empty preview and skip unneeded alternatives: " + page);
                    if (!"COMPLETED".equals(page.path("status").asText()) || !verdict.equals(result.path("validation").asText())
                            || !"[Price] * 2".equals(result.path("expression").asText()) || !"[102] * 2".equals(result.path("boundExpression").asText()))
                        throw new AssertionError("Expected a verified formula for " + scenario + ": " + page);
                    if (scenario.startsWith("dialect-") && (sent.size() != 2 || checked.size() != 2
                            || !checked.containsAll(List.of("early", "dates")) || sent.toString().contains("private-extension")
                            || page.toString().contains("private-extension")))
                        throw new AssertionError("Expected one read, one verified proposal and a clean follow-up: " + checked);
                    if ("read-topics".equals(scenario) || scenario.startsWith("dialect-")) {
                        var results = new HashMap<String, JsonNode>();
                        for (var message : sent.getLast().path("messages")) {
                            if ("tool".equals(message.path("role").asText()))
                                results.put(message.path("tool_call_id").asText(), JSON.readTree(message.path("content").asText()));
                        }
                        boolean correct = "read-topics".equals(scenario)
                                ? results.keySet().containsAll(Set.of("DATE_FORMAT", "FROM_UNIXTIME", "read-date", "read-calendar"))
                                        && results.get("FROM_UNIXTIME").findValuesAsText("id").contains("date")
                                        && results.get("DATE_FORMAT").findValuesAsText("id").contains("calendar")
                                        && results.get("read-date").hasNonNull("date") && results.get("read-calendar").hasNonNull("body")
                                : results.keySet().equals(Set.of("early", "dates"))
                                        && "DEFERRED".equals(results.get("early").path("status").asText())
                                        && results.get("dates").path("date").asText().contains("FROM_UNIXTIME(");
                        if (!correct) throw new AssertionError("Incorrect model-visible dialect results for " + scenario + ": " + results.keySet());
                    }
                } else if (scenario.endsWith("invalid")) {
                    boolean duplicate = scenario.equals("duplicate-invalid");
                    if (!"COMPLETED".equals(page.path("status").asText()) || !page.path("retryEligible").asBoolean()
                            || !page.at("/result/text").asText().contains("Which field")
                            || !(duplicate ? "[Unknown1]" : "[Unknown2]").equals(result.path("expression").asText()) || !"INVALID".equals(result.path("validation").asText())
                            || !"invalid_formula".equals(result.path("reason").asText()) || result.hasNonNull("boundExpression")
                            || page.at("/recovery/corrections").asInt() != 2 || duplicate && checked.contains("second"))
                        throw new AssertionError("Failed alternatives must return their validation: " + page);
                } else if (scenario.startsWith("projection-")) {
                    verifyProjection(page, sent, ProjectionResult.DATASET_FAILED);
                } else if ("outage".equals(scenario)) {
                    if (!"PREVIEW_FAILED".equals(result.path("validation").asText()) || !"preview_connection_failed".equals(result.path("reason").asText())
                            || !page.at("/result/text").asText().contains("preview connection failed")
                            || !sent.getLast().path("messages").toString().contains("preview_connection_failed")
                            || !sent.getLast().path("messages").toString().contains("DEFERRED") || checked.contains("second"))
                        throw new AssertionError("Explain the connection failure without previewing the remaining alternatives: " + page);
                } else if ("clarify".equals(scenario)) {
                    if (!"COMPLETED".equals(page.path("status").asText()) || !"EXPLANATION".equals(page.at("/result/type").asText())
                            || !page.at("/result/text").asText().contains("Which Price")
                            || !sent.getLast().path("messages").toString().contains("DEFERRED") || checked.contains("second"))
                        throw new AssertionError("Clarification must defer remaining alternatives and keep the field choices: " + page);
                } else {
                    String expected = switch (scenario) {
                        case "truncated" -> "response_truncated";
                        case "over-budget" -> "tool_batch_limit";
                        case "mixed" -> "tool_combination_invalid";
                        default -> "tool_unavailable";
                    };
                    if (sent.size() != 2 || !checked.equals(List.of("rejected")) || page.at("/recovery/corrections").asInt() != 1
                            || !"FAILED".equals(page.path("status").asText()) || !page.path("events").get(page.path("events").size() - 1).path("error").asText().equals(expected))
                        throw new AssertionError("Expected " + expected + " for " + scenario + ": " + page);
                }
                if ("initial".equals(scenario) && sent.size() != 1)
                    throw new AssertionError("A ready formula needs no closing model request");
                if (fixture.previews.get() != previews + (success ? 1 : 0)
                        || sent.stream().anyMatch(request -> request.path("parallel_tool_calls").asBoolean(true)))
                    throw new AssertionError("Unexpected previews, model retries or parallel tool opt-in for " + scenario);
            } finally {
                fixture.previewMode = "";
                mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
            }
        }
        System.out.println("PASS calculated-field correction batches, retained validation and independent protocol failures");
    }
}

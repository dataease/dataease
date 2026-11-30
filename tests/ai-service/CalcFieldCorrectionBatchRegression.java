package io.dataease.ai;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static io.dataease.ai.ToolConversationRegression.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/** A rejected proposal followed by two streamed corrections from a provider ignoring parallel_tool_calls=false. */
final class CalcFieldCorrectionBatchRegression {
    private static final String TOOL = "propose_calc_field";
    private static final String REJECTED = "[Missing] + 1";

    static String respond(String scenario, int step) throws Exception {
        if (step == 1 && !"initial".equals(scenario)) return call("rejected", TOOL, arguments(REJECTED));
        if (step > 2) return frame(Map.of("content", "Which Price field do you mean?"), "stop");
        String firstExpression = switch (scenario) {
            case "next" -> "[Unknown]";
            case "reused" -> REJECTED;
            case "invalid", "duplicate-invalid" -> "[Unknown1]";
            default -> "[Price] * 2";
        };
        String secondExpression = switch (scenario) {
            case "duplicate-invalid" -> firstExpression;
            case "invalid" -> "[Unknown2]";
            case "first", "empty", "outage" -> "[Price] + 2";
            default -> "[Price] * 2";
        };
        var first = tool(0, "first", TOOL, arguments(firstExpression));
        var second = switch (scenario) {
            case "unknown" -> tool(1, "second", "unknown_tool", "{}");
            case "mixed" -> tool(1, "second", "revalidate_current_formula", "{}");
            default -> tool(1, "second", TOOL, arguments(secondExpression));
        };
        if ("over-budget".equals(scenario)) {
            var calls = List.of(first, second, tool(2, "third", TOOL, arguments("[Price] + 3")),
                    tool(3, "fourth", TOOL, arguments("[Price] + 4")));
            return frame(Map.of("tool_calls", calls), "tool_calls");
        }
        String prefix = frame(Map.of("tool_calls", List.of(first)), "").replace("\"finish_reason\":\"\"", "\"finish_reason\":null");
        return prefix + frame(Map.of("tool_calls", List.of(second)), "truncated".equals(scenario) ? "length" : "tool_calls");
    }

    private static Map<String, Object> tool(int index, String id, String name, String arguments) {
        return Map.of("index", index, "id", id, "type", "function", "function", Map.of("name", name, "arguments", arguments));
    }

    private static String arguments(String expression) throws Exception {
        return JSON.writeValueAsString(Map.of("expression", expression, "name", "Result", "groupType", "q", "deType", "2"));
    }

    static void verify(MockMvc mvc, AtomicReference<String> mode, List<JsonNode> sent, CalcFieldRegression fixture) throws Exception {
        var field = Map.of("id", "102", "datasetTableId", "1", "datasourceId", "11", "name", "Price",
                "originName", "ID", "deType", 2, "extField", 0, "checked", true);
        var node = Map.of("id", "1", "datasourceId", "11", "type", "db", "tableName", "AI_PROBE", "info", "{\"table\":\"AI_PROBE\"}");
        for (var scenario : List.of("first", "next", "reused", "invalid", "duplicate-invalid", "initial",
                "clarify", "empty", "outage", "unknown", "mixed", "truncated", "over-budget")) {
            sent.clear();
            int previews = fixture.previews.get();
            mode.set("formula-batch-" + scenario);
            fixture.previewMode = switch (scenario) {
                case "outage" -> "calc-outage";
                case "empty" -> "calc-empty";
                default -> "";
            };
            var params = "clarify".equals(scenario) ? List.of(Map.of("id", "params_88", "name", "Price", "value", "10")) : List.of();
            var target = Map.of("id", "301", "name", "", "extField", 2, "deType", 2, "checked", true, "params", params);
            var dataset = Map.of("pid", "0", "isCross", false, "union", List.of(Map.of("currentDs", node, "currentDsFields", List.of(field))),
                    "allFields", List.of(field, target));
            var opening = Map.of("scene", "dataset-calc-field", "resourceId", "11", "editorId", mode.get(), "sql", "",
                    "isCross", false, "calcField", Map.of("fieldId", "301", "dataset", dataset));
            var session = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                    .content(JSON.writeValueAsBytes(opening))).andReturn().getResponse().getContentAsString());
            try {
                var page = terminal(mvc, start(mvc, session, "Calculate a value"));
                var result = page.at("/result/calcField");
                var checked = new ArrayList<String>();
                for (var event : page.path("events"))
                    if ("SUCCEEDED".equals(event.at("/tool/status").asText())) checked.add(event.at("/tool/callId").asText());
                boolean success = List.of("first", "next", "reused", "initial", "empty").contains(scenario);
                if (success) {
                    var expected = switch (scenario) {
                        case "next" -> List.of("rejected", "first", "second");
                        case "reused" -> List.of("rejected", "second");
                        case "initial" -> List.of("first");
                        default -> List.of("rejected", "first");
                    };
                    String verdict = "empty".equals(scenario) ? "NO_PREVIEW_ROWS" : "DETAIL_PASS";
                    if (!"COMPLETED".equals(page.path("status").asText()) || !verdict.equals(result.path("validation").asText())
                            || !"[Price] * 2".equals(result.path("expression").asText()) || !"[102] * 2".equals(result.path("boundExpression").asText())
                            || !expected.equals(checked))
                        throw new AssertionError("Expected the first verified alternative in " + scenario + ": " + page);
                } else if (scenario.endsWith("invalid")) {
                    boolean duplicate = scenario.equals("duplicate-invalid");
                    if (!"COMPLETED".equals(page.path("status").asText()) || !page.path("retryEligible").asBoolean()
                            || !(duplicate ? "[Unknown1]" : "[Unknown2]").equals(result.path("expression").asText()) || !"INVALID".equals(result.path("validation").asText())
                            || !"invalid_formula".equals(result.path("reason").asText()) || result.hasNonNull("boundExpression")
                            || !(duplicate ? List.of("rejected", "first") : List.of("rejected", "first", "second")).equals(checked))
                        throw new AssertionError("Failed alternatives must return their validation: " + page);
                } else if ("outage".equals(scenario)) {
                    if (!"PREVIEW_FAILED".equals(result.path("validation").asText()) || !"preview_unavailable".equals(result.path("reason").asText())
                            || !List.of("rejected", "first").equals(checked))
                        throw new AssertionError("A preview failure must stop further proposals: " + page);
                } else if ("clarify".equals(scenario)) {
                    if (!"COMPLETED".equals(page.path("status").asText()) || !"EXPLANATION".equals(page.at("/result/type").asText())
                            || !page.at("/result/text").asText().contains("Which Price") || sent.size() != 3
                            || !sent.getLast().path("messages").toString().contains("DEFERRED") || !List.of("rejected", "first").equals(checked))
                        throw new AssertionError("Clarification must defer remaining alternatives and keep the field choices: " + page);
                } else {
                    String expected = switch (scenario) {
                        case "truncated" -> "response_truncated";
                        case "over-budget" -> "output_limit";
                        default -> "unsupported";
                    };
                    if (!"FAILED".equals(page.path("status").asText()) || !page.path("events").get(page.path("events").size() - 1).path("error").asText().equals(expected))
                        throw new AssertionError("Expected " + expected + " for " + scenario + ": " + page);
                }
                int expectedSends = switch (scenario) { case "initial" -> 1; case "clarify" -> 3; default -> 2; };
                if (sent.size() != expectedSends || fixture.previews.get() != previews + (success ? 1 : 0)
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

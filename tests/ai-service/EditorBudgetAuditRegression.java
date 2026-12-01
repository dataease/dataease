package io.dataease.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationManage;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static io.dataease.ai.ToolConversationRegression.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/** Compare the editor's terminal reason with actual loopback sends and authorized execution audit. */
final class EditorBudgetAuditRegression {
    static String reply(JsonNode request) throws Exception {
        var messages = request.path("messages");
        boolean first = !"tool".equals(messages.get(messages.size() - 1).path("role").asText());
        if (first && request.path("tools").findValuesAsText("name").contains("propose_calc_field"))
            return call("candidate", "propose_calc_field", JSON.writeValueAsString(Map.of(
                    "expression", "DATE_FORMAT([Price], '%Y')", "name", "Result", "deType", "0", "groupType", "d")));
        return call(first ? "first-topic" : "next-topic", "list_dialect_topics", JSON.writeValueAsString(Map.of(
                "query", first ? "ABS" : "MONTH", "offset", "0")));
    }

    static void verify(MockMvc mvc, AiConversationManage manage, List<JsonNode> sends, AtomicInteger previews) throws Exception {
        var settings = settings(mvc);
        int previous = settings.path("maxModelRequests").asInt();
        configure(mvc, settings, 2);
        try {
            for (String probe : List.of("sql-budget", "calc-budget", "calc-auth")) {
                boolean calc = probe.startsWith("calc");
                boolean auth = probe.endsWith("auth");
                String opening = calc ? CalcFieldRegression.opening() : JSON.writeValueAsString(Map.of(
                        "scene", "dataset-sql", "resourceId", "11", "editorId", probe, "sql", "SELECT 1"));
                var session = JSON.readTree(mvc.perform(post("/ai/conversations").contentType("application/json").content(opening))
                        .andReturn().getResponse().getContentAsByteArray());
                try {
                    sends.clear();
                    int before = previews.get();
                    String run = start(mvc, session, auth ? "probe-auth" : "probe-budget");
                    String execution = run.substring(run.lastIndexOf('/') + 1);
                    var page = terminal(mvc, run);
                    var events = page.path("events");
                    var last = events.get(events.size() - 1);
                    String reason = auth ? "provider_authentication" : "step_limit";
                    if (!reason.equals(last.path("error").asText()) || sends.size() != (auth ? 1 : 2)
                            || last.path("modelRequests").asInt(-1) != sends.size() || last.path("maxModelRequests").asInt(-1) != 2
                            || previews.get() != before)
                        throw new AssertionError(probe + " expected " + reason + " after " + sends.size() + " real sends: " + last);
                    if (calc && !auth) {
                        var messages = sends.get(1).path("messages");
                        var correction = JSON.readTree(messages.get(messages.size() - 1).path("content").asText());
                        if (!"DATE_FORMAT".equals(correction.path("function").asText()) || !events.toString().contains("unsupported_formula_function"))
                            throw new AssertionError("The completed validation and next model request must retain the rejected function");
                    }
                    audit(mvc, execution, sends.size(), auth ? 0 : 2, reason);
                } finally {
                    mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
                }
            }
            if ("1".equals(System.getenv("AI_EDITOR_BUDGET_BROWSER"))) {
                var service = ConversationSocketRegression.editorServer(manage);
                try {
                    service.start();
                    ConversationSocketRegression.browserSuite(service.getPort(), "dataset-calc-assistant-budget.live.spec.cjs");
                    var evidence = System.getenv("DATASET_BUDGET_EVIDENCE");
                    if (evidence != null) {
                        for (String line : java.nio.file.Files.readAllLines(java.nio.file.Path.of(evidence))) {
                            var row = JSON.readTree(line);
                            boolean auth = row.path("probe").asText().contains("auth");
                            audit(mvc, row.path("executionId").asText(), auth ? 1 : 2, auth ? 0 : 2, auth ? "provider_authentication" : "step_limit");
                        }
                    }
                } finally {
                    service.stop();
                    service.destroy();
                }
            }
        } finally { configure(mvc, settings(mvc), previous); }
    }

    private static void audit(MockMvc mvc, String execution, int sends, int tools, String reason) throws Exception {
        var detail = JSON.readTree(mvc.perform(get("/ai/audit/" + execution)).andReturn().getResponse().getContentAsByteArray());
        var kinds = detail.path("entries").findValuesAsText("kind");
        if (!"FAILED".equals(detail.path("status").asText()) || !execution.equals(detail.path("executionId").asText())
                || java.util.Collections.frequency(kinds, "MODEL") != sends || java.util.Collections.frequency(kinds, "TOOL") != tools)
            throw new AssertionError("Unexpected execution audit " + execution + " status=" + detail.path("status") + " kinds=" + kinds);
        System.out.println("DIAG execution=" + execution + " reason=" + reason + " model=" + sends + "/2 tools=" + tools + " previews=0 audit=" + kinds);
    }

    private static ObjectNode settings(MockMvc mvc) throws Exception {
        return (ObjectNode) JSON.readTree(mvc.perform(get("/ai/settings")).andReturn().getResponse().getContentAsByteArray());
    }
    private static void configure(MockMvc mvc, ObjectNode settings, int limit) throws Exception {
        settings.put("expectedVersion", settings.path("rowVersion").asLong()).put("maxModelRequests", limit);
        if (mvc.perform(post("/ai/settings").contentType("application/json").content(JSON.writeValueAsBytes(settings)))
                .andReturn().getResponse().getStatus() != 200) throw new AssertionError("Could not set model request limit");
    }
}

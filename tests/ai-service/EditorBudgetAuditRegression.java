package io.dataease.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.configuration.AiConfigurationManage;
import io.dataease.ai.engine.conversation.AiConversationManage;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static io.dataease.ai.ToolConversationRegression.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/** Compare the editor's terminal reason with actual loopback sends and authorized execution audit. */
final class EditorBudgetAuditRegression {
    static volatile CountDownLatch blockedReply;

    static String reply(JsonNode request) throws Exception {
        var messages = request.path("messages");
        var last = messages.get(messages.size() - 1);
        boolean first = !"tool".equals(last.path("role").asText());
        if (last.path("content").asText().contains("previousAttemptDiagnostics"))
            return frame(Map.of("content", "This is the new answer."), "stop");
        boolean followupLookup = messages.toString().contains("probe-candidate-then-lookup");
        boolean malformedProposal = messages.toString().contains("probe-candidate-then-malformed");
        if (!first && followupLookup)
            return call("followup-lookup", "list_dialect_topics", JSON.writeValueAsString(Map.of("query", "ABS", "offset", "0")));
        if (!first && malformedProposal)
            return call("malformed-proposal", request.path("tools").findValuesAsText("name").contains("propose_calc_field")
                    ? "propose_calc_field" : "propose_sql", "{}");
        if (followupLookup || malformedProposal || messages.toString().contains("probe-saved-candidate") || messages.toString().contains("probe-keep-two")) {
            boolean calc = request.path("tools").findValuesAsText("name").contains("propose_calc_field");
            boolean invalid = !first && messages.toString().contains("probe-saved-candidate");
            boolean followUp = first || !messages.toString().contains("probe-keep-two-completed");
            String identity = first ? "candidate-a" : "candidate-b";
            String proposal = calc ? call(identity, "propose_calc_field", JSON.writeValueAsString(Map.of(
                    "followUp", followUp, "expression", invalid ? "[Missing field] * 2" : first ? "[Price] * 2" : "[Price] * 3",
                    "name", "Result", "deType", "2", "groupType", "d")))
                    : call(identity, "propose_sql", JSON.writeValueAsString(Map.of(
                    "followUp", followUp, "sql", invalid ? "SELECT 1; SELECT 2" : first ? "SELECT 1 AS id" : "SELECT 2 AS id")));
            return proposal + "data: {\"choices\":[],\"usage\":{\"prompt_tokens\":9,\"completion_tokens\":2}}\n\n";
        }
        if (first && request.path("tools").findValuesAsText("name").contains("propose_calc_field"))
            return call("candidate", "propose_calc_field", JSON.writeValueAsString(Map.of(
                    "expression", "DATE_FORMAT([Missing field], '%Y')", "name", "Result", "deType", "0", "groupType", "d")));
        return call(first ? "first-topic" : "next-topic", "list_dialect_topics", JSON.writeValueAsString(Map.of(
                "query", first ? "ABS" : "MONTH", "offset", "0")));
    }

    static void verify(MockMvc mvc, AiConversationManage manage, List<JsonNode> sends, CalcFieldRegression calculated,
                       AtomicBoolean firstResourceAllowed, AiConfigurationManage config) throws Exception {
        var settings = settings(mvc);
        int previous = settings.path("maxModelRequests").asInt();
        configure(mvc, settings, 2);
        calculated.previewMode = "interrupted-suggestions";
        try {
            for (String probe : List.of("sql-budget", "calc-budget", "calc-auth")) {
                boolean calc = probe.startsWith("calc");
                boolean auth = probe.endsWith("auth");
                String opening = calc ? CalcFieldRegression.opening() : JSON.writeValueAsString(Map.of(
                        "scene", "dataset-sql", "resourceId", "11", "editorId", probe, "sql", "SELECT 1 AS id"));
                var session = JSON.readTree(mvc.perform(post("/ai/conversations").contentType("application/json").content(opening))
                        .andReturn().getResponse().getContentAsByteArray());
                try {
                    sends.clear();
                    int before = calculated.previews.get();
                    String run = start(mvc, session, auth ? "probe-auth" : "probe-budget");
                    String execution = run.substring(run.lastIndexOf('/') + 1);
                    var page = terminal(mvc, run);
                    var events = page.path("events");
                    var last = events.get(events.size() - 1);
                    String reason = auth ? "provider_authentication" : "step_limit";
                    if (!reason.equals(last.path("error").asText()) || sends.size() != (auth ? 1 : 2)
                            || last.path("modelRequests").asInt(-1) != sends.size() || last.path("maxModelRequests").asInt(-1) != 2
                            || calculated.previews.get() != before)
                        throw new AssertionError(probe + " expected " + reason + " after " + sends.size() + " real sends: " + last);
                    if (calc && !auth) {
                        var messages = sends.get(1).path("messages");
                        var correction = JSON.readTree(messages.get(messages.size() - 1).path("content").asText());
                        if (!"invalid_formula".equals(correction.path("code").asText()) || !events.toString().contains("invalid_formula"))
                            throw new AssertionError("The invalid reference must appear in the validation step and next model request");
                    }
                    audit(mvc, execution, sends.size(), auth ? 0 : 2, reason);
                } finally {
                    mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
                }
            }
            for (boolean calc : List.of(false, true)) for (String probe : List.of(
                    "probe-saved-candidate", "probe-candidate-then-lookup", "probe-candidate-then-malformed")) {
                String opening = calc ? CalcFieldRegression.opening() : JSON.writeValueAsString(Map.of(
                        "scene", "dataset-sql", "resourceId", "11", "editorId", "sql-saved", "sql", "SELECT 1 AS id"));
                var session = JSON.readTree(mvc.perform(post("/ai/conversations").contentType("application/json").content(opening))
                        .andReturn().getResponse().getContentAsByteArray());
                try {
                    sends.clear();
                    var run = start(mvc, session, probe);
                    var page = terminal(mvc, run);
                    var events = page.path("events");
                    var last = events.get(events.size() - 1);
                    if (!"FAILED".equals(page.path("status").asText()) || !"step_limit".equals(last.path("error").asText())
                            || sends.size() != 2 || last.path("modelRequests").asInt() != 2)
                        throw new AssertionError(probe + " expected a quota failure after two model sends: " + page);
                    var candidates = page.path("suggestions");
                    if (candidates.size() != 1 || !candidates.get(0).hasNonNull("candidateId"))
                        throw new AssertionError("The earlier applicable candidate must survive the quota failure: " + page);
                    var checked = mvc.perform(post(run + "/check-application").contentType("application/json")
                            .content(application(session, candidates.get(0)))).andReturn().getResponse();
                    var result = JSON.readTree(checked.getContentAsByteArray());
                    if (checked.getStatus() != 200 || sends.size() != 2 || (calc
                            ? !"[102] * 2".equals(result.at("/calcField/boundExpression").asText()) || !"DETAIL_PASS".equals(result.at("/calcField/validation").asText())
                            : !"SELECT 1 AS id".equals(result.path("sql").asText())))
                        throw new AssertionError("Application must return the preserved candidate: " + result);
                    System.out.println("PASS " + (calc ? "calc-field" : "dataset-sql")
                            + " " + probe + ": candidate applied after step_limit, actual requests=2");
                } finally {
                    mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
                }
            }
            for (boolean calc : List.of(false, true)) verifyVersions(mvc, sends, calc, "completed", firstResourceAllowed, config);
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
            configure(mvc, settings(mvc), 3);
            for (boolean calc : List.of(false, true)) {
                for (String ending : List.of("stop", "model-error"))
                    verifyVersions(mvc, sends, calc, ending, firstResourceAllowed, config);
            }
            configure(mvc, settings(mvc).put("interactiveTimeoutSeconds", 60), 3);
            verifyVersions(mvc, sends, false, "lease", firstResourceAllowed, config);
            configure(mvc, settings(mvc).put("interactiveTimeoutSeconds", 10), 3);
            verifyVersions(mvc, sends, true, "timeout", firstResourceAllowed, config);
        } finally {
            calculated.previewMode = "";
            configure(mvc, settings(mvc).put("interactiveTimeoutSeconds", settings.path("interactiveTimeoutSeconds").asInt()), previous);
        }
    }

    private static void verifyVersions(MockMvc mvc, List<JsonNode> sends, boolean calc, String ending,
                                       AtomicBoolean firstResourceAllowed, AiConfigurationManage config) throws Exception {
        String opening = calc ? CalcFieldRegression.opening() : JSON.writeValueAsString(Map.of(
                "scene", "dataset-sql", "resourceId", "11", "editorId", "sql-versions", "sql", "SELECT 1 AS id"));
        var session = JSON.readTree(mvc.perform(post("/ai/conversations").contentType("application/json").content(opening))
                .andReturn().getResponse().getContentAsByteArray());
        try {
            sends.clear();
            blockedReply = new CountDownLatch(1);
            var run = start(mvc, session, "probe-keep-two-" + ending + (calc ? "" : " with the constant output id"));
            boolean completed = "completed".equals(ending);
            int expectedSends = completed ? 2 : 3;
            if ("stop".equals(ending) || "lease".equals(ending)) {
                // The third actual request is sent only after both distinct proposals were validated.
                for (int attempt = 0; sends.size() < expectedSends && attempt < 200; attempt++) Thread.sleep(20);
                if (sends.size() != expectedSends) throw new AssertionError("Third controlled model request did not start");
                if ("stop".equals(ending)) {
                    var active = JSON.readTree(mvc.perform(get(run + "/events").param("after", "0"))
                            .andReturn().getResponse().getContentAsByteArray());
                    if (!"RUNNING".equals(active.path("status").asText()) || active.path("suggestions").size() != 2)
                        throw new AssertionError("Both checked cards must be available while the explanation is still running");
                    enableService(config, false);
                    var stopped = JSON.readTree(mvc.perform(post(run + "/stop")).andReturn().getResponse().getContentAsByteArray());
                    if (!active.path("suggestions").equals(stopped.path("suggestions")))
                        throw new AssertionError("Stopping must preserve the already displayed cards and their identities");
                } else Thread.sleep(31_000);
            }
            var page = terminal(mvc, run);
            String status = completed ? "COMPLETED" : "stop".equals(ending) ? "CANCELLED" : "FAILED";
            String reason = switch (ending) {
                case "stop" -> "cancelled";
                case "model-error" -> "provider_authentication";
                case "lease" -> "connection_interrupted";
                case "timeout" -> "execution_timeout";
                default -> "";
            };
            var events = page.path("events");
            var last = events.get(events.size() - 1);
            var candidates = page.path("suggestions");
            if (!status.equals(page.path("status").asText()) || !reason.equals(last.path("error").asText(""))
                    || last.path("modelRequests").asInt() != expectedSends || sends.size() != expectedSends
                    || page.at("/metering/inputTokens").asInt() != 18 || page.at("/metering/outputTokens").asInt() != 4
                    || !(completed ? "COMPLETE" : "PARTIAL").equals(page.at("/metering/usageStatus").asText())
                    || candidates.size() != 2)
                throw new AssertionError("Expected both original suggestions and " + status + " / " + ending + ": " + page);
            if (completed && !candidates.get(1).path("candidateId").equals(page.at("/result/candidateId")))
                throw new AssertionError("The last allowed model request must complete with the last candidate");
            if ("lease".equals(ending)) {
                var summary = JSON.readTree(mvc.perform(get("/ai/audit/" + page.path("executionId").asText() + "/summary"))
                        .andReturn().getResponse().getContentAsByteArray());
                if (!status.equals(summary.path("status").asText()) || !reason.equals(summary.path("failureCode").asText()))
                    throw new AssertionError("Lease expiry must retain connection_interrupted in the execution audit: " + summary);
            }
            var resumed = JSON.readTree(mvc.perform(get(run + "/events").param("after", page.path("cursor").asText()))
                    .andReturn().getResponse().getContentAsByteArray());
            if (!candidates.equals(resumed.path("suggestions")) || !resumed.path("events").isEmpty())
                throw new AssertionError("Catch-up must preserve identities without replaying already acknowledged events: " + resumed);
            boolean checkAudit = "stop".equals(ending);
            String summaryPath = "/ai/audit/" + page.path("executionId").asText() + "/summary";
            var original = checkAudit ? summary(mvc, summaryPath) : null;
            long total = checkAudit ? summary(mvc, "/ai/audit").path("total").asLong() : 0;
            for (int index = 0; index < candidates.size(); index++) {
                var candidate = candidates.get(index);
                var response = mvc.perform(post(run + "/check-application").contentType("application/json")
                        .content(application(session, candidate))).andReturn().getResponse();
                var result = JSON.readTree(response.getContentAsByteArray());
                List<String> expected = calc ? List.of("[102] * 2", "[102] * 3")
                        : List.of("SELECT 1 AS id", "SELECT 2 AS id");
                if (response.getStatus() != 200 || !candidate.path("candidateId").equals(result.path("candidateId"))
                        || (calc && !"DETAIL_PASS".equals(result.at("/calcField/validation").asText()))
                        || !expected.get(index).equals(result.at(calc ? "/calcField/boundExpression" : "/sql").asText())
                        || sends.size() != expectedSends)
                    throw new AssertionError("Applying each candidate must preserve its original version: " + result);
            }
            if ("model-error".equals(ending)) {
                var retried = JSON.readTree(mvc.perform(post(run + "/retry").contentType("application/json")
                        .content(JSON.writeValueAsBytes(Map.of("retryKey", "new-answer", "expectedAttemptId", page.path("attemptId").asText()))))
                        .andReturn().getResponse().getContentAsByteArray());
                var retryRun = run.substring(0, run.lastIndexOf('/') + 1) + retried.path("executionId").asText();
                var retryResult = terminal(mvc, retryRun);
                if (!"COMPLETED".equals(retryResult.path("status").asText()) || !retryResult.path("suggestions").isEmpty()
                        || !candidates.equals(terminal(mvc, run).path("suggestions")) || sends.size() != 4)
                    throw new AssertionError("Retry must keep the original candidates attached to the original answer");
            }
            if (checkAudit) {
                var stale = ((ObjectNode) session).deepCopy().put("draftVersion", "stale");
                applicationRefused(mvc, run, stale, candidates.get(0), "scope_changed");
                firstResourceAllowed.set(false);
                try {
                    applicationRefused(mvc, run, session, candidates.get(0), "forbidden");
                } finally { firstResourceAllowed.set(true); }
                if (total < 1 || total != summary(mvc, "/ai/audit").path("total").asLong()
                        || !original.equals(summary(mvc, summaryPath)) || sends.size() != expectedSends)
                    throw new AssertionError("Applying an existing suggestion cannot add or replace audit records or model calls");
            }
            System.out.println("PASS " + (calc ? "calc-field" : "dataset-sql") + " suggestions " + ending
                    + " status=" + status + " actual requests=" + expectedSends + ", restored and applied both original candidates");
        } finally {
            blockedReply.countDown();
            blockedReply = null;
            if ("stop".equals(ending)) enableService(config, true);
            mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
        }
    }

    private static JsonNode summary(MockMvc mvc, String path) throws Exception {
        var response = mvc.perform(get(path)).andReturn().getResponse();
        if (response.getStatus() != 200) throw new AssertionError("Could not read the authorized audit");
        return JSON.readTree(response.getContentAsByteArray());
    }

    private static void applicationRefused(MockMvc mvc, String run, JsonNode session, JsonNode candidate, String reason) throws Exception {
        var response = mvc.perform(post(run + "/check-application").contentType("application/json")
                .header("X-DE-Error-Contract", "2").content(application(session, candidate))).andReturn().getResponse();
        var error = JSON.readTree(response.getContentAsByteArray());
        if (response.getStatus() < 400 || !("i18n_ai_" + reason).equals(error.path("messageKey").asText())
                || error.hasNonNull("data") || response.getHeader("X-DE-AI-Audit-Request") != null)
            throw new AssertionError("An application refusal should not issue a new diagnostic number: " + error);
    }

    private static byte[] application(JsonNode session, JsonNode candidate) throws Exception {
        return JSON.writeValueAsBytes(Map.of("candidateId", candidate.path("candidateId").asText(),
                "contextVersion", session.path("contextVersion").asText(), "draftVersion", session.path("draftVersion").asText()));
    }

    private static void audit(MockMvc mvc, String execution, int sends, int tools, String reason) throws Exception {
        var detail = JSON.readTree(mvc.perform(get("/ai/audit/" + execution)).andReturn().getResponse().getContentAsByteArray());
        var kinds = detail.path("entries").findValuesAsText("kind");
        if (!"FAILED".equals(detail.path("status").asText()) || !execution.equals(detail.path("executionId").asText())
                || java.util.Collections.frequency(kinds, "MODEL") != sends || java.util.Collections.frequency(kinds, "TOOL") != tools)
            throw new AssertionError("Unexpected execution audit " + execution + " status=" + detail.path("status") + " kinds=" + kinds);
        System.out.println("DIAG execution=" + execution + " reason=" + reason + " model=" + sends + "/2 tools=" + tools + " audit=" + kinds);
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

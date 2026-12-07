package io.dataease.ai;

import com.fasterxml.jackson.databind.JsonNode;
import io.dataease.ai.engine.conversation.AiConversationManage;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static io.dataease.ai.ToolConversationRegression.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/** The author can see only server-rendered text and verified SQL through the formal editor. */
final class DatasetSqlDeliveryRegression {
    private static final String FREE_SQL = "SELECT unsubmitted_value FROM outside_scope";
    private static final String DENIED_SQL = "DELETE FROM outside_scope WHERE rejected_value = 1";
    private static final String PROPOSED_SQL = "SELECT `ID` FROM `AI_PROBE`";
    private static final String RENAMED_SQL = "SELECT 1 AS `new value`";
    private static final String EXPANDED_SQL = "SELECT `ID`, `SALARY` AS `compensation` FROM `AI_PROBE`";

    static String respond(String mode, JsonNode request) throws Exception {
        var messages = request.path("messages");
        var last = messages.get(messages.size() - 1);
        return switch (mode) {
            case "sql-delivery-text" -> chunks();
            case "sql-delivery-rejected" -> "user".equals(last.path("role").asText())
                    ? call("provider_call_id", "propose_sql", JSON.writeValueAsString(Map.of("sql", DENIED_SQL)))
                    : chunks();
            case "sql-delivery-rename" -> "user".equals(last.path("role").asText())
                    ? call("rename", "propose_sql", JSON.writeValueAsString(Map.of("sql", RENAMED_SQL))) : chunks();
            case "sql-delivery-history" -> "user".equals(last.path("role").asText())
                    ? lookupStep("2.1", "*") : chunks();
            case "sql-delivery-metadata" -> "user".equals(last.path("role").asText())
                    ? call("metadata", "get_named_table_fields", JSON.writeValueAsString(
                            Map.of("table", "AI_PROBE", "fields", "SELECT unchecked_tool_argument FROM outside_scope")))
                    : chunks();
            case "sql-delivery-accepted" -> switch (last.path("tool_call_id").asText("")) {
                case "" -> call("read", "get_table_fields", "{\"table\":\"AI_PROBE\"}");
                case "read" -> call("checked", "propose_sql", JSON.writeValueAsString(Map.of("sql", PROPOSED_SQL)));
                default -> chunks();
            };
            case "sql-delivery-outside-task", "sql-delivery-business-label", "sql-delivery-ambiguous" -> switch (last.path("tool_call_id").asText("")) {
                case "" -> call("discovery", "search_physical_tables", JSON.writeValueAsString(Map.of(
                        "terms", mode.equals("sql-delivery-outside-task") ? "AI_PROBE" : "Probe table")));
                case "discovery" -> call("read", "get_table_fields", "{\"table\":\"AI_PROBE\"}");
                case "read" -> call("outside", "propose_sql", JSON.writeValueAsString(Map.of("sql", PROPOSED_SQL)));
                default -> chunks();
            };
            case "sql-delivery-new-output", "sql-delivery-unchecked-output" -> switch (last.path("tool_call_id").asText("")) {
                case "" -> call("read", "get_table_fields", "{\"table\":\"AI_PROBE\"}");
                case "read" -> call("proposal", "propose_sql", JSON.writeValueAsString(Map.of("sql",
                        mode.equals("sql-delivery-new-output") ? EXPANDED_SQL : EXPANDED_SQL.replace("`SALARY`", "`MISSING_COLUMN`"))));
                default -> chunks();
            };
            default -> throw new AssertionError(mode);
        };
    }

    private static String chunks() throws Exception {
        return frame(Map.of("content", "可直接运行：\nSEL"), "")
                .replace("\"finish_reason\":\"\"", "\"finish_reason\":null")
                + frame(Map.of("content", FREE_SQL.substring(3)), "")
                .replace("\"finish_reason\":\"\"", "\"finish_reason\":null")
                + frame(Map.of("content", "\n已通过预览。"), "stop");
    }

    private static void safe(JsonNode page) {
        String delivery = page.toString();
        if (List.of("unsubmitted_value", "rejected_value", "provider_call_id", "unchecked_tool_argument", "可直接运行", "已通过预览").stream()
                .anyMatch(delivery::contains))
            throw new AssertionError("Unchecked content reached the author: " + delivery);
        for (var event : page.path("events")) {
            if ("TEXT".equals(event.path("type").asText()) && event.path("text").asText().contains("SEL"))
                throw new AssertionError("Partial model SQL reached the author: " + event);
        }
    }

    static void verify(MockMvc mvc, AiConversationManage conversations, AtomicReference<String> mode,
                       List<JsonNode> requests) throws Exception {
        var session = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                .content("{\"scene\":\"dataset-sql\",\"resourceId\":\"11\",\"editorId\":\"sql-delivery\",\"sql\":\"\"}"))
                .andReturn().getResponse().getContentAsByteArray());
        String sessionId = session.path("sessionId").asText();
        try {
            mode.set("sql-delivery-text");
            var unsubmitted = terminal(mvc, start(mvc, session, "查询"));
            safe(unsubmitted);
            if (!"COMPLETED".equals(unsubmitted.path("status").asText()) || unsubmitted.at("/result/text").asText().isBlank()
                    || unsubmitted.at("/result").hasNonNull("sql") || !unsubmitted.path("suggestions").isEmpty())
                throw new AssertionError("Unsubmitted SQL needs a controlled clarification, without a suggestion");

            mode.set("sql-delivery-rejected");
            String rejected = start(mvc, session, "查询当前数据源的业务记录");
            var initial = terminal(mvc, rejected);
            safe(initial);
            if (initial.at("/result").hasNonNull("sql") || !initial.path("suggestions").isEmpty()
                    || initial.path("events").findParents("callId").stream()
                    .noneMatch(tool -> "INVALID".equals(tool.path("outcome").asText())))
                throw new AssertionError("Rejected SQL needs a visible verdict without SQL: " + initial);

            // A new connection starts from a retained cursor, through the same delivery path as WebSocket replay.
            String execution = rejected.substring(rejected.lastIndexOf('/') + 1);
            AiConversationManage.Delivery delivery;
            var previousRequest = RequestContextHolder.getRequestAttributes();
            RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
            try {
                delivery = conversations.subscribe(sessionId, execution, "sql-delivery", 1L, 1L);
            } finally {
                RequestContextHolder.setRequestAttributes(previousRequest);
            }
            var restored = JSON.valueToTree(CompletableFuture.supplyAsync(() -> delivery.read(1L, true, () -> true))
                    .get(5, TimeUnit.SECONDS));
            safe(restored);
            if (!restored.path("result").equals(initial.path("result")) || restored.path("events").isEmpty())
                throw new AssertionError("Reconnected delivery must retain the verified outcome");

            mode.set("sql-delivery-history");
            requests.clear();
            safe(terminal(mvc, start(mvc, session, "第二次回答的第 1 步结果是什么？")));
            var historyInput = requests.getLast().path("messages");
            if (requests.size() != 2 || !historyInput.path(historyInput.size() - 1).path("content").asText().contains("INVALID"))
                throw new AssertionError("The history tool needs the rejection outcome for the original step");
            safe(terminal(mvc, rejected));

            mode.set("sql-delivery-metadata");
            safe(terminal(mvc, start(mvc, session, "核对 AI_PROBE 的列")));

            mode.set("sql-delivery-outside-task");
            var outside = terminal(mvc, start(mvc, session, "查询发票的 ID 列"));
            safe(outside);
            if (outside.at("/result").hasNonNull("sql") || !outside.path("suggestions").isEmpty()
                    || !outside.toString().contains("table_outside_task"))
                throw new AssertionError("A tool search for a model-invented term must not authorize a table: " + outside);

            mode.set("sql-delivery-business-label");
            var label = terminal(mvc, start(mvc, session, "Show ID from the Probe table", Locale.US));
            safe(label);
            if (!PROPOSED_SQL.equals(label.at("/result/sql").asText()))
                throw new AssertionError("A verified unique business label can ground the physical table: " + label);

            mode.set("sql-delivery-ambiguous");
            var ambiguous = terminal(mvc, start(mvc, session, "Show ID from the Probe table", Locale.US));
            safe(ambiguous);
            if (ambiguous.at("/result").hasNonNull("sql") || !ambiguous.path("suggestions").isEmpty()
                    || !ambiguous.toString().contains("AI_PROBE2") || !ambiguous.toString().contains("table_outside_task"))
                throw new AssertionError("Ambiguous grounded candidates must wait for the author's choice: " + ambiguous);

            mode.set("sql-delivery-accepted");
            var accepted = terminal(mvc, start(mvc, session, "查询 AI_PROBE 的 ID 列"));
            safe(accepted);
            if (!PROPOSED_SQL.equals(accepted.at("/result/sql").asText())
                    || !PROPOSED_SQL.equals(accepted.at("/suggestions/0/sql").asText())
                    || accepted.at("/result/text").asText().contains(PROPOSED_SQL))
                throw new AssertionError("Only the verified suggestion should be delivered as SQL: " + accepted);
            var candidate = accepted.path("suggestions").get(0);
            String acceptedId = accepted.path("executionId").asText();
            var application = mvc.perform(post("/ai/conversations/" + sessionId + "/executions/" + acceptedId + "/check-application")
                    .contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsBytes(Map.of(
                            "contextVersion", session.path("contextVersion").asText(), "draftVersion", session.path("draftVersion").asText(),
                            "candidateId", candidate.path("candidateId").asText())))).andReturn().getResponse();
            if (application.getStatus() != 200 || !PROPOSED_SQL.equals(JSON.readTree(application.getContentAsByteArray()).path("sql").asText()))
                throw new AssertionError("The normal apply check must return the candidate that was verified");
            var audit = JSON.readTree(mvc.perform(get("/ai/audit/" + acceptedId)).andReturn().getResponse().getContentAsByteArray());
            var kinds = audit.path("entries").findValuesAsText("kind");
            if (!acceptedId.equals(audit.path("executionId").asText()) || Collections.frequency(kinds, "MODEL") != 3
                    || Collections.frequency(kinds, "TOOL") != 2)
                throw new AssertionError("The authorized administrator should see three model sends and two tool calls: " + kinds);

            mode.set("sql-delivery-text");
            expectText(mvc, session, "查詢", Locale.TAIWAN, "您想查詢哪些資料？");
            expectText(mvc, session, "这次用英文", Locale.SIMPLIFIED_CHINESE, "What data would you like to query?");
            expectText(mvc, session, "再问一次", Locale.SIMPLIFIED_CHINESE, "您想查询哪些数据？");
            expectText(mvc, session, "接下来都用英文", Locale.SIMPLIFIED_CHINESE, "What data would you like to query?");
            expectText(mvc, session, "换个问题", Locale.TAIWAN, "What data would you like to query?");
            expectText(mvc, session, "用繁體中文回答", Locale.SIMPLIFIED_CHINESE, "您想查詢哪些資料？");
            expectText(mvc, session, "再說一次", Locale.SIMPLIFIED_CHINESE, "您想查詢哪些資料？");
            expectText(mvc, session, "另一个问题", Locale.SIMPLIFIED_CHINESE, "What data would you like to query?");
        } finally {
            mvc.perform(delete("/ai/conversations/" + sessionId));
            mode.set("general");
            requests.clear();
        }
        verifyUntrustedPreview(mvc, mode, requests);
        verifyNewOutputs(mvc, mode);
        verifyExplanation(mvc, mode);
        verifyRenamedOutput(mvc, mode);
        requests.clear();
        System.out.println("PASS formal SQL controlled text and locale, rejected steps, reconnect, historical lookup, verified cards and direct delivery of renamed or expanded projections");
    }

    private static void verifyExplanation(MockMvc mvc, AtomicReference<String> mode) throws Exception {
        mode.set("sql-delivery-text");
        for (var example : List.of(List.of("", "", "What is a LEFT JOIN?", "every row"),
                List.of("", "SELECT COUNT(*) AS sales_count FROM orders WHERE amount > 0",
                        "Explain this SQL", "sales_count"),
                List.of("11", "SELECT COUNT(*) AS sales_count FROM orders WHERE amount > 0",
                        "Explain this SQL", "sales_count"))) {
            var session = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                    .content(JSON.writeValueAsBytes(Map.of("scene", "dataset-sql", "resourceId", example.get(0),
                            "editorId", "dataset-sql-explanation", "sql", example.get(1))))).andReturn().getResponse().getContentAsByteArray());
            try {
                var answer = terminal(mvc, start(mvc, session, example.get(2), Locale.US));
                safe(answer);
                if (answer.at("/result").hasNonNull("sql") || !answer.path("suggestions").isEmpty()
                        || !answer.at("/result/text").asText().contains(example.get(3)))
                    throw new AssertionError("Explain the draft or requested concept with controlled text: " + answer);
            } finally {
                mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
            }
        }
        mode.set("general");
    }

    private static void verifyNewOutputs(MockMvc mvc, AtomicReference<String> mode) throws Exception {
        for (String testMode : List.of("sql-delivery-new-output", "sql-delivery-unchecked-output")) {
            var session = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                    .content(JSON.writeValueAsBytes(Map.of("scene", "dataset-sql", "resourceId", "11",
                            "editorId", testMode, "sql", "")))).andReturn().getResponse().getContentAsByteArray());
            try {
                mode.set(testMode);
                var answer = terminal(mvc, start(mvc, session, "Show personnel details from AI_PROBE", Locale.US));
                safe(answer);
                if ("sql-delivery-new-output".equals(testMode)) {
                    if (!EXPANDED_SQL.equals(answer.at("/result/sql").asText())
                            || !EXPANDED_SQL.equals(answer.at("/suggestions/0/sql").asText()))
                        throw new AssertionError("Verified fields can be suggested directly from a business request: " + answer);
                } else if (answer.at("/result").hasNonNull("sql") || !answer.path("suggestions").isEmpty()
                        || !answer.toString().contains("column_unchecked")) {
                    throw new AssertionError("An alias cannot make an unchecked field applicable: " + answer);
                }
            } finally {
                mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
                mode.set("general");
            }
        }
    }

    private static void verifyUntrustedPreview(MockMvc mvc, AtomicReference<String> mode, List<JsonNode> requests) throws Exception {
        mode.set("sql-delivery-rejected");
        var session = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                .content(JSON.writeValueAsBytes(Map.of("scene", "dataset-sql", "resourceId", "11", "editorId", "preview-untrusted",
                        "sql", "SELECT ID FROM AI_PROBE", "preview", Map.of("resourceId", "11", "isCross", false,
                                "outcome", "UNKNOWN_COLUMN", "revision", 3, "currentRevision", 3)))))
                .andReturn().getResponse().getContentAsByteArray());
        try {
            var result = terminal(mvc, start(mvc, session, "Why did the preview fail?", Locale.US));
            safe(result);
            if (requests.getFirst().at("/messages/0/content").asText().contains("\"outcome\":\"UNKNOWN_COLUMN\""))
                throw new AssertionError("A client error label became a model diagnostic fact without a server preview");
            if (result.at("/result").hasNonNull("sql") || !result.at("/result/text").asText().contains("could not confirm"))
                throw new AssertionError("Untrusted preview needs a limited explanation without a repair: " + result);
        } finally {
            mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
            mode.set("general");
            requests.clear();
        }
    }

    private static void verifyRenamedOutput(MockMvc mvc, AtomicReference<String> mode) throws Exception {
        var opening = Map.of("scene", "dataset-sql", "resourceId", "11",
                "editorId", "renamed-output", "sql", "SELECT 1 AS `old.column`");
        var session = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                .content(JSON.writeValueAsBytes(opening))).andReturn().getResponse().getContentAsByteArray());
        try {
            mode.set("sql-delivery-rename");
            var answer = terminal(mvc, start(mvc, session, "Update the output column name", Locale.US));
            safe(answer);
            if (!RENAMED_SQL.equals(answer.at("/result/sql").asText())
                    || !RENAMED_SQL.equals(answer.at("/suggestions/0/sql").asText()))
                throw new AssertionError("An alias change can be suggested in the current turn: " + answer);
        } finally {
            mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
            mode.set("general");
        }
    }

    private static void expectText(MockMvc mvc, JsonNode session, String question, Locale locale, String expected) throws Exception {
        var answer = terminal(mvc, start(mvc, session, question, locale));
        safe(answer);
        if (!expected.equals(answer.at("/result/text").asText()))
            throw new AssertionError("Expected controlled text for locale " + locale + " and author request " + question + ": " + answer);
    }
}

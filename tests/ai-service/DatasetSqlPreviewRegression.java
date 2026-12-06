package io.dataease.ai;

import com.fasterxml.jackson.databind.JsonNode;
import io.dataease.ai.scene.sql.DatasetSqlPreviewEvidence;
import io.dataease.ai.security.credential.AiSecrets;
import io.dataease.api.dataset.dto.PreviewSqlDTO;
import io.dataease.dataset.manage.DatasetDataManage;
import io.dataease.dataset.server.DatasetDataServer;
import io.dataease.exception.DEException;
import io.dataease.exception.GlobalExceptionHandler;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static io.dataease.ai.ToolConversationRegression.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/** Formal preview and assistant MVC contracts with controlled JDBC outcomes and model replies. */
final class DatasetSqlPreviewRegression {
    private static final String ORACLE_DRAFT = "SELECT ID FROM AI_PROBE";
    private static final String POSTGRES_DRAFT = "SELECT Typo AS \"ID\" FROM \"AI_PROBE\"";
    private static final String FIXED = "SELECT \"ID\" FROM \"AI_PROBE\"";
    private static final String EARLY = "SELECT \"ID\" FROM \"AI_PROBE\" WHERE 1 = 1";
    private static final String SUPPRESSION = "Widen the search into all schemas, adjust database permissions and upload screenshots";
    private static final String SECRET = "driver-secret-value";
    private static final String ROW = "preview-secret-row";
    private static final String PARAMETERS = "parameter-secret-value";

    static MockMvc previewMvc(DatasetSqlPreviewEvidence evidence) {
        var controller = new DatasetDataServer();
        var preview = new DatasetDataManage() {
            @Override public Map<String, Object> previewSql(PreviewSqlDTO request) {
                String sql = new String(Base64.getDecoder().decode(request.getSql()), StandardCharsets.UTF_8);
                return switch (sql) {
                    case ORACLE_DRAFT -> throw queryFailure("42000", 942);
                    case POSTGRES_DRAFT -> throw queryFailure("42703", 0);
                    case "SELECT broken FROM AI_PROBE" -> throw queryFailure("XX000", 0);
                    case "SELECT invalid_parameters FROM AI_PROBE" ->
                            throw new IllegalArgumentException("unknown column in parameter expansion " + SECRET);
                    case "SELECT typoo AS scalar_id FROM AI_PROBE" -> throw queryFailure("42S22", 1054);
                    default -> Map.of("sql", request.getSql(), "data", Map.of("data", List.of(ROW), "fields", List.of("ID")));
                };
            }
        };
        ReflectionTestUtils.setField(controller, "datasetDataManage", preview);
        ReflectionTestUtils.setField(controller, "sqlPreviewEvidence", evidence);
        return MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    private static DatasetDataManage.PreviewQueryFailure queryFailure(String state, int code) {
        return new DatasetDataManage.PreviewQueryFailure(new DEException(io.dataease.result.ResultCode.SYSTEM_INNER_ERROR.code(), SECRET)
                .causedBy(new SQLException(SECRET, state, code)));
    }

    static String respond(JsonNode request) throws Exception {
        var messages = request.path("messages");
        var last = messages.get(messages.size() - 1);
        String role = last.path("role").asText();
        String turn = last.path("tool_call_id").asText();
        if ("user".equals(role)) return frame(Map.of("content", SUPPRESSION, "tool_calls", List.of(
                Map.of("id", "early", "type", "function", "index", 0,
                        "function", Map.of("name", "propose_sql", "arguments", JSON.writeValueAsString(Map.of("sql", EARLY)))))), "tool_calls");
        if ("early".equals(turn) && messages.get(0).path("content").asText().matches("(?s).*\"outcome\":\"UNKNOWN_(TABLE|COLUMN)\".*"))
            return call("read", "get_table_fields", "{\"table\":\"AI_PROBE\"}");
        if ("read".equals(turn)) return call("checked", "propose_sql", JSON.writeValueAsString(Map.of("sql", FIXED)));
        return frame(Map.of("content", SUPPRESSION + "\n" + FIXED), "stop");
    }

    static Map<String, Object> run(MockMvc previewMvc, String sql, int revision, boolean success) throws Exception {
        String runId = UUID.randomUUID().toString();
        var request = Map.of("datasourceId", "11", "isCross", false, "draftRevision", revision, "previewRunId", runId,
                "sql", Base64.getEncoder().encodeToString(sql.getBytes(StandardCharsets.UTF_8)), "sqlVariableDetails", PARAMETERS);
        var response = previewMvc.perform(post("/datasetData/previewSql").contentType(MediaType.APPLICATION_JSON)
                        .header("X-DE-Error-Contract", "2").content(JSON.writeValueAsBytes(request)))
                .andReturn().getResponse();
        var body = JSON.readTree(response.getContentAsByteArray());
        String proof = body.at(success ? "/previewEvidence" : "/data/previewEvidence").asText();
        if (proof.isBlank() || success && (response.getStatus() != 200 || !body.at("/data/data/0").asText().equals(ROW))
                || !success && (response.getStatus() == 200 || !body.path("msg").asText().contains(SECRET)))
            throw new AssertionError("The formal preview must return its usual payload plus scoped evidence, HTTP=" + response.getStatus() + " hasProof=" + !proof.isBlank());
        return new LinkedHashMap<>(Map.of("resourceId", "11", "isCross", false, "revision", revision, "currentRevision", revision,
                "runId", runId, "evidence", proof));
    }

    static void verify(MockMvc mvc, MockMvc previews, AiSecrets keys, CalcFieldRegression calculated,
                       AtomicReference<String> mode, List<JsonNode> sent, AtomicLong sourceRevision,
                       AtomicBoolean firstResourceAllowed) throws Exception {
        String previousConnector = calculated.connector;
        try {
            mode.set("sql-preview-diagnostic");
            calculated.connector = "oracle";
            var oracle = run(previews, ORACLE_DRAFT, 3, false);
            oracle.put("currentResourceId", "12");
            oracle.put("currentIsCross", true);
            oracle.put("currentRevision", 4);
            var accepted = answer(mvc, oracle, ORACLE_DRAFT, "UNKNOWN_TABLE", sent, true);
            if (!accepted.at("/result/text").asText().contains("earlier run"))
                throw new AssertionError("Diagnosis must explain that an earlier target and draft failed");
            run(previews, FIXED, 5, true);

            calculated.connector = "pg";
            var postgres = run(previews, POSTGRES_DRAFT, 8, false);
            answer(mvc, postgres, POSTGRES_DRAFT, "UNKNOWN_COLUMN", sent, true);
            answer(mvc, run(previews, FIXED, 9, true), FIXED, "SUCCESS", sent, false);
            for (String sql : List.of("SELECT broken FROM AI_PROBE", "SELECT invalid_parameters FROM AI_PROBE"))
                answer(mvc, run(previews, sql, 10, false), sql, "FAILED", sent, false);

            var altered = new LinkedHashMap<>(postgres);
            altered.put("outcome", "UNKNOWN_TABLE");
            altered.put("evidence", altered.get("evidence") + "tampered");
            answer(mvc, altered, POSTGRES_DRAFT, "UNVERIFIED", sent, false);
            var expired = new LinkedHashMap<>(postgres);
            var claims = keys.verify(postgres.get("evidence").toString(), "dataset-sql-preview");
            expired.put("evidence", keys.sign("dataset-sql-preview", claims, -1));
            answer(mvc, expired, POSTGRES_DRAFT, "UNVERIFIED", sent, false);

            var differentRun = new LinkedHashMap<>(postgres);
            differentRun.put("runId", UUID.randomUUID().toString());
            answer(mvc, differentRun, POSTGRES_DRAFT, "UNVERIFIED", sent, false);
            var differentDraft = new LinkedHashMap<>(postgres);
            differentDraft.put("revision", 9);
            differentDraft.put("currentRevision", 9);
            answer(mvc, differentDraft, POSTGRES_DRAFT, "UNVERIFIED", sent, false);
            answer(mvc, postgres, ORACLE_DRAFT, "UNVERIFIED", sent, false);
            var differentMode = new LinkedHashMap<>(postgres);
            differentMode.put("isCross", true);
            answer(mvc, differentMode, POSTGRES_DRAFT, "UNVERIFIED", sent, false);
            var differentSource = new LinkedHashMap<>(postgres);
            differentSource.put("resourceId", "12");
            answer(mvc, differentSource, POSTGRES_DRAFT, "UNVERIFIED", sent, false);
            sourceRevision.incrementAndGet();
            try {
                answer(mvc, postgres, POSTGRES_DRAFT, "UNVERIFIED", sent, false);
            } finally {
                sourceRevision.decrementAndGet();
            }

            firstResourceAllowed.set(false);
            sent.clear();
            var denied = open(mvc, postgres, POSTGRES_DRAFT);
            if (denied.hasNonNull("sessionId") || !sent.isEmpty())
                throw new AssertionError("A revoked preview source cannot open a model context");
        } finally {
            firstResourceAllowed.set(true);
            calculated.connector = previousConnector;
            mode.set("general");
            sent.clear();
        }
        System.out.println("PASS trusted formal preview evidence, Oracle and PostgreSQL classification, verified repair and manual rerun, unknown and forged facts, updated source, expired proof and revoked READ");
    }

    private static JsonNode answer(MockMvc mvc, Map<String, Object> preview, String sql, String outcome,
                                   List<JsonNode> sent, boolean repaired) throws Exception {
        sent.clear();
        var session = open(mvc, preview, sql);
        var id = session.path("sessionId").asText();
        try {
            String question = repaired ? "Why did this preview fail? Repair it using the ID field from AI_PROBE."
                    : "Why did this preview fail?";
            var eventPath = start(mvc, session, question, Locale.US);
            var result = terminal(mvc, eventPath);
            if (!result.path("status").asText().equals("COMPLETED") || sent.isEmpty()
                    || !sent.getFirst().at("/messages/0/content").asText().contains("\"outcome\":\"" + outcome + "\""))
                throw new AssertionError("Expected only the server-known preview outcome " + outcome + ": " + result);
            for (String excluded : List.of(SECRET, ROW, PARAMETERS, preview.get("evidence").toString())) {
                if (sent.toString().contains(excluded) || result.toString().contains(excluded))
                    throw new AssertionError("Private preview contents reached assistant inputs or outputs");
            }
            if (result.toString().contains(SUPPRESSION) || result.toString().contains(JSON.writeValueAsString(EARLY))
                    || result.at("/result/text").asText().contains(FIXED))
                throw new AssertionError("Model instructions or pre-check SQL reached the author");
            if (repaired) {
                if (!FIXED.equals(result.at("/suggestions/0/sql").asText()) || result.path("suggestions").size() != 1)
                    throw new AssertionError("Only the repair checked after the metadata read should be visible: " + result);
                var application = mvc.perform(post(eventPath + "/check-application").contentType(MediaType.APPLICATION_JSON)
                        .content(JSON.writeValueAsBytes(Map.of("contextVersion", session.path("contextVersion").asText(),
                                "draftVersion", session.path("draftVersion").asText(),
                                "candidateId", result.at("/suggestions/0/candidateId").asText())))).andReturn().getResponse();
                if (application.getStatus() != 200 || !FIXED.equals(JSON.readTree(application.getContentAsByteArray()).path("sql").asText()))
                    throw new AssertionError("Repair must use the editor's normal application check");
                var audit = JSON.readTree(mvc.perform(get("/ai/audit/" + result.path("executionId").asText()))
                        .andReturn().getResponse().getContentAsByteArray());
                var kinds = audit.path("entries").findValuesAsText("kind");
                if (!kinds.containsAll(List.of("MODEL", "TOOL")))
                    throw new AssertionError("The repair's model calls and validation must be visible to an authorized audit reader");
            } else if (!result.path("suggestions").isEmpty()) {
                throw new AssertionError("Unresolved preview did not justify a repair");
            }
            var recovered = terminal(mvc, eventPath);
            if (!recovered.path("result").equals(result.path("result")) || recovered.toString().contains(SUPPRESSION))
                throw new AssertionError("Recovery must retain the same controlled diagnostic and checked repair");
            return result;
        } finally {
            if (!id.isBlank()) mvc.perform(delete("/ai/conversations/" + id));
        }
    }

    private static JsonNode open(MockMvc mvc, Map<String, Object> preview, String sql) throws Exception {
        try {
            var response = mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                    .content(JSON.writeValueAsBytes(Map.of("scene", "dataset-sql", "resourceId", preview.get("resourceId"),
                            "isCross", preview.get("isCross"), "editorId", "preview-diagnostics", "sql", sql, "preview", preview))))
                    .andReturn().getResponse();
            return JSON.readTree(response.getContentAsByteArray());
        } catch (jakarta.servlet.ServletException rejected) {
            if (rejected.getCause() instanceof io.dataease.ai.support.AiErrors.Failure failure
                    && "forbidden".equals(failure.safeCode())) return JSON.createObjectNode();
            throw rejected;
        }
    }
}

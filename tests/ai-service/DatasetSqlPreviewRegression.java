package io.dataease.ai;

import com.fasterxml.jackson.databind.JsonNode;
import io.dataease.ai.scene.sql.DatasetSqlPreviewEvidence;
import io.dataease.ai.security.credential.AiSecrets;
import io.dataease.api.dataset.dto.PreviewSqlDTO;
import io.dataease.dataset.manage.DatasetDataManage;
import io.dataease.dataset.server.DatasetDataServer;
import io.dataease.datasource.provider.CalciteProvider;
import io.dataease.exception.DEException;
import io.dataease.exception.GlobalExceptionHandler;
import io.dataease.extensions.datasource.dto.DatasourceRequest;
import io.dataease.extensions.datasource.dto.DatasourceSchemaDTO;
import org.h2.tools.SimpleResultSet;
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
import java.util.function.Function;

import static io.dataease.ai.ToolConversationRegression.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/** Formal preview and assistant MVC contracts with controlled JDBC outcomes and model replies. */
final class DatasetSqlPreviewRegression {
    private static final String ORACLE_DRAFT = "SELECT ID FROM AI_PROBE";
    private static final String CROSS_DRAFT = "SELECT OLD_ID FROM AI_PROBE";
    private static final String POSTGRES_DRAFT = "SELECT Typo AS \"ID\" FROM \"AI_PROBE\"";
    private static final String FIXED = "SELECT \"ID\" FROM \"AI_PROBE\"";
    private static final String INVALID_FUNCTION = "SELECT UNKNOWN_FUNCTION(\"ID\") FROM \"AI_PROBE\"";
    private static final String FUNCTION_ERROR = "函数 UNKNOWN_FUNCTION 不支持当前参数类型。";
    private static final String COLUMN_ERROR = "column \"typo\" does not exist";
    private static final String REPAIR = "为什么报错，帮我改一下";
    private static final String CHECK = "I will check the SQL from the selected preview.";
    private static final String SECRET = "driver-secret-value";
    private static final String ROW = "preview-secret-row";
    private static final String PARAMETERS = "parameter-secret-value";

    static DatasetDataManage assistantPreview() {
        return new DatasetDataManage() {
            @Override public AssistantSqlPreview previewAssistantSql(PreviewSqlDTO request, long deadline) {
                String sql = new String(Base64.getDecoder().decode(request.getSql()), StandardCharsets.UTF_8);
                if (sql.contains("MISSING_COLUMN")) throw queryFailure("42S22", 1054);
                if (sql.endsWith(" AS PREVIEW_ERROR")) throw new IllegalStateException(SECRET);
                if (sql.endsWith("WHERE 1 = 0")) return new AssistantSqlPreview("NO_PREVIEW_ROWS", false);
                if (INVALID_FUNCTION.equals(sql)) throw queryFailure(new SQLException(FUNCTION_ERROR, "XX000"));
                boolean missing = sql.contains("$[minimum]");
                if (missing && !sql.contains("$f2cde[123456789012345678]")) throw new AssertionError("Missing system ID for preview");
                return new AssistantSqlPreview("PREVIEW_PASS", missing);
            }
        };
    }

    static MockMvc previewMvc(DatasetSqlPreviewEvidence evidence) {
        var controller = new DatasetDataServer();
        var preview = new DatasetDataManage() {
            @Override public Map<String, Object> previewSql(PreviewSqlDTO request) {
                String sql = new String(Base64.getDecoder().decode(request.getSql()), StandardCharsets.UTF_8);
                return switch (sql) {
                    case ORACLE_DRAFT -> throw queryFailure("42000", 942);
                    case CROSS_DRAFT -> crossRowFailure(this);
                    case POSTGRES_DRAFT -> throw queryFailure(new SQLException(COLUMN_ERROR, "42703"));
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
        return queryFailure(new SQLException(SECRET, state, code));
    }

    private static DatasetDataManage.PreviewQueryFailure queryFailure(SQLException cause) {
        return new DatasetDataManage.PreviewQueryFailure(new DEException(io.dataease.result.ResultCode.SYSTEM_INNER_ERROR.code(), SECRET)
                .causedBy(cause));
    }

    private static Map<String, Object> crossRowFailure(DatasetDataManage data) {
        var source = new DatasourceSchemaDTO();
        source.setType("oracle");
        var request = new DatasourceRequest();
        request.setDsList(Map.of(11L, source));
        request.setIsCross(true);
        request.setQuery(CROSS_DRAFT);
        request.setRetainSqlFailureCause(true);
        try (var rows = new SimpleResultSet() {
            @Override public boolean next() throws SQLException {
                var failure = new SQLException(SECRET);
                failure.setNextException(new SQLException("invalid identifier \"OLD_ID\"", "42000", 904));
                throw failure;
            }
        }) {
            rows.addColumn("ID", java.sql.Types.INTEGER, 10, 0);
            Function<DatasourceRequest, Object> read = query ->
                    ReflectionTestUtils.invokeMethod(new CalciteProvider(), "getDataResult", rows, query);
            return ReflectionTestUtils.invokeMethod(data, "previewQuery", request, read);
        }
    }

    static String respond(JsonNode request) throws Exception {
        var messages = request.path("messages");
        var last = messages.get(messages.size() - 1);
        String role = last.path("role").asText();
        String turn = last.path("tool_call_id").asText();
        if ("user".equals(role) && last.path("content").asText().equals("Check this preview"))
            return frame(Map.of("content", "Checking"), "length");
        if ("user".equals(role) && !last.path("content").asText().contains(REPAIR))
            return frame(Map.of("content", "The preview alone does not establish the cause."), "stop");
        if ("user".equals(role)) return frame(Map.of("content", CHECK, "tool_calls", List.of(
                Map.of("id", "read", "type", "function", "index", 0,
                        "function", Map.of("name", "get_table_fields", "arguments", "{\"table\":\"AI_PROBE\"}")))), "tool_calls");
        var feedback = JSON.readTree(last.path("content").asText());
        if ("read".equals(turn) && feedback.path("fields").findValuesAsText("name").contains("ID"))
            return call("trial", "propose_sql", JSON.writeValueAsString(Map.of("sql", INVALID_FUNCTION)));
        if ("trial".equals(turn) && "INVALID".equals(feedback.path("status").asText())
                && "VALIDATION".equals(feedback.path("reason").asText())
                && FUNCTION_ERROR.equals(feedback.path("databaseError").asText()))
            return call("checked", "propose_sql", JSON.writeValueAsString(Map.of("sql", FIXED)));
        return frame(Map.of("content", "The available preview information does not confirm a repair."), "stop");
    }

    static Map<String, Object> run(MockMvc previewMvc, String sql, int revision, boolean success) throws Exception {
        String runId = UUID.randomUUID().toString();
        boolean cross = CROSS_DRAFT.equals(sql);
        var request = Map.of("datasourceId", "11", "isCross", cross, "draftRevision", revision, "previewRunId", runId,
                "sql", Base64.getEncoder().encodeToString(sql.getBytes(StandardCharsets.UTF_8)), "sqlVariableDetails", PARAMETERS);
        var response = previewMvc.perform(post("/datasetData/previewSql").contentType(MediaType.APPLICATION_JSON)
                        .header("X-DE-Error-Contract", "2").content(JSON.writeValueAsBytes(request)))
                .andReturn().getResponse();
        var body = JSON.readTree(response.getContentAsByteArray());
        String proof = body.at(success ? "/previewEvidence" : "/data/previewEvidence").asText();
        if (proof.isBlank() || success && (response.getStatus() != 200 || !body.at("/data/data/0").asText().equals(ROW))
                || !success && (response.getStatus() == 200 || !body.path("msg").asText().contains(SECRET)))
            throw new AssertionError("The formal preview must return its usual payload plus scoped evidence, HTTP=" + response.getStatus() + " hasProof=" + !proof.isBlank());
        return new LinkedHashMap<>(Map.of("resourceId", "11", "isCross", cross, "revision", revision, "currentRevision", revision,
                "runId", runId, "evidence", proof));
    }

    static void verifyInconsistentRevision(MockMvc mvc, MockMvc previews) throws Exception {
        var stale = run(previews, FIXED, 4, true);
        stale.put("currentRevision", 3);
        var response = mvc.perform(post("/ai/conversations").header("X-DE-Error-Contract", "2")
                .contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsBytes(Map.of("scene", "dataset-sql",
                        "resourceId", "11", "isCross", false, "editorId", "preview-diagnostics", "sql", FIXED,
                        "preview", stale, "openKey", "stale-sql-preview")))).andReturn().getResponse();
        var error = JSON.readTree(response.getContentAsByteArray());
        if (response.getStatus() != 400 || !"i18n_ai_sql_preview_invalid".equals(error.path("messageKey").asText())
                || !"REJECTED".equals(error.at("/data/admission").asText()) || error.toString().contains(FIXED))
            throw new AssertionError("Inconsistent SQL preview revisions must prompt a new preview: " + error);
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
            if (!accepted.path("events").findValuesAsText("text").contains(CHECK))
                throw new AssertionError("The explanation before the preview check should remain visible");
            run(previews, FIXED, 5, true);
            var cross = run(previews, CROSS_DRAFT, 6, false);
            var diagnostic = keys.verify(cross.get("evidence").toString(), "dataset-sql-preview");
            if (!"UNKNOWN_COLUMN".equals(diagnostic.get("outcome")) || !"invalid identifier \"OLD_ID\"".equals(diagnostic.get("databaseError")))
                throw new AssertionError("The cross-source read must retain the physical driver's diagnostic");

            calculated.connector = "pg";
            var postgres = run(previews, POSTGRES_DRAFT, 8, false);
            var current = new LinkedHashMap<>(postgres);
            current.put("currentResourceId", "11");
            current.put("currentIsCross", false);
            answer(mvc, current, POSTGRES_DRAFT, "UNKNOWN_COLUMN", sent, true, COLUMN_ERROR);
            var changed = new LinkedHashMap<>(postgres);
            changed.put("currentRevision", 9);
            answer(mvc, changed, POSTGRES_DRAFT, "UNKNOWN_COLUMN", sent, false);
            current.put("currentResourceId", "12");
            answer(mvc, current, POSTGRES_DRAFT, "UNKNOWN_COLUMN", sent, false);
            var claims = keys.verify(postgres.get("evidence").toString(), "dataset-sql-preview");
            if (!COLUMN_ERROR.equals(claims.get("databaseError")) || claims.toString().contains(SECRET)
                    || claims.toString().contains(PARAMETERS))
                throw new AssertionError("Only the checked query diagnostic should be added to the signed preview");
            var legacy = new LinkedHashMap<>(postgres);
            var legacyClaims = new LinkedHashMap<>(claims);
            legacyClaims.remove("databaseError");
            legacy.put("evidence", keys.sign("dataset-sql-preview", legacyClaims, 60000));
            answer(mvc, legacy, POSTGRES_DRAFT, "UNKNOWN_COLUMN", sent, false);
            var original = open(mvc, postgres, POSTGRES_DRAFT);
            var interrupted = terminal(mvc, start(mvc, original, "Check this preview"));
            if (!"FAILED".equals(interrupted.path("status").asText())) throw new AssertionError("Expected interruption");
            var edited = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                    .content(JSON.writeValueAsBytes(Map.of("scene", "dataset-sql", "resourceId", "11",
                            "editorId", "preview-diagnostics", "sql", FIXED, "previousSessionId", original.path("sessionId").asText()))))
                    .andReturn().getResponse().getContentAsString());
            sent.clear();
            terminal(mvc, start(mvc, edited, "What failed in that earlier preview?"));
            var messages = sent.getFirst().path("messages");
            var prior = earlierDialogue(messages).get(0);
            if (!POSTGRES_DRAFT.equals(prior.path("sqlBasis").asText()) || !"UNKNOWN_COLUMN".equals(prior.at("/manualPreview/outcome").asText())
                    || prior.at("/manualPreview/revision").asInt() != 8 || messages.get(0).toString().contains("UNKNOWN_COLUMN")
                    || prior.path("manualPreview").has("databaseError")
                    || List.of(SECRET, ROW, PARAMETERS, postgres.get("evidence").toString()).stream().anyMatch(messages.toString()::contains))
                throw new AssertionError("The prior failure, SQL and revision belong to the interrupted answer only");
            mvc.perform(delete("/ai/conversations/" + edited.path("sessionId").asText()));
            mvc.perform(delete("/ai/conversations/" + original.path("sessionId").asText()));
            answer(mvc, run(previews, FIXED, 9, true), FIXED, "SUCCESS", sent, false);
            for (String sql : List.of("SELECT broken FROM AI_PROBE", "SELECT invalid_parameters FROM AI_PROBE"))
                answer(mvc, run(previews, sql, 10, false), sql, "FAILED", sent, false);

            var altered = new LinkedHashMap<>(postgres);
            altered.put("outcome", "UNKNOWN_TABLE");
            altered.remove("evidence");
            answer(mvc, altered, POSTGRES_DRAFT, "UNVERIFIED", sent, false);
            altered.put("evidence", postgres.get("evidence") + "tampered");
            answer(mvc, altered, POSTGRES_DRAFT, "UNVERIFIED", sent, false);
            var expired = new LinkedHashMap<>(postgres);
            expired.put("evidence", keys.sign("dataset-sql-preview", claims, -1));
            // The expired run proves nothing. The draft and freshly authorized fields can still support a suggestion.
            answer(mvc, expired, POSTGRES_DRAFT, "UNVERIFIED", sent, true);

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
        System.out.println("PASS controlled SQL diagnostics, legacy and current preview evidence, Oracle and PostgreSQL classification, revalidation after authorized reads, manual rerun, pasted errors, missing and forged facts, updated source, expired proof and revoked READ");
    }

    private static JsonNode answer(MockMvc mvc, Map<String, Object> preview, String sql, String outcome,
                                   List<JsonNode> sent, boolean repaired) throws Exception {
        return answer(mvc, preview, sql, outcome, sent, repaired, null);
    }

    private static JsonNode answer(MockMvc mvc, Map<String, Object> preview, String sql, String outcome,
                                   List<JsonNode> sent, boolean repaired, String databaseError) throws Exception {
        sent.clear();
        var session = open(mvc, preview, sql);
        var id = session.path("sessionId").asText();
        try {
            String question = repaired ? REPAIR : "我看到 unknown column，能确认这次预览的情况吗？";
            var eventPath = start(mvc, session, question, Locale.US);
            var result = terminal(mvc, eventPath);
            if (!result.path("status").asText().equals("COMPLETED") || sent.isEmpty())
                throw new AssertionError("Expected a completed answer for the selected preview: " + result);
            var facts = sent.getFirst().at("/messages/0/content").asText().lines()
                    .filter(line -> line.startsWith("{\"manualPreview\":")).findFirst().orElseThrow();
            var manual = JSON.readTree(facts).path("manualPreview");
            if (!outcome.equals(manual.path("outcome").asText())
                    || (databaseError == null ? manual.has("databaseError") : !databaseError.equals(manual.path("databaseError").asText())))
                throw new AssertionError("Expected the verified manual preview outcome and diagnostic: " + manual);
            if (result.toString().contains("databaseError") || result.toString().contains(FUNCTION_ERROR))
                throw new AssertionError("The assistant's tool diagnostic must stay out of the editor steps and suggestion");
            for (String excluded : new String[]{SECRET, ROW, PARAMETERS, (String) preview.get("evidence")}) {
                if (excluded != null && (sent.toString().contains(excluded) || result.toString().contains(excluded)))
                    throw new AssertionError("Private preview contents reached assistant inputs or outputs");
            }
            var input = sent.getFirst().path("messages");
            if (databaseError != null && !input.get(0).path("content").asText().contains("\"sqlBasis\":" + JSON.writeValueAsString(sql)))
                throw new AssertionError("The model must receive the SQL that produced the verified error");
            var user = input.get(input.size() - 1);
            if (!"user".equals(user.path("role").asText()) || !user.path("content").asText().contains(question))
                throw new AssertionError("Keep the author's own report in the question");
            if (repaired) {
                if (!result.path("events").findValuesAsText("outcome").containsAll(List.of("INVALID", "PREVIEW_PASS"))
                        || !"PREVIEW_PASS".equals(result.at("/suggestions/0/sqlValidation").asText())
                        || !"ID".equals(result.at("/suggestions/0/evidence/0/fields/0/name").asText())
                        || !FIXED.equals(result.at("/suggestions/0/sql").asText()) || result.path("suggestions").size() != 1)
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
                if (audit.toString().contains(SECRET) || audit.toString().contains(PARAMETERS) || !kinds.containsAll(List.of("MODEL", "TOOL")))
                    throw new AssertionError("The repair's model calls and validation must be visible to an authorized audit reader");
            } else if (result.at("/result/text").asText().isBlank() || !result.path("suggestions").isEmpty()) {
                throw new AssertionError("The pasted error belongs to the question and can be explained without a suggestion");
            }
            var recovered = terminal(mvc, eventPath);
            if (!recovered.path("result").equals(result.path("result")) || !recovered.path("suggestions").equals(result.path("suggestions")))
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
                            "isCross", preview.get("isCross"), "editorId", "preview-diagnostics", "sql", sql, "preview", preview,
                            "sqlVariableDetails", JSON.writeValueAsString(List.of(Map.of("variableName", "year", "defaultValue", PARAMETERS)))))))
                    .andReturn().getResponse();
            return JSON.readTree(response.getContentAsByteArray());
        } catch (jakarta.servlet.ServletException rejected) {
            if (rejected.getCause() instanceof io.dataease.ai.support.AiErrors.Failure failure
                    && "forbidden".equals(failure.safeCode())) return JSON.createObjectNode();
            throw rejected;
        }
    }
}

package io.dataease.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.support.AiErrors;
import io.dataease.datasource.provider.DatasourceExecutionVersion;
import io.dataease.extensions.datasource.vo.DatasourceConfiguration.DatasourceType;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

import static io.dataease.ai.ToolConversationRegression.JSON;
import static io.dataease.ai.ToolConversationRegression.start;
import static io.dataease.ai.ToolConversationRegression.terminal;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** Inspect the outbound model request before any dialect tool can supply the database version. */
final class EditorDatabaseVersionRegression {
    private final AtomicInteger probes = new AtomicInteger();
    private volatile boolean verifying;
    private volatile String version;
    private volatile Integer compatibilityLevel;
    private volatile Runnable duringRead = () -> { };

    DatasourceExecutionVersion read(long id, String expectedType, long expectedId, String connector, Consumer<DatasourceExecutionVersion> onPartial) {
        if (!verifying) return DatasourceExecutionVersion.unknown();
        if (id != expectedId || !expectedType.equals(connector)) throw new AssertionError("Unexpected version probe target");
        probes.incrementAndGet();
        if ("sqlServer".equals(connector) && version != null) {
            onPartial.accept(new DatasourceExecutionVersion(version, null));
        }
        duringRead.run();
        return new DatasourceExecutionVersion(version, compatibilityLevel);
    }

    void verify(MockMvc mvc, CalcFieldRegression fixture, List<JsonNode> requests,
                AtomicLong revision, AtomicBoolean allowed) throws Exception {
        var savedType = fixture.connector;
        long savedRevision = revision.get();
        try {
            verifying = true;
            for (String opening : List.of(sqlOpening(), CalcFieldRegression.opening())) {
                checkDirect(mvc, fixture, requests, revision, opening, "sqlServer", "16.0.5000.1", 120);
                checkDirect(mvc, fixture, requests, revision, opening, "sqlServer", "16.0.5000.1", null);
                checkDirect(mvc, fixture, requests, revision, opening, "sqlServer", null, 160);
                checkCompatibilityTimeout(mvc, fixture, requests, revision, opening);
                checkDirect(mvc, fixture, requests, revision, opening, "sqlServer", null, null);
                checkDirect(mvc, fixture, requests, revision, opening, "oracle", "11.2.0.4", null);
                checkDirect(mvc, fixture, requests, revision, opening, "oracle", "19.23.0.0", null);
                checkDirect(mvc, fixture, requests, revision, opening, "ck", "23.3.1.1", null);
                checkDirect(mvc, fixture, requests, revision, opening, "ck", "23.4.1.1", null);
                checkDirect(mvc, fixture, requests, revision, opening, "oracle", null, null);

                checkCross(mvc, requests, opening);
                checkAccess(mvc, requests, opening, allowed);

                String imported = opening.replace("\"type\":\"db\",", "");
                for (var type : List.of(DatasourceType.API, DatasourceType.Excel, DatasourceType.ExcelRemote)) {
                    fixture.connector = type.getType();
                    fixture.engineType = "pg";
                    checkObservation(mvc, requests, imported, "pg", "17.4", null);
                    fixture.engineType = "sqlServer";
                    checkObservation(mvc, requests, imported, "sqlServer", "16.0.4140.3", 160);
                    checkObservation(mvc, requests, imported, "sqlServer", null, 120);
                    checkObservation(mvc, requests, imported, "sqlServer", "16.0.4140.3", null);
                    checkObservation(mvc, requests, imported, "sqlServer", null, null);
                    checkCross(mvc, requests, imported);
                }
                duringRead = () -> fixture.engineRevision++;
                try {
                    expectDenied(mvc, requests, imported, "scope_changed");
                } finally {
                    duringRead = () -> {};
                }
                checkAccess(mvc, requests, imported, allowed);
            }
            System.out.println("PASS both first HTTP model requests reflect the native or import execution engine and independent SQL Server compatibility, including unknowns, cross-source isolation, revocation and concurrent engine changes");
        } finally {
            verifying = false;
            revision.set(savedRevision);
            fixture.connector = savedType;
            fixture.engineType = "mysql";
            allowed.set(true);
            requests.clear();
        }
    }

    private void checkCross(MockMvc mvc, List<JsonNode> requests, String opening) throws Exception {
        int before = probes.get();
        var cross = firstRequest(mvc, requests, opening.replace("\"isCross\":false", "\"isCross\":true"));
        if (!"Apache Calcite".equals(cross.path("executionDialect").asText())
                || cross.has("databaseVersion") || cross.has("databaseCompatibilityLevel") || probes.get() != before)
            throw new AssertionError("Cross-source context read or exposed a database version: " + cross);
    }

    private void checkAccess(MockMvc mvc, List<JsonNode> requests, String opening, AtomicBoolean allowed) throws Exception {
        int before = probes.get();
        allowed.set(false);
        try {
            expectDenied(mvc, requests, opening, "forbidden");
            if (probes.get() != before) throw new AssertionError("Denied editor reached the database");
            allowed.set(true);
            duringRead = () -> allowed.set(false);
            expectDenied(mvc, requests, opening, "forbidden");
            if (probes.get() != before + 1) throw new AssertionError("Did not exercise revocation during the probe");
        } finally {
            allowed.set(true);
            duringRead = () -> { };
        }
    }

    private void checkCompatibilityTimeout(MockMvc mvc, CalcFieldRegression fixture, List<JsonNode> requests,
                                           AtomicLong revision, String opening) throws Exception {
        var cancelled = new CountDownLatch(1);
        duringRead = () -> {
            try {
                new CountDownLatch(1).await(8, TimeUnit.SECONDS);
                throw new AssertionError("SQL Server compatibility probe exceeded the editor deadline");
            } catch (InterruptedException deadline) {
                cancelled.countDown();
                Thread.currentThread().interrupt();
            }
        };
        try {
            checkDirect(mvc, fixture, requests, revision, opening, "sqlServer", "16.0.5000.1", null);
            if (!cancelled.await(2, TimeUnit.SECONDS)) throw new AssertionError("Timed-out compatibility probe was not cancelled");
        } finally {
            duringRead = () -> { };
        }
    }

    private static void expectDenied(MockMvc mvc, List<JsonNode> requests, String opening, String reason) throws Exception {
        requests.clear();
        try {
            mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON).content(opening));
            throw new AssertionError("A denied datasource opened the editor");
        } catch (jakarta.servlet.ServletException denied) {
            if (!(denied.getCause() instanceof AiErrors.Failure failure) || !reason.equals(failure.safeCode())) throw denied;
        }
        if (!requests.isEmpty()) throw new AssertionError("Denied editor reached the model");
    }

    private void checkDirect(MockMvc mvc, CalcFieldRegression fixture, List<JsonNode> requests, AtomicLong revision,
                             String opening, String sourceType, String expectedVersion, Integer expectedLevel) throws Exception {
        fixture.connector = sourceType;
        revision.incrementAndGet();
        checkObservation(mvc, requests, opening, sourceType, expectedVersion, expectedLevel);
    }

    private void checkObservation(MockMvc mvc, List<JsonNode> requests, String opening, String executionType,
                                  String expectedVersion, Integer expectedLevel) throws Exception {
        version = expectedVersion;
        compatibilityLevel = expectedLevel;
        int before = probes.get();
        var context = firstRequest(mvc, requests, opening);
        if (!DatasourceType.valueOf(executionType).getName().equals(context.path("executionDialect").asText()))
            throw new AssertionError("Unexpected execution dialect: " + context);
        if (!JSON.valueToTree(expectedVersion).equals(context.path("databaseVersion")))
            throw new AssertionError(executionType + " databaseVersion: expected " + expectedVersion + ", got " + context.path("databaseVersion"));
        if ("sqlServer".equals(executionType)) {
            if (!JSON.valueToTree(expectedLevel).equals(context.path("databaseCompatibilityLevel")))
                throw new AssertionError("SQL Server compatibilityLevel: expected " + expectedLevel + ", got " + context.path("databaseCompatibilityLevel"));
        } else if (context.has("databaseCompatibilityLevel")) {
            throw new AssertionError("Unexpected SQL Server compatibility in " + executionType);
        }
        if (probes.get() != before + 1) throw new AssertionError("Expected one authorized probe for this editor context");
    }

    private static String sqlOpening() {
        return "{\"scene\":\"dataset-sql\",\"resourceId\":\"11\",\"editorId\":\"editor-version\",\"isCross\":false,\"sql\":\"\"}";
    }

    private static JsonNode firstRequest(MockMvc mvc, List<JsonNode> requests, String opening) throws Exception {
        requests.clear();
        var session = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON).content(opening))
                .andReturn().getResponse().getContentAsByteArray());
        try {
            var run = terminal(mvc, start(mvc, session, "How can I filter rows where the amount is positive?"));
            if (!"COMPLETED".equals(run.path("status").asText()) || requests.size() != 1)
                throw new AssertionError("Expected one model request with no tools executed: " + run);
            String system = requests.getFirst().at("/messages/0/content").asText();
            if (system.contains("fixture-private-")) throw new AssertionError("Model received private engine metadata");
            for (String line : system.split("\n")) {
                if (line.startsWith("{") && line.contains("\"executionDialect\"")) {
                    return JSON.readValue(line, ObjectNode.class);
                }
            }
            throw new AssertionError("No execution-dialect context in the model's first message");
        } finally {
            mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
        }
    }
}

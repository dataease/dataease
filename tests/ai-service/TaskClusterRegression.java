package io.dataease.ai;

import io.dataease.ai.dao.entity.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.sun.net.httpserver.HttpServer;
import io.dataease.i18n.Translator;
import io.dataease.listener.sql.*;
import org.h2.tools.Server;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.orm.jpa.*;
import org.springframework.transaction.support.TransactionTemplate;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** Observable public task behavior across independent JVMs sharing an owned H2 TCP database. */
public final class TaskClusterRegression {
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final Map<String, CountDownLatch> release = new ConcurrentHashMap<>();
    private static final Map<String, Integer> sends = new ConcurrentHashMap<>();
    private static final Map<String, JsonNode> modelRequests = new ConcurrentHashMap<>();
    private static final List<Process> processes = new ArrayList<>();
    private static Path output;
    private static String url;
    private static int checks;
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); checks++; }
    private static HttpResponse<String> call(int port, String path, String method, String body, String actor) throws Exception {
        return call(port, path, method, body, actor, null);
    }
    private static HttpResponse<String> call(int port, String path, String method, String body, String actor, String proxy) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).timeout(java.time.Duration.ofSeconds(10))
                .header("Content-Type", "application/json").header("X-Test-Actor", actor).method(method, HttpRequest.BodyPublishers.ofString(body));
        if (proxy != null) request.header("X-Test-Proxy", proxy);
        return HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
    private static JsonNode call(int port, String path, String method, String body) throws Exception {
        var response = call(port, path, method, body, "1");
        if (response.statusCode() != 200) throw new AssertionError(method + " " + path + " returned " + response.statusCode() + ": " + response.body());
        return TaskNode.JSON.readTree(response.body());
    }
    private static String body(String key) throws Exception {
        return TaskNode.JSON.writeValueAsString(Map.of("submissionKey", key, "capability", "sql.assist", "scene", "sql", "resourceId", "11", "editorId", "cluster", "sql", "select 1", "text", key));
    }
    private static String settingsBody(JsonNode current, int running, int queued, int perUser, int wait) throws Exception {
        var value = (com.fasterxml.jackson.databind.node.ObjectNode) current.deepCopy();
        value.put("expectedVersion", current.path("rowVersion").asLong());
        var limits = value.putObject("taskScheduling");
        limits.put("maxRunning", running); limits.put("maxQueued", queued); limits.put("maxQueuedPerUser", perUser); limits.put("maxWaitSeconds", wait);
        return TaskNode.JSON.writeValueAsString(value);
    }
    private static JsonNode settings(int port, int running, int queued, int perUser, int wait) throws Exception {
        return call(port, "/ai/settings", "POST", settingsBody(call(port, "/ai/settings", "GET", ""), running, queued, perUser, wait));
    }
    private static void awaitSend(int port, String path, String key) throws Exception { awaitSend(port, path, key, "1"); }
    private static void awaitSend(int port, String path, String key, String actor) throws Exception {
        long deadline = System.currentTimeMillis() + 10000;
        while (!sends.containsKey(key) && System.currentTimeMillis() < deadline) {
            var task = TaskNode.JSON.readTree(call(port, path, "GET", "", actor).body());
            if (Set.of("COMPLETED", "FAILED", "INTERRUPTED", "CANCELLED").contains(task.path("status").asText())) throw new AssertionError("expected provider send for " + key + ": " + task);
            Thread.sleep(25);
        }
        check(sends.containsKey(key), "bounded wait observed model send: " + key);
    }
    private static JsonNode await(int port, String path, String state) throws Exception {
        JsonNode result = null;
        for (int i = 0; i < 900; i++) {
            result = call(port, path, "GET", "");
            if (state.equals(result.path("status").asText())) return result;
            if (Set.of("COMPLETED", "FAILED", "INTERRUPTED", "CANCELLED").contains(result.path("status").asText())) throw new AssertionError("expected " + state + ": " + result);
            Thread.sleep(25);
        }
        throw new AssertionError("timed out awaiting " + state + ": " + result);
    }
    private static Process node(String name, boolean schedule) throws Exception {
        var process = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "-cp", System.getProperty("java.class.path"),
                "io.dataease.ai.TaskNode", url, output.toString(), name, Boolean.toString(schedule), Boolean.toString(Boolean.getBoolean("ai.test.disabledErrorsOnly") || Boolean.getBoolean("ai.test.conflictErrorsOnly")), Boolean.toString(Boolean.getBoolean("ai.test.auditRecoveryOnly")))
                .redirectErrorStream(true).redirectOutput(output.resolve(name + ".log").toFile()).start();
        processes.add(process);
        long deadline = System.currentTimeMillis() + 20000;
        while (!Files.exists(output.resolve(name + ".port"))) {
            if (!process.isAlive() || System.currentTimeMillis() > deadline) throw new AssertionError("backend node failed: " + Files.readString(output.resolve(name + ".log")));
            Thread.sleep(25);
        }
        return process;
    }
    private static int port(String name) throws Exception { return Integer.parseInt(Files.readString(output.resolve(name + ".port"))); }
    private static void signal(Process process, String signal) throws Exception {
        check(new ProcessBuilder("/bin/kill", "-" + signal, Long.toString(process.pid())).start().waitFor() == 0, "process signal " + signal);
    }
    private static void enabled(int port, boolean enabled) throws Exception {
        var value = (com.fasterxml.jackson.databind.node.ObjectNode) call(port, "/ai/settings", "GET", "");
        value.put("expectedVersion", value.path("rowVersion").asLong()); value.put("enabled", enabled);
        if (!enabled) value.put("impactToken", call(port, "/ai/settings/impact?defaultModelId=42&enabled=false", "GET", "").path("token").asText());
        call(port, "/ai/settings", "POST", TaskNode.JSON.writeValueAsString(value));
    }
    private static void disabledErrors(int port) throws Exception {
        var failures = new ArrayList<String>();
        for (String reason : List.of("disabled", "organization_disabled")) {
            boolean organization = "organization_disabled".equals(reason);
            String proxy = organization ? "777" : null;
            var session = TaskNode.JSON.readTree(call(port, "/ai/conversations", "POST", "{\"scene\":\"sql\",\"resourceId\":\"11\",\"editorId\":\"disabled-errors\",\"sql\":\"select 1\"}", "1", proxy).body());
            var task = TaskNode.JSON.readTree(call(port, "/ai/tasks", "POST", body(reason + "-existing"), "1", proxy).body());
            String taskPath = "/ai/tasks/" + task.path("taskId").asText();
            if (organization) call(port, "/ai/org-policies/batch", "POST", "{\"organizations\":[{\"id\":\"777\",\"expectedVersion\":null}],\"mode\":\"DISABLED\"}");
            else enabled(port, false);
            var unavailable = TaskNode.JSON.readTree(call(port, "/ai/availability", "GET", "", "1", proxy).body());
            check(!unavailable.path("available").asBoolean(true) && reason.equals(unavailable.path("reason").asText()),
                    "availability identifies an explicitly disabled service or organization");
            var unauthorized = TaskNode.JSON.readTree(call(port, "/ai/availability", "GET", "", "3", proxy).body());
            check(!unauthorized.path("available").asBoolean(true) && !unauthorized.hasNonNull("reason"),
                    "availability does not disclose settings to a caller without usage access");
            check(call(port, "/ai/settings", "GET", "", "1").statusCode() == 200, "administrator settings remain readable during " + reason);
            if (organization) {
                var other = TaskNode.JSON.readTree(call(port, "/ai/availability", "GET", "", "1", "888").body());
                check(other.path("available").asBoolean() && !other.hasNonNull("reason"), "organization shutdown leaves another scope available");
            }
            var paths = List.of("/ai/tasks", taskPath + "/retry", taskPath);
            var methods = List.of("POST", "POST", "GET");
            var bodies = List.of(body(reason + "-new"), TaskNode.JSON.writeValueAsString(Map.of("retryKey", reason + "-retry", "expectedAttemptId", task.path("attemptId").asText())), "");
            for (boolean modern : List.of(true, false)) for (int i = 0; i < paths.size(); i++) {
                var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + paths.get(i)))
                        .timeout(java.time.Duration.ofSeconds(10)).header("Content-Type", "application/json").header("X-Test-Actor", "1")
                        .method(methods.get(i), HttpRequest.BodyPublishers.ofString(bodies.get(i)));
                if (proxy != null) request.header("X-Test-Proxy", proxy);
                if (modern) request.header("X-DE-Error-Contract", "2");
                var response = HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
                var error = TaskNode.JSON.readTree(response.body());
                boolean expected = response.statusCode() == 403 && error.path("code").asInt() == 70001
                        && (modern ? "FORBIDDEN".equals(error.path("category").asText()) && ("i18n_ai_" + reason).equals(error.path("messageKey").asText()) && !error.path("retryable").asBoolean(true)
                        : !error.has("category") && !error.has("messageKey"));
                String evidence = reason + " " + (modern ? "contract2" : "legacy") + " " + methods.get(i) + " " + (i == 0 ? "newTask" : i == 1 ? "retry" : "oldResult")
                        + " HTTP" + response.statusCode() + " code=" + error.path("code") + " category=" + error.path("category") + " messageKey=" + error.path("messageKey");
                System.out.println("DIAG " + evidence);
                if (!expected) failures.add(evidence); else checks++;
            }
            var deniedQuestion = call(port, "/ai/conversations/" + session.path("sessionId").asText() + "/executions", "POST",
                    TaskNode.JSON.writeValueAsString(Map.of("contextVersion", session.path("contextVersion").asText(), "text", "new question while disabled")), "1", proxy);
            check(deniedQuestion.statusCode() == 403, "disabled AI rejects a new foreground question: " + reason);
            if (organization) {
                JsonNode row = null;
                for (var item : call(port, "/ai/org-policies", "GET", "").path("items")) if ("777".equals(item.path("id").asText())) row = item;
                call(port, "/ai/org-policies/batch", "POST", TaskNode.JSON.writeValueAsString(Map.of("organizations", List.of(Map.of("id", "777", "expectedVersion", row.path("rowVersion").asLong())), "mode", "INHERIT")));
            } else enabled(port, true);
            var terminal = TaskNode.JSON.readTree(call(port, taskPath, "GET", "", "1", proxy).body());
            check("CANCELLED".equals(terminal.path("status").asText()) && reason.equals(terminal.path("errorCode").asText()), "re-enable preserves cancellation safeCode " + reason);
            var continued = call(port, "/ai/conversations", "POST", TaskNode.JSON.writeValueAsString(Map.of("scene", "sql", "resourceId", "11",
                    "editorId", "disabled-errors", "sql", "select 1", "previousSessionId", session.path("sessionId").asText())), "1", proxy);
            check(continued.statusCode() == 200, "AI policy changes preserve foreground context after " + reason);
        }
        var session = call(port, "/ai/conversations", "POST", "{\"scene\":\"sql\",\"resourceId\":\"11\",\"editorId\":\"model-disabled\",\"sql\":\"select 1\"}");
        var model = call(port, "/ai/models/42", "GET", "");
        var impact = call(port, "/ai/models/42/impact?action=DISABLE", "GET", "");
        call(port, "/ai/models/42/enabled", "POST", TaskNode.JSON.writeValueAsString(Map.of(
                "expectedVersion", model.path("rowVersion").asLong(), "enabled", false, "impactToken", impact.path("token").asText())));
        String path = "/ai/conversations/" + session.path("sessionId").asText() + "/executions";
        String question = TaskNode.JSON.writeValueAsString(Map.of("contextVersion", session.path("contextVersion").asText(),
                "submissionKey", "disabled-model", "text", "new question"));
        for (boolean modern : List.of(true, false)) {
            var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).timeout(java.time.Duration.ofSeconds(10))
                    .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(question));
            if (modern) request.header("X-DE-Error-Contract", "2");
            var response = HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
            var error = TaskNode.JSON.readTree(response.body());
            check(error.path("code").asInt() == 500 && !error.hasNonNull("executionId") && (modern
                    ? response.statusCode() == 400 && "VALIDATION".equals(error.path("category").asText())
                    && "i18n_ai_model_disabled".equals(error.path("messageKey").asText()) && !error.path("retryable").asBoolean(true)
                    : response.statusCode() == 500 && !error.has("category") && !error.has("messageKey")),
                    "disabled model refusal: HTTP " + response.statusCode() + " " + error.path("messageKey"));
        }
        check(sends.isEmpty(), "shutdown refusals and context continuation never reach the model transport");
        if (!failures.isEmpty()) throw new AssertionError("shutdown policy error contract failures: " + failures);
        System.out.println("PASS disabled error contracts " + checks + " assertions (actual MVC advice, contract2/legacy, global/organization)");
    }
    private static void conflictResponse(int port, String path, String body, String actor, String reason, List<String> failures) throws Exception {
        for (boolean modern : List.of(true, false)) {
            var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).timeout(java.time.Duration.ofSeconds(10))
                    .header("Content-Type", "application/json").header("X-Test-Actor", actor).POST(HttpRequest.BodyPublishers.ofString(body));
            if (modern) request.header("X-DE-Error-Contract", "2");
            var response = HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
            var error = TaskNode.JSON.readTree(response.body());
            boolean expected = response.statusCode() == 409 && error.path("code").asInt() == 50005
                    && (modern ? "CONFLICT".equals(error.path("category").asText()) && ("i18n_ai_" + reason).equals(error.path("messageKey").asText())
                    : !error.has("category") && !error.has("messageKey"));
            String evidence = reason + " " + (modern ? "contract2" : "legacy") + " HTTP" + response.statusCode() + " code=" + error.path("code")
                    + " category=" + error.path("category") + " messageKey=" + error.path("messageKey");
            System.out.println("DIAG " + evidence);
            if (!expected) failures.add(evidence); else checks++;
        }
    }
    private static void conflictErrors(int port) throws Exception {
        var failures = new ArrayList<String>();
        var task = call(port, "/ai/tasks", "POST", body("conflict-seed"));
        String path = "/ai/tasks/" + task.path("taskId").asText();
        conflictResponse(port, "/ai/tasks", body("conflict-seed").replace("select 1", "select 2"), "1", "conflict", failures);
        conflictResponse(port, path + "/retry", TaskNode.JSON.writeValueAsString(Map.of("retryKey", "still-running", "expectedAttemptId", task.path("attemptId").asText())), "1", "conflict", failures);
        call(port, path + "/cancel", "POST", "");
        var retried = call(port, path + "/retry", "POST", TaskNode.JSON.writeValueAsString(Map.of("retryKey", "same-retry", "expectedAttemptId", task.path("attemptId").asText())));
        conflictResponse(port, path + "/retry", TaskNode.JSON.writeValueAsString(Map.of("retryKey", "same-retry", "expectedAttemptId", retried.path("attemptId").asText())), "1", "conflict", failures);
        call(port, path + "/cancel", "POST", "");
        settings(port, 2, 1, 1, 120);
        var queued = call(port, "/ai/tasks", "POST", body("queue-conflict"));
        conflictResponse(port, "/ai/tasks", body("queue-overflow"), "2", "task_queue_full", failures);
        call(port, "/ai/tasks/" + queued.path("taskId").asText() + "/cancel", "POST", "");
        settings(port, 2, 10, 1, 120);
        queued = call(port, "/ai/tasks", "POST", body("user-queue-conflict"));
        conflictResponse(port, "/ai/tasks", body("user-queue-overflow"), "1", "task_user_queue_full", failures);
        call(port, "/ai/tasks/" + queued.path("taskId").asText() + "/cancel", "POST", "");
        settings(port, 2, 100, 10, 120);
        queued = call(port, "/ai/tasks", "POST", mutexBody("resource-owner", "A"));
        conflictResponse(port, "/ai/tasks", mutexBody("resource-conflict", "A"), "1", "task_resource_busy", failures);
        call(port, "/ai/tasks/" + queued.path("taskId").asText() + "/cancel", "POST", "");
        node("import-worker", true);
        var session = call(port, "/ai/conversations", "POST", "{\"scene\":\"sql\",\"resourceId\":\"11\",\"editorId\":\"cluster\",\"sql\":\"select 1\"}");
        var origin = Map.of("sessionId", session.path("sessionId").asText(), "contextVersion", session.path("contextVersion").asText());
        var input = (com.fasterxml.jackson.databind.node.ObjectNode) TaskNode.JSON.readTree(body("import-result")); input.set("origin", TaskNode.JSON.valueToTree(origin));
        var linked = call(port, "/ai/tasks", "POST", TaskNode.JSON.writeValueAsString(input));
        String linkedPath = "/ai/tasks/" + linked.path("taskId").asText(); await(port, linkedPath, "COMPLETED");
        var busy = call(port, "/ai/conversations/" + session.path("sessionId").asText() + "/executions", "POST", TaskNode.JSON.writeValueAsString(Map.of("contextVersion", origin.get("contextVersion"), "text", "slow-import-busy")));
        long deadline = System.currentTimeMillis() + 10000;
        while (!sends.containsKey("slow-import-busy") && System.currentTimeMillis() < deadline) Thread.sleep(20);
        check(sends.containsKey("slow-import-busy"), "original conversation really has an active turn before import");
        conflictResponse(port, linkedPath + "/conversation", TaskNode.JSON.writeValueAsString(origin), "1", "concurrency", failures);
        release.get("slow-import-busy").countDown();
        String sessionPath = "/ai/conversations/" + session.path("sessionId").asText();
        await(port, sessionPath + "/executions/" + busy.path("executionId").asText() + "/events", "COMPLETED");
        check(call(port, linkedPath + "/conversation", "POST", TaskNode.JSON.writeValueAsString(origin)).path("result").path("text").asText().equals("persisted import-result"), "busy import does not consume completed task delivery");
        call(port, linkedPath + "/conversation", "POST", TaskNode.JSON.writeValueAsString(origin));
        var follow = call(port, sessionPath + "/executions", "POST", TaskNode.JSON.writeValueAsString(Map.of("contextVersion", origin.get("contextVersion"), "text", "follow-after-import")));
        await(port, sessionPath + "/executions/" + follow.path("executionId").asText() + "/events", "COMPLETED");
        long copies = 0;
        for (var message : modelRequests.get("follow-after-import").path("messages")) if ("assistant".equals(message.path("role").asText()) && message.path("content").asText().contains("persisted import-result")) copies++;
        check(copies == 1 && sends.get("import-result") == 1, "repeated imports append one background answer without another task model send");
        if (!failures.isEmpty()) throw new AssertionError("conflict error contract failures: " + failures);
        System.out.println("PASS conflict error contracts " + checks + " assertions (actual MVC advice, contract2/legacy, busy import idempotency)");
    }
    private static void policy(int accepting) throws Exception {
        settings(accepting, 1, 20, 20, 120);
        var policyA = node("policy-a", true); int a = port("policy-a"); node("policy-b", true); int b = port("policy-b");
        var oldSession = call(a, "/ai/conversations", "POST", "{\"scene\":\"sql\",\"resourceId\":\"11\",\"editorId\":\"old-policy-editor\",\"sql\":\"select 1\"}");
        var running = call(a, "/ai/tasks", "POST", mutexBody("slow-policy-running", "POLICY"));
        String runningPath = "/ai/tasks/" + running.path("taskId").asText(); awaitSend(b, runningPath, "slow-policy-running");
        var queued = call(b, "/ai/tasks", "POST", mutexBody("policy-queued", "QUEUED"));
        String queuedPath = "/ai/tasks/" + queued.path("taskId").asText();
        signal(policyA, "STOP");
        enabled(accepting, false);
        check(!call(b, "/ai/availability", "GET", "").path("available").asBoolean(), "public usage visibility is disabled independently of configuration access");
        check(call(b, runningPath, "GET", "", "1").statusCode() != 200, "disabled AI never delivers old task output");
        enabled(accepting, true); signal(policyA, "CONT");
        var oldStart = call(a, "/ai/conversations/" + oldSession.path("sessionId").asText() + "/executions", "POST", TaskNode.JSON.writeValueAsString(Map.of("contextVersion", oldSession.path("contextVersion").asText(), "text", "old-policy-session")), "1");
        check(oldStart.statusCode() == 200, "a valid foreground session survives a missed global off/on interval");
        String continued = TaskNode.JSON.readTree(oldStart.body()).path("executionId").asText();
        await(a, "/ai/conversations/" + oldSession.path("sessionId").asText() + "/executions/" + continued + "/events", "COMPLETED");
        check(sends.getOrDefault("old-policy-session", 0) == 1, "only the explicit follow-up reaches the model");
        var cancelledQueue = call(a, queuedPath, "GET", "");
        check("CANCELLED".equals(cancelledQueue.path("status").asText()) && "disabled".equals(cancelledQueue.path("errorCode").asText()), "off synchronously fences queued work even when immediately re-enabled");
        check("CANCELLED".equals(call(b, runningPath, "GET", "").path("status").asText()), "off fences remote running attempt before reopening admission");
        var replacement = call(b, "/ai/tasks", "POST", mutexBody("slow-policy-replacement", "POLICY"));
        String replacementPath = "/ai/tasks/" + replacement.path("taskId").asText(); awaitSend(a, replacementPath, "slow-policy-replacement");
        release.get("slow-policy-running").countDown(); Thread.sleep(600);
        check(call(a, runningPath, "GET", "").path("result").isNull() && "RUNNING".equals(call(a, replacementPath, "GET", "").path("status").asText()), "late remote output cannot commit or release replacement ownership");
        check(!sends.containsKey("policy-queued"), "re-enable never restarts cancelled queued work");
        call(a, replacementPath + "/cancel", "POST", ""); release.get("slow-policy-replacement").countDown();
        // Revocation is inspected even while another actor occupies every running slot.
        var blocker = call(a, "/ai/tasks", "POST", body("slow-policy-blocker"));
        String blockerPath = "/ai/tasks/" + blocker.path("taskId").asText(); awaitSend(b, blockerPath, "slow-policy-blocker");
        var revokedQueue = TaskNode.JSON.readTree(call(b, "/ai/tasks", "POST", body("policy-revoked-queue"), "2").body());
        Files.createFile(output.resolve("revoked-2")); Thread.sleep(1000); Files.delete(output.resolve("revoked-2"));
        var revokedView = TaskNode.JSON.readTree(call(a, "/ai/tasks/" + revokedQueue.path("taskId").asText(), "GET", "", "2").body());
        check("CANCELLED".equals(revokedView.path("status").asText()) && "forbidden".equals(revokedView.path("errorCode").asText()), "disabled account is fenced in queue even when running capacity is full");
        var resourceQueue = call(b, "/ai/tasks", "POST", body("policy-resource-queue"));
        Files.createFile(output.resolve("resource-revoked-1")); Thread.sleep(1000); Files.delete(output.resolve("resource-revoked-1"));
        check("CANCELLED".equals(call(a, blockerPath, "GET", "").path("status").asText()) && "CANCELLED".equals(call(b, "/ai/tasks/" + resourceQueue.path("taskId").asText(), "GET", "").path("status").asText()), "resource authorization loss fences both queued and running owner attempts");
        release.get("slow-policy-blocker").countDown();
        var policySettings = (com.fasterxml.jackson.databind.node.ObjectNode) call(a, "/ai/settings", "GET", "");
        policySettings.put("expectedVersion", policySettings.path("rowVersion").asLong());
        policySettings.putObject("recovery").put("stepRetries", 1).put("attemptRetries", 1).put("initialDelayMillis", 1000);
        call(a, "/ai/settings", "POST", TaskNode.JSON.writeValueAsString(policySettings));
        var backoff = call(b, "/ai/tasks", "POST", body("retry-slot-policy")); String backoffPath = "/ai/tasks/" + backoff.path("taskId").asText();
        awaitSend(a, backoffPath, "retry-slot-policy"); enabled(a, false); enabled(a, true); Thread.sleep(1300);
        check(sends.get("retry-slot-policy") == 1 && "CANCELLED".equals(call(b, backoffPath, "GET", "").path("status").asText()), "off during technical backoff forbids every later resend after re-enable");
        var tool = call(a, "/ai/tasks", "POST", body("read-slot-policy").replace("select 1", "controlled-read"));
        String toolPath = "/ai/tasks/" + tool.path("taskId").asText();
        for (int i=0; i<300 && !Files.exists(output.resolve("tool-started-1")); i++) Thread.sleep(20);
        check(Files.exists(output.resolve("tool-started-1")), "actual controlled tool is running before shutdown");
        enabled(b, false); enabled(b, true); Files.createFile(output.resolve("release-tools")); Thread.sleep(500);
        check(sends.get("read-slot-policy") == 1 && "CANCELLED".equals(call(a, toolPath, "GET", "").path("status").asText()), "off during tool prevents next model and final result commit");
        var scopeA = TaskNode.JSON.readTree(call(a, "/ai/conversations", "POST", "{\"scene\":\"sql\",\"resourceId\":\"11\",\"editorId\":\"scope-a\",\"sql\":\"select 1\"}", "1", "777").body());
        var scopeB = TaskNode.JSON.readTree(call(b, "/ai/conversations", "POST", "{\"scene\":\"sql\",\"resourceId\":\"11\",\"editorId\":\"scope-b\",\"sql\":\"select 1\"}", "1", "888").body());
        var scopedTask = TaskNode.JSON.readTree(call(b, "/ai/tasks", "POST", mutexBody("slow-policy-org", "ORG"), "1", "777").body());
        String scopedPath = "/ai/tasks/" + scopedTask.path("taskId").asText();
        for (int i=0; i<300 && !sends.containsKey("slow-policy-org"); i++) Thread.sleep(20);
        check(sends.containsKey("slow-policy-org"), "controlled original organization background task actually runs");
        signal(policyA, "STOP");
        call(accepting, "/ai/org-policies/batch", "POST", "{\"organizations\":[{\"id\":\"777\",\"expectedVersion\":null}],\"mode\":\"DISABLED\",\"modelId\":null}");
        JsonNode policyRow = null;
        for (var row : call(accepting, "/ai/org-policies", "GET", "").path("items")) if (row.path("id").asText().equals("777")) policyRow = row;
        call(accepting, "/ai/org-policies/batch", "POST", TaskNode.JSON.writeValueAsString(Map.of("organizations", List.of(Map.of("id", "777", "expectedVersion", policyRow.path("rowVersion").asLong())), "mode", "INHERIT")));
        signal(policyA, "CONT");
        var restoredScope = call(a, "/ai/conversations/" + scopeA.path("sessionId").asText() + "/executions", "POST", TaskNode.JSON.writeValueAsString(Map.of("contextVersion", scopeA.path("contextVersion").asText(), "text", "old-org-policy-session")), "1", "777");
        var retainedScope = call(b, "/ai/conversations/" + scopeB.path("sessionId").asText() + "/executions", "POST", TaskNode.JSON.writeValueAsString(Map.of("contextVersion", scopeB.path("contextVersion").asText(), "text", "unaffected-org-policy-session")), "1", "888");
        check(restoredScope.statusCode() == 200 && retainedScope.statusCode() == 200, "valid foreground sessions in both organizations accept new questions after re-enable");
        var scopedEnd = TaskNode.JSON.readTree(call(a, scopedPath, "GET", "", "1", "777").body());
        check("CANCELLED".equals(scopedEnd.path("status").asText()) && "organization_disabled".equals(scopedEnd.path("errorCode").asText()), "organization shutdown records its distinct terminal reason and does not resume background work");
        release.get("slow-policy-org").countDown();
        System.out.println("PASS dynamic policy shutdown across independent JVMs " + checks + " assertions");
    }
    private static void legacyUpgrade(JdbcTemplate jdbc, jakarta.persistence.EntityManagerFactory factory,
                                      jakarta.persistence.EntityManager em, org.springframework.transaction.PlatformTransactionManager manager) {
        // Owned historical-schema fixture. Migration facts may be observed in this isolated metadata database.
        for (String column : List.of("task_max_running", "task_max_queued", "task_max_queued_per_user", "task_max_wait_seconds")) jdbc.execute("alter table core_ai_setting drop column " + column);
        jdbc.execute("alter table core_ai_setting drop column call_limits_version");
        jdbc.execute("alter table core_ai_task drop column actor_id");
        jdbc.execute("alter table core_ai_task_attempt drop column queue_deadline");
        jdbc.execute("alter table core_ai_task_attempt drop column queue_sequence");
        long created = System.currentTimeMillis() - 1000;
        for (long id : List.of(901L, 903L)) {
            jdbc.update("insert into core_ai_task(id,current_attempt_id,owner_binding,submission_hash,input_hash,owner_json,input_json,context_json,created_at) values(?,?,?,?,?,?,?,?,?)",
                    id, id + 1, "old-binding-" + id, "legacy-submission-" + id, "legacy-input-digest", "{\"actor\":1}", "{}", "{}", created);
            jdbc.update("insert into core_ai_task_attempt(id,task_id,attempt_number,retry_hash,status,created_at,result_json,retry_safe) values(?,?,?,?,?,?,?,?)",
                    id + 1, id, 1, "legacy-retry-" + id, id == 901L ? "QUEUED" : "COMPLETED", created, id == 901L ? null : "historical-result", false);
        }
        var upgrade = new AiTaskSchedulingInit(jdbc, factory, em, manager); upgrade.execute();
        check(jdbc.queryForObject("select queue_deadline from core_ai_task_attempt where id=902", Long.class) == created + 300000,
                "old accepted queue gets fixed default wait from original acceptance time");
        check(jdbc.queryForObject("select actor_id from core_ai_task where id=901", Long.class) == 1L,
                "legacy actor backfill uses original server identity without changing submission hash");
        jdbc.update("update core_ai_task_attempt set queue_deadline=? where id=902", created + 123000);
        upgrade.execute();
        check(jdbc.queryForObject("select queue_deadline from core_ai_task_attempt where id=902", Long.class) == created + 123000,
                "retrying partially applied scheduler migration preserves existing wait deadline");
        check(jdbc.queryForObject("select queue_deadline from core_ai_task_attempt where id=904", Long.class) == null
                && "historical-result".equals(jdbc.queryForObject("select result_json from core_ai_task_attempt where id=904", String.class))
                && "legacy-input-digest".equals(jdbc.queryForObject("select input_hash from core_ai_task where id=901", String.class)),
                "terminal history and input/submission compatibility are not rewritten by queue migration");
        jdbc.update("delete from core_ai_task_attempt where id in (902,904)"); jdbc.update("delete from core_ai_task where id in (901,903)");
    }
    private static String mutexBody(String key, String tables) throws Exception { return body(key).replace("select 1", "mutex:" + tables); }
    private static void mutex(int a) throws Exception {
        node("mutex-peer", false); int b = port("mutex-peer");
        var ab = call(a, "/ai/tasks", "POST", mutexBody("mutex-ab", "A,B"));
        check(call(b, "/ai/tasks", "POST", mutexBody("mutex-bc", "B,C"), "1").statusCode() == 409,
                "overlapping batch is rejected immediately across nodes rather than queued");
        var own = call(b, "/ai/tasks", "POST", mutexBody("mutex-own", "B"), "1");
        check(TaskNode.JSON.readTree(own.body()).path("data").path("taskId").asText().equals(ab.path("taskId").asText()),
                "same full owner can locate their current task from a safe conflict");
        var other = call(b, "/ai/tasks", "POST", mutexBody("mutex-other", "A"), "2");
        check(other.statusCode() == 409 && !other.body().contains(ab.path("taskId").asText()) && !other.body().contains("mutex-ab"),
                "another actor sees busy without task identity or request content");
        var proxy = call(b, "/ai/tasks", "POST", mutexBody("mutex-proxy", "A"), "1", "777");
        check(proxy.statusCode() == 409 && !proxy.body().contains(ab.path("taskId").asText()), "another workspace/proxy binding cannot locate task");
        check(call(b, "/ai/tasks", "POST", mutexBody("mutex-ab", "A,B")).path("taskId").equals(ab.path("taskId")), "same submission replay wins over its own busy claim");
        var anotherDatasource = call(b, "/ai/tasks", "POST", mutexBody("mutex-other-datasource", "A").replace("\"11\"", "\"22\""));
        var anotherOperation = call(b, "/ai/tasks", "POST", mutexBody("mutex-other-operation", "A").replace("mutex:A", "mutex2:A"));
        var ordinary = call(b, "/ai/tasks", "POST", body("mutex-ordinary"));
        check(anotherDatasource.path("status").asText().equals("QUEUED") && anotherOperation.path("status").asText().equals("QUEUED") && ordinary.path("status").asText().equals("QUEUED"),
                "different DE datasource or trusted operation is independent and ordinary SQL declares no lock");
        for (var task : List.of(anotherDatasource, anotherOperation, ordinary)) call(a, "/ai/tasks/" + task.path("taskId").asText() + "/cancel", "POST", "");
        var c = call(b, "/ai/tasks", "POST", mutexBody("mutex-c", "C"));
        check(c.path("status").asText().equals("QUEUED"), "rejected BC leaves no residual C claim");
        call(a, "/ai/tasks/" + c.path("taskId").asText() + "/cancel", "POST", "");
        call(b, "/ai/tasks/" + ab.path("taskId").asText() + "/cancel", "POST", "");
        var bc = call(a, "/ai/tasks", "POST", mutexBody("mutex-bc-after-cancel", "B,C"));
        check(bc.path("status").asText().equals("QUEUED"), "queued cancellation releases all batch claims across nodes");
        call(a, "/ai/tasks/" + bc.path("taskId").asText() + "/cancel", "POST", "");
        settings(a, 2, 1, 1, 1);
        var expiring = call(a, "/ai/tasks", "POST", mutexBody("mutex-expiring", "E"));
        check(call(b, "/ai/tasks", "POST", mutexBody("mutex-capacity", "F,G"), "2").statusCode() == 409,
                "capacity refusal is atomic after checking distinct resource batch");
        Thread.sleep(1150);
        var replacement = call(b, "/ai/tasks", "POST", mutexBody("mutex-expired-replacement", "E"));
        check(replacement.path("status").asText().equals("QUEUED"), "expired waiting batch releases before new conflict check even without dispatcher");
        call(a, "/ai/tasks/" + replacement.path("taskId").asText() + "/cancel", "POST", "");
        var fg = call(b, "/ai/tasks", "POST", mutexBody("mutex-capacity-recovered", "F,G"));
        check(fg.path("status").asText().equals("QUEUED"), "queue failure leaves neither F nor G claimed");
        call(a, "/ai/tasks/" + fg.path("taskId").asText() + "/cancel", "POST", "");
        settings(a, 2, 100, 10, 300);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var go = new CountDownLatch(1);
            var one = pool.submit(() -> { go.await(); return call(a, "/ai/tasks", "POST", mutexBody("mutex-race-one", "R,S"), "1"); });
            var two = pool.submit(() -> { go.await(); return call(b, "/ai/tasks", "POST", mutexBody("mutex-race-two", "S,T"), "2"); });
            go.countDown(); var first = one.get(); var second = two.get();
            check((first.statusCode() == 200 && second.statusCode() == 409) || (first.statusCode() == 409 && second.statusCode() == 200), "cross-JVM overlapping submission race has exactly one winner");
            var winner = TaskNode.JSON.readTree(first.statusCode() == 200 ? first.body() : second.body());
            call(a, "/ai/tasks/" + winner.path("taskId").asText() + "/cancel", "POST", "", first.statusCode() == 200 ? "1" : "2");
        } finally { pool.shutdownNow(); }
        var workerOne = node("mutex-worker-one", true); var workerTwo = node("mutex-worker-two", true);
        int runPort = port("mutex-worker-one"), peerPort = port("mutex-worker-two");
        var complete = call(a, "/ai/tasks", "POST", mutexBody("mutex-completes", "U"));
        String completePath = "/ai/tasks/" + complete.path("taskId").asText();
        await(runPort, completePath, "COMPLETED");
        var unapplied = call(b, "/ai/tasks", "POST", mutexBody("slow-mutex-unapplied", "U"));
        String unappliedPath = "/ai/tasks/" + unapplied.path("taskId").asText(); awaitSend(peerPort, unappliedPath, "slow-mutex-unapplied");
        check(call(a, completePath, "GET", "").path("status").asText().equals("COMPLETED"), "completed result remains available while a new owner holds its resource; application is not occupancy");
        call(b, unappliedPath + "/cancel", "POST", "");
        var replacementRun = call(a, "/ai/tasks", "POST", mutexBody("slow-mutex-new-owner", "U"));
        String replacementPath = "/ai/tasks/" + replacementRun.path("taskId").asText(); awaitSend(peerPort, replacementPath, "slow-mutex-new-owner");
        release.get("slow-mutex-unapplied").countDown(); Thread.sleep(400);
        check(call(b, "/ai/tasks", "POST", mutexBody("mutex-after-late-old", "U"), "2").statusCode() == 409
                && call(a, unappliedPath, "GET", "").path("result").isNull()
                && call(a, replacementPath, "GET", "").path("status").asText().equals("RUNNING"), "late cancelled execution cannot write a result or release the newer owner");
        check(call(a, unappliedPath + "/retry", "POST", TaskNode.JSON.writeValueAsString(Map.of("retryKey", "mutex-busy-retry", "expectedAttemptId", unapplied.path("attemptId").asText())), "1").statusCode() == 409,
                "manual retry must reacquire the original resource batch and rejects while a new task owns it");
        call(a, replacementPath + "/cancel", "POST", ""); release.get("slow-mutex-new-owner").countDown();
        String retryBody = TaskNode.JSON.writeValueAsString(Map.of("retryKey", "mutex-safe-retry", "expectedAttemptId", unapplied.path("attemptId").asText()));
        var retry = call(b, unappliedPath + "/retry", "POST", retryBody);
        check(retry.path("taskId").equals(unapplied.path("taskId")) && retry.path("attemptNumber").asInt() == 2,
                "manual retry creates next attempt only after original batch is available");
        check(call(a, unappliedPath + "/retry", "POST", retryBody).path("attemptId").equals(retry.path("attemptId")), "retry replay returns its original attempt before resource conflict checks");
        await(a, unappliedPath, "COMPLETED");
        var retryPolicy = (com.fasterxml.jackson.databind.node.ObjectNode) call(a, "/ai/settings", "GET", "");
        retryPolicy.put("expectedVersion", retryPolicy.path("rowVersion").asLong());
        var delayed = retryPolicy.putObject("recovery"); delayed.put("stepRetries", 1); delayed.put("attemptRetries", 1); delayed.put("initialDelayMillis", 3000);
        call(a, "/ai/settings", "POST", TaskNode.JSON.writeValueAsString(retryPolicy));
        var waiting = call(a, "/ai/tasks", "POST", mutexBody("retry-slot-mutex", "WAIT"));
        String waitPath = "/ai/tasks/" + waiting.path("taskId").asText(); awaitSend(a, waitPath, "retry-slot-mutex");
        check(call(b, "/ai/tasks", "POST", mutexBody("mutex-during-backoff", "WAIT"), "2").statusCode() == 409
                && call(a, waitPath, "GET", "").path("status").asText().equals("RUNNING"), "automatic backoff retains the same resource owner");
        call(b, waitPath + "/cancel", "POST", "");
        var afterWait = call(a, "/ai/tasks", "POST", mutexBody("slow-mutex-after-backoff", "WAIT"));
        String afterWaitPath = "/ai/tasks/" + afterWait.path("taskId").asText(); awaitSend(b, afterWaitPath, "slow-mutex-after-backoff");
        Thread.sleep(3300);
        check(sends.getOrDefault("retry-slot-mutex", 0) == 1 && call(b, "/ai/tasks", "POST", mutexBody("mutex-after-backoff-cancel", "WAIT"), "2").statusCode() == 409,
                "cancelled backoff never makes a late request or releases the new resource owner");
        call(a, afterWaitPath + "/cancel", "POST", ""); release.get("slow-mutex-after-backoff").countDown();
        var stale = call(a, "/ai/tasks", "POST", mutexBody("slow-mutex-stale", "V"));
        String stalePath = "/ai/tasks/" + stale.path("taskId").asText(); awaitSend(runPort, stalePath, "slow-mutex-stale");
        signal(workerOne, "STOP"); signal(workerTwo, "STOP");
        try {
            node("mutex-recovery", true); int recoveryPort = port("mutex-recovery");
            await(recoveryPort, stalePath, "INTERRUPTED");
            var newOwner = call(a, "/ai/tasks", "POST", mutexBody("slow-mutex-after-lease", "V"));
            String newPath = "/ai/tasks/" + newOwner.path("taskId").asText(); awaitSend(recoveryPort, newPath, "slow-mutex-after-lease");
            release.get("slow-mutex-stale").countDown(); signal(workerOne, "CONT"); signal(workerTwo, "CONT"); Thread.sleep(500);
            check(call(a, stalePath, "GET", "").path("status").asText().equals("INTERRUPTED") && call(b, "/ai/tasks", "POST", mutexBody("mutex-after-stale", "V"), "2").statusCode() == 409,
                    "lease failure fences original attempt before release; resumed old node cannot drop replacement claim");
            call(a, newPath + "/cancel", "POST", ""); release.get("slow-mutex-after-lease").countDown();
        } finally { signal(workerOne, "CONT"); signal(workerTwo, "CONT"); }
        var timeoutPolicy = (com.fasterxml.jackson.databind.node.ObjectNode) call(a, "/ai/settings", "GET", "");
        timeoutPolicy.put("expectedVersion", timeoutPolicy.path("rowVersion").asLong()); timeoutPolicy.put("backgroundTimeoutSeconds", 10);
        call(a, "/ai/settings", "POST", TaskNode.JSON.writeValueAsString(timeoutPolicy));
        var timeout = call(a, "/ai/tasks", "POST", mutexBody("slow-mutex-timeout", "TIMEOUT"));
        String timeoutPath = "/ai/tasks/" + timeout.path("taskId").asText(); awaitSend(a, timeoutPath, "slow-mutex-timeout");
        check(await(b, timeoutPath, "FAILED").path("errorCode").asText().equals("execution_timeout"), "execution deadline fences running resource owner");
        var afterTimeout = call(b, "/ai/tasks", "POST", mutexBody("mutex-after-timeout", "TIMEOUT"));
        check(afterTimeout.path("taskId").isTextual(), "execution timeout releases resource before a new submission"); release.get("slow-mutex-timeout").countDown();
        await(a, "/ai/tasks/" + afterTimeout.path("taskId").asText(), "COMPLETED");
        System.out.println("PASS resource mutex " + checks + " assertions");
    }
    private static void auditRecovery(int accepting, jakarta.persistence.EntityManager em,
            org.springframework.transaction.PlatformTransactionManager manager, JdbcTemplate jdbc) throws Exception {
        var settings = (com.fasterxml.jackson.databind.node.ObjectNode) call(accepting, "/ai/settings", "GET", "");
        settings.put("expectedVersion", settings.path("rowVersion").asLong());
        settings.putObject("retention").put("auditDays", 45).put("deliveryDays", 7);
        call(accepting, "/ai/settings", "POST", settings.toString());
        var worker = node("audit-owner", true);
        var submitted = call(accepting, "/ai/tasks", "POST", body("slow-audit-orphan"));
        String taskPath = "/ai/tasks/" + submitted.path("taskId").asText();
        awaitSend(accepting, taskPath, "slow-audit-orphan");
        String execution = call(accepting, taskPath, "GET", "").path("executionId").asText();
        String auditPath = "/ai/audit/" + execution;
        var initial = call(accepting, auditPath, "GET", "");
        check(initial.path("status").asText().equals("RUNNING") && initial.path("entries").size() == 1,
                "actual model send has durable audit before owner loss");
        String request = initial.path("entries").get(0).path("requestBody").asText();
        settings = (com.fasterxml.jackson.databind.node.ObjectNode) call(accepting, "/ai/settings", "GET", "");
        settings.put("expectedVersion", settings.path("rowVersion").asLong());
        settings.putObject("retention").put("auditDays", 90).put("deliveryDays", 7);
        call(accepting, "/ai/settings", "POST", settings.toString());
        // Older in-flight batch snapshots also copied the last failed item's diagnostics to the top level.
        var item = Map.of("item", "Orders", "stage", "MODEL", "errorCode", "provider_gateway_timeout",
                "httpStatus", 504, "providerCode", "gateway_timeout");
        var checkpoint = Map.of("stage", "MODEL", "httpStatus", 504, "providerCode", "gateway_timeout",
                "failedItems", List.of(item), "partialResult", true);
        jdbc.update("update core_ai_task_attempt set audit_diagnostics=? where execution_id=?",
                TaskNode.JSON.writeValueAsString(checkpoint), execution);
        worker.destroyForcibly().waitFor();
        var recoveryWorker = node("audit-recovery", true);
        int recovered = port("audit-recovery");
        var interrupted = await(recovered, taskPath, "INTERRUPTED");
        var cleanup = new io.dataease.ai.retention.AiRetentionCleanup(em, manager);
        cleanup.clean(); cleanup.clean();
        var evidence = call(recovered, auditPath, "GET", "");
        var interruptedSummary = call(recovered, auditPath + "/summary", "GET", "");
        check("interrupted".equals(interruptedSummary.path("failureCode").asText()) && "INTERRUPTED".equals(interruptedSummary.path("status").asText()),
                "the audit summary reports the authoritative worker-loss reason");
        var diagnostics = interruptedSummary.path("taskDiagnostics");
        check(!diagnostics.hasNonNull("stage") && !diagnostics.hasNonNull("httpStatus") && !diagnostics.hasNonNull("providerCode")
                        && diagnostics.path("failedItems").equals(TaskNode.JSON.valueToTree(List.of(item)))
                        && diagnostics.path("partialResult").asBoolean(),
                "worker loss preserves earlier failed items without attributing their HTTP response to the interruption");
        check("INTERRUPTED".equals(evidence.path("status").asText()) && evidence.path("incomplete").asBoolean(),
                "another node must finalize audit after its execution owner is killed");
        check(evidence.path("finishedAt").asLong() == interrupted.path("finishedAt").asLong()
                && evidence.path("retentionExpiresAt").asLong() - evidence.path("finishedAt").asLong() == TimeUnit.DAYS.toMillis(45),
                "recovered audit retains its own original policy and authoritative attempt finish");
        var entry = evidence.path("entries").get(0);
        check(request.equals(entry.path("requestBody").asText()) && entry.path("incomplete").asBoolean()
                && "INTERRUPTED".equals(entry.path("status").asText()) && !entry.path("finishedAt").isNull(),
                "recovery keeps captured evidence and marks unfinished model entry interrupted");
        check(sends.get("slow-audit-orphan") == 1 && interrupted.path("result").isNull(), "audit recovery never reruns model or manufactures result");
        jdbc.update("update core_ai_audit_execution set retention_expires_at=? where id=?", System.currentTimeMillis() - 1, execution);
        cleanup.clean(); cleanup.clean();
        check(call(recovered, auditPath, "GET", "", "1").statusCode() == 403
                && jdbc.queryForObject("select count(*) from core_ai_audit_entry where execution_id=?", Long.class, execution) == 0,
                "recovered audit expires independently and cleanup removes its bodies");
        System.out.println("PASS audit recovery after hard-killed JVM: durable state, frozen retention, preserved partial evidence and no model replay");

        var stopping = call(accepting, "/ai/tasks", "POST", body("slow-audit-shutdown"));
        String stoppingPath = "/ai/tasks/" + stopping.path("taskId").asText();
        awaitSend(accepting, stoppingPath, "slow-audit-shutdown");
        String stoppingExecution = call(accepting, stoppingPath, "GET", "").path("executionId").asText();
        recoveryWorker.destroy();
        check(recoveryWorker.waitFor(20, TimeUnit.SECONDS), "worker exits through its shutdown hook");
        var stopped = await(accepting, stoppingPath, "INTERRUPTED");
        var summary = call(accepting, "/ai/audit/" + stoppingExecution + "/summary", "GET", "");
        check("INTERRUPTED".equals(summary.path("status").asText())
                        && summary.path("finishedAt").equals(stopped.path("finishedAt")),
                "graceful shutdown records the committed attempt status and finish time before cleanup");
        var rows = call(accepting, "/ai/audit?status=INTERRUPTED", "GET", "");
        check(rows.path("items").findValuesAsText("executionId").contains(stoppingExecution),
                "interrupted audit filter includes the gracefully stopped task");
        System.out.println("PASS graceful shutdown preserves the interrupted attempt in audit summary and list");
        auditExecutionTimeouts(accepting);
    }
    private static void auditExecutionTimeouts(int accepting) throws Exception {
        var settings = (com.fasterxml.jackson.databind.node.ObjectNode) call(accepting, "/ai/settings", "GET", "");
        settings.put("expectedVersion", settings.path("rowVersion").asLong()).put("backgroundTimeoutSeconds", 10);
        check(call(accepting, "/ai/settings", "POST", settings.toString()).path("backgroundTimeoutSeconds").asInt() == 10,
                "the public settings endpoint accepted the ten-second background execution timeout");
        String modelKey = "slow-audit-deadline";
        String prepareKey = "audit-deadline-during-prepare";
        var model = call(accepting, "/ai/tasks", "POST", body(modelKey));
        var prepare = call(accepting, "/ai/tasks", "POST", body(prepareKey).replace("select 1", "controlled-start-read"));
        // The accepting node has no scheduler. Hold the worker's first resource check past its deadline.
        Files.createFile(output.resolve("start-read-enabled"));
        node("audit-timeouts", true);
        String modelPath = "/ai/tasks/" + model.path("taskId").asText();
        awaitSend(accepting, modelPath, modelKey);
        try {
            verifyExecutionTimeout(accepting, model, modelKey, "MODEL", 1);
            check(Files.exists(output.resolve("start-read-consumed")), "worker entered the pre-dispatch resource check");
            verifyExecutionTimeout(accepting, prepare, prepareKey, "PREPARE", 0);
        } finally {
            release.get(modelKey).countDown();
        }
    }
    private static void verifyExecutionTimeout(int port, JsonNode accepted, String key, String stage, int expectedSends) throws Exception {
        String taskId = accepted.path("taskId").asText();
        var task = await(port, "/ai/tasks/" + taskId, "FAILED");
        String execution = task.path("executionId").asText();
        var summary = await(port, "/ai/audit/" + execution + "/summary", "FAILED");
        var listed = call(port, "/ai/audit?status=FAILED", "GET", "").path("items");
        var row = java.util.stream.StreamSupport.stream(listed.spliterator(), false)
                .filter(item -> execution.equals(item.path("executionId").asText())).findFirst().orElseThrow();
        check("execution_timeout".equals(task.path("errorCode").asText()) && task.path("result").isNull()
                        && task.path("startedAt").equals(summary.path("runStartedAt")) && task.path("finishedAt").equals(summary.path("finishedAt"))
                        && task.path("finishedAt").asLong() - task.path("startedAt").asLong() >= TimeUnit.SECONDS.toMillis(10),
                "the running task reached its configured deadline and kept its actual execution timing");
        for (var record : List.of(row, summary)) {
            check(taskId.equals(record.path("taskId").asText()) && "execution_timeout".equals(record.path("failureCode").asText())
                            && stage.equals(record.at("/taskDiagnostics/stage").asText())
                            && record.at("/tokenUsage/modelRequests").asInt(-1) == expectedSends
                            && record.path("lastSequence").asInt(-1) == expectedSends,
                    "audit list and detail report the same execution timeout, stage and observed requests");
        }
        check(sends.getOrDefault(key, 0) == expectedSends, "actual upstream request count matches audit evidence");
        System.out.println("DIAG execution_timeout taskId=" + taskId + " executionId=" + execution + " stage=" + stage
                + " runStartedAt=" + summary.path("runStartedAt").asLong() + " finishedAt=" + summary.path("finishedAt").asLong()
                + " durationMillis=" + summary.path("durationMillis").asLong() + " modelRequests=" + expectedSends);
    }
    private static void idleWindow(JdbcTemplate jdbc, String label) throws Exception {
        // H2 measures executed SQL in the owned database, including transactions from the other JVM.
        jdbc.execute("SET QUERY_STATISTICS FALSE");
        jdbc.execute("SET QUERY_STATISTICS TRUE");
        Thread.sleep(4000);
        long taskQueries = 0, locks = 0, bodies = 0, heartbeats = 0;
        for (var row : jdbc.queryForList("SELECT SQL_STATEMENT, EXECUTION_COUNT FROM INFORMATION_SCHEMA.QUERY_STATISTICS")) {
            String sql = row.get("SQL_STATEMENT").toString().toLowerCase(Locale.ROOT);
            long count = ((Number) row.get("EXECUTION_COUNT")).longValue();
            if (!sql.contains("core_ai_task")) continue;
            if (sql.startsWith("update core_ai_task_node")) { heartbeats += count; continue; }
            taskQueries += count;
            if (sql.contains("for update")) locks += count;
            if (sql.contains("input_json") || sql.contains("result_json")) bodies += count;
        }
        jdbc.execute("SET QUERY_STATISTICS FALSE");
        System.out.println("DIAG idle " + label + " 4s taskSql=" + taskQueries + " locks=" + locks + " bodies=" + bodies + " heartbeats=" + heartbeats);
        check(locks == 0, "idle " + label + " never takes a shared task scheduling lock");
        check(bodies == 0, "idle " + label + " never loads task or attempt payloads");
        check(heartbeats == 0, "idle " + label + " does not renew an execution lease");
        check(taskQueries > 0 && taskQueries <= 8, "idle " + label + " retains bounded database discovery instead of full dispatch sweeps");
    }
    private static void idle(int accepting, JdbcTemplate jdbc) throws Exception {
        var workerProcess = node("idle-worker", true); int worker = port("idle-worker");
        Thread.sleep(1200);
        idleWindow(jdbc, "empty-enabled");
        // This accepting JVM has no scheduler: the remote worker cannot receive its local wakeup.
        long submitted = System.nanoTime();
        var remote = call(accepting, "/ai/tasks", "POST", body("idle-remote"));
        String path = "/ai/tasks/" + remote.path("taskId").asText();
        await(worker, path, "COMPLETED");
        long started = jdbc.queryForObject("select started_at from core_ai_task_attempt where task_id=?", Long.class, remote.path("taskId").asLong());
        long created = jdbc.queryForObject("select created_at from core_ai_task where id=?", Long.class, remote.path("taskId").asLong());
        System.out.println("DIAG remote accepted-to-claim=" + (started - created) + "ms complete=" + TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - submitted) + "ms");
        check(started - created < 2500, "remote submission is discovered within 2s plus bounded fixture scheduling tolerance");
        check(sends.get("idle-remote") == 1, "database fallback executes exactly one model request");
        var local = call(worker, "/ai/tasks", "POST", body("idle-local"));
        await(worker, "/ai/tasks/" + local.path("taskId").asText(), "COMPLETED");
        Thread.sleep(1200);
        idleWindow(jdbc, "terminal-history");
        enabled(accepting, false); Thread.sleep(1200);
        idleWindow(jdbc, "disabled");
        enabled(accepting, true);
        var reopened = call(accepting, "/ai/tasks", "POST", body("idle-reenabled"));
        await(worker, "/ai/tasks/" + reopened.path("taskId").asText(), "COMPLETED");
        check(sends.get("idle-reenabled") == 1, "re-enabling AI wakes new work without replaying history");
        // One dispatcher must be able to fill another slot while the first task reads metadata.
        JsonNode slow, fast;
        signal(workerProcess, "STOP");
        try {
            slow = call(accepting, "/ai/tasks", "POST", body("initial-read").replace("select 1", "controlled-start-read"));
            fast = call(accepting, "/ai/tasks", "POST", body("other-free-slot"));
            Files.createFile(output.resolve("start-read-enabled"));
        } finally { signal(workerProcess, "CONT"); }
        var quickResult = await(worker, "/ai/tasks/" + fast.path("taskId").asText(), "COMPLETED");
        var slowResult = await(worker, "/ai/tasks/" + slow.path("taskId").asText(), "COMPLETED");
        check(slowResult.path("finishedAt").asLong() - slowResult.path("startedAt").asLong() >= 10000
                        && quickResult.path("finishedAt").asLong() < slowResult.path("finishedAt").asLong(),
                "initial resource checks must not serialize independent running slots");
        idleLeases(accepting, worker, workerProcess, jdbc);
        System.out.println("PASS idle scheduling " + checks + " assertions (actual SQL and public HTTP across JVMs)");
    }
    private static void idleLeases(int accepting, int worker, Process workerProcess, JdbcTemplate jdbc) throws Exception {
        var longTask = call(worker, "/ai/tasks", "POST", body("slow-active-lease"));
        String longPath = "/ai/tasks/" + longTask.path("taskId").asText();
        awaitSend(worker, longPath, "slow-active-lease");
        String oldLease = jdbc.queryForObject("select node_id from core_ai_task_attempt where task_id=?", String.class, longTask.path("taskId").asLong());
        long heartbeat = jdbc.queryForObject("select heartbeat_at from core_ai_task_node where id=?", Long.class, oldLease);
        Files.createFile(output.resolve("hold-claim-commit"));
        try {
            var pending = call(worker, "/ai/tasks", "POST", body("claim-during-running"));
            long until = System.currentTimeMillis() + 5000;
            while (!Files.exists(output.resolve("claim-commit-held")) && System.currentTimeMillis() < until) Thread.sleep(10);
            check(Files.exists(output.resolve("claim-commit-held")), "controlled claim reached its commit barrier");
            long before = jdbc.queryForObject("select heartbeat_at from core_ai_task_node where id=?", Long.class, oldLease);
            Thread.sleep(2200);
            check(jdbc.queryForObject("select heartbeat_at from core_ai_task_node where id=?", Long.class, oldLease) > before,
                    "an in-flight claim cannot block renewal of an existing execution lease");
            Files.delete(output.resolve("hold-claim-commit"));
            await(worker, "/ai/tasks/" + pending.path("taskId").asText(), "COMPLETED");
        } finally { Files.deleteIfExists(output.resolve("hold-claim-commit")); }
        Thread.sleep(16000);
        check("RUNNING".equals(call(worker, longPath, "GET", "").path("status").asText())
                        && jdbc.queryForObject("select heartbeat_at from core_ai_task_node where id=?", Long.class, oldLease) > heartbeat + 10000,
                "active execution keeps renewing beyond a full lease period");
        release.get("slow-active-lease").countDown(); await(worker, longPath, "COMPLETED");
        Thread.sleep(1200);
        heartbeat = jdbc.queryForObject("select heartbeat_at from core_ai_task_node where id=?", Long.class, oldLease);
        Thread.sleep(16000);
        check(jdbc.queryForObject("select heartbeat_at from core_ai_task_node where id=?", Long.class, oldLease) == heartbeat,
                "idle worker stops renewing beyond a full lease period");
        var resumed = call(worker, "/ai/tasks", "POST", body("slow-idle-reactivation"));
        String path = "/ai/tasks/" + resumed.path("taskId").asText();
        awaitSend(worker, path, "slow-idle-reactivation");
        String lease = jdbc.queryForObject("select node_id from core_ai_task_attempt where task_id=?", String.class, resumed.path("taskId").asLong());
        check(!lease.equals(oldLease), "reactivation claims with a fresh identity rather than reviving an expired lease");
        check(jdbc.queryForObject("select count(*) from core_ai_task_node where id=?", Long.class, oldLease) == 0,
                "reactivation removes its unreferenced prior lease instead of accumulating rows per task");
        // Freeze only the owned worker JVM. Its lease is still healthy while the new observer starts.
        signal(workerProcess, "STOP");
        try {
            node("idle-observer", true); int observer = port("idle-observer");
            idleWindow(jdbc, "healthy-remote-running");
            long lastBeat = jdbc.queryForObject("select heartbeat_at from core_ai_task_node where id=?", Long.class, lease);
            check(System.currentTimeMillis() - lastBeat < 15000, "remote lease remained valid throughout idle SQL measurement");
            // With no queued/local work, the same lightweight probe must still discover stale ownership.
            await(observer, path, "INTERRUPTED");
        } finally { signal(workerProcess, "CONT"); }
        release.get("slow-idle-reactivation").countDown();
        int observer = port("idle-observer");
        Thread.sleep(1200);
        check("INTERRUPTED".equals(call(observer, path, "GET", "").path("status").asText()) && sends.get("slow-idle-reactivation") == 1,
                "expired worker cannot commit late output or replay its attempt");
        var next = call(accepting, "/ai/tasks", "POST", body("after-remote-expiry"));
        await(observer, "/ai/tasks/" + next.path("taskId").asText(), "COMPLETED");
        Thread.sleep(1200); idleWindow(jdbc, "after-recovery");
    }
    private static void capacityTransitions(int a, int b) throws Exception {
        for (int i = 0; i < 12; i++) {
            settings(a, 2, 100, 10, 300);
            String oneKey = "slow-capacity-transition-" + i + "-one", twoKey = "slow-capacity-transition-" + i + "-two";
            var one = call(a, "/ai/tasks", "POST", body(oneKey));
            var two = call(b, "/ai/tasks", "POST", body(twoKey));
            String onePath = "/ai/tasks/" + one.path("taskId").asText(), twoPath = "/ai/tasks/" + two.path("taskId").asText();
            await(a, onePath, "RUNNING"); await(b, twoPath, "RUNNING");
            settings(a, 1, 100, 10, 300);
            Thread.sleep(300);
            var oneState = call(b, onePath, "GET", ""); var twoState = call(a, twoPath, "GET", "");
            check("RUNNING".equals(oneState.path("status").asText()) && "RUNNING".equals(twoState.path("status").asText()),
                    "capacity transition " + i + " preserves claimed tasks: " + oneState.path("status") + "/" + oneState.path("errorCode")
                            + ", " + twoState.path("status") + "/" + twoState.path("errorCode"));
            call(a, onePath + "/cancel", "POST", ""); call(b, twoPath + "/cancel", "POST", "");
            release.computeIfAbsent(oneKey, ignored -> new CountDownLatch(1)).countDown();
            release.computeIfAbsent(twoKey, ignored -> new CountDownLatch(1)).countDown();
        }
        settings(a, 2, 100, 10, 300);
        System.out.println("PASS repeated capacity transitions preserve claimed tasks through initialization");
    }
    public static void main(String[] args) throws Exception { run(); }
    public static void run() throws Exception {
        output = Files.createTempDirectory("ai-task-cluster-");
        String oldBind = System.getProperty("h2.bindAddress"); System.setProperty("h2.bindAddress", "127.0.0.1");
        var database = Server.createTcpServer("-tcpPort", "0", "-tcpDaemon", "-ifNotExists").start();
        var provider = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var workers = Executors.newCachedThreadPool(r -> { var thread = new Thread(r); thread.setDaemon(true); return thread; }); provider.setExecutor(workers);
        provider.createContext("/v1/chat/completions", exchange -> {
            String key = "";
            try {
                var request = TaskNode.JSON.readTree(exchange.getRequestBody());
                key = request.path("messages").get(Boolean.getBoolean("ai.test.conflictErrorsOnly") ? request.path("messages").size() - 1 : 1).path("content").asText();
                if (Boolean.getBoolean("ai.test.conflictErrorsOnly")) modelRequests.put(key, request);
                sends.merge(key, 1, Integer::sum);
                if (key.startsWith("retry-slot-") && sends.get(key) == 1) {
                    byte[] temporary = "{\"error\":{\"message\":\"controlled transient provider failure\"}}".getBytes(StandardCharsets.UTF_8);
                    exchange.getResponseHeaders().set("Content-Type", "application/json"); exchange.sendResponseHeaders(503, temporary.length);
                    exchange.getResponseBody().write(temporary); return;
                }
                if ("execution-after-wait".equals(key)) Thread.sleep(2500);
                if (key.startsWith("slow-")) release.computeIfAbsent(key, ignored -> new CountDownLatch(1)).await(40, TimeUnit.SECONDS);
                String content = "data: {\"choices\":[{\"index\":0,\"delta\":{\"content\":\"persisted " + key + "\"},\"finish_reason\":\"stop\"}]}\n\ndata: [DONE]\n\n";
                if (key.startsWith("read-slot-") && !request.path("messages").toString().contains("tool-result"))
                    content = "data: {\"choices\":[{\"index\":0,\"delta\":{\"tool_calls\":[{\"index\":0,\"id\":\"inspect-1\",\"type\":\"function\",\"function\":{\"name\":\"inspect\",\"arguments\":\"{}\"}}]},\"finish_reason\":\"tool_calls\"}]}\n\ndata: [DONE]\n\n";
                byte[] body = content.getBytes(StandardCharsets.UTF_8); exchange.getResponseHeaders().set("Content-Type", "text/event-stream");
                exchange.sendResponseHeaders(200, body.length); exchange.getResponseBody().write(body);
            } catch (Exception ignored) { }
            finally { exchange.close(); }
        }); provider.start();
        url = "jdbc:h2:tcp://127.0.0.1:" + database.getPort() + "/mem:ai_tasks;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000";
        try (var factory = TaskNode.factory(url)) {
            var em = SharedEntityManagerCreator.createSharedEntityManager(factory); var manager = new JpaTransactionManager(factory);
            var jdbc = new JdbcTemplate(new DriverManagerDataSource(url, "sa", ""));
            new AiConfigurationInit(jdbc, factory, em, manager).execute(); var migration = new AiTaskInit(jdbc, factory, em, manager); migration.execute(); migration.execute();
            for (String table : List.of("core_ai_setting", "core_ai_org_policy")) jdbc.execute("alter table " + table + " drop column usage_epoch");
            var epochMigration = new AiUsageEpochInit(jdbc, factory); epochMigration.execute(); epochMigration.execute();
            check(jdbc.queryForObject("select usage_epoch from core_ai_setting where id=1", Long.class) == 0L, "2.57 adds a conservative durable epoch and is retryable on old settings");
            var delivery = new AiTaskDeliveryInit(jdbc, factory); delivery.execute(); delivery.execute();
            legacyUpgrade(jdbc, factory, em, manager);
            new AiCallLimitsInit(jdbc, factory).execute();
            new AiTaskResourceInit(jdbc, factory, em, manager).execute();
            if (Boolean.getBoolean("ai.test.auditRecoveryOnly")) {
                new io.dataease.listener.sql.AiAuditInit(jdbc, factory, em, manager).execute();
                new io.dataease.listener.sql.AiAuditRequestInit(jdbc, factory, em, manager).execute();
                new io.dataease.listener.sql.AiRetentionInit(jdbc, factory, em, manager).execute();
            }
            new TransactionTemplate(manager).executeWithoutResult(status -> {
                var model = new CoreAiModel(); model.setId(42L); model.setName("controlled task model"); model.setNameKey("controlled-task-model");
                model.setModelIdentifier("cluster-model-v1"); model.setBaseUrl("http://127.0.0.1:" + provider.getAddress().getPort() + "/v1");
                model.setKeyEnvelope(TaskNode.secrets().encrypt("synthetic-key", 42L)); model.setValidatedRevision(1L); em.persist(model);
                var setting = em.find(CoreAiSetting.class, 1L); setting.setEnabled(true); setting.setDefaultModelId(42L); setting.setBackgroundTimeoutSeconds(60); em.flush();
            });
            // A queued request survives the accepting process without ever having an execution owner.
            var accepting = node("accepting", false); int acceptingPort = port("accepting");
            if (Boolean.getBoolean("ai.test.idleOnly")) { idle(acceptingPort, jdbc); return; }
            if (Boolean.getBoolean("ai.test.auditRecoveryOnly")) { auditRecovery(acceptingPort, em, manager, jdbc); return; }
            if (Boolean.getBoolean("ai.test.disabledErrorsOnly")) { disabledErrors(acceptingPort); return; }
            if (Boolean.getBoolean("ai.test.conflictErrorsOnly")) { conflictErrors(acceptingPort); return; }
            if (Boolean.getBoolean("ai.test.policyOnly")) { policy(acceptingPort); return; }
            if (Boolean.getBoolean("ai.test.mutexOnly")) { mutex(acceptingPort); return; }
            var originalSettings = call(acceptingPort, "/ai/settings", "GET", "");
            check(originalSettings.path("taskScheduling").path("maxRunning").asInt() == 5
                    && originalSettings.path("taskScheduling").path("maxQueued").asInt() == 200
                    && originalSettings.path("taskScheduling").path("maxQueuedPerUser").asInt() == 20
                    && originalSettings.path("taskScheduling").path("maxWaitSeconds").asInt() == 1800,
                    "administrator settings expose separate task scheduling defaults");
            var capacity = new ArrayList<JsonNode>();
            for (int i = 0; i < 20; i++) capacity.add(call(acceptingPort, "/ai/tasks", "POST", body("queue-default-" + i)));
            check(call(acceptingPort, "/ai/tasks", "POST", body("queue-default-overflow"), "1").statusCode() != 200,
                    "default per-actor queue accepts twenty and rejects the twenty-first");
            check(call(acceptingPort, "/ai/tasks", "POST", body("queue-proxy-overflow"), "1", "777").statusCode() == 409,
                    "same real actor cannot bypass personal queue quota with another proxy/workspace binding");
            check(call(acceptingPort, "/ai/tasks", "GET", "").size() == 20, "queue-full rejection leaves no false acceptance");
            check(call(acceptingPort, "/ai/tasks", "POST", body("queue-default-0")).path("taskId").equals(capacity.get(0).path("taskId")),
                    "same submission replay precedes capacity checks");
            for (var row : capacity) call(acceptingPort, "/ai/tasks/" + row.path("taskId").asText() + "/cancel", "POST", "");
            var settingsBaseline = call(acceptingPort, "/ai/settings", "GET", "");
            String staleSettings = settingsBody(settingsBaseline, 2, 2, 2, 300);
            check(call(acceptingPort, "/ai/settings", "POST", settingsBody(settingsBaseline, 2, 2, 2, 300), "2").statusCode() == 403,
                    "ordinary actor without AI configuration permission cannot change shared task capacity");
            check(call(acceptingPort, "/ai/settings", "POST", settingsBody(settingsBaseline, 0, 2, 2, 300), "1").statusCode() != 200,
                    "invalid task capacity is rejected by settings API");
            call(acceptingPort, "/ai/settings", "POST", staleSettings);
            check(call(acceptingPort, "/ai/settings", "POST", staleSettings, "1").statusCode() == 409, "stale administrator settings update cannot overwrite newer capacity");
            var globalOne = call(acceptingPort, "/ai/tasks", "POST", body("global-queue-one"));
            var globalTwo = TaskNode.JSON.readTree(call(acceptingPort, "/ai/tasks", "POST", body("global-queue-two"), "2").body());
            check(call(acceptingPort, "/ai/tasks", "POST", body("global-queue-overflow"), "2").statusCode() != 200,
                    "global queued capacity rejects across actors before false acceptance");
            call(acceptingPort, "/ai/tasks/" + globalOne.path("taskId").asText() + "/cancel", "POST", "");
            call(acceptingPort, "/ai/tasks/" + globalTwo.path("taskId").asText() + "/cancel", "POST", "", "2");
            check(call(acceptingPort, "/ai/tasks", "POST", body("unknown-resource").replace("\"11\"", "\"99\""), "1").statusCode() == 403,
                    "unknown or unauthorized resource is rejected before queue admission");
            var revokedBeforeStart = TaskNode.JSON.readTree(call(acceptingPort, "/ai/tasks", "POST", body("resource-revoked-before-start"), "2").body());
            Files.createFile(output.resolve("resource-revoked-2"));
            var disable = (com.fasterxml.jackson.databind.node.ObjectNode) call(acceptingPort, "/ai/settings", "GET", "");
            disable.put("expectedVersion", disable.path("rowVersion").asLong()); disable.put("enabled", false);
            disable.put("impactToken", call(acceptingPort, "/ai/settings/impact?defaultModelId=42&enabled=false", "GET", "").path("token").asText());
            call(acceptingPort, "/ai/settings", "POST", TaskNode.JSON.writeValueAsString(disable));
            check(call(acceptingPort, "/ai/tasks", "POST", body("disabled-rejected"), "1").statusCode() != 200,
                    "disabled AI is rejected before queue acceptance");
            var enable = (com.fasterxml.jackson.databind.node.ObjectNode) call(acceptingPort, "/ai/settings", "GET", "");
            enable.put("expectedVersion", enable.path("rowVersion").asLong()); enable.put("enabled", true);
            call(acceptingPort, "/ai/settings", "POST", TaskNode.JSON.writeValueAsString(enable));
            settings(acceptingPort, 2, 100, 10, 1);
            var expiring = call(acceptingPort, "/ai/tasks", "POST", body("expired-before-start"));
            settings(acceptingPort, 2, 100, 10, 300);
            var budgetPolicy = (com.fasterxml.jackson.databind.node.ObjectNode) call(acceptingPort, "/ai/settings", "GET", "");
            budgetPolicy.put("expectedVersion", budgetPolicy.path("rowVersion").asLong()); budgetPolicy.put("backgroundTimeoutSeconds", 10);
            call(acceptingPort, "/ai/settings", "POST", TaskNode.JSON.writeValueAsString(budgetPolicy));
            var budgetTask = call(acceptingPort, "/ai/tasks", "POST", body("execution-after-wait"));
            var startingRead = call(acceptingPort, "/ai/tasks", "POST", body("deadline-includes-initial-read").replace("select 1", "controlled-start-read"));
            Files.createFile(output.resolve("start-read-enabled"));
            Thread.sleep(10100);
            var queued = call(acceptingPort, "/ai/tasks", "POST", body("queued-after-restart"));
            check("QUEUED".equals(queued.path("status").asText()), "unstarted task durably queued"); accepting.destroyForcibly().waitFor();
            var first = node("first", true); var second = node("second", true); int a = port("first"), b = port("second");
            String queuedPath = "/ai/tasks/" + queued.path("taskId").asText();
            check(await(b, queuedPath, "COMPLETED").path("result").path("text").asText().equals("persisted queued-after-restart"), "queued task scheduled after accepting node restart");
            var expired = await(a, "/ai/tasks/" + expiring.path("taskId").asText(), "FAILED");
            check("queue_timeout".equals(expired.path("errorCode").asText()) && !sends.containsKey("expired-before-start"),
                    "accepted queue deadline stays fixed after configuration change and expired work never sends model request");
            Files.delete(output.resolve("resource-revoked-2"));
            var revokedResult = TaskNode.JSON.readTree(call(b, "/ai/tasks/" + revokedBeforeStart.path("taskId").asText(), "GET", "", "2").body());
            check("CANCELLED".equals(revokedResult.path("status").asText()) && !sends.containsKey("resource-revoked-before-start"),
                    "resource permission is rechecked before claimed queued work can execute");
            var budgetResult = await(a, "/ai/tasks/" + budgetTask.path("taskId").asText(), "COMPLETED");
            check(budgetResult.path("finishedAt").asLong() - budgetResult.path("createdAt").asLong() > 10000
                    && budgetResult.path("finishedAt").asLong() - budgetResult.path("startedAt").asLong() < 10000,
                    "execution has its own fixed ten-second budget beginning after queue wait");
            var readDeadline = await(b, "/ai/tasks/" + startingRead.path("taskId").asText(), "FAILED");
            check("execution_timeout".equals(readDeadline.path("errorCode").asText()) && !sends.containsKey("deadline-includes-initial-read"),
                    "initial authorized data read counts toward the execution deadline fixed when RUNNING starts");
            var restorePolicy = (com.fasterxml.jackson.databind.node.ObjectNode) call(a, "/ai/settings", "GET", "");
            restorePolicy.put("expectedVersion", restorePolicy.path("rowVersion").asLong()); restorePolicy.put("backgroundTimeoutSeconds", 60);
            call(a, "/ai/settings", "POST", TaskNode.JSON.writeValueAsString(restorePolicy));
            // Simultaneous retry of one submission at different real HTTP backends yields one task and one model send.
            var pool = Executors.newFixedThreadPool(2);
            try {
                var x = pool.submit(() -> call(a, "/ai/tasks", "POST", body("same-two-nodes")));
                var y = pool.submit(() -> call(b, "/ai/tasks", "POST", body("same-two-nodes")));
                var one = x.get(); var two = y.get(); check(one.path("taskId").equals(two.path("taskId")), "cross-node duplicate submission maps one task");
                await(a, "/ai/tasks/" + one.path("taskId").asText(), "COMPLETED");
                check(sends.getOrDefault("same-two-nodes", 0) == 1, "two independent schedulers send the model exactly once");
            } finally { pool.shutdownNow(); }
            var capOne = call(a, "/ai/tasks", "POST", body("slow-cap-one"));
            var capTwo = call(b, "/ai/tasks", "POST", body("slow-cap-two"));
            await(a, "/ai/tasks/" + capOne.path("taskId").asText(), "RUNNING");
            await(b, "/ai/tasks/" + capTwo.path("taskId").asText(), "RUNNING");
            var capThree = call(b, "/ai/tasks", "POST", body("slow-cap-three"));
            Thread.sleep(750);
            check("QUEUED".equals(call(a, "/ai/tasks/" + capThree.path("taskId").asText(), "GET", "").path("status").asText())
                    && !sends.containsKey("slow-cap-three"), "two independent JVMs share exactly two Task RUNNING slots");
            var fairA1 = call(a, "/ai/tasks", "POST", body("slow-fair-a1"));
            var fairA2 = call(b, "/ai/tasks", "POST", body("slow-fair-a2"));
            var fairB1 = TaskNode.JSON.readTree(call(b, "/ai/tasks", "POST", body("slow-fair-b1"), "2").body());
            var fairB2 = TaskNode.JSON.readTree(call(a, "/ai/tasks", "POST", body("slow-fair-b2"), "2").body());
            // Remove the older queued actor-1 task first: releasing a running slot may wake a
            // scheduler immediately, legitimately consuming that task's round-robin turn.
            for (var entry : List.of(capThree, capOne, capTwo)) call(a, "/ai/tasks/" + entry.path("taskId").asText() + "/cancel", "POST", "");
            for (var key : List.of("slow-cap-one", "slow-cap-two", "slow-cap-three")) release.computeIfAbsent(key, ignored -> new CountDownLatch(1)).countDown();
            awaitSend(a, "/ai/tasks/" + fairA1.path("taskId").asText(), "slow-fair-a1");
            awaitSend(b, "/ai/tasks/" + fairB1.path("taskId").asText(), "slow-fair-b1", "2");
            check(sends.containsKey("slow-fair-a1") && sends.containsKey("slow-fair-b1") && !sends.containsKey("slow-fair-a2") && !sends.containsKey("slow-fair-b2"),
                    "shared scheduler alternates actors while preserving each actor FIFO");
            call(a, "/ai/tasks/" + fairA1.path("taskId").asText() + "/cancel", "POST", "");
            call(b, "/ai/tasks/" + fairB1.path("taskId").asText() + "/cancel", "POST", "", "2");
            awaitSend(a, "/ai/tasks/" + fairA2.path("taskId").asText(), "slow-fair-a2");
            awaitSend(b, "/ai/tasks/" + fairB2.path("taskId").asText(), "slow-fair-b2", "2");
            check(sends.containsKey("slow-fair-a2") && sends.containsKey("slow-fair-b2"), "next oldest task for each actor starts after prior work releases slots");
            for (var entry : List.of(fairA1, fairA2)) call(a, "/ai/tasks/" + entry.path("taskId").asText() + "/cancel", "POST", "");
            for (var entry : List.of(fairB1, fairB2)) call(b, "/ai/tasks/" + entry.path("taskId").asText() + "/cancel", "POST", "", "2");
            for (var key : List.of("slow-fair-a1", "slow-fair-a2", "slow-fair-b1", "slow-fair-b2")) release.computeIfAbsent(key, ignored -> new CountDownLatch(1)).countDown();
            check(call(b, queuedPath, "GET", "", "2").statusCode() == 403, "another trusted actor cannot read task/result");
            Files.createFile(output.resolve("revoked-1"));
            check(call(a, queuedPath, "GET", "", "1").statusCode() == 403, "revoked owner cannot retrieve persisted result"); Files.delete(output.resolve("revoked-1"));
            var cancel = call(a, "/ai/tasks", "POST", body("slow-cancel")); String cancelPath = "/ai/tasks/" + cancel.path("taskId").asText();
            await(a, cancelPath, "RUNNING");
            awaitSend(a, cancelPath, "slow-cancel");
            check("CANCELLED".equals(call(b, cancelPath + "/cancel", "POST", "").path("status").asText()), "other node durably cancels current attempt");
            release.computeIfAbsent("slow-cancel", ignored -> new CountDownLatch(1)).countDown(); Thread.sleep(500);
            check(call(a, cancelPath, "GET", "").path("result").isNull(), "cancel accepted before model return prevents late result commit");
            var retryPool = Executors.newFixedThreadPool(2);
            try {
                String retryBody = TaskNode.JSON.writeValueAsString(Map.of("retryKey", "same-cross-node-retry", "expectedAttemptId", cancel.path("attemptId").asText()));
                var retryA = retryPool.submit(() -> call(a, cancelPath + "/retry", "POST", retryBody));
                var retryB = retryPool.submit(() -> call(b, cancelPath + "/retry", "POST", retryBody));
                var retriedA = retryA.get(); var retriedB = retryB.get();
                check(retriedA.path("attemptId").equals(retriedB.path("attemptId")) && retriedA.path("attemptNumber").asInt() == 2, "simultaneous cross-node retry creates exactly one new attempt");
                await(b, cancelPath, "COMPLETED");
                check(sends.getOrDefault("slow-cancel", 0) == 2, "manual retry adds exactly one model execution after cancelled original");
            } finally { retryPool.shutdownNow(); }
            var readingOne = call(a, "/ai/tasks", "POST", body("read-slot-one").replace("select 1", "controlled-read"));
            var readingTwo = TaskNode.JSON.readTree(call(b, "/ai/tasks", "POST", body("read-slot-two").replace("select 1", "controlled-read"), "2").body());
            long toolDeadline = System.currentTimeMillis() + 10000;
            while ((!Files.exists(output.resolve("tool-started-1")) || !Files.exists(output.resolve("tool-started-2"))) && System.currentTimeMillis() < toolDeadline) Thread.sleep(25);
            check(Files.exists(output.resolve("tool-started-1")) && Files.exists(output.resolve("tool-started-2")), "both background tasks entered controlled external metadata reads");
            var duringRead = call(b, "/ai/tasks", "POST", body("queued-during-read"));
            Thread.sleep(500);
            check("QUEUED".equals(call(a, "/ai/tasks/" + duringRead.path("taskId").asText(), "GET", "").path("status").asText()) && !sends.containsKey("queued-during-read"),
                    "external data read retains the running task slot between model requests");
            var frontSession = call(a, "/ai/conversations", "POST", "{\"scene\":\"sql\",\"resourceId\":\"11\",\"editorId\":\"front-independent\",\"sql\":\"select 1\"}");
            String frontPath = "/ai/conversations/" + frontSession.path("sessionId").asText();
            var front = call(a, frontPath + "/executions", "POST", TaskNode.JSON.writeValueAsString(Map.of("contextVersion", frontSession.path("contextVersion").asText(), "text", "foreground-during-tool-wait")));
            String eventPath = frontPath + "/executions/" + front.path("executionId").asText() + "/events";
            check("COMPLETED".equals(await(a, eventPath, "COMPLETED").path("status").asText()), "foreground model request remains available while complete Task slots are occupied by data reads");
            call(a, frontPath, "DELETE", "");
            Files.createFile(output.resolve("release-tools"));
            await(a, "/ai/tasks/" + readingOne.path("taskId").asText(), "COMPLETED");
            long readingDeadline = System.currentTimeMillis() + 10000;
            JsonNode readingResult;
            do { readingResult = TaskNode.JSON.readTree(call(b, "/ai/tasks/" + readingTwo.path("taskId").asText(), "GET", "", "2").body()); if ("COMPLETED".equals(readingResult.path("status").asText())) break; Thread.sleep(25); } while (System.currentTimeMillis() < readingDeadline);
            check("COMPLETED".equals(readingResult.path("status").asText()), "second actor read task completes after controlled data source release");
            await(b, "/ai/tasks/" + duringRead.path("taskId").asText(), "COMPLETED");
            settings(a, 1, 100, 10, 300);
            var retryPolicy = (com.fasterxml.jackson.databind.node.ObjectNode) call(a, "/ai/settings", "GET", "");
            var previousRecovery = retryPolicy.path("recovery").deepCopy();
            retryPolicy.put("expectedVersion", retryPolicy.path("rowVersion").asLong());
            var delayedRecovery = retryPolicy.putObject("recovery"); delayedRecovery.put("stepRetries", 1); delayedRecovery.put("attemptRetries", 1); delayedRecovery.put("initialDelayMillis", 3000);
            call(a, "/ai/settings", "POST", TaskNode.JSON.writeValueAsString(retryPolicy));
            var retryWait = call(a, "/ai/tasks", "POST", body("retry-slot-resume"));
            String retryWaitPath = "/ai/tasks/" + retryWait.path("taskId").asText();
            awaitSend(b, retryWaitPath, "retry-slot-resume");
            JsonNode waiting = call(b, retryWaitPath, "GET", "");
            check("RUNNING".equals(waiting.path("status").asText()) && waiting.path("recovery").path("technicalRetries").asInt() == 0,
                    "backoff retains the running task and a retry is counted only when it is sent");
            var queuedDuringRetry = call(b, "/ai/tasks", "POST", body("queued-during-auto-retry"));
            Thread.sleep(500);
            check("QUEUED".equals(call(a, "/ai/tasks/" + queuedDuringRetry.path("taskId").asText(), "GET", "").path("status").asText())
                    && !sends.containsKey("queued-during-auto-retry") && sends.getOrDefault("retry-slot-resume", 0) == 1,
                    "retry backoff retains its complete task slot while no model HTTP request is in flight");
            var retried = await(b, retryWaitPath, "COMPLETED");
            check(retried.path("attemptId").equals(retryWait.path("attemptId")) && retried.path("startedAt").equals(waiting.path("startedAt"))
                    && retried.path("recovery").path("technicalRetries").asInt() == 1 && sends.getOrDefault("retry-slot-resume", 0) == 2, "controlled technical retry reuses the original task attempt and start time");
            await(a, "/ai/tasks/" + queuedDuringRetry.path("taskId").asText(), "COMPLETED");
            var cancelledWait = call(a, "/ai/tasks", "POST", body("retry-slot-cancel"));
            String cancelledWaitPath = "/ai/tasks/" + cancelledWait.path("taskId").asText();
            awaitSend(b, cancelledWaitPath, "retry-slot-cancel");
            var queuedAfterCancel = call(b, "/ai/tasks", "POST", body("queued-after-retry-cancel"));
            call(b, cancelledWaitPath + "/cancel", "POST", "");
            await(a, "/ai/tasks/" + queuedAfterCancel.path("taskId").asText(), "COMPLETED");
            Thread.sleep(3300);
            check("CANCELLED".equals(call(a, cancelledWaitPath, "GET", "").path("status").asText()) && sends.getOrDefault("retry-slot-cancel", 0) == 1,
                    "cross-node cancel releases the waiting task slot and prevents its delayed model retry");
            var restoredRecovery = (com.fasterxml.jackson.databind.node.ObjectNode) call(a, "/ai/settings", "GET", "");
            restoredRecovery.put("expectedVersion", restoredRecovery.path("rowVersion").asLong()); restoredRecovery.set("recovery", previousRecovery);
            call(a, "/ai/settings", "POST", TaskNode.JSON.writeValueAsString(restoredRecovery));
            settings(a, 2, 100, 10, 300);
            var lowerOne = call(a, "/ai/tasks", "POST", body("slow-lower-one"));
            var lowerTwo = call(b, "/ai/tasks", "POST", body("slow-lower-two"));
            await(a, "/ai/tasks/" + lowerOne.path("taskId").asText(), "RUNNING");
            await(b, "/ai/tasks/" + lowerTwo.path("taskId").asText(), "RUNNING");
            var lowerOldOne = call(a, "/ai/tasks", "POST", body("slow-lower-old-one"));
            var lowerOldTwo = call(b, "/ai/tasks", "POST", body("slow-lower-old-two"));
            settings(a, 1, 1, 1, 1);
            Thread.sleep(750);
            var lowerOneState = call(b, "/ai/tasks/" + lowerOne.path("taskId").asText(), "GET", "");
            var lowerTwoState = call(a, "/ai/tasks/" + lowerTwo.path("taskId").asText(), "GET", "");
            check("RUNNING".equals(lowerOneState.path("status").asText()) && "RUNNING".equals(lowerTwoState.path("status").asText()),
                    "lowering capacity preserves existing running work across nodes: " + lowerOneState.path("status") + "/" + lowerOneState.path("errorCode")
                            + ", " + lowerTwoState.path("status") + "/" + lowerTwoState.path("errorCode"));
            release.computeIfAbsent("slow-lower-one", ignored -> new CountDownLatch(1)).countDown();
            check("COMPLETED".equals(await(b, "/ai/tasks/" + lowerOne.path("taskId").asText(), "COMPLETED").path("status").asText()),
                    "capacity-only settings change does not invalidate accepted execution policy");
            check(call(a, "/ai/tasks", "POST", body("lower-overflow"), "1").statusCode() != 200,
                    "lower queue capacity pauses new acceptance without deleting accepted tasks");
            call(a, "/ai/tasks/" + lowerOne.path("taskId").asText() + "/cancel", "POST", "");
            Thread.sleep(1250);
            check("QUEUED".equals(call(b, "/ai/tasks/" + lowerOldOne.path("taskId").asText(), "GET", "").path("status").asText())
                    && "QUEUED".equals(call(a, "/ai/tasks/" + lowerOldTwo.path("taskId").asText(), "GET", "").path("status").asText()),
                    "start waits until running count is below lowered limit and old wait deadlines stay unchanged");
            call(b, "/ai/tasks/" + lowerTwo.path("taskId").asText() + "/cancel", "POST", "");
            await(a, "/ai/tasks/" + lowerOldOne.path("taskId").asText(), "RUNNING");
            check("QUEUED".equals(call(b, "/ai/tasks/" + lowerOldTwo.path("taskId").asText(), "GET", "").path("status").asText()), "lowered shared running limit starts only one accepted task");
            for (var row : List.of(lowerOne, lowerTwo, lowerOldOne, lowerOldTwo)) call(a, "/ai/tasks/" + row.path("taskId").asText() + "/cancel", "POST", "");
            for (var key : List.of("slow-lower-one", "slow-lower-two", "slow-lower-old-one", "slow-lower-old-two")) release.computeIfAbsent(key, ignored -> new CountDownLatch(1)).countDown();
            settings(a, 2, 100, 10, 300);
            // Only node A published the last change. Force B to own the next fresh request.
            signal(first, "STOP");
            try {
                var otherNode = call(b, "/ai/tasks", "POST", body("fresh-capacity-other-node"));
                check("COMPLETED".equals(await(b, "/ai/tasks/" + otherNode.path("taskId").asText(), "COMPLETED").path("status").asText()),
                        "a second standalone node admits current committed policy after capacity update on another node");
            } finally { signal(first, "CONT"); }
            if (Boolean.getBoolean("ai.test.schedulingOnly")) {
                capacityTransitions(a, b);
                System.out.println("PASS task scheduling " + checks + " public HTTP assertions across independent JVMs");
                return;
            }
            // No foreground event polls, page/session state or login activity for longer than the old 15-second lease.
            var detached = call(a, "/ai/tasks", "POST", body("slow-detached")); String detachedPath = "/ai/tasks/" + detached.path("taskId").asText();
            awaitSend(a, detachedPath, "slow-detached");
            Thread.sleep(16000); release.get("slow-detached").countDown();
            check(await(b, detachedPath, "COMPLETED").path("result").path("text").asText().equals("persisted slow-detached"), "detached task survives old frontend lease without polling");
            var stale = call(a, "/ai/tasks", "POST", body("slow-stale")); String stalePath = "/ai/tasks/" + stale.path("taskId").asText();
            awaitSend(a, stalePath, "slow-stale");
            signal(first, "STOP"); signal(second, "STOP");
            var recovered = node("recovered", true); int c = port("recovered");
            check(await(c, stalePath, "INTERRUPTED").path("result").isNull(), "stale node running attempt interrupted without resuming");
            release.get("slow-stale").countDown(); signal(first, "CONT"); signal(second, "CONT"); Thread.sleep(1000);
            check("INTERRUPTED".equals(call(c, stalePath, "GET", "").path("status").asText()) && call(c, stalePath, "GET", "").path("result").isNull(), "resumed old JVM cannot commit after recovery fencing");
            check(sends.getOrDefault("slow-stale", 0) == 1, "node recovery never automatically reexecutes interrupted attempt");
            first.destroyForcibly().waitFor(); second.destroyForcibly().waitFor(); recovered.destroyForcibly().waitFor();
            var restarted = node("restarted", true); int d = port("restarted");
            check(call(d, detachedPath, "GET", "").path("result").path("text").asText().equals("persisted slow-detached"), "completed result and model snapshot survive all backend restarts");
            var pending = call(d, "/ai/tasks/notices", "GET", "");
            check(java.util.stream.StreamSupport.stream(pending.spliterator(), false).anyMatch(notice -> notice.path("attemptId").equals(detached.path("attemptId"))), "offline completion notice survives all backend restarts");
            check(java.util.stream.StreamSupport.stream(pending.spliterator(), false).anyMatch(notice -> "INTERRUPTED".equals(notice.path("status").asText())), "node loss terminal creates durable interrupted completion notice");
            var ownerNoticeIds = java.util.stream.StreamSupport.stream(pending.spliterator(), false).map(notice -> notice.path("attemptId").asText()).collect(java.util.stream.Collectors.toSet());
            var otherNotices = TaskNode.JSON.readTree(call(d, "/ai/tasks/notices", "GET", "", "2").body());
            check(java.util.stream.StreamSupport.stream(otherNotices.spliterator(), false).noneMatch(notice -> ownerNoticeIds.contains(notice.path("attemptId").asText())),
                    "another actor's own notices cannot include this owner's pending completion notices");
            Files.createFile(output.resolve("revoked-1"));
            check(call(d, "/ai/tasks/notices", "GET", "", "1").statusCode() == 403, "revoked actor cannot poll pending notices");
            Files.delete(output.resolve("revoked-1"));
            for (var notice : pending) call(d, "/ai/tasks/notices/" + notice.path("attemptId").asText() + "/ack", "POST", "");
            check(call(d, "/ai/tasks/notices", "GET", "").size() == 0, "acknowledged attempts do not reappear in pending delivery");
            var observer = node("observer", false); int e = port("observer");
            check(call(e, "/ai/tasks/notices", "GET", "").size() == 0, "notice acknowledgement is shared across independent JVM nodes");
            check(call(e, detachedPath, "GET", "").path("result").path("text").asText().equals("persisted slow-detached"), "notice acknowledgement never consumes own task result");
            check(call(d, "/ai/tasks", "GET", "").size() == 0, "assistant active query does not list terminal task history");
            System.out.println("PASS task cluster " + checks + " public HTTP assertions (independent JVM nodes, shared isolated H2 TCP, controlled identity/scene/model; no Redis/global model-limit or XPack claim)");
        } finally {
            for (var process : processes) if (process.isAlive()) { try { signal(process, "CONT"); } catch (Exception ignored) { } process.destroyForcibly().waitFor(); }
            release.values().forEach(CountDownLatch::countDown); provider.stop(0); workers.shutdownNow(); database.stop();
            if (oldBind == null) System.clearProperty("h2.bindAddress"); else System.setProperty("h2.bindAddress", oldBind);
            try (var files = Files.walk(output)) { for (Path path : files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path); }
        }
    }
}

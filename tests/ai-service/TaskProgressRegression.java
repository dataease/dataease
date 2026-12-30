package io.dataease.ai;

import io.dataease.ai.audit.AiAuditManage;
import io.dataease.ai.configuration.AiConfigurationManage;
import io.dataease.ai.dao.entity.*;
import io.dataease.ai.dao.repository.*;
import io.dataease.ai.engine.conversation.AiConversationManage;
import io.dataease.ai.engine.conversation.AiConversationScene;
import io.dataease.ai.engine.runtime.AiAdmission;
import io.dataease.ai.engine.runtime.AiOutboundPolicy;
import io.dataease.ai.engine.runtime.AiRuntimeManage;
import io.dataease.ai.engine.runtime.AiTransport;
import io.dataease.ai.engine.task.AiTaskManage;
import io.dataease.ai.scene.sql.ToolSceneFixture;
import io.dataease.ai.security.identity.AiDeploymentMode;
import io.dataease.ai.server.AiAvailabilityServer;
import io.dataease.ai.server.AiConversationServer;
import io.dataease.ai.server.AiTaskServer;
import io.dataease.ai.support.AiErrors;

import com.fasterxml.jackson.databind.JsonNode;
import com.sun.net.httpserver.HttpServer;
import io.dataease.api.ai.runtime.AiFeature;
import io.dataease.api.ds.DatasourceApi;
import io.dataease.api.permissions.auth.api.InteractiveAuthApi;
import io.dataease.extensions.datasource.dto.*;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.i18n.Translator;
import io.dataease.listener.sql.*;
import io.dataease.datasource.server.MetadataTaskRegression;
import io.dataease.model.BusiNodeVO;
import io.dataease.permission.util.V3UserUtil;
import io.dataease.system.manage.CorePermissionManage;
import io.dataease.utils.*;
import org.hibernate.cfg.Configuration;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.orm.jpa.*;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionTemplate;
import java.lang.reflect.*;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.Consumer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/** Public task HTTP timing: real SQL scene/runtime/transport/JPA, bounded controlled provider and JDBC latency. */
public final class TaskProgressRegression {
    private static final AtomicReference<Runnable> DISPATCH_PERMISSION = new AtomicReference<>();
    private static final AtomicReference<Long> ACTIVE_ORGANIZATION = new AtomicReference<>();
    private static final AtomicBoolean USAGE_UNAVAILABLE = new AtomicBoolean();
    private static final AtomicReference<DEException> MANAGE_ERROR = new AtomicReference<>();
    private static final AtomicInteger DELAY = new AtomicInteger();
    private static String delayScope = "all";
    private static Object invoke(Object target, Method method, Object[] args) throws Throwable {
        try { return method.invoke(target, args); } catch (InvocationTargetException failure) { throw failure.getCause(); }
    }
    private static Connection delayed(Connection connection) {
        return (Connection) Proxy.newProxyInstance(TaskProgressRegression.class.getClassLoader(), new Class<?>[]{Connection.class}, (proxy, method, args) -> {
            Object result = invoke(connection, method, args);
            String sql = args != null && args.length > 0 && args[0] instanceof String text ? text.toLowerCase(Locale.ROOT) : "";
            boolean stateRead = sql.startsWith("select") && (sql.contains("core_ai_task_attempt") || sql.contains("core_ai_task_node"));
            boolean delayed = delayScope.equals("all") || delayScope.equals("state") == stateRead;
            if (result instanceof PreparedStatement statement) return Proxy.newProxyInstance(TaskProgressRegression.class.getClassLoader(), new Class<?>[]{PreparedStatement.class}, (p, m, a) -> {
                if (m.getName().startsWith("execute") && delayed && DELAY.get() > 0) Thread.sleep(DELAY.get());
                return invoke(statement, m, a);
            });
            return result;
        });
    }
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static HttpResponse<String> response(int port, String path, String method, Object body) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).timeout(java.time.Duration.ofSeconds(10))
                .header("Content-Type", "application/json").method(method, HttpRequest.BodyPublishers.ofString(body == null ? "" : TaskNode.JSON.writeValueAsString(body)));
        return HTTP.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }
    private static JsonNode request(int port, String path, String method, Object body) throws Exception {
        var response = response(port, path, method, body);
        if (response.statusCode() != 200) throw new AssertionError("public task request failed: " + response.statusCode());
        return response.body().isEmpty() ? null : TaskNode.JSON.readTree(response.body());
    }
    private static HttpServer api(MockMvc mvc) throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            try {
                V3UserUtil.setUid(1L);
                var request = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request(org.springframework.http.HttpMethod.valueOf(exchange.getRequestMethod()), exchange.getRequestURI())
                        .contentType("application/json").content(exchange.getRequestBody().readAllBytes());
                String languages = exchange.getRequestHeaders().getFirst("Accept-Language");
                if (languages != null) request.locale(Locale.forLanguageTag(Locale.LanguageRange.parse(languages).getFirst().getRange()));
                var response = mvc.perform(request).andReturn().getResponse(); byte[] bytes = response.getContentAsByteArray();
                exchange.sendResponseHeaders(response.getStatus(), bytes.length); exchange.getResponseBody().write(bytes);
            } catch (Exception failure) {
                Throwable cause = failure instanceof jakarta.servlet.ServletException ? failure.getCause() : failure;
                int status = cause instanceof DEException conflict && conflict.getCategory() == ErrorCategory.CONFLICT ? 409
                        : cause instanceof AiErrors.Failure known && known.getCategory() == ErrorCategory.FORBIDDEN ? 403 : 500;
                byte[] bytes = TaskNode.JSON.writeValueAsBytes(cause instanceof AiErrors.Failure known && known.getErrorData() != null
                        ? Map.of("data", known.getErrorData()) : Map.of());
                exchange.sendResponseHeaders(status, bytes.length); exchange.getResponseBody().write(bytes);
            }
            finally { exchange.close(); V3UserUtil.clear(); CommunityUtils.clear(); }
        });
        server.start(); return server;
    }
    private static JsonNode metadataResult(int port, String path, String taskId) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20); // Includes the real 10-second execution timeout.
        JsonNode result;
        do {
            result = request(port, path + "/status", "POST", Map.of("taskId", taskId));
            if (!Set.of("QUEUED", "RUNNING").contains(result.path("status").asText())) return result;
            Thread.sleep(25);
        } while (System.nanoTime() < deadline);
        throw new AssertionError("metadata task did not finish: " + result);
    }
    private static JsonNode auditResult(int port, String number, String status) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        JsonNode execution;
        do {
            execution = request(port, "/ai/audit/lookup?number=" + number, "GET", null).path(0);
            if (status.equals(execution.path("status").asText())) return execution;
            Thread.sleep(25);
        } while (System.nanoTime() < deadline);
        throw new AssertionError("audit lookup did not find the expected terminal execution: " + execution);
    }
    private static void verifyMetadataRejection(int port, String semantics, MetadataTaskRegression provider, JdbcTemplate jdbc) throws Exception {
        int before = provider.requestCount();
        String path = semantics + "?submissionKey=disabled-orders";
        var tables = List.of("Orders");
        var lookup = Map.of("submissionKey", "disabled-orders", "tables", tables);
        jdbc.update("update core_ai_setting set enabled=false where id=1");
        var refused = TaskNode.JSON.readTree(response(port, path, "POST", tables).body()).path("data");
        if (!refused.equals(TaskNode.JSON.readTree(response(port, semantics + "/status", "POST", lookup).body()).path("data")))
            throw new AssertionError("an original refusal must remain verifiable while AI is disabled");
        jdbc.update("update core_ai_setting set enabled=true where id=1");
        String number = refused.path("diagnosticId").asText();
        if (!"REJECTED".equals(refused.path("admission").asText()) || !number.matches("[0-9a-f]{32}")
                || !refused.equals(TaskNode.JSON.readTree(response(port, path, "POST", tables).body()).path("data"))
                || !refused.equals(TaskNode.JSON.readTree(response(port, semantics + "/status", "POST", lookup).body()).path("data"))
                || request(port, semantics + "/status", "POST", Map.of("submissionKey", "disabled-orders", "tables", List.of("Customers"))) != null)
            throw new AssertionError("replayed metadata submission or status must recover the original refusal without new work");
        var refusal = auditResult(port, number, "REJECTED");
        if (!"SUBMIT".equals(refusal.at("/taskDiagnostics/stage").asText()) || !"disabled".equals(refusal.path("failureCode").asText())
                || !"datasource-semantics".equals(refusal.path("feature").asText())
                || !refusal.path("taskId").isNull() || refusal.path("lastSequence").asInt(-1) != 0 || refusal.toString().contains("Orders")
                || request(port, "/ai/audit?status=REJECTED", "GET", null).path("total").asInt() != 1 || before != provider.requestCount())
            throw new AssertionError("one safe, queryable refusal and no execution expected: " + refusal);
        var invalid = TaskNode.JSON.readTree(response(port, "/datasource/metadata/11/ai/RELATION?submissionKey=invalid-selection", "POST", tables).body());
        if (!"REJECTED".equals(invalid.at("/data/admission").asText()))
            throw new AssertionError("invalid selection must report a submission refusal instead of invalid AI configuration");
        var rejected = auditResult(port, invalid.at("/data/diagnosticId").asText(), "REJECTED");
        if (!"metadata_selection_invalid".equals(rejected.path("failureCode").asText()))
            throw new AssertionError("the administrator must see that the table selection was invalid");
        String denied = "/datasource/metadata/22/ai/SEMANTIC";
        var forbidden = TaskNode.JSON.readTree(response(port, denied + "?submissionKey=denied", "POST", tables).body());
        var denial = auditResult(port, forbidden.at("/data/diagnosticId").asText(), "REJECTED");
        if (!"forbidden".equals(denial.path("failureCode").asText())
                || denial.toString().contains("Orders") || denial.hasNonNull("resourceReference")
                || response(port, denied + "/status", "POST", lookup).statusCode() != 403
                || request(port, "/ai/audit?status=REJECTED", "GET", null).path("total").asInt() != 3
                || before != provider.requestCount())
            throw new AssertionError("permission denial must not identify the resource or audit a read");
        jdbc.update("update core_ai_audit_execution set retention_expires_at=? where id=?", System.currentTimeMillis() - 1L, number);
        if (request(port, semantics + "/status", "POST", lookup) != null
                || !request(port, "/ai/audit/lookup?number=" + number, "GET", null).isEmpty())
            throw new AssertionError("an expired refusal cannot be delivered or used for diagnosis");
        MANAGE_ERROR.set(new DEException(20003, "private-details"));
        var account = TaskNode.JSON.readTree(response(port, semantics + "?submissionKey=account", "POST", tables).body());
        if (!account.at("/data/diagnosticId").isTextual() || !"forbidden".equals(auditResult(port,
                account.at("/data/diagnosticId").asText(), "REJECTED").path("failureCode").asText()))
            throw new AssertionError("a legacy account rejection must create one safe denial");
        MANAGE_ERROR.set(new DEException(40001, "private-details").causedBy(DEException.of(ErrorCategory.FORBIDDEN, "i18n_ai_forbidden")));
        var wrapped = TaskNode.JSON.readTree(response(port, semantics + "?submissionKey=wrapped-denial", "POST", tables).body());
        if (!wrapped.at("/data/diagnosticId").isTextual() || !"forbidden".equals(auditResult(port,
                wrapped.at("/data/diagnosticId").asText(), "REJECTED").path("failureCode").asText()))
            throw new AssertionError("a confirmed denial wrapped by the resource provider must keep its reason");
        var permissionLookup = Map.of("submissionKey", "unknown-permission", "tables", tables);
        int refusals = request(port, "/ai/audit?status=REJECTED", "GET", null).path("total").asInt();
        var internal = new DEException(70001, "private-details").setCategory(ErrorCategory.INTERNAL);
        MANAGE_ERROR.set(internal);
        var interrupted = response(port, semantics + "/status", "POST", permissionLookup);
        if (interrupted.statusCode() != 500 || interrupted.body().contains("admission")
                || interrupted.body().contains("private-details")
                || !"i18n_error_internal".equals(TaskNode.JSON.readTree(interrupted.body()).path("messageKey").asText()))
            throw new AssertionError("an interrupted permission read must not settle an unconfirmed submission");
        MANAGE_ERROR.set(DEException.of(ErrorCategory.CONFLICT, "i18n_error_conflict"));
        var conflict = response(port, semantics + "?submissionKey=permission-conflict", "POST", tables);
        if (conflict.statusCode() != 409 || conflict.body().contains("admission")
                || request(port, "/ai/audit?status=REJECTED", "GET", null).path("total").asInt() != refusals)
            throw new AssertionError("a concurrent permission read must retain its conflict response");
        MANAGE_ERROR.set(internal);
        var unknown = response(port, semantics + "?submissionKey=unknown-permission", "POST", tables);
        var permissionReceipt = TaskNode.JSON.readTree(unknown.body()).path("data");
        if (unknown.statusCode() != 403 || unknown.body().contains("private-details") || provider.requestCount() != before
                || !"REJECTED".equals(permissionReceipt.path("admission").asText())
                || !"permission_unconfirmed".equals(auditResult(port, permissionReceipt.path("diagnosticId").asText(), "REJECTED").path("failureCode").asText())
                || !permissionReceipt.equals(TaskNode.JSON.readTree(response(port, semantics + "/status", "POST", permissionLookup).body()).path("data")))
            throw new AssertionError("an unavailable resource permission check must leave a safe, recoverable refusal");
        USAGE_UNAVAILABLE.set(true);
        var unavailable = response(port, semantics + "?submissionKey=usage-unavailable", "POST", tables);
        var receipt = TaskNode.JSON.readTree(unavailable.body()).path("data");
        if (unavailable.statusCode() != 403 || unavailable.body().contains("private-details") || provider.requestCount() != before
                || !"permission_unconfirmed".equals(auditResult(port, receipt.path("diagnosticId").asText(), "REJECTED").path("failureCode").asText())
                || !receipt.equals(TaskNode.JSON.readTree(response(port, semantics + "/status", "POST",
                        Map.of("submissionKey", "usage-unavailable", "tables", tables)).body()).path("data")))
            throw new AssertionError("an unavailable usage check must retain a distinct, safe refusal without dispatch");
        System.out.println("PASS submission refusals replay safely, distinguish unavailable permissions from denials and exclude interrupted reads and conflicts");
    }

    private static void verifyMetadataAudit(int port, MetadataTaskRegression provider, JdbcTemplate jdbc,
                                            Runnable changeModel, Runnable cleanRetention, AtomicBoolean auditAllowed,
                                            Consumer<Runnable> disablePolicy) throws Exception {
        String datasource = "/datasource/metadata/11";
        String semantics = datasource + "/ai/SEMANTIC";
        var tables = List.of("Orders", "Customers");
        request(port, datasource + "/tables/add", "POST", tables);
        provider.beforeCustomers(changeModel);
        String keyed = semantics + "?submissionKey=orders-original";
        var lookup = Map.of("submissionKey", "orders-original", "tables", tables);
        if (request(port, semantics + "/status", "POST", lookup) != null)
            throw new AssertionError("early lookup must not create a task");
        String taskId = request(port, keyed, "POST", tables).path("id").asText();
        var result = metadataResult(port, semantics, taskId);
        if (!result.equals(request(port, semantics + "/status", "POST", lookup))
                || !result.equals(request(port, keyed, "POST", tables))
                || request(port, semantics + "/status", "POST", Map.of("submissionKey", "orders-original", "tables", tables.reversed())) != null
                || request(port, datasource + "/ai/RELATION/status", "POST", lookup) != null
                || provider.requestCount() != 2)
            throw new AssertionError("missing receipt must recover only the exact submission without re-executing");
        if (!"SUCCESS".equals(result.path("status").asText())) throw new AssertionError("metadata task did not complete: " + result);
        var latest = Map.of("includeLatest", true);
        if (!result.equals(request(port, semantics + "/status", "POST", latest))
                || request(port, datasource + "/ai/RELATION/status", "POST", latest) != null
                || request(port, semantics + "/status", "POST", Map.of()) != null)
            throw new AssertionError("new drawers recover the latest matching result; legacy active reads remain empty");
        jdbc.update("update core_ai_setting set enabled=false where id=1");
        for (var query : List.of(lookup, latest, Map.of("taskId", taskId))) {
            var blocked = response(port, semantics + "/status", "POST", query);
            if (blocked.statusCode() == 200 || blocked.body().contains("Orders") || blocked.body().contains("admission"))
                throw new AssertionError("disabled AI must prevent business delivery without auditing the read: " + query);
        }
        var success = auditResult(port, taskId, "COMPLETED");
        jdbc.update("update core_ai_setting set enabled=true where id=1");
        if (result.at("/metadata/completed").asInt() != 2 || result.path("written").asInt() != 4
                || !result.path("metadata").equals(success.at("/taskDiagnostics/metadata")))
            throw new AssertionError("two tables and four description writes must agree in delivery and audit: " + result);
        var list = request(port, "/ai/audit", "GET", null);
        if (list.path("total").asInt() != 1 || !success.equals(list.path("items").path(0)) || !taskId.equals(success.path("taskId").asText()))
            throw new AssertionError("two metadata tables must produce one audit execution with their trusted task ID: " + list);
        if (!"progress-model".equals(success.path("modelIdentifier").asText()) || success.path("modelCount").asInt() != 1)
            throw new AssertionError("an accepted attempt must keep its model across both tables");
        verifyMetadataExchanges(port, success, tables, List.of("progress-model", "progress-model"), List.of(1L, 1L), Set.of());
        var modelPage = request(port, "/ai/audit?modelId=42", "GET", null);
        if (modelPage.path("total").asInt() != 1 || !success.equals(modelPage.path("items").path(0))
                || !modelPage.at("/options/models").findValuesAsText("id").equals(List.of("42", "43"))
                || request(port, "/ai/audit?modelId=43", "GET", null).path("total").asInt() != 0)
            throw new AssertionError("The new default is selectable before its first call, but only the previous model matches: " + modelPage);

        provider.invalidSemantics(Set.of("Customers"));
        String partialTask = request(port, semantics, "POST", tables).path("id").asText();
        var partial = metadataResult(port, semantics, partialTask);
        if (!"FAILED".equals(partial.path("status").asText()) || partial.path("failed").asInt(-1) != 1
                || partial.path("skipped").asInt(-1) != 1 || partial.path("written").asInt(-1) != 0
                || !"metadata_parse_failed".equals(partial.path("errorCode").asText()))
            throw new AssertionError("unchanged and invalid output without a write must fail: " + partial);
        var partialAudit = auditResult(port, partialTask, "FAILED");
        if (!partial.path("metadata").equals(partialAudit.at("/taskDiagnostics/metadata"))
                || partialAudit.at("/taskDiagnostics/partialResult").asBoolean())
            throw new AssertionError("zero writes must not be partial in audit: " + partialAudit);
        verifyMetadataExchanges(port, partialAudit, tables,
                List.of("next-model", "next-model"), List.of(2L, 2L), Set.of("Customers"));
        var partialSummary = request(port, "/ai/audit/" + partialAudit.path("executionId").asText() + "/summary", "GET", null);
        var failedItems = partialSummary.at("/taskDiagnostics/failedItems");
        var filtered = request(port, "/ai/audit?status=FAILED", "GET", null);
        if (filtered.path("total").asInt(-1) != 1 || !partialAudit.equals(filtered.path("items").path(0))
                || failedItems.size() != 1 || !"Customers".equals(failedItems.path(0).path("item").asText())
                || !partial.path("errorCode").equals(failedItems.path(0).path("errorCode"))
                || !"VALIDATE".equals(failedItems.path(0).path("stage").asText()))
            throw new AssertionError("execution must identify the failed table and its business error: " + partialSummary);
        System.out.println("PASS unchanged table and invalid output fail without marking the unchanged exchange");
        // Versions predating task diagnostics recorded successful model steps and only the business summary's counters.
        long historicalFinish = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(2);
        long historicalExpiry = historicalFinish + TimeUnit.DAYS.toMillis(30);
        jdbc.update("update core_ai_task_attempt set status='COMPLETED',execution_id=null,audit_retention_days=null,audit_diagnostics=null,error_code=null,"
                        + "created_at=?,started_at=?,finished_at=? where task_id=?",
                historicalFinish - 1000, historicalFinish - 900, historicalFinish, Long.valueOf(partialTask));
        jdbc.update("update core_ai_audit_execution set status='COMPLETED',failure_code=null,task_diagnostics=null,"
                        + "finished_at=?,retention_expires_at=? where id=?", historicalFinish, historicalExpiry, partialAudit.path("executionId").asText());
        cleanRetention.run();
        if (!result.equals(request(port, semantics + "/status", "POST", latest)))
            throw new AssertionError("latest is ordered by actual finish time, independent of submission order");
        var historicalPartial = auditResult(port, partialTask, "PARTIAL");
        if (!partialAudit.path("executionId").equals(historicalPartial.path("executionId"))
                || !partial.path("errorCode").equals(historicalPartial.path("failureCode"))
                || historicalPartial.path("retentionExpiresAt").asLong() != historicalExpiry || !historicalPartial.path("taskDiagnostics").isNull()
                || historicalPartial.at("/tokenUsage/modelRequests").asInt(-1) != 2)
            throw new AssertionError("historical batch repair must keep its prior ID, evidence and known retention without inferring failed names: " + historicalPartial);

        provider.invalidSemantics(Set.copyOf(tables));
        String secondTask = request(port, semantics, "POST", tables).path("id").asText();
        if (secondTask.equals(taskId) || !"FAILED".equals(metadataResult(port, semantics, secondTask).path("status").asText()))
            throw new AssertionError("completed submission must release its resource for an independent task");
        var failure = auditResult(port, secondTask, "FAILED");
        if (success.path("executionId").equals(failure.path("executionId")) || !secondTask.equals(failure.path("taskId").asText())
                || request(port, "/ai/audit", "GET", null).path("total").asInt() != 3)
            throw new AssertionError("separate submissions of the same resource must have distinct execution associations");
        verifyMetadataExchanges(port, failure, tables, List.of("next-model", "next-model"), List.of(2L, 2L), Set.copyOf(tables));
        System.out.println("PASS real datasource submissions have one audit row each, ordered per-table evidence, actual revisions and durable business status despite successful model steps");

        // Create an aged fixture where the task transaction committed but its audit callback did not.
        long finished = System.currentTimeMillis() - 10_000;
        String failedExecution = failure.path("executionId").asText();
        jdbc.update("update core_ai_task_attempt set finished_at=?, delivery_expires_at=? where task_id=?", finished, finished, Long.valueOf(secondTask));
        jdbc.update("update core_ai_audit_execution set status='RUNNING',finished_at=null,retention_expires_at=null,task_diagnostics=null,failure_code=null where id=?", failedExecution);
        cleanRetention.run();
        if (request(port, semantics + "/status", "POST", Map.of("taskId", secondTask)) != null)
            throw new AssertionError("expired metadata delivery must be unavailable");
        if (!result.equals(request(port, semantics + "/status", "POST", latest)))
            throw new AssertionError("expired delivery cannot replace an available result");
        var recovered = auditResult(port, secondTask, "FAILED");
        if (!failedExecution.equals(recovered.path("executionId").asText()) || recovered.path("finishedAt").asLong() != finished)
            throw new AssertionError("retention recovery must preserve the audit ID and use the durable attempt end time: " + recovered);
        var repaired = request(port, "/ai/audit/" + failedExecution + "/summary", "GET", null);
        if (!repaired.at("/taskDiagnostics/failedItems").findValuesAsText("item").equals(tables)
                || repaired.path("failureCode").asText("").isBlank())
            throw new AssertionError("repair must persist both table failures before delivery cleanup: " + repaired);
        verifyMetadataExchanges(port, recovered, tables, List.of("next-model", "next-model"), List.of(2L, 2L), Set.copyOf(tables));
        auditAllowed.set(false);
        if (!request(port, "/ai/audit/lookup?number=" + secondTask, "GET", null).isEmpty()
                || response(port, "/ai/audit/" + failedExecution + "/summary", "GET", null).statusCode() != 403)
            throw new AssertionError("revoked permissions must prevent task lookup and direct reads");
        auditAllowed.set(true);
        jdbc.update("update core_ai_audit_execution set retention_expires_at=? where id=?", finished, failedExecution);
        jdbc.update("update core_ai_task_attempt set execution_id=null where task_id=?", Long.valueOf(secondTask));
        cleanRetention.run();
        cleanRetention.run();
        if (!request(port, "/ai/audit/lookup?number=" + secondTask, "GET", null).isEmpty()
                || response(port, "/ai/audit/" + failedExecution + "/summary", "GET", null).statusCode() != 403
                || jdbc.queryForObject("select audit_diagnostics from core_ai_task_attempt where task_id=?", String.class, Long.valueOf(secondTask)) != null)
            throw new AssertionError("audit expiry must deny both lookups and clear the attempt's diagnostic copy");
        System.out.println("PASS missing terminal callback is recovered, and task lookup survives delivery expiry with evidence until audit expiry or revocation");

        verifyMetadataInputLimit(port, datasource, provider, jdbc);
        verifyMetadataRejection(port, semantics, provider, jdbc);
        verifyUnstartedTables(port, semantics, provider, jdbc);
        verifyTaskRetryAudit(port, provider);
        verifyHistoricalAudit(port, jdbc, taskId);

        provider.invalidSemantics(Set.of());
        int beforeMissing = provider.requestCount();
        String missing = request(port, semantics, "POST", List.of("Notes")).path("id").asText();
        var missingResult = metadataResult(port, semantics, missing);
        if (!"FAILED".equals(missingResult.path("status").asText())
                || !"metadata_unavailable".equals(missingResult.at("/metadata/details/0/reason").asText()))
            throw new AssertionError("a missing table at preparation is not a cancelled task: " + missingResult);
        var missingAudit = auditResult(port, missing, "FAILED");
        var missingSummary = request(port, "/ai/audit/" + missingAudit.path("executionId").asText() + "/summary", "GET", null);
        var latestFailure = request(port, semantics + "/status", "POST", latest);
        if (!missing.equals(latestFailure.path("id").asText())
                || !missingAudit.path("executionId").equals(latestFailure.path("diagnosticId"))
                || latestFailure.hasNonNull("stackTrace"))
            throw new AssertionError("the failed business result must show its retained execution number without technical details");
        jdbc.update("update core_ai_audit_execution set retention_expires_at=? where id=?", finished, missingAudit.path("executionId").asText());
        var afterAuditExpiry = request(port, semantics + "/status", "POST", latest);
        if (!missing.equals(afterAuditExpiry.path("id").asText()) || afterAuditExpiry.hasNonNull("diagnosticId"))
            throw new AssertionError("delivery can outlive its evidence, but cannot promise an expired diagnostic");
        if (!"metadata_unavailable".equals(missingResult.path("errorCode").asText()) || provider.requestCount() != beforeMissing
                || !"metadata_unavailable".equals(missingSummary.path("failureCode").asText())
                || !"Notes".equals(missingSummary.at("/taskDiagnostics/failedItems/0/item").asText())
                || !"PREPARE".equals(missingSummary.at("/taskDiagnostics/failedItems/0/stage").asText())
                || missingSummary.path("lastSequence").asInt(-1) != 0 || missingSummary.at("/tokenUsage/modelRequests").asInt(-1) != 0)
            throw new AssertionError("metadata preparation must report the selected missing table with zero sends: " + missingSummary);
        verifySemanticSuggestions(port, datasource, provider);
        verifyRelations(port, datasource, provider);
        verifyProviderTimeouts(port, semantics, provider, jdbc);
        verifyConcurrentRevocation(port, semantics, provider, jdbc, "forbidden", commit -> DISPATCH_PERMISSION.set(() -> {
            commit.run();
            throw AiErrors.error("forbidden");
        }));
        verifyConcurrentRevocation(port, semantics, provider, jdbc, "disabled", disablePolicy);
        ACTIVE_ORGANIZATION.set(777L);
        try {
            verifyConcurrentRevocation(port, semantics, provider, jdbc, "organization_disabled", disablePolicy);
        } finally {
            ACTIVE_ORGANIZATION.set(null);
        }
        verifyPartialExecutionTimeout(port, semantics, provider, jdbc);
        jdbc.update("update core_ai_setting set max_model_requests=1 where id=1");
        jdbc.update("update core_datasource_table_semantic set business_description=null where datasource_id=11 and table_name='Orders'");
        String limited = request(port, semantics, "POST", List.of("Orders", "Customers", "Notes")).path("id").asText();
        var stopped = metadataResult(port, semantics, limited);
        var row = auditResult(port, limited, "PARTIAL");
        var summary = request(port, "/ai/audit/" + row.path("executionId").asText() + "/summary", "GET", null);
        if (!"PARTIAL".equals(stopped.path("status").asText()) || stopped.path("failed").asInt(-1) != 1
                || !"step_limit".equals(stopped.path("errorCode").asText()) || !"PARTIAL".equals(row.path("status").asText())
                || !"Notes".equals(stopped.at("/metadata/unprocessed/0").asText())
                || !stopped.path("metadata").equals(summary.at("/taskDiagnostics/metadata"))
                || !"step_limit".equals(summary.path("failureCode").asText()) || summary.at("/tokenUsage/modelRequests").asInt(-1) != 1)
            throw new AssertionError("a second table needing a send must end the attempt with the real request limit: " + stopped + " " + row + " " + summary);
        System.out.println("PASS metadata table continuation stops the whole attempt at the shared request limit and retains the real model exchange");
        verifySkippedAndHistoricalTasks(port, semantics, provider, jdbc, cleanRetention);

        String successId = success.path("executionId").asText();
        jdbc.update("update core_ai_audit_execution set incomplete=false where id=?", successId);
        jdbc.update("update core_ai_audit_entry set status='RUNNING',finished_at=null where execution_id=? and sequence=2", successId);
        cleanRetention.run();
        var completed = auditResult(port, taskId, "COMPLETED");
        var steps = request(port, "/ai/audit/" + successId + "/entries", "GET", null);
        if (!completed.path("incomplete").asBoolean() || !"SUCCEEDED".equals(steps.at("/items/0/status").asText())
                || !"INTERRUPTED".equals(steps.at("/items/1/status").asText()))
            throw new AssertionError("repairing only an open step must mark its completed parent incomplete: " + completed + " " + steps);
    }
    private static void verifyMetadataInputLimit(int port, String datasource, MetadataTaskRegression provider, JdbcTemplate jdbc) throws Exception {
        int before = provider.requestCount();
        int limit = jdbc.queryForObject("select max_input_chars from core_ai_setting where id=1", Integer.class);
        try {
            jdbc.update("update core_ai_setting set max_input_chars=1 where id=1");
            for (String kind : List.of("SEMANTIC", "RELATION")) {
                var path = datasource + "/ai/" + kind;
                var id = request(port, path, "POST", List.of("Orders", "Customers")).path("id").asText();
                var task = metadataResult(port, path, id);
                var audit = auditResult(port, id, "FAILED");
                var diagnostics = audit.path("taskDiagnostics");
                if (!"input_limit".equals(task.path("errorCode").asText()) || !audit.path("executionId").equals(task.path("diagnosticId"))
                        || !"PREPARE".equals(diagnostics.path("stage").asText()) || audit.at("/tokenUsage/modelRequests").asInt(-1) != 0
                        || "SEMANTIC".equals(kind) && !diagnostics.path("failedItems").findValuesAsText("stage").equals(List.of("PREPARE", "PREPARE"))
                        || before != provider.requestCount())
                    throw new AssertionError("oversized metadata input must fail in preparation before dispatch: " + diagnostics);
            }
        } finally {
            jdbc.update("update core_ai_setting set max_input_chars=? where id=1", limit);
        }
        System.out.println("PASS metadata input limits identify preparation with no model dispatch");
    }

    private static void verifyUnstartedTables(int port, String path, MetadataTaskRegression provider, JdbcTemplate jdbc) throws Exception {
        int before = provider.requestCount();
        var tables = List.of("Orders", "private-unverified", "Orders");
        int capacity = jdbc.queryForObject("select task_max_running from core_ai_setting where id=1", Integer.class);
        for (String failure : List.of("queue_timeout", "metadata_read_failed")) {
            boolean queued = failure.equals("queue_timeout");
            try {
                if (queued) jdbc.update("update core_ai_setting set task_max_running=0 where id=1");
                else provider.listUnavailable = true;
                var id = request(port, path, "POST", tables).path("id").asText();
                if (queued) jdbc.update("update core_ai_task_attempt set queue_deadline=0 where task_id=?", Long.valueOf(id));
                var result = metadataResult(port, path, id);
                var audit = auditResult(port, id, "FAILED");
                var stats = result.path("metadata");
                if (!failure.equals(result.path("errorCode").asText()) || stats.path("unprocessedCount").asInt() != 2
                        || stats.path("failed").asInt(-1) != 0 || !stats.path("unprocessed").isEmpty()
                        || !stats.equals(audit.at("/taskDiagnostics/metadata")) || audit.toString().contains("private-unverified")
                        || result.toString().contains("private-unverified") || before != provider.requestCount())
                    throw new AssertionError("Expected only the known unprocessed table count before processing: " + result
                            + " versus " + audit + " model requests=" + (provider.requestCount() - before));
            } finally {
                provider.listUnavailable = false;
                jdbc.update("update core_ai_setting set task_max_running=? where id=1", capacity);
            }
        }
        System.out.println("PASS expired queue and unavailable table list retain counts without unauthorised names or sends");
    }

    private static Map<String, Object> join(String left, String right, String leftField, String rightField) {
        return Map.of("name", left + "-" + right, "leftTable", left, "rightTable", right,
                "conditions", List.of(Map.of("leftField", leftField, "rightField", rightField)),
                "cardinality", "MANY_TO_ONE", "joinType", "LEFT");
    }

    private static void verifyRelations(int port, String datasource, MetadataTaskRegression provider) throws Exception {
        var path = datasource + "/ai/RELATION";
        var tables = List.of("Orders", "Customers", "Regions", "Notes");
        var order = join("Orders", "Customers", "Customer_ID", "Id");
        var reverse = join("Customers", "Orders", "Id", "Customer_ID");
        var badType = new HashMap<>(order);
        badType.put("joinType", "invalid");
        var badConditions = new HashMap<>(order);
        badConditions.put("conditions", List.of());
        var withNotes = join("Notes", "Orders", "Message", "Customer_ID");
        for (boolean write : List.of(false, true)) {
            if (!write) failCustomerRecheck(provider);
            provider.removeNotesAfterAnswer = provider.failRelationWrite = write;
            try {
                var failed = submitAnswer(port, path, tables, provider,
                        Map.of("relations", List.of(order, badConditions, withNotes)), "FAILED");
                var stats = failed.path("metadata");
                var audit = auditResult(port, failed.path("id").asText(), "FAILED");
                if (!(write ? "metadata_write_failed" : "metadata_read_failed").equals(failed.path("errorCode").asText())
                        || !(write ? "WRITE" : "PREPARE").equals(audit.at("/taskDiagnostics/stage").asText())
                        || stats.path("failed").asInt() != 1 || stats.path("skipped").asInt(-1) != 0
                        || stats.path("changed").asInt(-1) != (write ? 1 : 0)
                        || stats.path("unprocessedCount").asInt() != (write ? 1 : 2)
                        || !stats.path("details").findValuesAsText("reason").equals(List.of(
                                "unprocessed", "invalid_condition", write ? "changed" : "unprocessed"))
                        || !request(port, datasource + "/relations", "GET", null).isEmpty())
                    throw new AssertionError("preserve known validation results and pending relationships on failure: " + failed);
            } finally {
                provider.notesMissing = provider.removeNotesAfterAnswer = provider.failRelationWrite = false;
            }
        }
        int before = provider.requestCount();
        provider.removeNotesAfterAnswer = true;
        provider.answerOnce(TaskNode.JSON.writeValueAsString(Map.of("relations", List.of(
                order, join("Customers", "Regions", "Id", "Id"), join("Orders", "Regions", "Customer_ID", "Id"),
                reverse, order, withNotes,
                join("private-table", "Orders", "Id", "Customer_ID"), join("Orders", "Customers", "private-key", "Id"),
                badConditions, badType))));
        var id = request(port, path, "POST", tables).path("id").asText();
        var task = metadataResult(port, path, id);
        var stats = task.path("metadata");
        provider.notesMissing = provider.removeNotesAfterAnswer = false;
        if (!"PARTIAL".equals(task.path("status").asText()) || stats.path("written").asInt() != 3
                || stats.path("skipped").asInt() != 2 || stats.path("changed").asInt() != 1 || stats.path("failed").asInt() != 4
                || !stats.path("details").findValuesAsText("reason").equals(List.of("duplicate", "duplicate", "changed",
                        "invalid_table", "invalid_field", "invalid_condition", "invalid_relation"))
                || task.toString().contains("private-"))
            throw new AssertionError("separate duplicate, changed and invalid suggestions from writes: " + task);
        var audit = auditResult(port, id, "PARTIAL");
        var stored = request(port, datasource + "/relations", "GET", null);
        if (!stats.equals(audit.at("/taskDiagnostics/metadata")) || stored.size() != 3 || before + 1 != provider.requestCount()
                || !"VALIDATE".equals(audit.at("/taskDiagnostics/stage").asText())
                || !request(port, "/ai/audit/" + audit.path("executionId").asText() + "/entries", "GET", null)
                        .at("/items/0/validationFailed").asBoolean())
            throw new AssertionError("three new relationships under a single audited request: " + audit + " " + stored);

        var empty = submitAnswer(port, path, tables, provider, Map.of("relations", List.of()), "SUCCESS");
        var duplicates = submitAnswer(port, path, tables, provider, Map.of("relations", List.of(order, reverse)), "SUCCESS");
        var invalid = submitAnswer(port, path, tables, provider, Map.of("relations", List.of(badType, badConditions)), "FAILED");
        var skipped = submitAnswer(port, path, tables, provider, Map.of("relations", List.of(order, badType)), "FAILED");
        var broken = submitAnswer(port, path, tables, provider, Map.of("other", List.of()), "FAILED");
        if (empty.at("/metadata/details").size() != 0 || empty.path("skipped").asInt(-1) != 0
                || duplicates.path("skipped").asInt() != 2 || invalid.path("failed").asInt() != 2
                || skipped.path("skipped").asInt() != 1 || skipped.path("failed").asInt() != 1
                || !"metadata_parse_failed".equals(broken.path("errorCode").asText())
                || !"metadata_invalid".equals(invalid.path("errorCode").asText())
                || !stored.equals(request(port, datasource + "/relations", "GET", null)))
            throw new AssertionError("empty, duplicates, invalid and malformed results must leave stored relationships untouched");
        provider.notesMissing = true;
        before = provider.requestCount();
        var unavailable = metadataResult(port, path, request(port, path, "POST", tables).path("id").asText());
        provider.notesMissing = false;
        if (!"FAILED".equals(unavailable.path("status").asText()) || before != provider.requestCount()
                || !"Notes".equals(unavailable.at("/metadata/details/0/table").asText())
                || !"metadata_unavailable".equals(unavailable.at("/metadata/details/0/reason").asText())
                || unavailable.path("failed").asInt(-1) != 0)
            throw new AssertionError("preparation must identify a missing table without inventing failed relationships: " + unavailable);
        System.out.println("PASS 3 writes, 2 duplicates, 1 schema change and 4 invalid suggestions; empty, duplicate-only and failed batches");
    }

    private static JsonNode submitAnswer(int port, String path, List<String> tables, MetadataTaskRegression provider,
                                         Object answer, String status) throws Exception {
        int before = provider.requestCount();
        provider.answerOnce(TaskNode.JSON.writeValueAsString(answer));
        String id = request(port, path, "POST", tables).path("id").asText();
        var task = metadataResult(port, path, id);
        if (!status.equals(task.path("status").asText()) || provider.requestCount() != before + 1)
            throw new AssertionError("expected one request and " + status + ": " + task);
        var audit = auditResult(port, id, "SUCCESS".equals(status) ? "COMPLETED" : status);
        if (audit.at("/tokenUsage/modelRequests").asInt() != 1 || task.path("written").asInt(-1) != 0
                || task.hasNonNull("metadata") && !task.path("metadata").equals(audit.at("/taskDiagnostics/metadata")))
            throw new AssertionError("expected one audited model request without writes: " + task + " " + audit);
        return task;
    }

    private static void verifySemanticSuggestions(int port, String datasource, MetadataTaskRegression provider) throws Exception {
        var path = datasource + "/ai/SEMANTIC";
        int before = provider.requestCount();
        provider.answerOnce("""
                {"description":"销售订单明细","fields":[
                {"fieldName":"Customer_ID","aliases":[]},
                {"fieldName":"Customer_ID","businessName":"买家编号","aliases":["invalid"]},
                {"fieldName":"Customer_ID","businessName":"不能替换首条可用建议"},
                {"fieldName":"secret-fabricated-field","description":"private-model-text"}]}
                """);
        var id = request(port, path, "POST", List.of("Orders")).path("id").asText();
        var task = metadataResult(port, path, id);
        var stats = task.path("metadata");
        var detail = stats.path("details");
        if (!"PARTIAL".equals(task.path("status").asText()) || stats.path("written").asInt() != 2
                || stats.path("partial").asInt() != 1 || stats.path("failed").asInt(-1) != 0
                || stats.path("completed").asInt(-1) != 0 || stats.path("skipped").asInt(-1) != 0
                || !detail.findValuesAsText("reason").equals(List.of("invalid_content", "invalid_content", "invalid_field"))
                || !"Customer_ID".equals(detail.path(0).path("field").asText()) || detail.path(2).path("index").asInt() != 4
                || task.toString().contains("secret-fabricated-field") || task.toString().contains("private-model-text"))
            throw new AssertionError("valid properties and unusable suggestions must count one partial table: " + task);
        var audit = auditResult(port, id, "PARTIAL");
        var rows = request(port, datasource + "/semantics", "GET", null).path("tables");
        var orders = rows.path(0);
        var fields = request(port, datasource + "/semantics/detail", "POST", Map.of("tableId", orders.path("id").asText()));
        var entries = request(port, "/ai/audit/" + audit.path("executionId").asText() + "/entries", "GET", null);
        if (!stats.equals(audit.at("/taskDiagnostics/metadata")) || !"VALIDATE".equals(audit.at("/taskDiagnostics/stage").asText())
                || !entries.at("/items/0/validationFailed").asBoolean() || before + 1 != provider.requestCount()
                || !"销售订单明细".equals(orders.path("description").asText()) || !"买家编号".equals(fields.at("/fields/0/businessName").asText())
                || fields.at("/fields/0/aliases").isTextual())
            throw new AssertionError("preserve usable writes, mark only the one model exchange: " + audit + " " + fields);
        request(port, datasource + "/tables/add", "POST", List.of("Notes"));
        var notes = List.of("Notes");
        provider.removeNotesAfterAnswer = true;
        var changed = submitAnswer(port, path, notes, provider, Map.of("description", "unsafe", "fields", List.of()), "SUCCESS");
        provider.notesMissing = provider.removeNotesAfterAnswer = false;
        if (changed.at("/metadata/changed").asInt() != 1 || changed.path("skipped").asInt(-1) != 0)
            throw new AssertionError("a removed table during generation must not be counted as unchanged: " + changed);
        request(port, datasource + "/table", "POST", Map.of("tableName", "Notes", "description", "人工说明"));
        var omitted = submitAnswer(port, path, notes, provider,
                Map.of("description", "ignored", "fields", List.of()), "SUCCESS");
        var preserved = request(port, datasource + "/semantics", "GET", null).at("/tables/2");
        if (!"人工说明".equals(preserved.path("description").asText()) || !preserved.path("confirmed").asBoolean()
                || omitted.path("skipped").asInt() != 1 || !"omitted".equals(omitted.at("/metadata/details/0/reason").asText()))
            throw new AssertionError("legal omission must preserve manually confirmed content: " + omitted);
        provider.beforeCustomers(() -> { throw new IllegalStateException("private-read-error"); });
        before = provider.requestCount();
        var failed = metadataResult(port, path, request(port, path, "POST", List.of("Customers")).path("id").asText());
        if (!"metadata_read_failed".equals(failed.path("errorCode").asText()) || provider.requestCount() != before
                || failed.toString().contains("private-read-error"))
            throw new AssertionError("a schema read failure must not imply a model failure or a changed schema: " + failed);
        failCustomerRecheck(provider);
        var recheck = submitAnswer(port, path, List.of("Customers"), provider,
                Map.of("description", "unsafe", "fields", List.of(Map.of("fieldName", "Id", "aliases", List.of()))), "FAILED");
        if (!"metadata_read_failed".equals(recheck.path("errorCode").asText()) || recheck.path("failed").asInt() != 1
                || !"Id".equals(recheck.at("/metadata/details/0/field").asText())
                || !recheck.at("/metadata/details").findValuesAsText("reason").equals(List.of("invalid_content", "metadata_read_failed")))
            throw new AssertionError("a failed schema recheck must retain validation issues without counting a table twice: " + recheck);
        System.out.println("PASS partial table, protected manual description, omitted fields, removed table and failed schema read");
    }

    private static void failCustomerRecheck(MetadataTaskRegression provider) {
        provider.beforeCustomers(() -> provider.beforeCustomers(() -> {
            throw new IllegalStateException("controlled schema recheck failure");
        }));
    }

    private static void verifyConcurrentRevocation(int port, String path, MetadataTaskRegression provider, JdbcTemplate jdbc,
                                                   String reason, Consumer<Runnable> revoke) throws Exception {
        jdbc.update("update core_datasource_table_semantic set business_description=null where datasource_id=11 and table_name='Orders'");
        int before = provider.requestCount();
        var first = new CountDownLatch(1);
        var committed = new CompletableFuture<Void>();
        var cancelled = new CompletableFuture<Void>();
        provider.holdResponse("Orders", first);
        provider.beforeCustomers(() -> {
            committed.complete(null);
            cancelled.orTimeout(5, TimeUnit.SECONDS).join();
        });
        try {
            var id = request(port, path, "POST", List.of("Orders", "Customers")).path("id").asText();
            // The recheck starts before Orders commits but returns only when the next table is reached.
            revoke.accept(() -> {
                first.countDown();
                committed.orTimeout(5, TimeUnit.SECONDS).join();
            });
            var task = metadataResult(port, path, id);
            var audit = auditResult(port, id, "CANCELLED");
            if (!"CANCELLED".equals(task.path("status").asText()) || !reason.equals(task.path("errorCode").asText())
                    || task.path("written").asInt() < 1 || !"Customers".equals(task.at("/metadata/unprocessed/0").asText())
                    || !task.path("metadata").equals(audit.at("/taskDiagnostics/metadata")) || provider.requestCount() != before + 1)
                throw new AssertionError("Revocation must preserve the committed first table in both projections: " + task
                        + " versus " + audit.at("/taskDiagnostics/metadata"));
        } finally {
            DISPATCH_PERMISSION.set(null);
            first.countDown();
            cancelled.complete(null);
            provider.holdResponse(null, null);
            provider.beforeCustomers(null);
        }
        System.out.println("PASS concurrent revocation (" + reason + ") preserves the last committed table in delivery and audit");
    }

    private static void verifyPartialExecutionTimeout(int port, String semantics, MetadataTaskRegression provider, JdbcTemplate jdbc) throws Exception {
        jdbc.update("update core_datasource_table_semantic set business_description=null where datasource_id=11 and table_name='Orders'");
        var original = jdbc.queryForMap("select background_timeout_seconds, model_idle_timeout_seconds from core_ai_setting where id=1");
        var release = new CountDownLatch(1);
        provider.holdResponse("Customers", release);
        try {
            jdbc.update("update core_ai_setting set background_timeout_seconds=10, model_idle_timeout_seconds=60 where id=1");
            String path = semantics + "?submissionKey=held-request";
            var tables = List.of("Orders", "Customers", "Notes");
            var id = request(port, path, "POST", tables).path("id").asText();
            var lookup = Map.of("submissionKey", "held-request", "tables", tables);
            var progress = request(port, semantics + "/status", "POST", lookup);
            var occupied = TaskNode.JSON.readTree(response(port, semantics + "?submissionKey=busy", "POST", tables).body());
            if (!Set.of("QUEUED", "RUNNING").contains(progress.path("status").asText())
                    || !id.equals(progress.path("id").asText()) || !id.equals(request(port, path, "POST", tables).path("id").asText())
                    || !id.equals(request(port, semantics + "/status", "POST", Map.of("includeLatest", true)).path("id").asText())
                    || request(port, semantics + "/status", "POST", Map.of("submissionKey", "unknown", "tables", tables)) != null
                    || !"REJECTED".equals(occupied.at("/data/admission").asText()) || occupied.at("/data").hasNonNull("taskId")
                    || !"task_resource_busy".equals(auditResult(port, occupied.at("/data/diagnosticId").asText(), "REJECTED").path("failureCode").asText()))
                throw new AssertionError("only the original submission must recover the active task; an occupied resource rejects a different submission");
            var task = metadataResult(port, semantics, id);
            var audit = auditResult(port, id, "PARTIAL");
            long elapsed = audit.path("finishedAt").asLong() - audit.path("runStartedAt").asLong();
            if (task.path("written").asInt() < 1 || !"PARTIAL".equals(task.path("status").asText())
                    || !"execution_timeout".equals(task.path("errorCode").asText()) || !"execution_timeout".equals(audit.path("failureCode").asText())
                    || audit.at("/tokenUsage/modelRequests").asInt(-1) != 2
                    || task.at("/metadata/failed").asInt(-1) != 1
                    || !"Customers".equals(task.at("/metadata/details/0/table").asText())
                    || !"execution_timeout".equals(task.at("/metadata/details/0/reason").asText())
                    || !"Notes".equals(task.at("/metadata/unprocessed/0").asText())
                    || !task.path("metadata").equals(audit.at("/taskDiagnostics/metadata"))
                    || elapsed < 10000)
                throw new AssertionError("the second table must time out after the first committed: " + task + " " + audit);
            System.out.println("PASS semantic task PARTIAL/execution_timeout after " + elapsed + " ms, writes=" + task.path("written")
                    + ", diagnostics=" + audit.path("taskDiagnostics"));
        } finally {
            release.countDown();
            provider.holdResponse(null, null);
            jdbc.update("update core_ai_setting set background_timeout_seconds=?, model_idle_timeout_seconds=? where id=1",
                    original.get("background_timeout_seconds"), original.get("model_idle_timeout_seconds"));
        }
    }

    private static void verifyProviderTimeouts(int port, String semantics, MetadataTaskRegression provider, JdbcTemplate jdbc) throws Exception {
        // Observe one response per failed table, regardless of the configured retry defaults.
        jdbc.update("update core_ai_setting set recovery_step_retries=0, recovery_attempt_retries=0 where id=1");
        provider.tableHttpErrors(Map.of("Orders", 408, "Customers", 504));
        var tables = List.of("Orders", "Customers");
        var taskId = request(port, semantics, "POST", tables).path("id").asText();
        var task = metadataResult(port, semantics, taskId);
        var row = auditResult(port, taskId, "FAILED");
        var summary = request(port, "/ai/audit/" + row.path("executionId").asText() + "/summary", "GET", null);
        var diagnostics = summary.path("taskDiagnostics");
        if (!"provider_gateway_timeout".equals(task.path("errorCode").asText())
                || !"provider_gateway_timeout".equals(summary.path("failureCode").asText())
                || !"MODEL".equals(diagnostics.path("stage").asText()) || diagnostics.path("httpStatus").asInt() != 504
                || !"gateway_timeout".equals(diagnostics.path("providerCode").asText())
                || diagnostics.toString().contains("private diagnostic body test marker") || diagnostics.toString().contains("private-unrecognized-code")
                || summary.at("/tokenUsage/modelRequests").asInt(-1) != 2)
            throw new AssertionError("gateway timeout must expose bounded model diagnostics and actual request count: " + summary);
        var items = diagnostics.path("failedItems");
        if (!items.findValuesAsText("item").equals(tables)
                || !items.findValuesAsText("errorCode").equals(List.of("provider_request_timeout", "provider_gateway_timeout"))
                || !items.findValuesAsText("stage").equals(List.of("MODEL", "MODEL"))
                || items.path(0).path("providerCode").asText(null) != null || !"gateway_timeout".equals(items.path(1).path("providerCode").asText())
                || items.path(0).path("httpStatus").asInt() != 408 || items.path(1).path("httpStatus").asInt() != 504)
            throw new AssertionError("each table must retain its own upstream HTTP failure: " + items);
        provider.tableHttpErrors(Map.of());
        System.out.println("PASS real HTTP 408 and 504 retain distinct per-table codes, stage and provider code without leaking body into summary");
    }

    private static void verifySkippedAndHistoricalTasks(int port, String semantics, MetadataTaskRegression provider,
                                                        JdbcTemplate jdbc, Runnable cleanRetention) throws Exception {
        jdbc.update("update core_datasource_table_semantic set confirmed=true where datasource_id=11");
        jdbc.update("update core_datasource_field_semantic set confirmed=true where table_semantic_id in (select id from core_datasource_table_semantic where datasource_id=11)");
        int before = provider.requestCount();
        String taskId = request(port, semantics, "POST", List.of("Orders", "Customers")).path("id").asText();
        var result = metadataResult(port, semantics, taskId);
        var execution = auditResult(port, taskId, "COMPLETED");
        if (!"SUCCESS".equals(result.path("status").asText()) || result.path("skipped").asInt() != 2
                || provider.requestCount() != before || execution.path("lastSequence").asInt(-1) != 0
                || execution.at("/tokenUsage/modelRequests").asInt(-1) != 0)
            throw new AssertionError("an all-skipped task must be auditable with zero model sends: " + execution);

        long finished = System.currentTimeMillis() - 10_000;
        String executionId = execution.path("executionId").asText();
        jdbc.update("delete from core_ai_audit_execution where id=?", executionId);
        cleanRetention.run();
        if (!executionId.equals(auditResult(port, taskId, "COMPLETED").path("executionId").asText()))
            throw new AssertionError("a newly accepted success must be recovered under its frozen ID");

        jdbc.update("delete from core_ai_audit_execution where id=?", executionId);
        jdbc.update("update core_ai_task_attempt set execution_id=null,audit_retention_days=null,audit_diagnostics=null where task_id=?", Long.valueOf(taskId));
        cleanRetention.run();
        if (!request(port, "/ai/audit/lookup?number=" + taskId, "GET", null).isEmpty())
            throw new AssertionError("an older successful attempt without audit evidence must stay absent");

        String partial = TaskNode.JSON.writeValueAsString(Map.of("type", "BUSINESS_SUMMARY", "text",
                "{\"written\":0,\"skipped\":1,\"failed\":1,\"errorCode\":\"invalid\"}"));
        jdbc.update("update core_ai_task_attempt set result_json=? where task_id=?", partial, Long.valueOf(taskId));
        cleanRetention.run();
        var repaired = auditResult(port, taskId, "PARTIAL");
        if (!"invalid".equals(repaired.path("failureCode").asText()) || !repaired.path("taskDiagnostics").isNull()
                || metadataResult(port, semantics, taskId).hasNonNull("metadata"))
            throw new AssertionError("a retained business summary must recover a historical partial failure without inventing details");

        // Restore a legacy pre-dispatch cancellation with no execution or retained result.
        jdbc.update("delete from core_ai_audit_execution where id=?", repaired.path("executionId").asText());
        jdbc.update("update core_ai_task set input_json='{}',context_json='{}',owner_json='{}' where id=?", Long.valueOf(taskId));
        jdbc.update("update core_ai_task_attempt set execution_id=null,status='CANCELLED',error_code='cancelled',"
                        + "started_at=null,finished_at=?,delivery_expires_at=?,delivery_purged_at=?,result_json=null,"
                        + "audit_diagnostics=null,audit_retention_days=null where task_id=?", finished, finished, finished, Long.valueOf(taskId));
        cleanRetention.run();
        cleanRetention.run();
        if (jdbc.queryForObject("select count(*) from core_ai_audit_execution where task_id=?", Integer.class, taskId) != 1)
            throw new AssertionError("repeat cleanup must persist a single execution before any audit read");
        var lookup = request(port, "/ai/audit/lookup?number=" + taskId, "GET", null);
        var restored = lookup.path(0);
        if (lookup.size() != 1 || !"CANCELLED".equals(restored.path("status").asText()) || !"cancelled".equals(restored.path("failureCode").asText())
                || restored.path("finishedAt").asLong() != finished || !restored.path("runStartedAt").isNull()
                || restored.path("lastSequence").asInt(-1) != 0 || restored.at("/tokenUsage/modelRequests").asInt(-1) != 0
                || !restored.path("attemptId").equals(execution.path("attemptId")) || !restored.path("actorId").equals(execution.path("actorId")))
            throw new AssertionError("legacy zero-send cancellation must persist exactly one audit across repeat cleanup: " + lookup);
        System.out.println("PASS skipped work and historical zero-send cancellation retain one execution, no model evidence and original finish time");
    }
    private static void verifyMetadataExchanges(int port, JsonNode execution, List<String> tables, List<String> models,
                                                List<Long> revisions, Set<String> invalidTables) throws Exception {
        String detail = "/ai/audit/" + execution.path("executionId").asText() + "/entries";
        var steps = request(port, detail, "GET", null);
        if (steps.path("total").asInt() != 2 || !"14".equals(execution.path("tokenUsage").path("totalTokens").asText())
                || !"COMPLETE".equals(execution.path("tokenUsage").path("coverage").asText()))
            throw new AssertionError("expected two model steps and actual usage from both model responses: " + steps);
        var stepIds = new HashSet<String>();
        for (int i = 0; i < tables.size(); i++) {
            var step = steps.path("items").path(i);
            var raw = request(port, detail + "/" + step.path("id").asText(), "GET", null);
            var payload = TaskNode.JSON.readTree(raw.path("requestBody").asText());
            var input = TaskNode.JSON.readTree(payload.path("messages").path(1).path("content").asText());
            var answer = TaskNode.JSON.readTree(raw.path("responseBody").asText()).path("choices").path(0).path("message").path("content");
            if (step.path("sequence").asInt() != i + 1 || !"MODEL".equals(step.path("kind").asText()) || !"SUCCEEDED".equals(step.path("status").asText())
                    || !stepIds.add(step.path("stepId").asText()) || !step.path("previousEntryId").isNull()
                    || !tables.get(i).equals(input.path("metadata").path("name").asText()) || !models.get(i).equals(payload.path("model").asText())
                    || !models.get(i).equals(step.path("modelIdentifier").asText()) || revisions.get(i) != step.path("modelRevision").asLong()
                    || revisions.get(i) != step.path("credentialRevision").asLong() || revisions.get(i) != step.path("settingRevision").asLong()
                    || answer.isMissingNode() || invalidTables.contains(tables.get(i)) != "controlled invalid business JSON".equals(answer.asText())
                    || invalidTables.contains(tables.get(i)) != step.path("validationFailed").asBoolean())
                throw new AssertionError("expected independent model exchange with actual table order, response and revisions: " + step);
        }
    }
    private static void verifyTaskRetryAudit(int port, MetadataTaskRegression provider) throws Exception {
        provider.rejectStreaming(true);
        var accepted = request(port, "/ai/tasks", "POST", Map.of("submissionKey", "ordinary-with-manual-retry", "capability", "dataset-sql.assist",
                "scene", "dataset-sql", "resourceId", "", "editorId", "audit-retry", "sql", "", "text", "Explain this SQL"));
        String taskId = accepted.path("taskId").asText();
        var first = auditResult(port, taskId, "FAILED");
        provider.rejectStreaming(false);
        var retried = request(port, "/ai/tasks/" + taskId + "/retry", "POST", Map.of("retryKey", "audit-manual-retry",
                "expectedAttemptId", first.path("attemptId").asText()));
        var second = auditResult(port, taskId, "COMPLETED");
        var all = request(port, "/ai/audit/lookup?number=" + taskId, "GET", null);
        if (all.size() != 2 || !all.path(0).path("executionId").equals(second.path("executionId"))
                || !all.path(1).path("executionId").equals(first.path("executionId"))
                || !"provider_authentication".equals(all.at("/1/failureCode").asText()) || all.at("/1/taskDiagnostics/httpStatus").asInt() != 403
                || !"MODEL".equals(all.at("/1/taskDiagnostics/stage").asText()) || !all.at("/0/failureCode").isNull()
                || !retried.path("attemptId").equals(second.path("attemptId")) || !first.path("attemptId").equals(second.path("sourceAttemptId"))
                || !all.path(1).equals(request(port, "/ai/audit/lookup?number=" + first.path("executionId").asText(), "GET", null).path(0)))
            throw new AssertionError("ordinary background task lookup must return both independently auditable attempts: " + all);
        System.out.println("PASS ordinary background retry adds an independently auditable attempt to the same task number and preserves the original execution");
    }
    private static void verifyHistoricalAudit(int port, JdbcTemplate jdbc, String taskId) throws Exception {
        String id = "historical-datasource-audit";
        String payload = "{\"legacy\":\"metadata body\"}";
        long start = System.currentTimeMillis() - 1000;
        jdbc.update("insert into core_ai_audit_execution(id,actor_id,feature,resource_reference,status,started_at,finished_at,retention_expires_at,last_sequence,gap_count) values(?,?,?,?,?,?,?,?,?,?)",
                id, 1L, "background-assistance", "datasource-semantics:11@mysql:1:tables=[Orders, Customers]", "COMPLETED", start, start + 10, start + 100_000, 1, 0);
        jdbc.update("insert into core_ai_audit_entry(id,execution_id,sequence,kind,status,request_body,started_at,finished_at) values(?,?,?,?,?,?,?,?)",
                900L, id, 1, "MODEL", "SUCCEEDED", payload, start, start + 10);
        var historical = request(port, "/ai/audit/lookup?number=" + id, "GET", null).path(0);
        var detail = request(port, "/ai/audit/" + id, "GET", null);
        if (!id.equals(historical.path("executionId").asText()) || !historical.path("taskId").isNull()
                || !payload.equals(detail.path("entries").path(0).path("requestBody").asText())
                || request(port, "/ai/audit/lookup?number=" + taskId, "GET", null).size() != 1)
            throw new AssertionError("historical audit must keep the original execution ID and evidence without inferred task association");
        System.out.println("PASS unlinked datasource audit preserves original execution lookup and evidence without inferring an association");
    }
    public static void main(String[] args) throws Exception {
        String only = args.length > 0 ? args[0] : "all";
        boolean metadataAudit = only.equals("metadata-audit");
        var metadataTasks = metadataAudit || only.equals("metadata") ? new MetadataTaskRegression() : null;
        int frames = args.length > 1 ? Integer.parseInt(args[1]) : 512;
        int latency = args.length > 2 ? Integer.parseInt(args[2]) : 2;
        int privateChars = args.length > 3 ? Integer.parseInt(args[3]) : 4096;
        delayScope = args.length > 4 ? args[4] : "all";
        new Translator().setMessageSource(new StaticMessageSource()); new IDUtils().setSnowFlake(new SnowFlake()); V3UserUtil.setUid(1L);
        var upstream = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var providerWorkers = Executors.newCachedThreadPool(); upstream.setExecutor(providerWorkers);
        var currentCase = new AtomicReference<String>(); var lastSent = new AtomicReference<JsonNode>(); var sent = new AtomicInteger(); var ended = new AtomicLong();
        upstream.createContext("/v1/chat/completions", exchange -> {
            try {
                var body = TaskNode.JSON.readTree(exchange.getRequestBody()); lastSent.set(body); sent.incrementAndGet();
                if (metadataTasks != null) { metadataTasks.answer(exchange, body); return; }
                String kind = currentCase.get(); boolean tool = kind.startsWith("sql");
                boolean hasResult = false;
                for (var message : body.path("messages")) if (message.path("role").asText().equals("tool")) hasResult = true;
                String content;
                if (tool && !hasResult) content = ToolConversationRegression.call("tables", "search_physical_tables", "{\"terms\":\"AI_PROBE\"}");
                else {
                    StringBuilder packets = new StringBuilder();
                    if (kind.endsWith("burst")) for (int frame = 0; frame < frames; frame++) {
                        int size = privateChars / frames + (frame < privateChars % frames ? 1 : 0);
                        packets.append(ToolConversationRegression.frame(Map.of("reasoning", "p".repeat(size)), "").replace("\"finish_reason\":\"\"", "\"finish_reason\":null"));
                    }
                    content = packets + ToolConversationRegression.frame(Map.of("content", "Short complete answer"), "stop");
                }
                byte[] bytes = (content + "data: [DONE]\n\n").getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "text/event-stream"); exchange.sendResponseHeaders(200, bytes.length);
                exchange.getResponseBody().write(bytes); exchange.getResponseBody().flush(); ended.set(System.nanoTime());
            } catch (Exception ignored) { }
            finally { exchange.close(); }
        }); upstream.start();
        var dataSource = new AbstractDataSource() {
            final DriverManagerDataSource delegate = new DriverManagerDataSource("jdbc:h2:mem:ai_task_progress;DB_CLOSE_DELAY=-1", "sa", "");
            public Connection getConnection() throws SQLException { return delayed(delegate.getConnection()); }
            public Connection getConnection(String user, String password) throws SQLException { return delayed(delegate.getConnection(user, password)); }
        };
        var mapping = new Configuration().addAnnotatedClass(CoreAiSetting.class).addAnnotatedClass(CoreAiModel.class).addAnnotatedClass(CoreAiOrgPolicy.class)
                .addAnnotatedClass(CoreAiAuditRequest.class).addAnnotatedClass(CoreAiAuditRetired.class).addAnnotatedClass(CoreAiAuditDraft.class).addAnnotatedClass(CoreAiAuditExecution.class).addAnnotatedClass(CoreAiAuditEntry.class)
                .addAnnotatedClass(CoreAiTask.class).addAnnotatedClass(CoreAiTaskAttempt.class).addAnnotatedClass(CoreAiTaskNode.class).addAnnotatedClass(CoreAiTaskSchedule.class).addAnnotatedClass(CoreAiTaskResource.class)
                .setProperty("hibernate.hbm2ddl.auto", "none").setProperty("hibernate.show_sql", "false");
        mapping.getProperties().put("hibernate.connection.datasource", dataSource);
        if (metadataTasks != null) metadataTasks.schema(mapping);
        try (var factory = mapping.buildSessionFactory()) {
            var em = SharedEntityManagerCreator.createSharedEntityManager(factory); var manager = new JpaTransactionManager(factory);
            var jdbc = new JdbcTemplate(dataSource);
            new AiConfigurationInit(jdbc, factory, em, manager).execute(); new AiTaskInit(jdbc, factory, em, manager).execute(); new AiTaskSchedulingInit(jdbc, factory, em, manager).execute(); new AiTaskResourceInit(jdbc, factory, em, manager).execute();
            new io.dataease.listener.sql.AiAuditInit(jdbc, factory, em, manager).execute();
            new io.dataease.listener.sql.AiAuditDatasetInit(jdbc, factory, em, manager).execute();
            new io.dataease.listener.sql.AiRetentionInit(jdbc, factory, em, manager).execute();
            new AiAuditEvidenceInit(jdbc, factory).execute();
            new AiAuditRequestInit(jdbc, factory, em, manager).execute();
            new io.dataease.listener.sql.AiUsageEpochInit(jdbc, factory).execute();
            new TransactionTemplate(manager).executeWithoutResult(status -> {
                var model = new CoreAiModel(); model.setId(42L); model.setName("progress controlled"); model.setNameKey("progress-controlled");
                model.setModelIdentifier("progress-model"); model.setBaseUrl("http://127.0.0.1:" + upstream.getAddress().getPort() + "/v1");
                model.setKeyEnvelope(TaskNode.secrets().encrypt("synthetic-key", 42L)); model.setValidatedRevision(1L); em.persist(model);
                var setting = em.find(CoreAiSetting.class, 1L); setting.setEnabled(true); setting.setDefaultModelId(42L); setting.setBackgroundTimeoutSeconds(10); em.flush();
            });
            var beans = new StaticListableBeanFactory();
            var auditAllowed = new AtomicBoolean(true);
            var access = new SyntheticAccess(null, null) {
                public AiDeploymentMode.State mode() { return new AiDeploymentMode.State(AiDeploymentMode.Mode.LICENSED, "progress-identity"); }
                public Identity capture() { return new Identity(V3UserUtil.getUid(), ACTIVE_ORGANIZATION.get(), null, mode()); }
                public void audit(Identity identity, Long organization) {
                    verify(identity, false);
                    if (!metadataAudit || !auditAllowed.get() || !Objects.equals(identity.organization(), organization)) throw AiErrors.error("forbidden");
                }
                public Set<Long> auditOrganizations(Identity identity, Set<Long> candidates) {
                    audit(identity, identity.organization());
                    return candidates.contains(identity.organization()) ? Collections.singleton(identity.organization()) : Set.of();
                }
                public void verify(Identity identity, boolean configuration) {
                    if (identity == null || !Objects.equals(identity.actor(), 1L) || !identity.deployment().equals(mode())) throw AiErrors.error("forbidden");
                    if (USAGE_UNAVAILABLE.getAndSet(false)) {
                        var denied = AiErrors.error("forbidden");
                        denied.initCause(new IllegalStateException("private-details"));
                        throw denied;
                    }
                }
            };
            beans.addBean("permission", (InteractiveAuthApi) Proxy.newProxyInstance(TaskProgressRegression.class.getClassLoader(), new Class<?>[]{InteractiveAuthApi.class}, (proxy, method, a) -> {
                if (method.getName().equals("checkAuth")) {
                    var check = (io.dataease.api.permissions.auth.dto.BusiPerCheckDTO) a[0];
                    if (check.getAuthEnum() == io.dataease.constant.AuthEnum.MANAGE) {
                        if ("de-ai-task-dispatch".equals(Thread.currentThread().getName())) {
                            var checkPermission = DISPATCH_PERMISSION.getAndSet(null);
                            if (checkPermission != null) checkPermission.run();
                        }
                        var error = MANAGE_ERROR.getAndSet(null);
                        if (error != null) throw error;
                    }
                    if (!Objects.equals(check.getId(), 11L) || (check.getAuthEnum() != io.dataease.constant.AuthEnum.READ && !(metadataTasks != null && check.getAuthEnum() == io.dataease.constant.AuthEnum.MANAGE))
                            || check.getBusiEnum() != io.dataease.constant.BusiResourceEnum.DATASOURCE) throw new AssertionError("SQL authority expanded resource scope");
                    return null;
                }
                throw new AssertionError("unexpected permission operation");
            }));
            var metadataChanged = new AtomicBoolean();
            var datasource = (DatasourceApi) Proxy.newProxyInstance(TaskProgressRegression.class.getClassLoader(), new Class<?>[]{DatasourceApi.class}, (proxy, method, a) -> {
                if (!Objects.equals(V3UserUtil.getUid(), 1L)) throw new AssertionError("SQL metadata lost trusted identity");
                if (org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()) throw new AssertionError("metadata I/O holds metadb transaction");
                return switch (method.getName()) {
                    case "tree" -> { var node = new BusiNodeVO(); node.setId(11L); node.setLeaf(true); node.setName("Probe"); yield List.of(node); }
                    case "getSimpleDs" -> { var ds = new DatasourceDTO(); ds.setId(11L); ds.setName("Probe"); ds.setType("mysql"); ds.setUpdateTime(1L); yield ds; }
                    case "getTableField" -> { var field = new TableField(); field.setOriginName("ID"); field.setName("ID"); field.setType(metadataChanged.get() ? "VARCHAR" : "BIGINT"); yield List.of(field); }
                    case "getTables" -> { if (!Objects.equals(((DatasetTableDTO) a[0]).getDatasourceId(), 11L)) throw new AssertionError("SQL metadata expanded resource scope"); var table = new DatasetTableDTO(); table.setTableName("AI_PROBE"); table.setName("Probe"); yield List.of(table); }
                    default -> throw new AssertionError("unexpected datasource operation: " + method.getName());
                };
            });
            var metadata = new ToolSceneFixture.Metadata(datasource, beans.getBeanProvider(InteractiveAuthApi.class), access, new CorePermissionManage());
            var selection = new TaskStructureNodeRegression.SelectedFields(metadata);
            if (only.equals("mutex")) beans.addBean("selection", selection);
            var repositories = new JpaRepositoryFactory(em); var settings = repositories.getRepository(CoreAiSettingRepository.class);
            var configuration = new AiConfigurationManage(manager);
            org.springframework.test.util.ReflectionTestUtils.setField(configuration, "settings", settings);
            org.springframework.test.util.ReflectionTestUtils.setField(configuration, "models", repositories.getRepository(CoreAiModelRepository.class));
            var admission = new AiAdmission("ehcache", "standalone", beans.getBeanProvider(org.springframework.data.redis.connection.RedisConnectionFactory.class), settings, "progress", manager);
            var transport = new AiTransport(new AiOutboundPolicy(), admission, TaskNode.JSON);
            if (metadataTasks != null) metadataTasks.register(beans, access, metadata, em, manager);
            else beans.addBean("datasetSql", DatasetSqlSemanticRegression.scene(metadata));
            var conversations = new AiConversationManage(beans.getBeanProvider(AiConversationScene.class), beans.getBeanProvider(AiRuntimeManage.class), access); beans.addBean("conversations", conversations);
            var tasks = new AiTaskManage(em, manager, beans.getBeanProvider(AiConversationScene.class), beans.getBeanProvider(AiRuntimeManage.class), access, TaskNode.JSON); beans.addBean("tasks", tasks);
            var audit = new AiAuditManage(em, manager, access, TaskNode.JSON);
            beans.addBean("runtime", new AiRuntimeManage(beans.getBeanProvider(AiFeature.class), configuration, repositories.getRepository(CoreAiOrgPolicyRepository.class), TaskNode.secrets(), transport, TaskNode.JSON, access, audit));
            List<Object> controllers = new ArrayList<>(List.of(new AiTaskServer(tasks), new AiConversationServer(conversations)));
            if (metadataTasks != null) {
                controllers.add(new AiAvailabilityServer(access, beans.getBean(AiRuntimeManage.class)));
                controllers.addAll(metadataTasks.controllers());
            }
            if (metadataAudit) controllers.add(new io.dataease.ai.server.AiAuditServer(audit));
            var mvc = MockMvcBuilders.standaloneSetup(controllers.toArray())
                    .addFilters(new io.dataease.filter.RequestIdFilter(), new io.dataease.ai.audit.AiDiagnosticRequest());
            if (metadataAudit) mvc.setControllerAdvice(new io.dataease.exception.GlobalExceptionHandler())
                    .defaultRequest(post("/").header("X-DE-Error-Contract", "2"));
            var api = api(mvc.build()); int port = api.getAddress().getPort();
            List<String> failures = new ArrayList<>();
            try {
                if (metadataTasks != null) {
                    tasks.start();
                    if (metadataAudit) verifyMetadataAudit(port, metadataTasks, jdbc,
                            () -> new TransactionTemplate(manager).executeWithoutResult(status -> {
                                var first = em.find(CoreAiModel.class, 42L);
                                var model = new CoreAiModel();
                                model.setId(43L);
                                model.setName("next controlled");
                                model.setNameKey("next-controlled");
                                model.setBaseUrl(first.getBaseUrl());
                                model.setKeyEnvelope(TaskNode.secrets().encrypt("synthetic-next-key", 43L));
                                model.setModelIdentifier("next-model");
                                model.setConfigRevision(2L);
                                model.setValidatedRevision(2L);
                                model.setCredentialRevision(2L);
                                em.persist(model);
                                var setting = em.find(CoreAiSetting.class, 1L);
                                setting.setDefaultModelId(model.getId());
                                setting.setRevision(2L);
                            }), () -> new io.dataease.ai.retention.AiRetentionCleanup(em, manager).clean(), auditAllowed,
                            commit -> new TransactionTemplate(manager).executeWithoutResult(status -> {
                                // Keep the pre-commit attempt in this transaction's persistence context.
                                em.createQuery("select a from CoreAiTaskAttempt a where a.status in ('QUEUED','RUNNING')",
                                        CoreAiTaskAttempt.class).getSingleResult();
                                commit.run();
                                Long organization = ACTIVE_ORGANIZATION.get();
                                tasks.policyDisabled(organization, organization == null ? "disabled" : "organization_disabled");
                            }));
                    else metadataTasks.verify(port);
                    return;
                }
                if (only.equals("mutex")) {
                    var restricted = Map.of("scene", selection.code(), "resourceId", "11", "editorId", "fore-bypass", "text", "Explain fields");
                    for (String route : List.of("/ai/conversations", "/ai/conversations/forged/executions"))
                        if (response(port, route, "POST", restricted).statusCode() < 400) throw new AssertionError("restricted business must reject all foreground routes: " + route);
                    if (response(port, "/ai/tasks/resources/11/tables", "GET", null).statusCode() != 404
                            || sent.get() != 0 || !request(port, "/ai/tasks", "GET", null).isEmpty())
                        throw new AssertionError("The retired table lookup must be absent and rejected requests must leave no active tasks");
                    request(port, "/ai/conversations", "POST", Map.of("scene", "dataset-sql", "resourceId", "11", "editorId", "ordinary-fore", "sql", ""));
                    var invalidInput = Map.of("submissionKey", "outside-structure", "capability", selection.capability(), "scene", selection.code(), "resourceId", "11", "editorId", "progress", "sql", "", "text", "Explain selected structures", "selectedTables", List.of("ai_probe"));
                    if (response(port, "/ai/tasks", "POST", invalidInput).statusCode() != 403) throw new AssertionError("case aliases outside actual canonical metadata must be rejected before claiming");
                    currentCase.set("mutex");
                    var accepted = request(port, "/ai/tasks", "POST", Map.of("submissionKey", "structure", "capability", selection.capability(), "scene", selection.code(), "resourceId", "11", "editorId", "progress", "sql", "", "text", "Explain selected structures", "selectedTables", List.of("AI_PROBE")));
                    // Change actual fields after acceptance, before dispatch: the old resource snapshot must be rejected.
                    metadataChanged.set(true);
                    var changedInput = Map.of("submissionKey", "changed-structure", "capability", selection.capability(), "scene", selection.code(), "resourceId", "11", "editorId", "progress", "sql", "", "text", "Explain current structures", "selectedTables", List.of("AI_PROBE"));
                    var inaccessibleOwner = response(port, "/ai/tasks", "POST", changedInput);
                    if (inaccessibleOwner.statusCode() != 409 || TaskNode.JSON.readTree(inaccessibleOwner.body()).has("data"))
                        throw new AssertionError("same-owner conflict may locate only a currently authorized task snapshot");
                    tasks.start();
                    JsonNode fresh = null;
                    for (int retry = 0; retry < 100 && fresh == null; retry++) {
                        var acceptedResponse = response(port, "/ai/tasks", "POST", changedInput);
                        if (acceptedResponse.statusCode() == 200) fresh = TaskNode.JSON.readTree(acceptedResponse.body());
                        else if (acceptedResponse.statusCode() == 409) Thread.sleep(25);
                        else throw new AssertionError("changed current structure failed for an unexpected reason: " + acceptedResponse.statusCode());
                    }
                    if (fresh == null) throw new AssertionError("obsolete queued structure owner was not fenced/released");
                    accepted = fresh;
                    long until = System.currentTimeMillis() + 7000; JsonNode terminal = accepted;
                    while (Set.of("QUEUED", "RUNNING").contains(terminal.path("status").asText()) && System.currentTimeMillis() < until) {
                        Thread.sleep(25); terminal = request(port, "/ai/tasks/" + accepted.path("taskId").asText(), "GET", null);
                    }
                    if (!terminal.path("status").asText().equals("COMPLETED") || !terminal.path("result").path("type").asText().equals("EXPLANATION") || !terminal.path("result").path("sql").isNull())
                        throw new AssertionError("controlled read-only structure scene must complete as explanation without applicable SQL: " + terminal);
                    if (sent.get() != 1 || lastSent.get() == null || !lastSent.get().path("messages").toString().contains("VARCHAR"))
                        throw new AssertionError("model must receive only the current authorized field snapshot: " + sent.get());
                    System.out.println("PASS controlled structure task uses real SQL metadata authorization outside metadb transactions, refuses stale field snapshot before model send and returns explanation only"); return;
                }
                tasks.start(); DELAY.set(latency);
                for (String kind : only.equals("all") ? List.of("text-plain", "sql-plain", "text-burst", "sql-burst") : List.of(only)) {
                    currentCase.set(kind); sent.set(0); ended.set(0); long start = System.nanoTime();
                    var accepted = request(port, "/ai/tasks", "POST", Map.of("submissionKey", kind, "capability", "dataset-sql.assist", "scene", "dataset-sql", "resourceId", kind.startsWith("sql") ? "11" : "", "editorId", "progress", "sql", "SELECT ID FROM AI_PROBE", "text", "Explain SQL"));
                    String path = "/ai/tasks/" + accepted.path("taskId").asText(); JsonNode terminal = accepted;
                    while (Set.of("QUEUED", "RUNNING").contains(terminal.path("status").asText()) && TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start) < 7000) {
                        Thread.sleep(25); terminal = request(port, path, "GET", null);
                    }
                    long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
                    long afterUpstream = ended.get() == 0 ? -1 : TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - ended.get());
                    String summary = kind + " status=" + terminal.path("status").asText() + " error=" + terminal.path("errorCode").asText() + " elapsed_ms=" + elapsed + " after_upstream_ms=" + afterUpstream + " model_sends=" + sent.get() + " frames=" + (kind.endsWith("burst") ? frames : 0) + " private_chars=" + (kind.endsWith("burst") ? privateChars : 0) + " jdbc_delay_ms=" + latency + " delay_scope=" + delayScope;
                    boolean sql = kind.startsWith("sql");
                    if (!"COMPLETED".equals(terminal.path("status").asText()) || afterUpstream < 0
                            || sent.get() != (sql ? 2 : 1) || !terminal.path("result").path("text").asText().equals("Short complete answer")) {
                        failures.add(summary);
                    } else if (sql) {
                        var messages = lastSent.get().path("messages");
                        var reply = messages.path(messages.size() - 1);
                        var search = TaskNode.JSON.readTree(reply.path("content").asText());
                        if (!"tool".equals(reply.path("role").asText()) || !"MATCHED".equals(search.path("status").asText())
                                || !"AI_PROBE".equals(search.at("/candidates/0/table").asText()))
                            throw new AssertionError("The dataset SQL continuation must include the authorized table match");
                    }
                    System.out.println("DIAG task progress " + summary);
                }
            } finally { DELAY.set(0); tasks.destroy(); conversations.destroy(); transport.close(); audit.close(); metadata.closeVersionReaders(); api.stop(0); }
            if (!failures.isEmpty()) throw new AssertionError("already-finished legal model output must complete promptly without consuming the 10-second deadline: " + failures);
            System.out.println("PASS task legal private-frame burst completes through public task HTTP/SQL scene/runtime/JPA within five-second policy");
        } finally { upstream.stop(0); providerWorkers.shutdownNow(); V3UserUtil.clear(); CommunityUtils.clear(); }
    }
}

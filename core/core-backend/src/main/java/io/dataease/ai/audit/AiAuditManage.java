package io.dataease.ai.audit;

import io.dataease.ai.dao.entity.*;
import io.dataease.ai.engine.runtime.AiModelUsage;
import io.dataease.ai.engine.runtime.AiRecovery;
import io.dataease.ai.engine.runtime.AiRuntimeManage;
import io.dataease.ai.engine.runtime.AiToolProtocol;
import io.dataease.ai.security.identity.AiAccess;
import io.dataease.ai.support.AiErrors;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.api.ai.audit.AiAuditApi.*;
import io.dataease.api.ai.runtime.*;
import io.dataease.utils.IDUtils;
import jakarta.annotation.PreDestroy;
import jakarta.persistence.EntityManager;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Function;
import java.util.function.Supplier;

/** Bounded audit evidence, isolated from task/result transactions. Failure queues contain metadata only. */
@Component
public class AiAuditManage {
    public static final int MAX_BODY = 4 * 1024 * 1024;
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(AiAuditManage.class);
    private static final ThreadFactory MODEL_START_WRITER = Thread.ofVirtual().name("de-ai-audit-start-", 0)
            .inheritInheritableThreadLocals(false).factory();
    private final EntityManager em;
    private final TransactionTemplate tx;
    private final AiAccess access;
    private final AiAuditEvidence evidence;
    private final AiAuditQuery query;
    private final AiTaskAudit tasks;
    private final ObjectMapper json;
    private record Gap(CoreAiAuditExecution execution, String requestId) { }
    private final Map<String, Gap> gaps = new LinkedHashMap<>();
    private final AtomicLong droppedGapMarkers = new AtomicLong();
    private final ScheduledExecutorService repair = Executors.newSingleThreadScheduledExecutor(r -> { var t = new Thread(r, "de-ai-audit-gaps"); t.setDaemon(true); return t; });
    public AiAuditManage(EntityManager em, PlatformTransactionManager manager, AiAccess access, ObjectMapper json) {
        this(em, manager, access, json, null);
    }
    @Autowired
    public AiAuditManage(EntityManager em, PlatformTransactionManager manager, AiAccess access, ObjectMapper json,
            AiAuditNames names) {
        this.em = em; this.access = access; this.json = json;
        this.evidence = new AiAuditEvidence(em, json);
        this.tasks = new AiTaskAudit(em, json);
        this.query = new AiAuditQuery(em, access, names, evidence);
        tx = new TransactionTemplate(manager); tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        tx.setTimeout(2);
        repair.scheduleWithFixedDelay(this::repairGaps, 5, 5, TimeUnit.SECONDS);
    }
    public Session session(AiExecutionContext context, AiRuntimeManage.ModelSnapshot model, Long settingsRevision, AiRecovery recovery, String resourceReference) {
        return session(context, model, settingsRevision, recovery, resourceReference, 30);
    }
    public Session session(AiExecutionContext context, AiRuntimeManage.ModelSnapshot model, Long settingsRevision, AiRecovery recovery, String resourceReference, int retentionDays) {
        var row = new CoreAiAuditExecution(); row.setId(context.executionId()); row.setFeature(context.feature());
        row.setActorId(context.actorId()); row.setOrganizationId(context.organizationId()); row.setProxyOrganizationId(context.proxyOrganizationId());
        row.setResourceReference(resourceReference);
        row.setDeploymentMode(access.mode().mode().name()); row.setStatus("RUNNING"); row.setIncomplete(false); row.setGapCount(0L); row.setLastSequence(0);
        row.setDeadline(context.deadline()); row.setRetentionDays(retentionDays);
        row.setFeature(bounded(row, row.getFeature(), 100));
        row.setResourceReference(bounded(row, row.getResourceReference(), 1000));
        model(row, model, settingsRevision);
        return new Session(row, recovery);
    }
    private void model(CoreAiAuditExecution row, AiRuntimeManage.ModelSnapshot model, Long settingsRevision) {
        row.setModelId(model.id()); row.setModelRevision(model.revision()); row.setCredentialRevision(model.credentialRevision());
        row.setModelIdentifier(bounded(row, model.identifier(), 256)); row.setSettingRevision(settingsRevision);
    }
    @FunctionalInterface
    public interface ModelCapture {
        Exchange begin(String request, String secret, Runnable dispatch);
    }
    /** Actual model exchanges join the execution assigned to the durable attempt. */
    public static final class TaskAttempt {
        private final String executionId;
        private final AiExecutionLink link;
        private final Long acceptedAt;
        private final long startedAt;
        private final Integer retentionDays;
        private final long deadline;
        private Session session;
        private CoreAiAuditEntry lastModel;
        private boolean finished;

        public TaskAttempt(String executionId, AiExecutionLink link, Long acceptedAt, long startedAt, long deadline, Integer retentionDays) {
            this.executionId = executionId;
            this.link = link;
            this.acceptedAt = acceptedAt;
            this.retentionDays = retentionDays;
            this.startedAt = startedAt;
            this.deadline = deadline;
        }
        public String executionId() { return executionId; }
        public String taskId() { return link.taskId(); }
        public long deadline() { return deadline; }
        public ModelCapture model(AiAuditManage audit, AiExecutionContext context, AiRuntimeManage.ModelSnapshot model,
                                  Long settingsRevision, String resourceReference, int retentionDays, AiRecovery recovery) {
            int days = this.retentionDays == null ? retentionDays : this.retentionDays;
            return (request, secret, dispatch) -> {
                Session capture;
                synchronized (this) {
                    if (finished) throw AiErrors.error("cancelled");
                    if (session == null) {
                        session = audit.session(context, model, settingsRevision, recovery, resourceReference, days);
                        session.row.setId(executionId);
                        session.taskTimes(acceptedAt, startedAt, days);
                        session.row.setDeadline(deadline);
                        session.link(link);
                    }
                    capture = session;
                }
                var exchange = capture.begin("MODEL", request, secret, dispatch, null, new ModelCall(model, settingsRevision));
                synchronized (this) {
                    if (!finished) lastModel = exchange.entry;
                }
                return exchange;
            };
        }
        public synchronized void validationFailed() {
            // The business worker validates each successful synchronous response before its next request.
            if (!finished && lastModel != null) session.validationFailed(lastModel);
        }
        public synchronized void end(String status, long finishedAt, String failureCode) {
            if (finished) return;
            finished = true;
            lastModel = null;
            if (session != null) session.end(status, finishedAt, true, null, failureCode, null);
        }
    }
    private record ModelCall(AiRuntimeManage.ModelSnapshot model, Long settingsRevision) { }
    private String bounded(CoreAiAuditExecution row, String value, int limit) {
        if (value == null || value.length() <= limit) return value;
        row.setIncomplete(true); return value.substring(0, limit);
    }
    public final class Session {
        private final ReentrantLock lock = new ReentrantLock();
        private final CoreAiAuditExecution row;
        private final AiRecovery recovery;
        private final Map<String, Long> previous = new HashMap<>();
        private String knownSecret;
        private String requestId;
        private volatile boolean recorded;
        public String diagnosticId() {
            return recorded && !expired(row) ? row.getId() : null;
        }
        private Session(CoreAiAuditExecution row, AiRecovery recovery) {
            this.row = row; this.recovery = recovery;
        }
        public void bindConversation(String conversationId) {
            bindConversation(conversationId, null);
        }
        public void bindConversation(String conversationId, String datasetRef) {
            if (conversationId == null || conversationId.isBlank() || conversationId.length() > 100) return;
            lock.lock();
            try {
                if (row.getConversationId() == null && row.getFinishedAt() == null) {
                    row.setConversationId(conversationId);
                    row.setDatasetRef(datasetRef);
                }
            } finally { lock.unlock(); }
        }
        /** Bind the durable attempt clocks before the first exchange. No evidence is created here. */
        public void taskTimes(Long acceptedAt, Long claimedAt, Integer retentionDays) {
            if (retentionDays != null) row.setRetentionDays(retentionDays);
            row.setStartedAt(acceptedAt == null ? claimedAt : acceptedAt);
            row.setRunStartedAt(claimedAt);
        }
        public void acceptForeground(io.dataease.ai.engine.runtime.AiAdmission.Ticket ticket) {
            lock.lock();
            try {
                row.setStartedAt(ticket.acceptedAt()); // elapsed time includes admission wait
                if (ticket.startedAt() != 0) row.setRunStartedAt(ticket.startedAt());
                row.setDeadline(ticket.deadline());
                row.setStatus(ticket.startedAt() == 0 ? "QUEUED" : "RUNNING");
                requestId = AiDiagnosticRequest.currentId();
                // Direct runs without an editor are persisted by the dispatch writer or terminal callback.
                // Preserve the existing guarantee that their audit insert cannot block a counted send.
                if (ticket.startedAt() == 0 || requestId != null && row.getConversationId() != null) save(this, null);
            } finally { lock.unlock(); }
        }
        public void startForeground(io.dataease.ai.engine.runtime.AiAdmission.Ticket ticket) {
            lock.lock();
            try {
                if (!"QUEUED".equals(row.getStatus())) return;
                row.setStatus("RUNNING"); row.setRunStartedAt(ticket.startedAt()); row.setDeadline(ticket.deadline());
                save(this, null);
            } finally { lock.unlock(); }
        }
        public void acceptRequest() {
            lock.lock();
            try {
                requestId = AiDiagnosticRequest.currentId();
                // The submission can be looked up before the first model or tool starts.
                if (requestId != null && row.getConversationId() != null) save(this, null);
            } finally { lock.unlock(); }
        }
        public Exchange begin(String kind, String request, String secret) {
            return begin(kind, request, secret, null, null, null);
        }
        public Exchange beginModel(String request, String secret, Runnable dispatch) {
            return begin("MODEL", request, secret, Objects.requireNonNull(dispatch), null, null);
        }
        private void link(AiExecutionLink link) {
            row.setTaskId(bounded(row, link.taskId(), 100));
            row.setAttemptId(bounded(row, link.attemptId(), 100));
            row.setSourceAttemptId(bounded(row, link.sourceAttemptId(), 100));
            row.setAttemptNumber(link.attemptNumber());
        }
        private Exchange prepare(String request, String secret) {
            var entry = new CoreAiAuditEntry();
            var exchange = new Exchange(this, entry, secret);
            entry.setRequestBody(exchange.limit(exchange.clean(request)));
            return exchange;
        }
        private Exchange begin(String kind, String request, String secret, Runnable dispatch, String toolName, ModelCall call) {
            // A stopped request can finish while its model payload is still being redacted.
            var prepared = dispatch == null ? null : prepare(request, secret);
            lock.lock();
            try {
                var exchange = prepared != null ? prepared : prepare(request, secret != null ? secret : knownSecret);
                var entry = exchange.entry;
                entry.setId(IDUtils.snowID()); entry.setExecutionId(row.getId());
                if (dispatch != null) {
                    if (row.getFinishedAt() != null) throw AiErrors.error("cancelled");
                    dispatch.run();
                }
                var p = recovery == null ? null : recovery.progress();
                String step = p == null || p.stepId() == null ? UUID.randomUUID().toString() : p.stepId();
                entry.setStepId(step); entry.setKind(kind);
                entry.setToolName(bounded(row, toolName, 128));
                entry.setRecoveryReason(p == null ? null : p.reason());
                entry.setTechnicalRetries(p == null ? 0 : p.technicalRetries()); entry.setCorrections(p == null ? 0 : p.corrections());
                if (call == null) {
                    entry.setModelId(row.getModelId()); entry.setModelRevision(row.getModelRevision());
                    entry.setCredentialRevision(row.getCredentialRevision()); entry.setSettingRevision(row.getSettingRevision());
                    entry.setModelIdentifier(row.getModelIdentifier());
                } else {
                    var model = call.model();
                    if (row.getLastSequence() == 0) {
                        model(row, model, call.settingsRevision());
                    }
                    entry.setModelId(model.id()); entry.setModelRevision(model.revision());
                    entry.setCredentialRevision(model.credentialRevision()); entry.setSettingRevision(call.settingsRevision());
                    entry.setModelIdentifier(bounded(row, model.identifier(), 256));
                }
                entry.setStartedAt(System.currentTimeMillis()); entry.setStatus("RUNNING"); entry.setIncomplete(true);
                if (row.getStartedAt() == null) row.setStartedAt(entry.getStartedAt());
                entry.setSequence(row.getLastSequence() + 1); row.setLastSequence(entry.getSequence());
                entry.setPreviousEntryId(previous.put(step, entry.getId()));
                if (secret != null) knownSecret = secret;
                if (dispatch == null) save(this, entry);
                else {
                    // One writer per admitted HTTP call. Its transport worker joins it before releasing the exchange.
                    exchange.startedWrite = CompletableFuture.runAsync(() -> {
                        lock.lock();
                        try { save(this, entry); }
                        finally { lock.unlock(); }
                    }, task -> MODEL_START_WRITER.newThread(task).start());
                }
                return exchange;
            } finally { lock.unlock(); }
        }
        public <T> T tool(String callId, String name, Map<String, String> arguments, Supplier<T> work) {
            String payload;
            try { payload = json.writeValueAsString(Map.of("callId", callId, "name", name, "arguments", arguments)); }
            catch (IOException invalid) { payload = "{\"capture\":\"unavailable\"}"; }
            var exchange = begin("TOOL", payload, null, null, name, null); boolean success = false; String code = null;
            try {
                T result = work.get();
                String output = String.valueOf(result);
                exchange.entry.setValidationFailed(AiToolProtocol.invalidResult(output));
                exchange.output(output); success = true; return result;
            }
            catch (RuntimeException failure) { code = safeCode(failure); throw failure; }
            finally { exchange.finish(success, code); }
        }
        private void validationFailed(CoreAiAuditEntry entry) {
            lock.lock();
            try {
                if ("SUCCEEDED".equals(entry.getStatus())) save(this, entry, true);
            } finally { lock.unlock(); }
        }
        public void end(String status) {
            end(status, System.currentTimeMillis());
        }
        public void end(String status, String cancellationReason) {
            end(status, cancellationReason, null);
        }
        public void end(String status, String cancellationReason, String failureCode) {
            end(status, cancellationReason, failureCode, null);
        }
        public void end(String status, String cancellationReason, String failureCode, TaskDiagnostics details) {
            end(status, System.currentTimeMillis(), false, cancellationReason, failureCode, details);
        }
        public void end(String status, long finishedAt) {
            end(status, finishedAt, false, null, null, null);
        }
        public void end(String status, long finishedAt, String failureCode) {
            end(status, finishedAt, false, null, failureCode, null);
        }
        private void end(String status, long finishedAt, boolean evidenceOnly, String cancellationReason,
                         String failureCode, TaskDiagnostics details) {
            lock.lock();
            try {
                if (row.getFinishedAt() != null) return;
                knownSecret = null;
                row.setStatus(status); row.setFinishedAt(finishedAt);
                if ("CANCELLED".equals(status)
                        && ("USER_CANCELLED".equals(cancellationReason) || "SESSION_INVALIDATED".equals(cancellationReason))) {
                    row.setCancellationReason(cancellationReason);
                }
                boolean revoked = "CANCELLED".equals(status) && "SESSION_INVALIDATED".equals(cancellationReason)
                        && details != null && "AUTHORIZATION".equals(details.stage());
                if (("FAILED".equals(status) || revoked) && failureCode != null && failureCode.matches("[a-z][a-z0-9_]{0,63}")) {
                    row.setFailureCode(failureCode);
                    if (details != null) {
                        try { row.setTaskDiagnostics(json.writeValueAsString(details)); }
                        catch (com.fasterxml.jackson.core.JsonProcessingException ignored) { row.setIncomplete(true); }
                    }
                }
                row.setRetentionExpiresAt(finishedAt + TimeUnit.DAYS.toMillis(row.getRetentionDays()));
                if (!"COMPLETED".equals(status)) row.setIncomplete(true);
                if (!evidenceOnly || row.getLastSequence() > 0) save(this, null);
            } finally { lock.unlock(); }
        }
    }
    public final class Exchange {
        private final Session session;
        private final CoreAiAuditEntry entry;
        private CompletableFuture<Void> startedWrite;
        private String secret;
        private final ByteArrayOutputStream response = new ByteArrayOutputStream();
        private boolean truncated, redacted, ended;
        private Exchange(Session session, CoreAiAuditEntry entry, String secret) { this.session = session; this.entry = entry; this.secret = secret; }
        private String clean(String text) {
            if (text == null || secret == null || secret.isEmpty()) return text;
            if (text.contains(secret)) { text = text.replace(secret, "[SYSTEM_SECRET_REDACTED]"); redacted = true; }
            var nodes = new ArrayList<com.fasterxml.jackson.databind.JsonNode>();
            var originals = new ArrayList<String>();
            boolean framed = text.stripLeading().startsWith("data:") || text.contains("\ndata:");
            try {
                if (framed) {
                    for (String frame : text.replace("\r\n", "\n").replace('\r', '\n').split("\n\n", -1)) {
                        var data = new StringBuilder();
                        for (String line : frame.split("\n")) if (line.startsWith("data:")) { if (!data.isEmpty()) data.append('\n'); data.append(line.substring(5).stripLeading()); }
                        originals.add(frame);
                        nodes.add(data.isEmpty() || "[DONE]".contentEquals(data) ? null : json.readTree(data.toString()));
                    }
                } else { nodes.add(json.readTree(text)); originals.add(text); }
                var streams = new HashMap<String, List<TextPart>>();
                for (var node : nodes) if (node != null) textParts(node, "", streams, secret, () -> redacted = true);
                for (var parts : streams.values()) {
                    var combined = new StringBuilder(); for (var part : parts) combined.append(part.text());
                    var masked = new java.util.BitSet(combined.length());
                    for (int at = combined.indexOf(secret); at >= 0; at = combined.indexOf(secret, at + secret.length())) masked.set(at, at + secret.length());
                    if (masked.isEmpty()) continue;
                    redacted = true; int offset = 0;
                    for (var part : parts) {
                        var value = new StringBuilder(); boolean replacing = false;
                        for (int index = 0; index < part.text().length(); index++) {
                            boolean hide = masked.get(offset + index);
                            if (hide && !replacing) value.append("[SYSTEM_SECRET_REDACTED]");
                            if (!hide) value.append(part.text().charAt(index));
                            replacing = hide;
                        }
                        part.replace().accept(value.toString()); offset += part.text().length();
                    }
                }
                if (!redacted) return text;
                if (!framed) return nodes.get(0).toString();
                var safe = new StringBuilder();
                for (int index = 0; index < nodes.size(); index++) {
                    safe.append(nodes.get(index) == null ? originals.get(index) : "data: " + nodes.get(index)).append("\n\n");
                    if (safe.length() > MAX_BODY) { truncated = true; return safe.substring(0, MAX_BODY); }
                }
                return safe.toString();
            } catch (IOException | RuntimeException malformed) {
                // Malformed/partial output is retained only when it cannot encode the known credential.
                String decoded = text;
                var matcher = java.util.regex.Pattern.compile("\\\\u([0-9a-fA-F]{4})").matcher(text);
                var normalized = new StringBuilder();
                while (matcher.find()) matcher.appendReplacement(normalized, java.util.regex.Matcher.quoteReplacement(String.valueOf((char) Integer.parseInt(matcher.group(1), 16))));
                matcher.appendTail(normalized); decoded = normalized.toString();
                if (decoded.contains(secret)) { redacted = true; return "[SYSTEM_SECRET_REDACTED_PARTIAL_PAYLOAD]"; }
                return text;
            }
        }
        public synchronized void markTruncated() {
            truncated = true;
        }
        private synchronized void bytes(byte[] bytes, int offset, int length) {
            int amount = Math.min(length, MAX_BODY - response.size());
            if (amount > 0) response.write(bytes, offset, amount);
            if (amount < length) truncated = true;
        }
        public InputStream capture(InputStream input) {
            return new FilterInputStream(input) {
                @Override public int read() throws IOException { int value = in.read(); if (value >= 0) bytes(new byte[]{(byte) value}, 0, 1); return value; }
                @Override public int read(byte[] bytes, int offset, int length) throws IOException { int count = in.read(bytes, offset, length); if (count > 0) Exchange.this.bytes(bytes, offset, count); return count; }
            };
        }
        private String limit(String text) {
            if (text == null || text.length() <= MAX_BODY) return text;
            truncated = true;
            int end = Character.isHighSurrogate(text.charAt(MAX_BODY - 1)) ? MAX_BODY - 1 : MAX_BODY;
            return text.substring(0, end);
        }
        public void output(String text) {
            byte[] bytes = limit(text).getBytes(StandardCharsets.UTF_8); bytes(bytes, 0, bytes.length);
        }
        public void finish(boolean success, String code) {
            if (startedWrite != null) startedWrite.join();
            session.lock.lock();
            try {
                synchronized (this) {
                    if (ended) return; ended = true;
                    String body = limit(clean(response.toString(StandardCharsets.UTF_8))); response.reset(); secret = null;
                    entry.setResponseBody(body); entry.setFinishedAt(System.currentTimeMillis());
                    entry.setCaptureTruncated(truncated);
                    if ("MODEL".equals(entry.getKind())) entry.setUsageJson(usage(body));
                    entry.setStatus(success ? "SUCCEEDED" : "cancelled".equals(code) ? "CANCELLED" : "FAILED"); entry.setErrorCode(code);
                    entry.setIncomplete(!success || truncated || redacted);
                }
                if (Boolean.TRUE.equals(entry.getIncomplete())) session.row.setIncomplete(true);
                save(session, entry);
                // Captured bodies have a single bounded owner and are discarded after the persistence boundary.
                entry.setRequestBody(null); entry.setResponseBody(null);
            } finally { session.lock.unlock(); }
        }
    }
    private record TextPart(String text, java.util.function.Consumer<String> replace) { }
    private void textParts(com.fasterxml.jackson.databind.JsonNode node, String path, Map<String, List<TextPart>> streams, String secret, Runnable redaction) {
        if (node.isObject()) {
            var object = (com.fasterxml.jackson.databind.node.ObjectNode) node;
            List.copyOf(object.properties()).forEach(field -> {
                String original = field.getKey();
                String key = original.replace(secret, "[SYSTEM_SECRET_REDACTED]");
                if (!key.equals(original)) { object.remove(original); object.set(key, field.getValue()); redaction.run(); }
                String nested = path + "/" + key.replace("~", "~0").replace("/", "~1");
                if (field.getValue().isTextual()) streams.computeIfAbsent(nested, ignored -> new ArrayList<>()).add(new TextPart(field.getValue().asText(), value -> object.put(key, value)));
                else textParts(field.getValue(), nested, streams, secret, redaction);
            });
        } else if (node.isArray()) {
            var array = (com.fasterxml.jackson.databind.node.ArrayNode) node;
            for (int index = 0; index < array.size(); index++) {
                final int position = index; String nested = path + "/" + index;
                if (array.get(index).isTextual()) streams.computeIfAbsent(nested, ignored -> new ArrayList<>()).add(new TextPart(array.get(index).asText(), value -> array.set(position, com.fasterxml.jackson.databind.node.TextNode.valueOf(value))));
                else textParts(array.get(index), nested, streams, secret, redaction);
            }
        }
    }
    private String usage(String body) {
        if (body == null || body.isEmpty()) return null;
        var usage = new AiModelUsage.ProviderReport();
        var details = json.createObjectNode();
        if (body.stripLeading().startsWith("{")) {
            captureUsage(usage, details, body);
        } else {
            var data = new StringBuilder();
            for (String line : body.split("\\r\\n|\\r|\\n")) {
                if (line.startsWith("data:")) {
                    if (!data.isEmpty()) data.append('\n');
                    data.append(line.substring(5).stripLeading());
                } else if (line.isEmpty() && !data.isEmpty()) {
                    captureUsage(usage, details, data.toString());
                    data.setLength(0);
                }
            }
            if (!data.isEmpty()) captureUsage(usage, details, data.toString());
        }
        if (details.isEmpty()) return null;
        // Keep provider details from the cleaned response. Valid counts survive later null frames.
        var counts = usage.json();
        details.setAll(counts);
        String encoded = details.toString();
        if (encoded.length() <= 4000) return encoded;
        String compact = counts.toString();
        return !counts.isEmpty() && compact.length() <= 4000 ? compact : null;
    }
    private void captureUsage(AiModelUsage.ProviderReport usage, ObjectNode details, String body) {
        try {
            var root = json.readTree(body);
            if (root != null && root.get("usage") instanceof ObjectNode report) {
                usage.capture(report);
                mergeUsage(details, report);
            }
        } catch (IOException ignored) {
            // Invalid frames do not erase valid counts from other frames.
        }
    }
    private static void mergeUsage(ObjectNode target, ObjectNode report) {
        for (var field : report.properties()) {
            var previous = target.get(field.getKey());
            if (previous instanceof ObjectNode nested && field.getValue() instanceof ObjectNode update) {
                mergeUsage(nested, update);
            } else if (previous == null || !field.getValue().isNull()) {
                target.set(field.getKey(), field.getValue());
            }
        }
    }
    private static String safeCode(Throwable failure) {
        return failure instanceof AiErrors.Failure known ? known.safeCode() : "upstream_failed";
    }
    private void save(Session session, CoreAiAuditEntry entry) {
        save(session, entry, false);
    }
    private void save(Session session, CoreAiAuditEntry entry, boolean flagValidationFailure) {
        var link = session.recovery == null ? null : session.recovery.link();
        if (link != null) session.link(link);
        var result = write(session.row, entry, session.requestId, flagValidationFailure);
        if (result != Write.FAILED) {
            if (result == Write.RECORDED) session.recorded = true;
            session.requestId = null;
            synchronized (gaps) { gaps.remove(session.row.getId()); }
            return;
        }
        session.row.setIncomplete(true); session.row.setGapCount(session.row.getGapCount() + 1);
        synchronized (gaps) {
            if (gaps.containsKey(session.row.getId()) || gaps.size() < 256) gaps.put(session.row.getId(), new Gap(copy(session.row), session.requestId));
            else droppedGapMarkers.incrementAndGet();
        }
        LOG.warn("AI audit gap execution={} count={} pending={} dropped={}", session.row.getId(), session.row.getGapCount(), pendingGapCount(), droppedGapMarkers.get());
    }
    private CoreAiAuditExecution copy(CoreAiAuditExecution row) { return json.convertValue(row, CoreAiAuditExecution.class); }
    private enum Write { RECORDED, SKIPPED, FAILED }
    private Write write(CoreAiAuditExecution snapshot, CoreAiAuditEntry entry, String requestId, boolean flagValidationFailure) {
        // Separate transactions prevent an audit outage from poisoning any suspended task/result transaction.
        boolean interrupted = Thread.interrupted();
        try {
            for (int attempt = 0; attempt < 2; attempt++) try {
                return tx.execute(status -> {
                    var current = em.find(CoreAiAuditExecution.class, snapshot.getId(), jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
                    if (em.find(CoreAiAuditRetired.class, snapshot.getId()) != null || expired(current) || expired(snapshot)) return Write.SKIPPED;
                    var row = copy(snapshot);
                    CoreAiAuditEntry existing = entry == null ? null : em.find(CoreAiAuditEntry.class, entry.getId());
                    if (flagValidationFailure && (existing == null || !"SUCCEEDED".equals(existing.getStatus())
                            || current != null && current.getRecoveredAt() != null)) return Write.SKIPPED;
                    // A recovered execution cannot acquire new steps or change recorded transport evidence.
                    if (entry != null && current != null && current.getRecoveredAt() != null && existing == null) return Write.SKIPPED;
                    if (entry != null) {
                        int sequence = existing != null ? existing.getSequence() : (current == null ? 0 : current.getLastSequence()) + 1;
                        entry.setSequence(sequence); snapshot.setLastSequence(Math.max(snapshot.getLastSequence(), sequence)); row.setLastSequence(snapshot.getLastSequence());
                    }
                    if (current != null) {
                        if ((current.getAttemptId() != null || row.getAttemptId() != null && "background-assistance".equals(row.getFeature()))
                                && (!Objects.equals(current.getTaskId(), row.getTaskId())
                                || !Objects.equals(current.getAttemptId(), row.getAttemptId())
                                || !Objects.equals(current.getActorId(), row.getActorId())
                                || !Objects.equals(current.getOrganizationId(), row.getOrganizationId())
                                || !Objects.equals(current.getProxyOrganizationId(), row.getProxyOrganizationId())
                                || !Objects.equals(current.getDeploymentMode(), row.getDeploymentMode()))) return Write.SKIPPED;
                        if (current.getTaskDiagnostics() != null) row.setTaskDiagnostics(current.getTaskDiagnostics());
                        if (current.getConversationId() != null) row.setConversationId(current.getConversationId());
                        if (!"QUEUED".equals(current.getStatus())) row.setDeadline(current.getDeadline());
                        row.setRetentionDays(current.getRetentionDays());
                        if (current.getRunStartedAt() != null) {
                            row.setRunStartedAt(current.getRunStartedAt());
                            if ("QUEUED".equals(row.getStatus())) row.setStatus(current.getStatus());
                        }
                        row.setRecoveredAt(current.getRecoveredAt());
                        row.setIncomplete(Boolean.TRUE.equals(current.getIncomplete()) || Boolean.TRUE.equals(row.getIncomplete()));
                        row.setGapCount(Math.max(current.getGapCount(), row.getGapCount()));
                        row.setLastSequence(Math.max(current.getLastSequence(), row.getLastSequence()));
                        if (current.getFinishedAt() != null && ("background-assistance".equals(current.getFeature()) && current.getAttemptId() != null
                                || current.getRecoveredAt() != null || row.getFinishedAt() == null
                                || current.getFinishedAt() > row.getFinishedAt()
                                || current.getFinishedAt().equals(row.getFinishedAt())
                                        && (current.getCancellationReason() != null || current.getFailureCode() != null))) {
                            row.setFinishedAt(current.getFinishedAt()); row.setRetentionExpiresAt(current.getRetentionExpiresAt()); row.setStatus(current.getStatus());
                            row.setCancellationReason(current.getCancellationReason());
                            row.setFailureCode(current.getFailureCode());
                        } else if (row.getFinishedAt() != null && current.getRetentionDays() != null)
                            row.setRetentionExpiresAt(row.getFinishedAt() + TimeUnit.DAYS.toMillis(current.getRetentionDays()));
                        if (current.getRecoveredAt() != null) row.setLastSequence(current.getLastSequence());
                    }
                    em.merge(row);
                    if (requestId != null) persistRequest(requestId, row.getId(), null, null);
                    if (flagValidationFailure) {
                        existing.setValidationFailed(true);
                    } else if (entry != null && (existing == null || existing.getFinishedAt() == null)) {
                        em.merge(entry);
                    }
                    em.flush();
                    return Write.RECORDED;
                });
            } catch (RuntimeException unavailable) { /* No body, credential, URL or upstream exception enters ordinary logs. */ }
            return Write.FAILED;
        } finally { if (interrupted) Thread.currentThread().interrupt(); }
    }
    private boolean expired(CoreAiAuditExecution row) {
        return row != null && row.getFinishedAt() != null && row.getRetentionExpiresAt() != null && row.getRetentionExpiresAt() <= System.currentTimeMillis();
    }
    public int pendingGapCount() { synchronized (gaps) { return gaps.size(); } }
    public long droppedGapMarkerCount() { return droppedGapMarkers.get(); }
    private void repairGaps() {
        List<Gap> pending; synchronized (gaps) { pending = List.copyOf(gaps.values()); }
        for (var gap : pending) {
            if (write(gap.execution(), null, gap.requestId(), false) != Write.FAILED) {
                synchronized (gaps) { gaps.remove(gap.execution().getId(), gap); }
            }
        }
    }
    public Page list(Search search) {
        var identity = access.capture();
        // Rebuild the whole page once if any contributing record expired during the read.
        for (int attempt = 0; attempt < 2; attempt++) {
            var visible = tx.execute(status -> query.list(identity, search));
            tx.executeWithoutResult(status -> {
                var allowed = access.auditOrganizations(identity, visible.organizations());
                if (!allowed.containsAll(visible.organizations())) throw AiErrors.error("forbidden");
            });
            if (System.currentTimeMillis() < visible.nextExpiry()) return visible.page();
        }
        throw AiErrors.error("conflict");
    }

    public List<Summary> lookup(String number) {
        if (number == null || number.isBlank() || number.length() > 100) return List.of();
        try {
            var identity = access.capture();
            access.audit(identity, identity.organization());
            return tx.execute(status -> {
                var results = new ArrayList<Summary>();
                // Retries returned by a single lookup usually refer to the same editor resources.
                var sources = new HashMap<String, Resource>();
                var datasets = new HashMap<String, Resource>();
                for (var row : diagnosticExecutions(number)) {
                    if (expired(row)) continue;
                    try {
                        access.audit(identity, row.getOrganizationId());
                        var result = query.namedSummary(identity, row, sources, datasets);
                        access.audit(identity, row.getOrganizationId());
                        if (!expired(row)) results.add(result);
                    } catch (AiErrors.Failure denied) {
                        if (!"forbidden".equals(denied.safeCode())) throw denied;
                    }
                }
                access.audit(identity, identity.organization());
                return List.copyOf(results);
            });
        } catch (AiErrors.Failure denied) {
            if (!"forbidden".equals(denied.safeCode())) throw denied;
            return List.of();
        }
    }

    private List<CoreAiAuditExecution> diagnosticExecutions(String number) {
        var exact = executions(number);
        if (!exact.isEmpty()) return exact;
        if (number.matches("[1-9][0-9]{0,18}")) return taskExecutions(number);
        if (number.matches("[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}")) {
            return em.createQuery("select e from CoreAiAuditExecution e where e.taskId=:task and e.attemptId is not null "
                            + "order by e.attemptNumber desc, e.startedAt desc, e.id desc", CoreAiAuditExecution.class)
                    .setParameter("task", number).getResultList();
        }
        if (!number.matches("[0-9a-f]{32}")) return List.of();
        var request = em.find(CoreAiAuditRequest.class, number);
        if (request == null) return List.of();
        if (request.getExecutionId() != null) return executions(request.getExecutionId());
        return em.createQuery("select e from CoreAiAuditExecution e where e.taskId=:task and e.attemptId=:attempt "
                        + "order by e.startedAt desc, e.id desc", CoreAiAuditExecution.class)
                .setParameter("task", request.getTaskId()).setParameter("attempt", request.getAttemptId()).getResultList()
                .stream().filter(row -> request.getTaskId().equals(row.getTaskId())
                        && request.getAttemptId().equals(row.getAttemptId())).toList();
    }

    private List<CoreAiAuditExecution> taskExecutions(String number) {
        long id;
        try { id = Long.parseLong(number); }
        catch (NumberFormatException invalid) { return List.of(); }
        return em.createQuery("select e from CoreAiTaskAttempt a, CoreAiAuditExecution e "
                        + "where a.taskId=:id and a.executionId=e.id and e.taskId=:number and e.attemptId=str(a.id) "
                        + "order by a.attemptNumber desc, a.id desc", CoreAiAuditExecution.class)
                .setParameter("id", id).setParameter("number", number).getResultList();
    }

    private List<CoreAiAuditExecution> executions(String executionId) {
        return em.createQuery("select e from CoreAiAuditExecution e where e.id=:id", CoreAiAuditExecution.class)
                .setParameter("id", executionId).getResultList().stream()
                .filter(row -> executionId.equals(row.getId())).toList();
    }

    public void syncTask(long attemptId) {
        tx.executeWithoutResult(status -> tasks.sync(attemptId, false));
    }

    /** Record a verified replay or durably accepted background attempt. No HTTP-supplied ID is trusted. */
    public void recordRequest(String executionId, String taskId, String attemptId) {
        String requestId = AiDiagnosticRequest.currentId();
        if (requestId == null) return;
        try {
            tx.executeWithoutResult(status -> {
                if (executionId != null) {
                    var row = em.find(CoreAiAuditExecution.class, executionId, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
                    if (expired(row) || em.find(CoreAiAuditRetired.class, executionId) != null) return;
                } else if (attemptId == null) {
                    // A submission replay can project the latest attempt; its original receipt remains the first.
                    var first = em.createQuery("select a.id from CoreAiTaskAttempt a where str(a.taskId)=:task and a.attemptNumber=1", Long.class)
                            .setParameter("task", taskId).setMaxResults(1).getResultList();
                    if (first.isEmpty()) return;
                    persistRequest(requestId, null, taskId, first.getFirst().toString());
                    return;
                }
                persistRequest(requestId, executionId, taskId, attemptId);
            });
        } catch (RuntimeException unavailable) {
            LOG.warn("AI audit request association unavailable");
        }
    }

    /** A refusal shares the audit scope and expiry, but has no execution, task, steps or resource. */
    public AiErrors.Refusal recordRejection(AiAccess.Identity owner, String feature, String stage, String code,
                                            String submission, String receiptKey) {
        String requestId = AiDiagnosticRequest.currentId();
        if (requestId == null || owner == null || owner.actor() == null) return null;
        try {
            if (!owner.equals(access.capture())) return null;
            return tx.execute(status -> {
                if (submission != null) {
                    // Serialize the refusal with the existing acceptance transaction, including
                    // a duplicate arriving on another node or a failed read after acceptance.
                    em.find(CoreAiTaskSchedule.class, 1L, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
                    if (!em.createQuery("select t.id from CoreAiTask t where t.submissionHash=:hash", Long.class)
                            .setParameter("hash", submission).setMaxResults(1).getResultList().isEmpty()) return null;
                    var previous = submissionRefusal(receiptKey);
                    if (previous != null) return previous;
                    persistRequest(receiptKey, requestId, null, null);
                }
                var settings = em.find(CoreAiSetting.class, 1L);
                int days = settings == null || settings.getAuditRetentionDays() == null ? 30 : settings.getAuditRetentionDays();
                long now = System.currentTimeMillis();
                var row = new CoreAiAuditExecution();
                row.setId(requestId);
                row.setFeature(feature);
                row.setActorId(owner.actor());
                row.setOrganizationId(owner.organization());
                row.setProxyOrganizationId(owner.proxy());
                row.setDeploymentMode(owner.deployment().mode().name());
                row.setStartedAt(now);
                row.setFinishedAt(now);
                row.setStatus("REJECTED");
                row.setFailureCode(code);
                row.setTaskDiagnostics(json.createObjectNode().put("stage", stage).toString());
                row.setRetentionDays(days);
                row.setRetentionExpiresAt(now + TimeUnit.DAYS.toMillis(days));
                row.setIncomplete(false);
                row.setGapCount(0L);
                row.setLastSequence(0);
                em.persist(row);
                return new AiErrors.Refusal(code, requestId);
            });
        } catch (RuntimeException unavailable) {
            LOG.warn("AI request refusal audit unavailable");
            return new AiErrors.Refusal(code, null);
        }
    }

    public AiErrors.Refusal submissionRefusal(String receiptKey) {
        var link = em.find(CoreAiAuditRequest.class, receiptKey);
        if (link == null || link.getExecutionId() == null) return null;
        var row = em.find(CoreAiAuditExecution.class, link.getExecutionId());
        if (row == null || expired(row) || !"REJECTED".equals(row.getStatus())) return null;
        return new AiErrors.Refusal(row.getFailureCode(), row.getId());
    }

    /** Uses the retained execution to distinguish a known invalidation from a generic progress denial. */
    public boolean wasConversationInvalidated(String sessionId, String executionId) {
        if (sessionId == null || executionId == null || executionId.length() > 100) return false;
        try {
            var identity = access.capture();
            return Boolean.TRUE.equals(tx.execute(status -> {
                var accepted = em.find(CoreAiAuditExecution.class, executionId);
                return accepted != null && executionId.equals(accepted.getId()) && !expired(accepted)
                        && "CANCELLED".equals(accepted.getStatus())
                        && "SESSION_INVALIDATED".equals(accepted.getCancellationReason())
                        && sessionId.equals(accepted.getConversationId())
                        && Objects.equals(identity.actor(), accepted.getActorId())
                        && Objects.equals(identity.organization(), accepted.getOrganizationId())
                        && Objects.equals(identity.proxy(), accepted.getProxyOrganizationId())
                        && Objects.equals(identity.deployment().mode().name(), accepted.getDeploymentMode());
            }));
        } catch (AiErrors.Failure denied) {
            return false;
        } catch (RuntimeException unavailable) {
            LOG.warn("AI conversation invalidation lookup unavailable");
            return false;
        }
    }

    private void persistRequest(String requestId, String executionId, String taskId, String attemptId) {
        if (em.find(CoreAiAuditRequest.class, requestId) != null) return;
        var link = new CoreAiAuditRequest();
        link.setId(requestId);
        link.setExecutionId(executionId);
        link.setTaskId(taskId);
        link.setAttemptId(attemptId);
        link.setCreatedAt(System.currentTimeMillis());
        em.persist(link);
    }

    public Summary summary(String executionId) {
        var identity = access.capture();
        return withExecution(identity, executionId, row -> query.namedSummary(identity, row, new HashMap<>(), new HashMap<>()));
    }

    public EntryPage entries(String executionId, EntrySearch search) {
        return withExecution(executionId, row -> evidence.entries(row, search));
    }

    public EntryEvidence evidence(String executionId, long entryId) {
        return withExecution(executionId, row -> evidence.evidence(row.getId(), entryId));
    }

    public Detail get(String executionId) {
        return withExecution(executionId, row -> {
            var entries = em.createQuery("select e from CoreAiAuditEntry e where e.executionId=:execution order by e.sequence", CoreAiAuditEntry.class)
                    .setParameter("execution", executionId).setMaxResults(100).getResultList().stream()
                    .map(e -> new Entry(e.getId(), e.getSequence(), e.getStepId(), e.getPreviousEntryId(), e.getKind(), e.getTechnicalRetries(), e.getCorrections(),
                            e.getRequestBody(), e.getResponseBody(), e.getUsageJson(), e.getStartedAt(), e.getFinishedAt(), e.getStatus(), e.getErrorCode(), e.getIncomplete(), e.getModelId(), e.getModelRevision(), e.getCredentialRevision(), e.getSettingRevision(), e.getModelIdentifier())).toList();
            return new Detail(row.getId(), row.getTaskId(), row.getAttemptId(), row.getSourceAttemptId(), row.getAttemptNumber(), row.getActorId(), row.getOrganizationId(),
                    row.getProxyOrganizationId(), row.getFeature(), row.getResourceReference(), row.getDeploymentMode(), row.getModelId(), row.getModelRevision(), row.getCredentialRevision(),
                    row.getSettingRevision(), row.getModelIdentifier(), row.getStartedAt(), row.getFinishedAt(), row.getRetentionExpiresAt(), row.getStatus(), row.getIncomplete(), row.getGapCount(), row.getLastSequence(), entries.size() < row.getLastSequence(), entries);
        });
    }

    private <T> T withExecution(String executionId, Function<CoreAiAuditExecution, T> read) {
        return withExecution(access.capture(), executionId, read);
    }

    private <T> T withExecution(AiAccess.Identity identity, String executionId, Function<CoreAiAuditExecution, T> read) {
        access.verify(identity, false);
        if (executionId == null || executionId.length() > 100) throw AiErrors.error("invalid");
        return tx.execute(status -> {
            var row = em.find(CoreAiAuditExecution.class, executionId);
            // The authorization target is always persisted execution scope.
            access.audit(identity, row == null ? null : row.getOrganizationId());
            if (row == null || expired(row)) throw AiErrors.error("forbidden");
            T result = read.apply(row);
            access.audit(identity, row.getOrganizationId());
            if (expired(row)) throw AiErrors.error("forbidden");
            return result;
        });
    }
    @PreDestroy public void close() { repair.shutdownNow(); }
}

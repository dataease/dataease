package io.dataease.ai.engine.task;

import io.dataease.ai.audit.AiAuditManage;
import io.dataease.ai.audit.AiTaskAudit;
import io.dataease.ai.dao.entity.*;
import io.dataease.ai.engine.conversation.AiConversationManage;
import io.dataease.ai.engine.conversation.AiConversationScene;
import io.dataease.ai.engine.runtime.AiRecovery;
import io.dataease.ai.engine.runtime.AiRuntimeManage;
import io.dataease.ai.engine.runtime.AiToolConversationFeature;
import io.dataease.ai.engine.runtime.AiToolProtocol;
import io.dataease.ai.security.identity.AiAccess;
import io.dataease.ai.security.identity.AiIdentityScope;
import io.dataease.ai.support.AiErrors;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.api.ai.audit.AiAuditApi.FailedItem;
import io.dataease.api.ai.audit.AiAuditApi.TaskDiagnostics;
import io.dataease.api.ai.config.AiConfigDtos;
import io.dataease.api.ai.runtime.*;
import io.dataease.api.ai.conversation.AiConversationDtos.Tool;
import io.dataease.api.ai.conversation.AiConversationDtos.Result;
import jakarta.annotation.PreDestroy;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import io.dataease.api.ai.task.AiTaskDtos.*;
import io.dataease.utils.IDUtils;
import io.dataease.utils.LogUtil;
import jakarta.persistence.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.request.RequestContextHolder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.stream.Collectors;

/** Durable owner of independent background assistance. All database transactions are short. */
@Component
public class AiTaskManage implements AiToolConversationFeature {
    public static final long DELIVERY_MILLIS = TimeUnit.DAYS.toMillis(7);
    private static final long NODE_LEASE_MILLIS = 15000;
    private static final long IDLE_POLL_MILLIS = 1500;
    private static final long ACTIVE_POLL_MILLIS = 250;
    // Periodic resource authorization may read metadata/configuration. Keep it off the
    // fast dispatch cadence; model/tool/result boundaries still perform fresh checks.
    private static final long RUNNING_MONITOR_MILLIS = 1000;
    private volatile String nodeId;
    // Serialize claim/registration with shutdown. Heartbeat I/O must not wait for a claim lock.
    private final Object leaseLock = new Object();
    private volatile String claimingLease;
    private final AtomicBoolean started = new AtomicBoolean();
    private volatile boolean stopped;
    private final ScheduledExecutorService heartbeat = Executors.newSingleThreadScheduledExecutor(r -> daemon(r, "de-ai-task-heartbeat"));
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> daemon(r, "de-ai-task-dispatch"));
    private final ScheduledExecutorService monitor = Executors.newSingleThreadScheduledExecutor(r -> daemon(r, "de-ai-task-monitor"));
    // A slow initial resource read must not hold the dispatcher or prevent another claim.
    private final ExecutorService workers = taskWorkers();
    private static ExecutorService taskWorkers() {
        int limit = AiConfigDtos.MAX_RUNNING_PER_CATEGORY;
        var pool = new ThreadPoolExecutor(limit, limit, 60, TimeUnit.SECONDS, new ArrayBlockingQueue<>(limit),
                work -> daemon(work, "de-ai-business-task"));
        pool.allowCoreThreadTimeOut(true);
        return pool;
    }
    private final Semaphore wakeup = new Semaphore(0);
    private long nextPolicyCheck;
    private long nextMaintenance;
    // Native SDK tasks have no persisted task attempt. Each owns a renewable lease in the
    // same store as dispatcher nodes, under a separate key prefix; slots are never revived.
    private final Map<String, Long> sdkDeadlines = new ConcurrentHashMap<>();
    private final Map<Long, Run> running = new ConcurrentHashMap<>();
    private record Work(Long taskId, Long attemptId, String nodeId, String fence, AiAccess.Identity owner, Submit input,
                        AiConversationScene.Context context, long deadline, AiAuditManage.TaskAttempt businessAudit) { }
    private static final class Run {
        final Work work;
        volatile Preview preview;
        volatile AiRuntimeManage.StreamHandle stream;
        Thread businessThread;
        final StringBuilder text = new StringBuilder();
        final List<AiToolProtocol.Message> transcript = new ArrayList<>();
        final List<Tool> tools = new ArrayList<>();
        final Set<String> ids = new HashSet<>(), requests = new HashSet<>();
        final Set<String> invalidRequests = new HashSet<>();
        volatile String failureCode;
        volatile String failureStackTrace;
        volatile String stage = "PREPARE";
        volatile List<FailedItem> failedItems = List.of();
        volatile boolean hasBatchProgress;
        volatile java.util.function.Supplier<AiBusinessTaskScene.BatchProgress> itemTimeout;
        Throwable lastItemFailure;
        volatile TaskDiagnostics pendingDiagnostics;
        volatile boolean unsafeToolInFlight;
        String recoverySource = "LEGACY";
        int maxModelRequests = 12; // Legacy accepted attempts predate configurable request counts.
        Run(Work work) { this.work = work; }
    }
    private static Thread daemon(Runnable work, String name) { var thread = new Thread(work, name); thread.setDaemon(true); return thread; }
    private final EntityManager em;
    private final TransactionTemplate tx;
    private final Map<String, AiConversationScene> scenes;
    private final ObjectProvider<AiRuntimeManage> runtime;
    private final AiAccess access;
    private final ObjectMapper json;
    private final ObjectProvider<AiConversationManage> conversations;
    public AiTaskManage(EntityManager em, PlatformTransactionManager manager, ObjectProvider<AiConversationScene> scenes,
                        ObjectProvider<AiRuntimeManage> runtime, AiAccess access, ObjectMapper json) {
        this(em, manager, scenes, runtime, access, json, null);
    }
    @org.springframework.beans.factory.annotation.Autowired
    public AiTaskManage(EntityManager em, PlatformTransactionManager manager, ObjectProvider<AiConversationScene> scenes,
                        ObjectProvider<AiRuntimeManage> runtime, AiAccess access, ObjectMapper json, ObjectProvider<AiConversationManage> conversations) {
        this.conversations = conversations;
        this.em = em; tx = new TransactionTemplate(manager); this.runtime = runtime; this.access = access; this.json = json;
        this.scenes = scenes.stream().collect(Collectors.toUnmodifiableMap(AiConversationScene::code, scene -> scene));
    }
    public Task submit(Submit request) {
        if (request != null && request.scene() != null && scenes.get(request.scene()) instanceof AiBusinessTaskScene) throw AiErrors.unsupported("operation_unavailable");
        return submit(request, identity());
    }

    private record BusinessFailure(String summary, String stackTrace) { }
    public record BusinessStatus(String id, String status, String summary, String errorCode, boolean owned,
                                 String diagnosticId, Long refreshAt) { }

    public record Preview(String id, long revision, String summary, String preview,
                          List<io.dataease.api.ds.DatasourceMetadataAiApi.TableProgress> tables) {}

    @org.springframework.beans.factory.annotation.Autowired
    private ObjectProvider<io.dataease.websocket.WsService> sockets;

    private void notifyMetadata(Run run, Object event) {
        if (sockets == null) return;
        try {
            sockets.ifAvailable(socket -> socket.releaseMessage(new io.dataease.websocket.WsMessage<>(
                    run.work.owner().actor(), "/metadata-ai", event)));
        } catch (RuntimeException unavailable) {
            // Status reads recover missed notifications.
        }
    }

    public Preview businessPreview(BusinessStatus status) {
        if (!status.owned() || !"RUNNING".equals(status.status())) return null;
        for (Run run : running.values()) {
            if (run.work.taskId().toString().equals(status.id())) return run.preview;
        }
        return null;
    }

    public BusinessStatus submitBusiness(String code, String resourceId, List<String> tables) {
        return submitBusiness(code, resourceId, tables, null);
    }

    private Submit businessInput(AiBusinessTaskScene scene, String resourceId, String key, List<String> tables) {
        return new Submit(key, scene.capability(), scene.code(), resourceId, scene.code(), null, scene.code(), null, tables);
    }

    // Distinct from the hexadecimal request IDs accepted by public audit lookup.
    // The link and its refusal expire together and retain no resource or table names.
    private String receiptKey(String submission, String fingerprint) {
        return "s" + hash(submission + ":" + fingerprint).substring(0, 31);
    }

    public BusinessStatus lookupBusiness(String code, String resourceId, String submissionKey, List<String> tables) {
        var scene = businessScene(code);
        var owner = access.capture();
        return authorized(owner, () -> {
            scene.authorizeResource(resourceId);
            if (!key(submissionKey)) throw AiErrors.error("invalid");
            var submission = hash(AiAccess.binding(owner) + ":" + submissionKey);
            var fingerprint = fingerprint(businessInput(scene, resourceId, submissionKey, tables));
            var task = bySubmission(submission);
            if (task == null) {
                runtime.getObject().checkSubmissionRefusal(receiptKey(submission, fingerprint));
                return null;
            }
            if (!fingerprint.equals(task.getInputHash())) return null;
            return businessResult(scene, resourceId, task, owner, false);
        });
    }

    public BusinessStatus submitBusiness(String code, String resourceId, List<String> tables, String submissionKey) {
        var scene = businessScene(code);
        if (RequestContextHolder.getRequestAttributes() == null) throw AiErrors.error("forbidden");
        var owner = access.capture();
        String key = submissionKey == null ? UUID.randomUUID().toString() : submissionKey;
        var input = businessInput(scene, resourceId, key, tables);
        Task task;
        try {
            runtime.getObject().verifyUsage(owner);
            if (submissionKey == null) {
                var current = businessStatus(scene, resourceId, null, owner, false);
                if (current != null) return current;
            }
            task = submit(input, owner);
        } catch (AiErrors.Failure rejected) {
            var failure = AiErrors.usageFailure(rejected);
            if (submissionKey == null && "task_resource_busy".equals(failure.safeCode())) {
                var occupied = businessStatus(scene, resourceId, null, owner, false);
                if (occupied != null) return occupied;
            }
            String reason = failure.admissionCode();
            if (reason != null && key(key) && (failure.getErrorData() == null || "task_resource_busy".equals(reason))) {
                String submission = hash(AiAccess.binding(owner) + ":" + key);
                if (bySubmission(submission) == null) {
                    var refusal = runtime.getObject().reject(owner, code, "SUBMIT", reason, submission,
                            receiptKey(submission, fingerprint(input)));
                    if (refusal != null) throw refusal.replay();
                }
            }
            throw failure;
        }
        return businessStatus(scene, resourceId, task.taskId().toString(), owner, false);
    }

    public BusinessStatus businessStatus(String code, String resourceId, String taskId) {
        return businessStatus(code, resourceId, taskId, false);
    }

    public BusinessStatus businessStatus(String code, String resourceId, String taskId, boolean includeLatest) {
        return businessStatus(businessScene(code), resourceId, taskId, access.capture(), includeLatest);
    }

    private AiBusinessTaskScene businessScene(String code) {
        if (scene(code) instanceof AiBusinessTaskScene business) return business;
        throw AiErrors.unsupported("operation_unavailable");
    }

    private BusinessStatus businessStatus(AiBusinessTaskScene scene, String resourceId, String taskId,
                                          AiAccess.Identity owner, boolean includeLatest) {
        return authorized(owner, () -> {
            scene.authorizeResource(resourceId);
            if (taskId != null) {
                try {
                    return businessResult(scene, resourceId, em.find(CoreAiTask.class, Long.valueOf(taskId)), owner, false);
                } catch (NumberFormatException invalid) { return null; }
            }
            var claim = em.find(CoreAiTaskResource.class, resourceKey(scene.resourceClaim(resourceId)));
            if (claim != null) {
                var task = em.find(CoreAiTask.class, claim.getTaskId());
                if (task != null && Objects.equals(task.getCurrentAttemptId(), claim.getAttemptId())) {
                    var active = businessResult(scene, resourceId, task, owner, true);
                    if (active != null) return active;
                }
            }
            return includeLatest ? latestResult(scene, resourceId, owner) : null;
        });
    }

    private BusinessStatus latestResult(AiBusinessTaskScene scene, String resourceId, AiAccess.Identity owner) {
        // Scene and source live in the original task payload. Page past unrelated tasks
        // without relying on database-specific JSON functions or notification delivery.
        long now = System.currentTimeMillis();
        var query = em.createQuery("""
                select t from CoreAiTask t, CoreAiTaskAttempt a
                where t.ownerBinding=:owner and t.currentAttemptId=a.id and a.taskId=t.id
                and a.finishedAt is not null and a.deliveryPurgedAt is null
                and (a.deliveryExpiresAt>:now or (a.deliveryExpiresAt is null and a.finishedAt>:legacy))
                order by a.finishedAt desc, a.id desc
                """, CoreAiTask.class).setParameter("owner", AiAccess.binding(owner)).setParameter("now", now)
                .setParameter("legacy", now - DELIVERY_MILLIS).setMaxResults(25);
        for (int offset = 0; ; offset += 25) {
            var tasks = query.setFirstResult(offset).getResultList();
            for (var task : tasks) {
                var result = businessResult(scene, resourceId, task, owner, false);
                if (result != null) return result;
            }
            if (tasks.size() < 25) return null;
        }
    }

    private BusinessStatus businessResult(AiBusinessTaskScene scene, String resourceId, CoreAiTask task,
                                          AiAccess.Identity owner, boolean occupancy) {
        String binding = AiAccess.binding(owner);
        if (task == null || !occupancy && !binding.equals(task.getOwnerBinding())
                || task.getInputJson() == null || task.getContextJson() == null
                || !scene.code().equals(input(task).scene()) || !resourceId.equals(context(task).resourceId())) return null;
        var attempt = em.find(CoreAiTaskAttempt.class, task.getCurrentAttemptId());
        if (attempt == null || !task.getId().equals(attempt.getTaskId())) return null;
        boolean active = Set.of("QUEUED", "RUNNING").contains(attempt.getStatus());
        if (!active && (occupancy || attempt.getFinishedAt() == null || attempt.getDeliveryPurgedAt() != null
                || System.currentTimeMillis() >= expires(attempt))) return null;
        runtime.getObject().verifyUsage(owner);
        var result = attempt.getResultJson() == null || active ? null : decode(attempt.getResultJson(), Result.class);
        boolean failure = result != null && "BUSINESS_FAILURE".equals(result.type());
        var diagnostics = !failure ? null : result.text().startsWith("{")
                ? decode(result.text(), BusinessFailure.class) : new BusinessFailure(null, result.text());
        var evidence = active ? null : new AiTaskAudit(em, json).diagnostic(task, attempt);
        Long refreshAt = active ? null : expires(attempt);
        if (evidence != null) refreshAt = Math.min(refreshAt, evidence.expiresAt());
        runtime.getObject().verifyUsage(owner);
        return new BusinessStatus(task.getId().toString(), attempt.getStatus(), failure ? diagnostics.summary() : result == null ? null : result.text(),
                attempt.getErrorCode(), binding.equals(task.getOwnerBinding()), evidence == null ? null : evidence.id(), refreshAt);
    }

    private String fingerprint(Submit request) {
        // Keep the exact V1 seven-field normalization for already persisted idempotency fingerprints.
        String legacy = encode(new LegacyInput(null, request.capability(), request.scene(), request.resourceId(), request.editorId(), request.sql(), request.text()));
        String normalized = request.origin() == null ? legacy : legacy + encode(request.origin());
        return hash(request.selectedTables() == null || request.selectedTables().isEmpty() ? normalized : normalized + encode(request.selectedTables()));
    }

    private Task submit(Submit request, AiAccess.Identity owner) {
        if (request == null || !key(request.submissionKey()) || request.editorId() == null || request.editorId().isBlank() || request.editorId().length() > 100
                || request.text() == null || request.text().isBlank() || request.text().length() > 30000
                || request.sql() != null && request.sql().length() > 30000
                || request.resourceId() != null && !request.resourceId().matches("[0-9]{1,20}|")) throw AiErrors.error("invalid");
        var scene = scene(request.scene());
        if (!scene.capability().equals(request.capability())) throw AiErrors.unsupported("operation_unavailable");
        String binding = AiAccess.binding(owner), submission = hash(binding + ":" + request.submissionKey());
        String fingerprint = fingerprint(request);
        String input = encode(new Submit(null, request.capability(), request.scene(), request.resourceId(), request.editorId(), request.sql(), request.text(), request.origin(), request.selectedTables()));
        var existing = bySubmission(submission);
        if (existing != null) return repeated(existing, fingerprint, owner);
        var context = authorized(owner, () -> {
            var resolved = scene.resolveTask(Objects.toString(request.resourceId(), ""), Objects.toString(request.sql(), ""), request.selectedTables());
            scene.authorize(resolved); return resolved;
        });
        if (request.origin() != null) conversationManage().validateTaskOrigin(request.origin(), request, context);
        var claims = authorized(owner, () -> resourceKeys(scene, context));
        runtime.getObject().verifyTaskAdmission(owner);
        try {
            Task accepted = tx.execute(status -> {
                // Independent shared acceptance coordinator; no external I/O under this lock.
                coordinate();
                var duplicate = bySubmission(submission);
                if (duplicate != null) {
                    if (!fingerprint.equals(duplicate.getInputHash())) throw AiErrors.error("conflict");
                    return view(duplicate);
                }
                if (scene instanceof AiBusinessTaskScene)
                    runtime.getObject().checkSubmissionRefusal(receiptKey(submission, fingerprint));
                resourceConflict(claims, binding);
                admission(owner.actor());
                var task = new CoreAiTask(); task.setId(IDUtils.snowID()); task.setOwnerBinding(binding); task.setActorId(owner.actor());
                task.setSubmissionHash(submission); task.setInputHash(fingerprint); task.setInputJson(input); task.setOwnerJson(encode(owner));
                task.setContextJson(encode(context)); task.setCreatedAt(System.currentTimeMillis());
                var attempt = attempt(task, 1, hash(task.getId() + ":initial"));
                // Business summaries are delivered through the resource's own status endpoint.
                if (scene instanceof AiBusinessTaskScene business) {
                    attempt.setNoticeAckAt(attempt.getCreatedAt());
                    var initial = business.initialProgress(context);
                    if (initial != null) saveBusinessProgress(attempt, context, request.editorId(), initial, List.of());
                }
                task.setCurrentAttemptId(attempt.getId()); em.persist(task); em.persist(attempt); claimResources(claims, task.getId(), attempt.getId()); em.flush(); wakeAfterCommit(); return view(task);
            });
            recordSubmissionRequest(accepted);
            return checkedView(em.find(CoreAiTask.class, accepted.taskId()), owner);
        } catch (RuntimeException failure) {
            // A unique constraint settles duplicate requests even across independent nodes.
            existing = bySubmission(submission);
            if (existing != null) return repeated(existing, fingerprint, owner);
            throw safeResourceFailure(failure, owner);
        }
    }
    private RuntimeException safeResourceFailure(RuntimeException failure, AiAccess.Identity owner) {
        if (failure instanceof AiErrors.Failure busy && "task_resource_busy".equals(busy.safeCode())
                && busy.getErrorData() instanceof Map<?, ?> details && details.get("taskId") instanceof String id) {
            try {
                var current = checkedView(em.find(CoreAiTask.class, Long.valueOf(id)), owner);
                if (!Set.of("QUEUED", "RUNNING").contains(current.status())) busy.setErrorData(null);
            } catch (RuntimeException unavailable) { busy.setErrorData(null); }
        }
        return failure;
    }
    private List<String> resourceKeys(AiConversationScene scene, AiConversationScene.Context context) {
        var declarations = scene.resourceClaims(context);
        if (declarations == null || declarations.size() > 32) throw AiErrors.error("invalid");
        var keys = new TreeSet<String>();
        for (var declaration : declarations) {
            if (declaration == null || declaration.datasourceId() == null || declaration.table() == null || declaration.operation() == null
                    || declaration.table().isBlank() || declaration.operation().isBlank()) throw AiErrors.error("invalid");
            keys.add(resourceKey(declaration));
        }
        return List.copyOf(keys);
    }
    private String resourceKey(AiConversationScene.ResourceClaim declaration) {
        return hash(encode(declaration));
    }

    private void resourceConflict(List<String> keys, String ownerBinding) {
        if (!keys.isEmpty()) expireWaiting();
        for (var key : keys) {
            var claim = em.find(CoreAiTaskResource.class, key, LockModeType.PESSIMISTIC_WRITE);
            if (claim == null) continue;
            var failure = AiErrors.error("task_resource_busy");
            var owner = em.find(CoreAiTask.class, claim.getTaskId());
            if (owner != null && ownerBinding.equals(owner.getOwnerBinding()) && Objects.equals(owner.getCurrentAttemptId(), claim.getAttemptId()))
                ((io.dataease.exception.DEException) failure).setErrorData(Map.of("taskId", owner.getId().toString()));
            throw failure;
        }
    }
    private void claimResources(List<String> keys, Long task, Long attempt) {
        for (var key : keys) {
            var claim = new CoreAiTaskResource(); claim.setResourceKey(key); claim.setTaskId(task); claim.setAttemptId(attempt); em.persist(claim);
        }
    }
    public interface SdkSlot extends AutoCloseable {
        void check();
        @Override void close();
    }

    /** A trusted native task may start immediately only when no durable task is waiting. */
    public SdkSlot admitSdk(AiExecutionContext context) {
        if (!context.background()) throw AiErrors.error("forbidden");
        String id = "sdk-" + UUID.randomUUID();
        long deadline = context.deadline();
        synchronized (leaseLock) {
            if (stopped) throw AiErrors.error("cancelled");
            tx.executeWithoutResult(status -> {
                coordinate();
                expireWaiting();
                long now = System.currentTimeMillis();
                if (deadline <= now) throw AiErrors.error("execution_timeout");
                em.createQuery("delete from CoreAiTaskNode n where n.id like 'sdk-%' and n.heartbeatAt<=:cutoff")
                        .setParameter("cutoff", now - NODE_LEASE_MILLIS).executeUpdate();
                if (hasTasks("('QUEUED')") || capacityFull()) throw AiErrors.error("concurrency");
                var lease = new CoreAiTaskNode();
                lease.setId(id); lease.setHeartbeatAt(now); em.persist(lease);
            });
            sdkDeadlines.put(id, deadline);
        }
        return new SdkSlot() {
            public void check() {
                if (System.currentTimeMillis() >= deadline) throw AiErrors.error("execution_timeout");
                if (!sdkDeadlines.containsKey(id) || em.createQuery(
                        "select count(n) from CoreAiTaskNode n where n.id=:id and n.heartbeatAt>:cutoff", Long.class)
                        .setParameter("id", id).setParameter("cutoff", System.currentTimeMillis() - NODE_LEASE_MILLIS)
                        .getSingleResult() == 0L) throw AiErrors.error("cancelled");
            }
            public void close() {
                if (sdkDeadlines.remove(id) != null) releaseSdk(List.of(id));
            }
        };
    }

    private void releaseSdk(Collection<String> ids) {
        if (ids.isEmpty()) return;
        try {
            tx.executeWithoutResult(status -> em.createQuery("delete from CoreAiTaskNode n where n.id in :ids")
                    .setParameter("ids", ids).executeUpdate());
        } finally { wakeup.release(); }
    }

    private void renewSdk() {
        if (sdkDeadlines.isEmpty()) return;
        long now = System.currentTimeMillis();
        var expired = new ArrayList<String>();
        sdkDeadlines.forEach((id, end) -> { if (end <= now && sdkDeadlines.remove(id, end)) expired.add(id); });
        releaseSdk(expired);
        var live = List.copyOf(sdkDeadlines.keySet());
        if (!live.isEmpty()) tx.executeWithoutResult(status -> em.createQuery(
                "update CoreAiTaskNode n set n.heartbeatAt=:now where n.id in :ids and n.heartbeatAt>:cutoff")
                .setParameter("ids", live).setParameter("now", now).setParameter("cutoff", now - NODE_LEASE_MILLIS).executeUpdate());
    }

    private boolean capacityFull() {
        long active = em.createQuery("select count(a) from CoreAiTaskAttempt a where a.status='RUNNING'", Long.class).getSingleResult();
        long sdk = em.createQuery("select count(n) from CoreAiTaskNode n where n.id like 'sdk-%' and n.heartbeatAt>:cutoff", Long.class)
                .setParameter("cutoff", System.currentTimeMillis() - NODE_LEASE_MILLIS).getSingleResult();
        int limit = em.createQuery("select s.taskMaxRunning from CoreAiSetting s where s.id=1", Integer.class).getSingleResult();
        return active + sdk >= limit;
    }

    private CoreAiTaskSchedule coordinate() {
        var coordinator = em.find(CoreAiTaskSchedule.class, 1L, LockModeType.PESSIMISTIC_WRITE);
        if (coordinator == null) throw AiErrors.error("configuration_unavailable");
        return coordinator;
    }
    /** A rolled-back acceptance must never wake work; a lost signal is covered by durable discovery. */
    private void wakeAfterCommit() {
        org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(new org.springframework.transaction.support.TransactionSynchronization() {
            @Override public void afterCommit() { wakeup.release(); }
        });
    }
    private void admission(Long actor) {
        expireWaiting();
        var settings = em.find(CoreAiSetting.class, 1L);
        Long total = em.createQuery("select count(a) from CoreAiTaskAttempt a where a.status='QUEUED'", Long.class).getSingleResult();
        Long own = em.createQuery("select count(t) from CoreAiTask t, CoreAiTaskAttempt a where t.currentAttemptId=a.id and t.actorId=:actor and a.status='QUEUED'", Long.class)
                .setParameter("actor", actor).getSingleResult();
        if (total >= settings.getTaskMaxQueued()) throw AiErrors.error("task_queue_full");
        if (own >= settings.getTaskMaxQueuedPerUser()) throw AiErrors.error("task_user_queue_full");
    }
    private CoreAiTaskAttempt attempt(CoreAiTask task, int number, String retryHash) {
        var attempt = new CoreAiTaskAttempt(); attempt.setId(IDUtils.snowID()); attempt.setTaskId(task.getId());
        attempt.setAttemptNumber(number); attempt.setRetryHash(retryHash); attempt.setStatus("QUEUED"); attempt.setCreatedAt(System.currentTimeMillis());
        var coordinator = em.find(CoreAiTaskSchedule.class, 1L);
        coordinator.setLastSequence(Math.addExact(coordinator.getLastSequence(), 1L)); attempt.setQueueSequence(coordinator.getLastSequence());
        var settings = em.find(CoreAiSetting.class, 1L); em.refresh(settings);
        attempt.setExecutionId(UUID.randomUUID().toString());
        attempt.setAuditRetentionDays(settings.getAuditRetentionDays());
        syncAuditAfterCommit(attempt.getId());
        attempt.setQueueDeadline(attempt.getCreatedAt() + settings.getTaskMaxWaitSeconds() * 1000L);
        attempt.setRecoveryJson(encode(new RecoverySnapshot(new io.dataease.api.ai.config.AiConfigDtos.Recovery(settings.getRecoveryStepRetries(),
                settings.getRecoveryAttemptRetries(), settings.getRecoveryInitialDelayMillis()), null, "ACCEPTED", settings.getMaxModelRequests())));
        return attempt;
    }
    public List<Task> active() {
        var owner = identity();
        var rows = em.createQuery("select t from CoreAiTask t, CoreAiTaskAttempt a where t.currentAttemptId=a.id and t.ownerBinding=:owner and a.status in ('QUEUED','RUNNING') order by t.createdAt", CoreAiTask.class)
                .setParameter("owner", AiAccess.binding(owner)).setMaxResults(10000 + AiConfigDtos.MAX_RUNNING_PER_CATEGORY).getResultList();
        return rows.stream().filter(task -> !(scenes.get(input(task).scene()) instanceof AiBusinessTaskScene))
                .map(task -> checkedView(task, owner)).toList();
    }
    /** Pending delivery only, never a task history or inbox. Re-authorize outside metadata transactions. */
    public List<Notice> notices() {
        var owner = identity();
        var result = new ArrayList<Notice>();
        int offset = 0;
        while (result.size() < 50) {
            var rows = em.createQuery("select a from CoreAiTaskAttempt a, CoreAiTask t where a.taskId=t.id and t.ownerBinding=:owner and a.status in ('COMPLETED','FAILED','CANCELLED','INTERRUPTED') and a.finishedAt is not null and a.deliveryPurgedAt is null and a.noticeAckAt is null and a.deliveryExpiresAt>:now order by a.finishedAt,a.id", CoreAiTaskAttempt.class)
                    .setParameter("owner", AiAccess.binding(owner)).setParameter("now", System.currentTimeMillis()).setFirstResult(offset).setMaxResults(50).getResultList();
            if (rows.isEmpty()) break;
            offset += rows.size();
            for (var attempt : rows) {
                var task = em.find(CoreAiTask.class, attempt.getTaskId());
                try {
                    authorized(owner, () -> { scene(input(task).scene()).authorize(context(task)); return null; });
                    if (attempt.getDeliveryExpiresAt() > System.currentTimeMillis())
                        result.add(new Notice(task.getId(), attempt.getId(), attempt.getAttemptNumber(), attempt.getStatus(), attempt.getErrorCode(), attempt.getDeliveryExpiresAt(), retryEligible(attempt)));
                } catch (AiErrors.Failure denied) { /* A revoked resource is never disclosed by its old notice. */ }
                if (result.size() == 50) break;
            }
            if (rows.size() < 50) break;
        }
        runtime.getObject().verifyUsage(owner);
        return result;
    }
    public void acknowledge(Long attemptId) {
        var owner = identity();
        var attempt = attemptId == null ? null : em.find(CoreAiTaskAttempt.class, attemptId);
        if (attempt == null) throw AiErrors.error("forbidden");
        checkedView(owned(attempt.getTaskId()), owner);
        tx.executeWithoutResult(status -> em.createQuery("update CoreAiTaskAttempt a set a.noticeAckAt=:now where a.id=:id and a.status in ('COMPLETED','FAILED','CANCELLED','INTERRUPTED') and a.finishedAt is not null and a.deliveryPurgedAt is null and a.noticeAckAt is null and a.deliveryExpiresAt>:now")
                .setParameter("now", System.currentTimeMillis()).setParameter("id", attemptId).executeUpdate());
    }
    void ended(CoreAiTaskAttempt attempt, String state, String code, String result) {
        ended(attempt, state, code, result, null);
    }
    private void ended(CoreAiTaskAttempt attempt, String state, String code, String result, TaskDiagnostics diagnostics) {
        long now = System.currentTimeMillis();
        // Acquiring the terminal locks can outlast the execution. Use the same instant for the verdict and audit.
        if ("COMPLETED".equals(state) && attempt.getDeadline() != null && now >= attempt.getDeadline()) {
            state = "FAILED"; code = "execution_timeout"; result = null; diagnostics = null;
        }
        var run = running.get(attempt.getId());
        if ("COMPLETED".equals(state) && run != null && !run.failedItems.isEmpty()) {
            var last = run.failedItems.getLast();
            code = last.errorCode();
            if (!run.hasBatchProgress) state = "FAILED";
            diagnostics = new TaskDiagnostics(last.stage(), last.httpStatus(), last.providerCode(), run.failedItems, run.hasBatchProgress);
        } else if (diagnostics == null && code != null) {
            if (run != null) diagnostics = diagnostics(run, null);
            else if (attempt.getStartedAt() == null) diagnostics = new TaskDiagnostics("QUEUE", null, null, List.of(), false);
        }
        if (code != null && attempt.getAuditDiagnostics() != null) {
            // Use the committed snapshot even if another node ended the task.
            try {
                var progress = json.readValue(attempt.getAuditDiagnostics(), TaskDiagnostics.class);
                if (progress != null) {
                    if (diagnostics == null) diagnostics = new TaskDiagnostics(null, null, null, progress.failedItems(),
                            progress.metadata() == null ? progress.partialResult() : progress.metadata().written() > 0);
                    diagnostics = diagnostics.withMetadata(progress.metadata());
                }
            } catch (com.fasterxml.jackson.core.JsonProcessingException invalid) {
                // A damaged progress snapshot must not block cancellation or worker-loss recovery.
                attempt.setAuditDiagnostics(null);
            }
        }
        if (diagnostics != null) attempt.setAuditDiagnostics(encode(diagnostics));
        attempt.setStatus(state); attempt.setErrorCode(code); attempt.setFinishedAt(now);
        if (result != null || attempt.getNoticeAckAt() == null) attempt.setResultJson(result);
        attempt.setDeliveryExpiresAt(now + TimeUnit.DAYS.toMillis(em.find(CoreAiSetting.class, 1L).getDeliveryRetentionDays()));
        attempt.setFence(null); attempt.setNodeId(null);
        // Persist the durable fence before releasing the exact owner, in this same terminal transaction.
        em.flush();
        em.createQuery("delete from CoreAiTaskResource r where r.taskId=:task and r.attemptId=:attempt")
                .setParameter("task", attempt.getTaskId()).setParameter("attempt", attempt.getId()).executeUpdate();
        wakeAfterCommit();
        syncAuditAfterCommit(attempt.getId());
        finishAuditAfterCommit(run, state, code, now);
    }
    private void syncAuditAfterCommit(Long attemptId) {
        org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(new org.springframework.transaction.support.TransactionSynchronization() {
            @Override public void afterCommit() {
                try { runtime.getObject().syncTaskAudit(attemptId); }
                catch (RuntimeException unavailable) { LogUtil.warn("AI task audit pending for attempt " + attemptId); }
            }
        });
    }
    private void finishAuditAfterCommit(Run run, String state, String code, long finishedAt) {
        if (run == null) return;
        org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(new org.springframework.transaction.support.TransactionSynchronization() {
            @Override public void afterCommit() {
                try {
                    if (run.work.businessAudit() != null) {
                        run.work.businessAudit().end(state, finishedAt, code);
                    } else if (run.stream != null) {
                        var audit = run.stream.recovery().audit();
                        if (audit != null) audit.end(state, finishedAt, code);
                    }
                } catch (RuntimeException unavailable) { LogUtil.warn("AI task audit pending for attempt " + run.work.attemptId()); }
            }
        });
    }
    private void interrupted(String node) {
        // Do not acquire the shared coordinator unless there is recovery work. Recheck under the lock.
        String condition = node == null ? "a.nodeId in (select n.id from CoreAiTaskNode n where n.heartbeatAt<=:cutoff)" : "a.nodeId=:node";
        var probe = em.createQuery("select a.id from CoreAiTaskAttempt a where a.status='RUNNING' and " + condition, Long.class);
        if (node == null) probe.setParameter("cutoff", System.currentTimeMillis() - NODE_LEASE_MILLIS); else probe.setParameter("node", node);
        if (probe.setMaxResults(1).getResultList().isEmpty()) return;
        tx.executeWithoutResult(status -> {
            coordinate();
            var rows = em.createQuery("select a from CoreAiTaskAttempt a where a.status='RUNNING' and " +
                    (node == null ? "a.nodeId in (select n.id from CoreAiTaskNode n where n.heartbeatAt<=:cutoff)" : "a.nodeId=:node"), CoreAiTaskAttempt.class);
            if (node == null) rows.setParameter("cutoff", System.currentTimeMillis() - NODE_LEASE_MILLIS); else rows.setParameter("node", node);
            for (var candidate : rows.getResultList()) {
                em.find(CoreAiTask.class, candidate.getTaskId(), LockModeType.PESSIMISTIC_WRITE);
                var attempt = em.find(CoreAiTaskAttempt.class, candidate.getId(), LockModeType.PESSIMISTIC_WRITE);
                em.refresh(attempt);
                if ("RUNNING".equals(attempt.getStatus())) ended(attempt, "INTERRUPTED", "interrupted", null);
            }
        });
    }
    private record LegacyInput(String submissionKey, String capability, String scene, String resourceId, String editorId, String sql, String text) { }
    private AiConversationManage conversationManage() {
        if (conversations == null || conversations.getIfAvailable() == null) throw AiErrors.error("scope_changed");
        return conversations.getObject();
    }
    /** Reads its own immutable task association, never the pending-notice queue. */
    public Task conversation(Long id, Origin origin) {
        var task = owned(id); deliverable(em.find(CoreAiTaskAttempt.class, task.getCurrentAttemptId())); var input = input(task);
        if (origin == null || !origin.equals(input.origin())) throw AiErrors.error("scope_changed");
        var result = checkedView(task, identity());
        if (!"COMPLETED".equals(result.status()) || result.result() == null) throw AiErrors.error("conflict");
        conversationManage().appendTaskResult(origin, input, context(task), result.attemptId().toString(), result.result());
        return result;
    }
    public Task get(Long id) { return checkedView(owned(id), identity()); }
    public Task cancel(Long id) {
        var task = owned(id);
        return tx.execute(status -> {
            coordinate();
            var locked = em.find(CoreAiTask.class, task.getId(), LockModeType.PESSIMISTIC_WRITE);
            var attempt = em.find(CoreAiTaskAttempt.class, locked.getCurrentAttemptId(), LockModeType.PESSIMISTIC_WRITE);
            if (Set.of("QUEUED", "RUNNING").contains(attempt.getStatus())) {
                ended(attempt, "CANCELLED", "cancelled", null); em.flush();
            }
            return statusOnly(locked, attempt);
        });
    }
    // Neither cancellation nor a retired scene can authorize disclosure of the resource or result.
    private Task statusOnly(CoreAiTask task, CoreAiTaskAttempt attempt) {
        return new Task(task.getId(), attempt.getId(), attempt.getAttemptNumber(), attempt.getStatus(), null, null, null,
                task.getCreatedAt(), attempt.getStartedAt(), attempt.getFinishedAt(), attempt.getErrorCode(), null, null, null, null,
                attempt.getExecutionId(), attempt.getSourceAttemptId(), retryEligible(attempt) && !retired(input(task).scene()), null);
    }
    public Task retry(Long id, Retry request) {
        var task = owned(id); var owner = identity();
        String code = input(task).scene();
        if (retired(code) || scene(code) instanceof AiBusinessTaskScene) throw AiErrors.unsupported("retry_unavailable");
        checkedView(task, owner);
        if (request == null || !key(request.retryKey()) || request.expectedAttemptId() == null) throw AiErrors.error("invalid");
        String retry = hash(task.getId() + ":" + request.retryKey());
        var repeated = em.createQuery("select a from CoreAiTaskAttempt a where a.retryHash=:hash", CoreAiTaskAttempt.class)
                .setParameter("hash", retry).setMaxResults(1).getResultList();
        if (!repeated.isEmpty()) {
            if (!Objects.equals(repeated.get(0).getSourceAttemptId(), request.expectedAttemptId())) throw AiErrors.error("conflict");
            var replay = authorized(owner, () -> {
                scene(input(task).scene()).authorize(context(task));
                return view(task, repeated.getFirst());
            });
            runtime.getObject().recordTaskRequest(replay.taskId(), replay.attemptId());
            return replay;
        }
        var claims = authorized(owner, () -> resourceKeys(scene(input(task).scene()), context(task)));
        runtime.getObject().verifyTaskAdmission(owner);
        Task accepted;
        try {
            accepted = tx.execute(status -> {
                coordinate();
                var locked = em.find(CoreAiTask.class, task.getId(), LockModeType.PESSIMISTIC_WRITE);
                var duplicate = em.createQuery("select a from CoreAiTaskAttempt a where a.retryHash=:hash", CoreAiTaskAttempt.class)
                        .setParameter("hash", retry).setMaxResults(1).getResultList();
                if (!duplicate.isEmpty()) {
                    if (!Objects.equals(duplicate.get(0).getSourceAttemptId(), request.expectedAttemptId())) throw AiErrors.error("conflict");
                    return view(locked, duplicate.get(0));
                }
                var previous = em.find(CoreAiTaskAttempt.class, locked.getCurrentAttemptId());
                if (!Objects.equals(previous.getId(), request.expectedAttemptId()) || !Set.of("FAILED", "CANCELLED", "INTERRUPTED").contains(previous.getStatus()))
                    throw AiErrors.error("conflict");
                if (!Boolean.TRUE.equals(previous.getRetrySafe())) throw AiErrors.error("outcome_unknown");
                resourceConflict(claims, AiAccess.binding(owner));
                admission(owner.actor());
                var next = attempt(locked, previous.getAttemptNumber() + 1, retry); next.setSourceAttemptId(previous.getId()); em.persist(next);
                locked.setCurrentAttemptId(next.getId()); claimResources(claims, locked.getId(), next.getId()); em.flush(); wakeAfterCommit(); return view(locked, next);
            });
        } catch (RuntimeException failure) { throw safeResourceFailure(failure, owner); }
        runtime.getObject().recordTaskRequest(accepted.taskId(), accepted.attemptId());
        // A repeated retry may already have a result; recheck delivery after releasing all database locks.
        return authorized(owner, () -> { scene(input(task).scene()).authorize(context(task)); return accepted; });
    }
    private Task repeated(CoreAiTask task, String fingerprint, AiAccess.Identity owner) {
        if (!fingerprint.equals(task.getInputHash())) throw AiErrors.error("conflict");
        var result = checkedView(task, owner);
        recordSubmissionRequest(result);
        return result;
    }
    private void recordSubmissionRequest(Task result) {
        runtime.getObject().recordTaskRequest(result.taskId(), result.attemptNumber() == 1 ? result.attemptId() : null);
    }
    private Task checkedView(CoreAiTask task, AiAccess.Identity owner) {
        if (!AiAccess.binding(owner).equals(task.getOwnerBinding())) throw AiErrors.error("forbidden");
        var attempt = em.find(CoreAiTaskAttempt.class, task.getCurrentAttemptId());
        deliverable(attempt);
        return authorized(owner, () -> {
            runtime.getObject().verifyUsage(owner);
            String code = input(task).scene();
            if (retired(code)) return statusOnly(task, attempt);
            scene(code).authorize(context(task));
            var result = view(task);
            runtime.getObject().verifyUsage(owner);
            return result;
        });
    }
    private Task view(CoreAiTask task) {
        return view(task, em.find(CoreAiTaskAttempt.class, task.getCurrentAttemptId()));
    }
    private boolean retryEligible(CoreAiTaskAttempt attempt) {
        return Boolean.TRUE.equals(attempt.getRetrySafe()) && Set.of("FAILED", "CANCELLED", "INTERRUPTED").contains(attempt.getStatus())
                && attempt.getFinishedAt() != null && attempt.getDeliveryPurgedAt() == null && System.currentTimeMillis() < expires(attempt);
    }
    private Task view(CoreAiTask task, CoreAiTaskAttempt attempt) {
        deliverable(attempt);
        var input = input(task); var context = context(task);
        var projection = new Task(task.getId(), attempt.getId(), attempt.getAttemptNumber(), attempt.getStatus(), input.scene(), context.resourceId(), context.resourceName(),
                task.getCreatedAt(), attempt.getStartedAt(), attempt.getFinishedAt(), attempt.getErrorCode(), attempt.getModelId(), attempt.getModelRevision(), attempt.getModelIdentifier(),
                attempt.getResultJson() == null || scenes.get(input.scene()) instanceof AiBusinessTaskScene
                        ? null : decode(attempt.getResultJson(), io.dataease.api.ai.conversation.AiConversationDtos.Result.class),
                attempt.getExecutionId(), attempt.getSourceAttemptId(), retryEligible(attempt),
                attempt.getRecoveryJson() == null ? null : decode(attempt.getRecoveryJson(), RecoverySnapshot.class).progress());
        deliverable(attempt); return projection;
    }
    private void deliverable(CoreAiTaskAttempt attempt) {
        if (attempt == null || !Set.of("QUEUED", "RUNNING").contains(attempt.getStatus())
                && (attempt.getFinishedAt() == null || attempt.getDeliveryPurgedAt() != null || System.currentTimeMillis() >= expires(attempt)))
            throw AiErrors.error("result_expired");
    }
    private long expires(CoreAiTaskAttempt attempt) {
        return attempt.getDeliveryExpiresAt() == null ? attempt.getFinishedAt() + DELIVERY_MILLIS : attempt.getDeliveryExpiresAt();
    }
    private CoreAiTask owned(Long id) {
        var owner = identity(); var task = id == null ? null : em.find(CoreAiTask.class, id);
        if (task == null || !task.getOwnerBinding().equals(AiAccess.binding(owner))) throw AiErrors.error("forbidden"); return task;
    }
    private CoreAiTask bySubmission(String hash) {
        return em.createQuery("select t from CoreAiTask t where t.submissionHash=:hash", CoreAiTask.class).setParameter("hash", hash).setMaxResults(1).getResultList().stream().findFirst().orElse(null);
    }
    private AiAccess.Identity identity() {
        if (RequestContextHolder.getRequestAttributes() == null) throw AiErrors.error("forbidden");
        var owner = access.capture(); runtime.getObject().verifyUsage(owner); return owner;
    }
    private <T> T authorized(AiAccess.Identity owner, java.util.function.Supplier<T> operation) { return new AiIdentityScope(access).call(owner, operation); }
    private Submit input(CoreAiTask task) { return decode(task.getInputJson(), Submit.class); }
    private AiConversationScene.Context context(CoreAiTask task) { return decode(task.getContextJson(), AiConversationScene.Context.class); }
    private boolean retired(String code) {
        return ("sql".equals(code) || "structure-mutex".equals(code)) && !scenes.containsKey(code);
    }
    private AiConversationScene scene(String code) { var scene = code == null ? null : scenes.get(code); if (scene == null) throw AiErrors.unsupported("operation_unavailable"); return scene; }
    private boolean key(String value) { return value != null && value.matches("[A-Za-z0-9_-]{1,100}"); }
    private String encode(Object value) { try { return json.writeValueAsString(value); } catch (Exception failure) { throw AiErrors.error("invalid"); } }
    private <T> T decode(String value, Class<T> type) { try { return json.readValue(value, type); } catch (Exception failure) { throw AiErrors.error("scope_changed"); } }
    private String hash(String value) { try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); } catch (Exception failure) { throw new IllegalStateException(failure); } }
    @Override public String code() { return "background-assistance"; }
    @Override public boolean supportsStreaming() { return true; }
    @Override public TaskIdentity taskIdentity(String taskId) {
        var task = task(taskId); var attempt = em.find(CoreAiTaskAttempt.class, task.getCurrentAttemptId());
        live(attempt);
        var owner = decode(task.getOwnerJson(), AiAccess.Identity.class);
        access.verify(owner, false);
        return new TaskIdentity(owner.actor(), owner.organization(), owner.proxy(), attempt.getId() + ":" + attempt.getFence());
    }
    @Override public void authorize(AiExecutionContext execution) {
        if (!execution.background()) throw AiErrors.error("forbidden");
        var task = task(execution.scope().reference()); var attempt = em.find(CoreAiTaskAttempt.class, task.getCurrentAttemptId());
        live(attempt);
        var owner = decode(task.getOwnerJson(), AiAccess.Identity.class);
        if (!Objects.equals(execution.scope().permissionVersion(), attempt.getId() + ":" + attempt.getFence())
                || !Objects.equals(owner.actor(), execution.actorId()) || !Objects.equals(owner.organization(), execution.organizationId())
                || !Objects.equals(owner.proxy(), execution.proxyOrganizationId())) throw AiErrors.error("forbidden");
        authorized(owner, () -> { scene(input(task).scene()).authorize(context(task)); return null; });
    }
    @Override public String auditReference(AiExecutionContext execution) {
        var task = task(execution.scope().reference()); var resource = context(task);
        return AiTaskAudit.reference(input(task).scene(), resource);
    }
    @Override public void authorizeInput(AiExecutionContext context, Prompt prompt) { authorize(context); }
    @Override public void authorizeToolInput(AiExecutionContext execution, AiToolProtocol.Input input) {
        authorize(execution); var task = task(execution.scope().reference());
        if (!scene(input(task).scene()).tools(context(task)).equals(input.tools())) throw AiErrors.error("scope_changed");
    }
    private CoreAiTask task(String id) {
        try { var task = em.find(CoreAiTask.class, Long.valueOf(id)); if (task != null) return task; }
        catch (NumberFormatException ignored) { }
        throw AiErrors.error("forbidden");
    }
    private void live(CoreAiTaskAttempt attempt) {
        if (attempt == null || !"RUNNING".equals(attempt.getStatus()) || attempt.getFence() == null || attempt.getNodeId() == null) throw AiErrors.error("cancelled");
        var node = em.find(CoreAiTaskNode.class, attempt.getNodeId());
        if (node == null || node.getHeartbeatAt() <= System.currentTimeMillis() - NODE_LEASE_MILLIS) throw AiErrors.error("cancelled");
    }
    /** Starts only after versioned migrations and all application runners have completed. */
    @EventListener(ApplicationReadyEvent.class)
    public void start() {
        if (!started.compareAndSet(false, true)) return;
        heartbeat.scheduleWithFixedDelay(this::pulse, 1000, 1000, TimeUnit.MILLISECONDS);
        monitor.scheduleWithFixedDelay(this::monitorRunning, 0, RUNNING_MONITOR_MILLIS, TimeUnit.MILLISECONDS);
        scheduler.execute(this::dispatchLoop);
    }
    private void pulse() {
        if (!stopped) {
            try { renewSdk(); } catch (RuntimeException unavailable) { /* Stale leases expire and cannot be resurrected. */ }
        }
        String lease = nodeId;
        if (stopped || lease == null || running.isEmpty() && !lease.equals(claimingLease)) return;
        try {
            boolean alive = Boolean.TRUE.equals(tx.execute(status -> em.createQuery("update CoreAiTaskNode n set n.heartbeatAt=:now where n.id=:id and n.heartbeatAt>:cutoff")
                    .setParameter("now", System.currentTimeMillis()).setParameter("id", lease).setParameter("cutoff", System.currentTimeMillis() - NODE_LEASE_MILLIS).executeUpdate() == 1));
            if (!alive) synchronized (leaseLock) {
                // This renewal may race normal idle reactivation; never stop a newer identity.
                if (!lease.equals(nodeId) || running.isEmpty()) return;
                stopped = true;
                try { interruptOwn(); }
                finally { running.values().forEach(this::close); running.clear(); }
            }
        } catch (RuntimeException unavailable) { /* Lease expires closed; every execution boundary checks durable ownership. */ }
    }
    /** A healthy remote execution does not make an otherwise idle worker busy. */
    private boolean hasActionableTasks() {
        return !em.createQuery("select a.id from CoreAiTaskAttempt a where a.status='QUEUED' or (a.status='RUNNING' and a.nodeId in (select n.id from CoreAiTaskNode n where n.heartbeatAt<=:cutoff))", Long.class)
                .setParameter("cutoff", System.currentTimeMillis() - NODE_LEASE_MILLIS).setMaxResults(1).getResultList().isEmpty();
    }
    private void dispatchLoop() {
        while (!stopped) {
            // Coalesce notifications received before this discovery. A notification during/after
            // discovery remains pending and makes the following wait return immediately.
            wakeup.drainPermits();
            long delay = dispatch();
            try { wakeup.tryAcquire(delay, TimeUnit.MILLISECONDS); }
            catch (InterruptedException shutdown) { Thread.currentThread().interrupt(); return; }
        }
    }
    private boolean hasTasks(String states) {
        return !em.createQuery("select a.id from CoreAiTaskAttempt a where a.status in " + states, Long.class)
                .setMaxResults(1).getResultList().isEmpty();
    }
    private long dispatch() {
        if (stopped) return IDLE_POLL_MILLIS;
        try {
            if (running.isEmpty() && !hasActionableTasks()) return IDLE_POLL_MILLIS;
            long now = System.nanoTime();
            if (now >= nextPolicyCheck) {
                invalidateUnauthorized();
                nextPolicyCheck = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(500);
            }
            if (now >= nextMaintenance) {
                maintainWaiting();
                interrupted(null);
                nextMaintenance = System.nanoTime() + TimeUnit.SECONDS.toNanos(1);
            }
            while (!stopped && running.size() < AiConfigDtos.MAX_RUNNING_PER_CATEGORY && hasTasks("('QUEUED')")) {
                Run run = claimRun(); if (run == null) break;
                try { workers.execute(() -> startRun(run)); }
                catch (RejectedExecutionException unavailable) { fail(run, AiErrors.error("concurrency")); }
            }
            return ACTIVE_POLL_MILLIS;
        } catch (RuntimeException unavailable) {
            // Avoid a fast retry loop while the durable store is unavailable. No model submission
            // can bypass the database claim or the runtime's fresh authorization/fence checks.
            return IDLE_POLL_MILLIS;
        }
    }
    private void monitorRunning() {
        if (stopped || running.isEmpty()) return;
        try {
            for (Run run : running.values()) {
                if (run.failureCode != null) { fail(run, run.failureCode, run.pendingDiagnostics); continue; }
                try { check(run); if (run.stream != null) run.stream.verifyDelivery(); }
                catch (RuntimeException terminal) { fail(run, terminal); }
            }
        } catch (RuntimeException unavailable) { /* Retry durable termination on the next active check. */ }
    }
    /** Called under the configuration transaction/coordinator: fence first, release exact resources second. */
    public void policyDisabled(Long organization, String reason) {
        if (!org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()) throw new IllegalStateException("AI policy invalidation requires transaction");
        coordinate();
        var revoked = new HashSet<Long>();
        for (var attempt : em.createQuery("select a from CoreAiTaskAttempt a, CoreAiTask t where t.currentAttemptId=a.id and a.status in ('QUEUED','RUNNING')", CoreAiTaskAttempt.class).getResultList()) {
            var task = em.find(CoreAiTask.class, attempt.getTaskId(), LockModeType.PESSIMISTIC_WRITE);
            if (organization != null && !organization.equals(decode(task.getOwnerJson(), AiAccess.Identity.class).organization())) continue;
            // The worker can commit another table between the initial query and the task lock.
            em.refresh(attempt, LockModeType.PESSIMISTIC_WRITE);
            if (!Objects.equals(task.getCurrentAttemptId(), attempt.getId())
                    || !Set.of("QUEUED", "RUNNING").contains(attempt.getStatus())) continue;
            ended(attempt, "CANCELLED", reason, null); revoked.add(attempt.getId());
        }
        org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(new org.springframework.transaction.support.TransactionSynchronization() {
            @Override public void afterCommit() {
                for (Long id : revoked) {
                    Run run = running.remove(id);
                    if (run != null) {
                        close(run);
                        if (scenes.get(run.work.input().scene()) instanceof AiBusinessTaskScene) {
                            notifyMetadata(run, Map.of("id", run.work.taskId().toString(), "finished", true));
                        }
                    }
                }
            }
        });
    }
    /** No business authorization or external metadata read holds a task/database lock. Capacity does not skip revocation. */
    private void invalidateUnauthorized() {
        boolean capacityFull = capacityFull();
        var candidates = em.createQuery("select t from CoreAiTask t, CoreAiTaskAttempt a where t.currentAttemptId=a.id and (a.status='QUEUED' or (a.status='RUNNING' and a.nodeId=:node)) order by t.createdAt", CoreAiTask.class).setParameter("node", nodeId).setMaxResults(10000 + AiConfigDtos.MAX_RUNNING_PER_CATEGORY).getResultList();
        for (var task : candidates) {
            var attempt = em.find(CoreAiTaskAttempt.class, task.getCurrentAttemptId());
            try {
                var owner = decode(task.getOwnerJson(), AiAccess.Identity.class);
                // License and authorization interceptors require the same installed identity as task workers.
                authorized(owner, () -> {
                    if ("QUEUED".equals(attempt.getStatus())) runtime.getObject().verifyTaskAdmission(owner);
                    else runtime.getObject().verifyTaskExecution(owner, attempt.getModelId());
                    // Runnable work performs its initial resource read only after claim fixes the execution deadline.
                    if ("QUEUED".equals(attempt.getStatus()) ? capacityFull : attempt.getModelId() != null)
                        scene(input(task).scene()).authorize(context(task));
                    return null;
                });
            } catch (AiErrors.Failure invalid) {
                String code = input(task).scene();
                boolean retired = retired(code);
                if (!retired && !Set.of("disabled", "organization_disabled", "forbidden", "scope_changed", "conflict", "model_unavailable").contains(invalid.safeCode())) continue;
                if (!retired) LogUtil.error("AI task authorization revoked: taskId=" + task.getId()
                        + ", attemptId=" + attempt.getId() + ", scene=" + code
                        + ", errorCode=" + invalid.safeCode(), invalid);
                String trace = scenes.get(code) instanceof AiBusinessTaskScene
                        ? io.dataease.ai.support.AiFailureTrace.format(invalid) : null;
                Long expected = attempt.getId();
                tx.executeWithoutResult(status -> {
                    coordinate(); var locked = em.find(CoreAiTask.class, task.getId(), LockModeType.PESSIMISTIC_WRITE);
                    var current = em.find(CoreAiTaskAttempt.class, expected, LockModeType.PESSIMISTIC_WRITE); em.refresh(current);
                    if (!Objects.equals(locked.getCurrentAttemptId(), expected) || !Set.of("QUEUED", "RUNNING").contains(current.getStatus())) return;
                    // An older node may have claimed the task since the queue scan. Its lease still owns the run.
                    if (retired && !"QUEUED".equals(current.getStatus())) return;
                    String detail = null;
                    if (trace != null) {
                        // A table may have committed while the permission check was in flight.
                        String summary = current.getResultJson() == null ? null : decode(current.getResultJson(), Result.class).text();
                        var resource = context(locked);
                        detail = encode(new Result("BUSINESS_FAILURE", encode(new BusinessFailure(summary, trace)), null,
                                resource.resourceId(), resource.resourceName(), resource.revision(), input(locked).editorId(), null));
                    }
                    ended(current, "CANCELLED", retired ? "operation_unavailable" : invalid.safeCode(), detail);
                });
            }
        }
    }
    private Run claimRun() {
        synchronized (leaseLock) {
            if (stopped) return null;
            // Keep an existing lease alive even if its last run ends while the next claim waits.
            claimingLease = running.isEmpty() ? null : nodeId;
            try {
                Work work = claim(claimingLease);
                if (work == null) return null;
                nodeId = work.nodeId();
                var run = new Run(work); running.put(work.attemptId(), run);
                return run;
            } finally { claimingLease = null; }
        }
    }
    private Work claim(String existingLease) {
        return tx.execute(status -> {
            coordinate();
            if (capacityFull()) return null;
            boolean activate = existingLease == null;
            String lease = activate ? UUID.randomUUID().toString() : existingLease;
            if (!activate) {
                var node = em.find(CoreAiTaskNode.class, lease);
                if (node == null || node.getHeartbeatAt() <= System.currentTimeMillis() - NODE_LEASE_MILLIS) return null;
            }
            var coordination = em.find(CoreAiTaskSchedule.class, 1L);
            var actors = em.createQuery("select distinct t.actorId from CoreAiTask t, CoreAiTaskAttempt a where t.currentAttemptId=a.id and a.status='QUEUED' and t.actorId is not null order by t.actorId", Long.class).getResultList();
            if (actors.isEmpty()) return null;
            Long previous = coordination.getLastActorId();
            Long actor = actors.stream().filter(candidate -> previous == null || candidate > previous).findFirst().orElse(actors.get(0));
            var task = em.createQuery("select t from CoreAiTaskAttempt a, CoreAiTask t where t.currentAttemptId=a.id and t.actorId=:actor and a.status='QUEUED' order by a.queueSequence,a.id", CoreAiTask.class)
                    .setParameter("actor", actor).setMaxResults(1).getSingleResult();
            Long id = task.getCurrentAttemptId();
            var input = input(task);
            if (retired(input.scene())) {
                em.lock(task, LockModeType.PESSIMISTIC_WRITE);
                ended(em.find(CoreAiTaskAttempt.class, id, LockModeType.PESSIMISTIC_WRITE), "CANCELLED", "operation_unavailable", null);
                return null;
            }
            String fence = UUID.randomUUID().toString();
            long now = System.currentTimeMillis();
            long deadline = now + em.find(CoreAiSetting.class, 1L).getBackgroundTimeoutSeconds() * 1000L;
            int won = em.createQuery("update CoreAiTaskAttempt a set a.status='RUNNING', a.nodeId=:node, a.fence=:fence, a.startedAt=:now, a.deadline=:deadline where a.id=:id and a.status='QUEUED' and a.queueDeadline>:now")
                    .setParameter("node", lease).setParameter("fence", fence).setParameter("now", now).setParameter("deadline", deadline).setParameter("id", id).executeUpdate();
            if (won != 1) return null;
            if (activate) {
                var node = new CoreAiTaskNode(); node.setId(lease); node.setHeartbeatAt(now); em.persist(node);
                // Retire only an unreferenced old lease. An uncertain earlier commit must remain
                // visible to stale-execution recovery and must never be renewed by this activation.
                if (nodeId != null) em.createQuery("delete from CoreAiTaskNode n where n.id=:node and not exists (select a.id from CoreAiTaskAttempt a where a.status='RUNNING' and a.nodeId=n.id)")
                        .setParameter("node", nodeId).executeUpdate();
            }
            coordination.setLastActorId(actor);
            var attempt = em.find(CoreAiTaskAttempt.class, id);
            if (attempt.getExecutionId() == null) attempt.setExecutionId(UUID.randomUUID().toString());
            syncAuditAfterCommit(id);
            AiAuditManage.TaskAttempt businessAudit = null;
            if (scenes.get(input.scene()) instanceof AiBusinessTaskScene) {
                var link = new AiExecutionLink(task.getId().toString(), id.toString(), attempt.getAttemptNumber(),
                        attempt.getSourceAttemptId() == null ? null : attempt.getSourceAttemptId().toString());
                businessAudit = new AiAuditManage.TaskAttempt(attempt.getExecutionId(), link, attempt.getCreatedAt(), now, deadline, attempt.getAuditRetentionDays());
            }
            return new Work(task.getId(), id, lease, fence, decode(task.getOwnerJson(), AiAccess.Identity.class), input, context(task), deadline, businessAudit);
        });
    }
    private void maintainWaiting() {
        var due = em.createQuery("select a.id from CoreAiTaskAttempt a, CoreAiTask t where t.currentAttemptId=a.id and a.status='QUEUED' and (a.queueDeadline is null or a.queueDeadline<=:now or t.actorId is null)", Long.class)
                .setParameter("now", System.currentTimeMillis()).setMaxResults(1).getResultList();
        if (!due.isEmpty()) tx.executeWithoutResult(status -> { coordinate(); expireWaiting(); });
    }
    private void expireWaiting() {
        var expired = em.createQuery("select a from CoreAiTaskAttempt a, CoreAiTask t where t.currentAttemptId=a.id and a.status='QUEUED' and (a.queueDeadline is null or a.queueDeadline<=:now or t.actorId is null)", CoreAiTaskAttempt.class)
                .setParameter("now", System.currentTimeMillis()).getResultList();
        for (var attempt : expired) {
            em.find(CoreAiTask.class, attempt.getTaskId(), LockModeType.PESSIMISTIC_WRITE);
            em.lock(attempt, LockModeType.PESSIMISTIC_WRITE);
            if ("QUEUED".equals(attempt.getStatus())) ended(attempt, "FAILED", "queue_timeout", null);
        }
    }
    /** Parser/validator hot loops only inspect local liveness; they never deliver or commit output. */
    private void progress(Run run) {
        if (stopped || run.failureCode != null || running.get(run.work.attemptId()) != run) throw AiErrors.error("cancelled");
        if (System.currentTimeMillis() >= run.work.deadline() || run.stream != null && System.currentTimeMillis() >= run.stream.deadline()) throw AiErrors.error("execution_timeout");
    }
    /** Fresh durable ownership check at dispatch, model/tool and result boundaries. */
    private void active(Run run) {
        progress(run);
        var attempt = em.find(CoreAiTaskAttempt.class, run.work.attemptId()); live(attempt);
        if (!Objects.equals(run.work.fence(), attempt.getFence()) || !run.work.nodeId().equals(attempt.getNodeId())) throw AiErrors.error("cancelled");
    }
    private void check(Run run) {
        active(run); authorized(run.work.owner(), () -> { scene(run.work.input().scene()).authorize(run.work.context()); return null; });
    }
    private record RecoverySnapshot(io.dataease.api.ai.config.AiConfigDtos.Recovery policy, io.dataease.api.ai.conversation.AiConversationDtos.RecoveryProgress progress, String source, Integer maxModelRequests) { }
    private void recoveryProgress(Run run, AiRecovery.Progress progress) {
        String snapshot = encode(new RecoverySnapshot(run.stream.recovery().policy(), new io.dataease.api.ai.conversation.AiConversationDtos.RecoveryProgress(
                progress.stepId(), progress.stepKind(), progress.technicalRetries(), progress.corrections(), progress.reason()), run.recoverySource, run.maxModelRequests));
        boolean saved = Boolean.TRUE.equals(tx.execute(status -> em.createQuery("update CoreAiTaskAttempt a set a.recoveryJson=:progress where a.id=:id and a.status='RUNNING' and a.fence=:fence and a.nodeId=:node")
                .setParameter("progress", snapshot).setParameter("id", run.work.attemptId()).setParameter("fence", run.work.fence()).setParameter("node", run.work.nodeId()).executeUpdate() == 1));
        if (!saved) throw AiErrors.error("cancelled");
    }
    private void startRun(Run run) {
        try {
            synchronized (run) {
                progress(run);
                run.businessThread = Thread.currentThread();
            }
            var scene = scene(run.work.input().scene());
            if (scene instanceof AiBusinessTaskScene) {
                notifyMetadata(run, Map.of("id", run.work.taskId().toString(), "started", true));
            }
            authorized(run.work.owner(), () -> { execute(run, scene); return null; });
            if (scene instanceof AiBusinessTaskScene) terminal(run, "COMPLETED", null, null);
        } catch (RuntimeException failure) {
            fail(run, failure);
        } finally {
            synchronized (run) { run.businessThread = null; }
        }
    }

    private void execute(Run run, AiConversationScene scene) {
        check(run);
        var work = run.work;
        var attemptIdentity = em.find(CoreAiTaskAttempt.class, work.attemptId());
        var acceptedPolicy = attemptIdentity.getRecoveryJson() == null ? null : decode(attemptIdentity.getRecoveryJson(), RecoverySnapshot.class);
        if (acceptedPolicy != null && acceptedPolicy.maxModelRequests() != null) {
            run.maxModelRequests = acceptedPolicy.maxModelRequests();
        }
        if (scene instanceof AiBusinessTaskScene business) {
            executeBusiness(run, business, acceptedPolicy);
            return;
        }
        var definitions = scene.tools(work.context());
        String draft = AiPromptFingerprint.of(new Prompt(Objects.toString(work.input().sql(), "")));
        String version = work.attemptId() + ":" + work.fence();
        AiRuntimeManage.StreamHandle stream;
        AiToolProtocol.Input input = null;
        if (definitions.isEmpty()) {
            var prompt = new Prompt(List.of(new SystemMessage(work.context().instruction()), new UserMessage(work.input().text())));
            stream = runtime.getObject().streamTask(code(), work.taskId().toString(), new AiDataScope(work.taskId().toString(), version, AiPromptFingerprint.of(prompt), false, null), prompt, work.deadline(), run.maxModelRequests, attemptIdentity.getExecutionId());
        } else {
            run.transcript.add(AiToolProtocol.Message.text("system", work.context().instruction()));
            run.transcript.add(AiToolProtocol.Message.text("user", work.input().text())); input = new AiToolProtocol.Input(run.transcript, definitions);
            stream = runtime.getObject().streamTaskTools(code(), work.taskId().toString(), new AiDataScope(work.taskId().toString(), version, AiToolProtocol.fingerprint(input), false, null), input, work.deadline(), run.maxModelRequests, attemptIdentity.getExecutionId());
        }
        var capture = stream.recovery().audit();
        if (capture != null) capture.taskTimes(attemptIdentity.getCreatedAt(), attemptIdentity.getStartedAt(), attemptIdentity.getAuditRetentionDays());
        // Legacy records never had an acceptance snapshot. Do not infer one from current admin settings.
        if (acceptedPolicy != null && "ACCEPTED".equals(acceptedPolicy.source())) {
            stream.recovery().freeze(acceptedPolicy.policy()); run.recoverySource = "ACCEPTED";
        } else stream.recovery().freeze(new io.dataease.api.ai.config.AiConfigDtos.Recovery(0, 0, 1000));
        stream.recovery().link(new io.dataease.api.ai.runtime.AiExecutionLink(work.taskId().toString(), work.attemptId().toString(), attemptIdentity.getAttemptNumber(),
                attemptIdentity.getSourceAttemptId() == null ? null : attemptIdentity.getSourceAttemptId().toString()));
        run.stream = stream;
        stream.recovery().observe(progress -> recoveryProgress(run, progress));
        bindModel(work, stream.executionId(), stream.model());
        run.stage = "MODEL";
        if (stream instanceof AiRuntimeManage.ToolStreaming tools) tools.send(input, () -> progress(run), value -> append(run, value), step -> step(run, step), failure -> fail(run, failure));
        else ((AiRuntimeManage.Streaming) stream).start(() -> progress(run), value -> append(run, value), () -> complete(run, draft), failure -> fail(run, failure));
    }
    private void bindModel(Work work, String executionId, AiRuntimeManage.ModelSnapshot model) {
        // Pin actual selected model before any network send; a failed state commit cannot submit a request.
        boolean saved = Boolean.TRUE.equals(tx.execute(status -> em.createQuery("update CoreAiTaskAttempt a set a.modelId=:model, a.modelRevision=:revision, a.credentialRevision=:credential, a.modelIdentifier=:identifier, a.deadline=:deadline, a.executionId=:execution where a.id=:id and a.status='RUNNING' and a.fence=:fence and a.nodeId=:node")
                .setParameter("model", model.id()).setParameter("revision", model.revision()).setParameter("credential", model.credentialRevision()).setParameter("identifier", model.identifier())
                .setParameter("deadline", work.deadline()).setParameter("execution", executionId).setParameter("id", work.attemptId()).setParameter("fence", work.fence()).setParameter("node", work.nodeId()).executeUpdate() == 1));
        if (!saved) throw AiErrors.error("cancelled");
    }
    private void executeBusiness(Run run, AiBusinessTaskScene scene, RecoverySnapshot acceptedPolicy) {
        var work = run.work;
        var version = work.attemptId() + ":" + work.fence();
        var scope = new AiDataScope(work.taskId().toString(), version, null, false, null);
        var calls = runtime.getObject().businessCalls(code(), scope, work.businessAudit(),
                acceptedPolicy != null && "ACCEPTED".equals(acceptedPolicy.source()) ? acceptedPolicy.policy()
                        : new AiConfigDtos.Recovery(0, 0, 1000), run.maxModelRequests);
        bindModel(work, work.businessAudit().executionId(), calls.model());
        scene.execute(work.context(), new AiBusinessTaskScene.Execution() {
            @Override
            public void check() {
                AiTaskManage.this.check(run);
            }

            @Override
            public void onItemTimeout(java.util.function.Supplier<AiBusinessTaskScene.BatchProgress> summary) {
                run.itemTimeout = summary;
            }

            @Override
            public void itemFailed(String item, RuntimeException cause) {
                var evidence = diagnostics(run, cause);
                var items = new ArrayList<>(run.failedItems);
                items.add(new FailedItem(item, AiErrors.taskCode(cause), evidence.stage(), evidence.httpStatus(), evidence.providerCode()));
                run.failedItems = List.copyOf(items);
                run.lastItemFailure = cause;
            }

            @Override
            public void preview(String summary, String text) {
                publish(summary, text, List.of());
            }

            @Override
            public void tableProgress(List<io.dataease.api.ds.DatasourceMetadataAiApi.TableProgress> tables) {
                publish(null, null, List.copyOf(tables));
            }

            private void publish(String summary, String text, List<io.dataease.api.ds.DatasourceMetadataAiApi.TableProgress> tables) {
                long revision = run.preview == null ? 1 : run.preview.revision() + 1;
                run.preview = new Preview(work.taskId().toString(), revision, summary, text, tables);
                if (running.get(work.attemptId()) == run) notifyMetadata(run, run.preview);
            }

            @Override
            public <T> T call(Prompt prompt, java.util.function.Function<String, T> validate) {
                return stream(prompt, null, validate);
            }

            @Override
            public <T> T stream(Prompt prompt, java.util.function.Consumer<String> delta,
                                java.util.function.Function<String, T> validate) {
                run.stage = "MODEL";
                check();
                var attempt = work.businessAudit();
                String result = calls.send().apply(prompt, delta).getResult().getOutput().getText();
                try {
                    run.stage = "VALIDATE";
                    int failures = run.failedItems.size();
                    T validated = validate.apply(result);
                    if (run.failedItems.size() > failures) attempt.validationFailed();
                    run.stage = "PREPARE";
                    return validated;
                } catch (RuntimeException invalid) {
                    attempt.validationFailed();
                    throw invalid;
                }
            }

            @Override
            public <T> T write(java.util.function.Supplier<T> operation) {
                run.stage = "WRITE";
                check();
                T saved = tx.execute(status -> {
                    em.find(CoreAiTask.class, work.taskId(), LockModeType.PESSIMISTIC_WRITE);
                    var attempt = em.find(CoreAiTaskAttempt.class, work.attemptId(), LockModeType.PESSIMISTIC_WRITE);
                    em.refresh(attempt);
                    active(run);
                    T summary = operation.get();
                    progress(run);
                    saveBusinessProgress(attempt, work.context(), work.input().editorId(), summary, run.failedItems);
                    // The terminal writer takes the same attempt lock. Never replace this write with a timeout.
                    run.itemTimeout = null;
                    return summary;
                });
                run.hasBatchProgress = hasBatchProgress(saved);
                run.stage = "PREPARE";
                return saved;
            }
        });
        check(run);
    }

    private void saveBusinessProgress(CoreAiTaskAttempt attempt, AiConversationScene.Context context, String editorId,
                                      Object summary, List<FailedItem> failures) {
        attempt.setResultJson(encode(new Result("BUSINESS_SUMMARY", encode(summary), null,
                context.resourceId(), context.resourceName(), context.revision(), editorId, null)));
        if (summary instanceof AiBusinessTaskScene.BatchProgress batch) {
            attempt.setAuditDiagnostics(encode(new TaskDiagnostics(null, null, null, failures,
                    !failures.isEmpty() && hasBatchProgress(batch)).withMetadata(batch.metadata())));
        }
    }

    private void append(Run run, String value) {
        synchronized (run) {
            progress(run); if (run.text.length() + value.length() > 262144) throw AiErrors.error("output_limit"); run.text.append(value);
        }
    }
    private void step(Run run, AiToolProtocol.Step step) {
        try {
            run.stage = "TOOL";
            check(run); var stream = (AiRuntimeManage.ToolStreaming) run.stream; stream.verifyStep();
            if (step.calls().isEmpty()) {
                complete(run, AiPromptFingerprint.of(new Prompt(Objects.toString(run.work.input().sql(), "")))); return;
            }
            if (step.calls().size() != 1) throw AiErrors.error("tool_batch_limit");
            var call = step.calls().get(0); var scene = scene(run.work.input().scene());
            if (run.ids.contains(call.id()))
                throw AiToolProtocol.duplicateCallId();
            var definition = AiToolProtocol.declared(scene.tools(run.work.context()), call);
            Map<String, String> arguments;
            try { arguments = AiToolProtocol.arguments(definition, call); }
            catch (AiErrors.Failure malformed) {
                if (!"tool_arguments_invalid".equals(malformed.safeCode())) throw malformed;
                String feedback = AiToolProtocol.correction(call, stream.recovery(), run.invalidRequests, malformed); stream.result(feedback);
                run.transcript.add(AiToolProtocol.Message.assistant(step)); run.transcript.add(AiToolProtocol.Message.result(call, feedback));
                run.stage = "MODEL";
                stream.send(new AiToolProtocol.Input(run.transcript, scene.tools(run.work.context())), () -> progress(run), value -> append(run, value), next -> step(run, next), failure -> fail(run, failure));
                return;
            }
            if (!run.requests.add(call.name() + ":" + new TreeMap<>(arguments)))
                throw AiToolProtocol.repeatedRequest();
            run.ids.add(call.id());
            java.util.function.Supplier<String> execute = () -> authorized(run.work.owner(), () -> {
                check(run); stream.verifyStep();
                String value = scene.execute(run.work.context(), call.name(), arguments, () -> progress(run), stream.deadline());
                check(run); stream.verifyStep(); return value;
            });
            if (definition.retrySafety() == AiToolProtocol.RetrySafety.UNKNOWN) {
                boolean safeSaved = Boolean.TRUE.equals(tx.execute(status -> em.createQuery("update CoreAiTaskAttempt a set a.retrySafe=false where a.id=:id and a.status='RUNNING' and a.fence=:fence and a.nodeId=:node")
                        .setParameter("id", run.work.attemptId()).setParameter("fence", run.work.fence()).setParameter("node", run.work.nodeId()).executeUpdate() == 1));
                if (!safeSaved) throw AiErrors.error("cancelled");
                run.unsafeToolInFlight = true;
            }
            String result = stream.recovery().execute("TOOL", stream.deadline(), () -> progress(run),
                    () -> definition.retrySafety() == AiToolProtocol.RetrySafety.UNKNOWN, () -> stream.recovery().tool(call.id(), call.name(), arguments, execute));
            run.unsafeToolInFlight = false;
            active(run); stream.result(result);
            if (AiToolProtocol.invalidResult(result) && !stream.recovery().correct(call.name() + ":" + new TreeMap<>(arguments))) throw AiErrors.error("invalid");
            run.tools.add(new Tool(call.id(), call.name(), "SUCCEEDED", arguments, result));
            run.transcript.add(AiToolProtocol.Message.assistant(step)); run.transcript.add(AiToolProtocol.Message.result(call, result));
            run.stage = "MODEL";
            stream.send(new AiToolProtocol.Input(run.transcript, scene.tools(run.work.context())), () -> progress(run), value -> append(run, value), next -> step(run, next), failure -> fail(run, failure));
        } catch (RuntimeException failure) { fail(run, failure); }
    }
    private void complete(Run run, String draft) {
        complete(run, draft, false);
    }
    private void complete(Run run, String draft, boolean requireCandidate) {
        try {
            run.stage = "DELIVER";
            check(run); run.stream.verifyDelivery();
            if (!requireCandidate && run.text.toString().isBlank()) throw AiErrors.error("response_invalid");
            var scene = scene(run.work.input().scene());
            Result result = scene.result(run.work.context(), run.text.toString(), run.tools, run.work.input().editorId(), draft);
            if (requireCandidate && !scene.applicable(result)) { fail(run, "step_limit", diagnostics(run, null)); return; }
            String encoded = encode(result);
            if (encoded.getBytes(StandardCharsets.UTF_8).length > 1048576) throw AiErrors.error("output_limit");
            terminal(run, "COMPLETED", null, encoded);
        } catch (RuntimeException failure) { fail(run, failure); }
    }
    private static boolean hasBatchProgress(Object summary) {
        return summary instanceof AiBusinessTaskScene.BatchProgress progress && progress.written() > 0;
    }
    private static TaskDiagnostics diagnostics(Run run, Throwable failure) {
        var known = failure instanceof AiErrors.Failure error ? error : null;
        var items = run.failedItems;
        var details = known == null ? null : AiErrors.diagnostics(known.safeCode(), known, run.stage);
        if (details != null && items.isEmpty() && !run.hasBatchProgress) {
            if (run.stream != null && "MODEL".equals(run.stage) && "RESPONSE".equals(details.stage())) return details;
            if ("TOOL_VALIDATION".equals(details.stage()) || "TOOL_RESULT".equals(details.stage())
                    || "TOOL".equals(details.stage()) && details.reason() != null) return details;
        }
        // Persisting the failed item's summary is a separate write from the operation that failed.
        String stage = failure != null && failure == run.lastItemFailure && !items.isEmpty()
                ? items.getLast().stage() : run.stage;
        if (details != null && "MODEL".equals(run.stage) && "PREPARE".equals(details.stage())) stage = details.stage();
        return new TaskDiagnostics(stage, known == null ? null : known.httpStatus(), known == null ? null : known.providerCode(),
                items, run.hasBatchProgress);
    }
    private void fail(Run run, Throwable failure) {
        String code = run.unsafeToolInFlight ? "outcome_unknown" : AiErrors.taskCode(failure);
        if ("step_limit".equals(code) && run.stream instanceof AiRuntimeManage.ToolStreaming) {
            complete(run, AiPromptFingerprint.of(new Prompt(Objects.toString(run.work.input().sql(), ""))), true);
            return;
        }
        LogUtil.error("AI task failed: taskId=" + run.work.taskId()
                + ", attemptId=" + run.work.attemptId()
                + ", scene=" + run.work.input().scene() + ", errorCode=" + code, failure);
        if (scenes.get(run.work.input().scene()) instanceof AiBusinessTaskScene) {
            run.failureStackTrace = io.dataease.ai.support.AiFailureTrace.format(failure);
        }
        fail(run, code, diagnostics(run, failure));
    }
    private void fail(Run run, String code, TaskDiagnostics diagnostics) {
        try {
            String detail = run.failureStackTrace == null ? null : encode(new Result("BUSINESS_FAILURE", run.failureStackTrace,
                    null, run.work.context().resourceId(), run.work.context().resourceName(), run.work.context().revision(), run.work.input().editorId(), null));
            terminal(run, Set.of("disabled", "organization_disabled", "forbidden", "scope_changed", "conflict", "model_unavailable").contains(code) ? "CANCELLED" : "FAILED", code, detail, diagnostics);
        }
        catch (RuntimeException unavailable) {
            LogUtil.error("AI task failure state could not be saved: taskId=" + run.work.taskId()
                    + ", attemptId=" + run.work.attemptId() + ", errorCode=" + code, unavailable);
            // Keep a bounded slot until a failure terminal can commit; never strand RUNNING under a healthy node.
            close(run); run.pendingDiagnostics = diagnostics; run.failureCode = code;
            // terminal() retains the registered slot on commit failure; never resurrect a
            // slot concurrently removed by a committed cancellation or shutdown.
        }
    }
    private void terminal(Run run, String state, String error, String result) {
        terminal(run, state, error, result, null);
    }
    private void terminal(Run run, String state, String error, String result, TaskDiagnostics diagnostics) {
        try {
            tx.executeWithoutResult(status -> {
                // The lock orders terminal commit against cancellation/retry. DB ownership is the final arbiter.
                coordinate();
                em.find(CoreAiTask.class, run.work.taskId(), LockModeType.PESSIMISTIC_WRITE);
                var attempt = em.find(CoreAiTaskAttempt.class, run.work.attemptId(), LockModeType.PESSIMISTIC_WRITE);
                if (attempt == null) return;
                if (attempt.getFinishedAt() != null) {
                    finishAuditAfterCommit(run, attempt.getStatus(), attempt.getErrorCode(), attempt.getFinishedAt());
                    return;
                }
                if (!"RUNNING".equals(attempt.getStatus()) || !Objects.equals(attempt.getFence(), run.work.fence()) || !run.work.nodeId().equals(attempt.getNodeId())) return;
                live(attempt);
                String savedResult = result;
                if (result != null && "BUSINESS_FAILURE".equals(decode(result, Result.class).type())) {
                    var failure = decode(result, Result.class);
                    String summary = attempt.getResultJson() == null ? null : decode(attempt.getResultJson(), Result.class).text();
                    var timeout = run.itemTimeout;
                    if ("execution_timeout".equals(error) && timeout != null && diagnostics != null) {
                        var stopped = timeout.get();
                        summary = encode(stopped);
                        attempt.setAuditDiagnostics(encode(diagnostics.withMetadata(stopped.metadata())));
                    }
                    savedResult = encode(new Result("BUSINESS_FAILURE", encode(new BusinessFailure(summary, failure.text())),
                            null, run.work.context().resourceId(), run.work.context().resourceName(), run.work.context().revision(), run.work.input().editorId(), null));
                }
                ended(attempt, state, error, savedResult, diagnostics); em.flush();
            });
            running.remove(run.work.attemptId(), run);
            if (scenes.get(run.work.input().scene()) instanceof AiBusinessTaskScene) {
                notifyMetadata(run, Map.of("id", run.work.taskId().toString(), "finished", true));
            }
        } finally { close(run); wakeup.release(); }
    }
    private void close(Run run) {
        if (run.stream != null) run.stream.close();
        synchronized (run) {
            if (run.businessThread != null && run.businessThread != Thread.currentThread()) run.businessThread.interrupt();
        }
    }
    private void interruptOwn() {
        if (nodeId != null) interrupted(nodeId);
    }
    @PreDestroy public void destroy() {
        synchronized (leaseLock) { stopped = true; }
        scheduler.shutdownNow(); heartbeat.shutdownNow(); monitor.shutdownNow(); workers.shutdownNow();
        try {
            if (started.get()) { try { interruptOwn(); } finally { running.values().forEach(this::close); running.clear(); } }
        } finally {
            var slots = List.copyOf(sdkDeadlines.keySet());
            sdkDeadlines.clear();
            releaseSdk(slots);
        }
    }
}

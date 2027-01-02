package io.dataease.ai.engine.runtime;

import io.dataease.ai.audit.AiAuditManage;
import io.dataease.ai.configuration.AiConfigurationManage;
import io.dataease.ai.dao.entity.*;
import io.dataease.ai.dao.repository.CoreAiOrgPolicyRepository;
import io.dataease.ai.security.credential.AiSecrets;
import io.dataease.ai.security.identity.AiAccess;
import io.dataease.ai.security.identity.AiIdentityScope;
import io.dataease.ai.security.identity.AiDeploymentMode;
import io.dataease.ai.support.AiErrors;

import io.dataease.api.ai.audit.AiAuditApi.TaskDiagnostics;
import io.dataease.api.ai.conversation.AiVisualizationDtos;
import io.dataease.api.ai.runtime.*;
import io.dataease.permission.util.V3UserUtil;
import org.springframework.ai.chat.model.*;
import org.springframework.ai.chat.prompt.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.context.request.*;
import reactor.core.publisher.Flux;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import java.util.stream.Collectors;

/** 原生 Spring AI 公共模型边界；无管理权限要求，无任意选模入口。 */
@Component
public class AiRuntimeManage implements AiContextFactory, AiModelProvider {
    private record Context(String executionId, String feature, Long actorId, Long organizationId, boolean background,
            long deadline, RequestAttributes request, String proxyBinding, String taskId, String taskVersion, AiDataScope scope, AiDeploymentMode.State deployment, String usageRevision, ExecutionSnapshot snapshot) implements AiExecutionContext {
        @Override public long deadline() {
            var ticket = snapshot.lifecycle.ticket;
            return ticket == null ? deadline : ticket.deadline();
        }
        @Override public void close() { snapshot.lifecycle.close(); }
        public Long proxyOrganizationId() { return proxyBinding != null && !proxyBinding.endsWith(":none") ? organizationId : null; }
    }
    private record ExecutionSnapshot(CoreAiSetting settings, CoreAiModel model, AiAccess.AcceptedUsage usage, AiRecovery recovery, Lifecycle lifecycle) {
        ExecutionSnapshot(CoreAiSetting settings, CoreAiModel model, AiAccess.AcceptedUsage usage, AiRecovery recovery) {
            this(settings, model, usage, recovery, new Lifecycle());
        }
    }
    private static final class Lifecycle {
        volatile AiAdmission.Ticket ticket;
        volatile io.dataease.ai.engine.task.AiTaskManage.SdkSlot backgroundSlot;
        boolean externalTask;
        String datasetRef;
        AiAuditManage.Session capture;
        boolean closed;
        synchronized void fail(RuntimeException failure) {
            if (capture == null || closed) return;
            String code = AiErrors.code(failure);
            if ("cancelled".equals(code)) capture.end("CANCELLED");
            else capture.end("FAILED", null, code);
        }
        synchronized void close() {
            if (closed) return;
            closed = true;
            try {
                if (capture != null) capture.end("COMPLETED");
            } finally {
                if (ticket != null) ticket.close();
                if (backgroundSlot != null) backgroundSlot.close();
            }
        }
    }
    private AiAdmission.Ticket admit(Context context) {
        var life = context.snapshot().lifecycle;
        synchronized (life) {
            if (life.closed) throw AiErrors.error("cancelled");
            if (life.ticket == null) {
                life.ticket = transport.admission().enter(settings(context));
                if (context.request() != null) context.request().registerDestructionCallback("de-ai-" + context.executionId(),
                        life::close, RequestAttributes.SCOPE_REQUEST);
            }
            return life.ticket;
        }
    }
    private CoreAiSetting settings(Context context) { return context.snapshot().settings(); }
    private final Map<String, AiFeature> features;
    private final AiConfigurationManage configuration;
    private final CoreAiOrgPolicyRepository policies;
    private final AiSecrets secrets;
    private final AiTransport transport;
    private final ObjectMapper json;
    private final AiAccess access;
    private final AiAuditManage audit;
    private final AiReviewImages reviewImages = new AiReviewImages();

    @Scheduled(fixedDelay = 15000)
    void expireReviewImages() { reviewImages.cleanUp(); }

    public AiRuntimeManage(ObjectProvider<AiFeature> features, AiConfigurationManage configuration,
                           CoreAiOrgPolicyRepository policies, AiSecrets secrets, AiTransport transport, ObjectMapper json, AiAccess access) {
        this(features, configuration, policies, secrets, transport, json, access, null);
    }
    @org.springframework.beans.factory.annotation.Autowired
    public AiRuntimeManage(ObjectProvider<AiFeature> features, AiConfigurationManage configuration,
                           CoreAiOrgPolicyRepository policies, AiSecrets secrets, AiTransport transport, ObjectMapper json, AiAccess access, AiAuditManage audit) {
        this.audit = audit;
        this.features = features.stream().collect(Collectors.toUnmodifiableMap(AiFeature::code, f -> f));
        this.configuration = configuration; this.policies = policies; this.secrets = secrets; this.transport = transport; this.json = json; this.access = access;
    }
    @Override public AiExecutionContext current(String feature, AiDataScope scope) {
        return foreground(feature, scope, false);
    }
    /** Delivery and history validation are part of the same audited synchronous turn. */
    public <T> T conversation(String feature, AiDataScope scope, String datasetRef,
                              java.util.function.Function<AiExecutionContext, T> turn) {
        var context = foreground(feature, scope, true);
        context.snapshot().lifecycle.datasetRef = datasetRef;
        try {
            return turn.apply(context);
        } catch (RuntimeException failure) {
            context.snapshot().lifecycle.fail(failure);
            throw failure;
        } finally {
            context.close();
        }
    }
    private Context foreground(String feature, AiDataScope scope, boolean conversation) {
        Objects.requireNonNull(scope); feature(feature);
        if (V3UserUtil.getUid() == null || V3UserUtil.getLink() != null || RequestContextHolder.getRequestAttributes() == null) throw AiErrors.error("forbidden");
        AiAccess.Identity identity = access.capture();
        var usage = conversation ? access.acceptUsage(identity) : null;
        if (!conversation) access.verify(identity, false);
        CoreAiSetting settings = json.convertValue(configuration.setting(), CoreAiSetting.class);
        CoreAiOrgPolicy policy = enabledPolicy(identity.organization(), settings);
        CoreAiModel model = json.convertValue(resolveModel(settings, policy), CoreAiModel.class);
        Context context = new Context(UUID.randomUUID().toString(), feature, identity.actor(), identity.organization(), false,
                System.currentTimeMillis() + settings.getInteractiveTimeoutSeconds() * 1000L,
                RequestContextHolder.getRequestAttributes(), binding(), null, null, scope, identity.deployment(), conversation ? null : usageRevision(settings, policy),
                new ExecutionSnapshot(settings, model, usage, new AiRecovery(settings)));
        if (conversation) resolve(context, settings);
        return context;
    }
    @Override public AiExecutionContext task(String feature, String taskId, AiDataScope scope) {
        Context c = (Context) task(feature, taskId, scope, Long.MAX_VALUE);
        c.snapshot().lifecycle.externalTask = true;
        return c;
    }
    public AiExecutionContext task(String feature, String taskId, AiDataScope scope, long deadline) {
        return task(feature, taskId, scope, deadline, UUID.randomUUID().toString());
    }
    private Context task(String feature, String taskId, AiDataScope scope, long deadline, String executionId) {
        Objects.requireNonNull(scope);
        if (taskId == null || taskId.isBlank()) throw AiErrors.error("invalid");
        AiFeature.TaskIdentity identity = feature(feature).taskIdentity(taskId);
        if (identity == null || identity.actorId() == null || identity.identityVersion() == null) throw AiErrors.error("forbidden");
        AiDeploymentMode.State deployment = access.mode();
        access.verify(new AiAccess.Identity(identity.actorId(), identity.organizationId(), identity.proxyOrganizationId(), deployment), false);
        var settings = json.convertValue(configuration.setting(), CoreAiSetting.class);
        var policy = enabledPolicy(identity.organizationId(), settings);
        var model = json.convertValue(resolveModel(settings, policy), CoreAiModel.class);
        return new Context(executionId, feature, identity.actorId(), identity.organizationId(), true,
                deadline == Long.MAX_VALUE ? System.currentTimeMillis() + settings.getBackgroundTimeoutSeconds() * 1000L : deadline,
                null, identity.actorId() + ":" + (identity.proxyOrganizationId() == null ? "none" : identity.proxyOrganizationId()), taskId, identity.identityVersion(), scope, deployment, usageRevision(settings, policy), new ExecutionSnapshot(settings, model, null, new AiRecovery(settings)));
    }
    @Override public ChatModel current(AiExecutionContext value) {
        if (!(value instanceof Context context)) throw AiErrors.error("forbidden");
        return current(context, null, null);
    }
    /** All validated prompts emitted by a durable business attempt share its selected model, limits and retry budget. */
    public record BusinessCalls(ModelSnapshot model, java.util.function.BiFunction<Prompt, java.util.function.Consumer<String>, ChatResponse> send) { }
    public BusinessCalls businessCalls(String feature, AiDataScope scope,
            AiAuditManage.TaskAttempt attempt, io.dataease.api.ai.config.AiConfigDtos.Recovery policy, int maxRequests) {
        var c = (Context) task(feature, attempt.taskId(), scope, attempt.deadline());
        var recovery = new AiRecovery(settings(c), maxRequests);
        recovery.freeze(policy);
        var snapshot = new ExecutionSnapshot(settings(c), c.snapshot().model(), null, recovery);
        var model = snapshot.model();
        return new BusinessCalls(new ModelSnapshot(model.getId(), model.getConfigRevision(), model.getCredentialRevision(), model.getModelIdentifier()), (prompt, delta) -> {
            var bound = new AiDataScope(scope.reference(), scope.permissionVersion(), AiPromptFingerprint.of(prompt), false, null);
            var context = new Context(c.executionId(), c.feature(), c.actorId(), c.organizationId(), true, c.deadline(),
                    c.request(), c.proxyBinding(), c.taskId(), c.taskVersion(), bound, c.deployment(), c.usageRevision(), snapshot);
            return current(context, attempt, delta).call(prompt);
        });
    }
    private ChatModel current(Context context, AiAuditManage.TaskAttempt attempt,
                              java.util.function.Consumer<String> delta) {
        caller(context);
        return new ChatModel() {
            @Override public ChatResponse call(Prompt prompt) {
                caller(context);
                if (TransactionSynchronizationManager.isActualTransactionActive()) throw AiErrors.error("transaction_active");
                CoreAiSetting s = settings(context);
                CoreAiModel model = resolve(context, s);
                Prompt finalPrompt = AiPromptPolicy.constrain(prompt, model.getModelIdentifier(), s.getMaxOutputTokens(), s.getMaxInputChars(), json, model.getOutputTokenParameter());
                if (context.scope().inputFingerprint() != null && !AiPromptFingerprint.of(finalPrompt).equals(context.scope().inputFingerprint())) throw AiErrors.error("scope_changed");
                inspect(context, finalPrompt);
                var connection = new AiConfigurationManage.Connection(model.getId(), model.getConfigRevision(), model.getProvider(),
                        model.getBaseUrl(), secrets.decrypt(model.getKeyEnvelope(), model.getId()), model.getModelIdentifier());
                Runnable verifyPolicy = () -> { inspect(context, finalPrompt); resolve(context, s); };
                // Transport runs policy rechecks on its own HTTP worker; install the trusted task identity there.
                Runnable recheck = context.snapshot().usage() != null ? verifyPolicy : () ->
                        new AiIdentityScope(access).call(new AiAccess.Identity(context.actorId(), context.organizationId(),
                                context.proxyOrganizationId(), context.deployment()), () -> {
                            verifyPolicy.run();
                            return null;
                        });
                var snapshot = new ModelSnapshot(model.getId(), model.getConfigRevision(), model.getCredentialRevision(), model.getModelIdentifier());
                var recovery = context.snapshot().recovery();
                var life = context.snapshot().lifecycle;
                var ticket = context.background() ? null : admit(context);
                AiAuditManage.Session capture;
                synchronized (life) {
                    if (life.closed) throw AiErrors.error("cancelled");
                    if (life.externalTask && life.backgroundSlot == null)
                        life.backgroundSlot = configuration.admitSdk(context);
                    if (audit != null && attempt == null && life.capture == null) {
                        life.capture = auditSession(context, snapshot, s.getRevision(), recovery, s.getAuditRetentionDays());
                        if (life.datasetRef != null) life.capture.bindConversation(context.scope().reference(), life.datasetRef);
                        if (ticket != null) life.capture.acceptForeground(ticket);
                    }
                    capture = life.capture;
                }
                try {
                    long nextCheck = System.currentTimeMillis() + 1000;
                    if (ticket != null) while (!ticket.tryStart()) {
                        if (System.currentTimeMillis() >= nextCheck) {
                            recheck.run();
                            nextCheck = System.currentTimeMillis() + 1000;
                        }
                        try { Thread.sleep(100); }
                        catch (InterruptedException stopped) { Thread.currentThread().interrupt(); throw AiErrors.error("cancelled"); }
                    }
                    long deadline = context.deadline();
                    if (capture != null && ticket != null) capture.startForeground(ticket);
                    recheck.run();
                    AiAuditManage.ModelCapture modelCapture = capture == null ? null : capture::beginModel;
                    if (audit != null && attempt != null) modelCapture = attempt.model(audit, context, snapshot, s.getRevision(),
                            feature(context.feature()).auditReference(context), s.getAuditRetentionDays(), recovery);
                    ChatResponse response = delta == null
                            ? transport.callModel(connection, s, finalPrompt, deadline, recheck, modelCapture, recovery)
                            : transport.streamBusiness(connection, s, finalPrompt, deadline, recheck, modelCapture, recovery, delta);
                    caller(context); recheck.run();
                    if (!context.background() && feature(context.feature()) instanceof AiToolConversationFeature
                            && response.getResult().getOutput().getText().contains(connection.key()))
                        throw AiErrors.error("response_invalid");
                    if (System.currentTimeMillis() >= deadline) throw AiErrors.error("execution_timeout");
                    return response;
                } catch (RuntimeException failure) {
                    life.fail(failure);
                    if (context.snapshot().lifecycle.ticket != null || context.snapshot().lifecycle.externalTask)
                        context.close();
                    throw failure;
                }
            }
            @Override public Flux<ChatResponse> stream(Prompt prompt) { return Flux.error(AiErrors.unsupported("operation_unavailable")); }
            @Override public ChatOptions getDefaultOptions() { return ChatOptions.builder().build(); }
        };
    }
    public void recordExecutionRequest(String executionId) {
        if (audit != null) audit.recordRequest(executionId, null, null);
    }

    public AiErrors.Refusal reject(AiAccess.Identity owner, String feature, String stage, String reason) {
        var refusal = reject(owner, feature, stage, reason, null, null);
        return refusal != null ? refusal : new AiErrors.Refusal(reason, null);
    }

    public AiErrors.Refusal reject(AiAccess.Identity owner, String feature, String stage, String reason,
                                   String submission, String receiptKey) {
        return audit == null ? new AiErrors.Refusal(reason, null)
                : audit.recordRejection(owner, feature, stage, reason, submission, receiptKey);
    }

    public void checkSubmissionRefusal(String receiptKey) {
        var refusal = audit == null ? null : audit.submissionRefusal(receiptKey);
        if (refusal != null) throw refusal.replay();
    }

    public boolean wasConversationInvalidated(String sessionId, String executionId) {
        return audit != null && audit.wasConversationInvalidated(sessionId, executionId);
    }

    public void syncTaskAudit(Long attemptId) {
        if (audit != null) audit.syncTask(attemptId);
    }

    public void recordTaskRequest(Long taskId, Long attemptId) {
        if (audit != null) audit.recordRequest(null, taskId.toString(), attemptId == null ? null : attemptId.toString());
    }

    private AiAuditManage.Session auditSession(Context context, ModelSnapshot model, Long settingsRevision, AiRecovery recovery, int retentionDays) {
        return audit.session(context, model, settingsRevision, recovery, feature(context.feature()).auditReference(context), retentionDays);
    }
    /** Created only in the authenticated request; the worker receives no Servlet state or request-bound model. */
    public record ModelSnapshot(Long id, Long revision, Long credentialRevision, String identifier) { }

    private enum ReviewMode { DISABLED, MASKED, ORIGINAL }

    private ReviewMode reviewMode(Context ctx, ModelSnapshot expected) {
        if (ctx.background() || !"development-assistant".equals(ctx.feature())) return ReviewMode.DISABLED;
        var live = configuration.setting();
        var policy = enabledPolicy(ctx.organizationId(), live);
        // Organization (including proxy) consent is independent of the administrator's system setting.
        boolean original;
        if (ctx.organizationId() != null) {
            if (policy == null || !Boolean.TRUE.equals(policy.getAllowReviewImages())) return ReviewMode.DISABLED;
            original = Boolean.TRUE.equals(policy.getAllowOriginalReviewImages());
        } else {
            if (!Boolean.TRUE.equals(live.getAllowReviewImages())) return ReviewMode.DISABLED;
            original = Boolean.TRUE.equals(live.getAllowOriginalReviewImages());
        }
        var model = resolveModel(live, policy);
        if (!expected.equals(new ModelSnapshot(model.getId(), model.getConfigRevision(),
                model.getCredentialRevision(), model.getModelIdentifier()))) return ReviewMode.DISABLED;
        return original ? ReviewMode.ORIGINAL : ReviewMode.MASKED;
    }

    private AiReviewImages.Scope reviewScope(Context ctx, ModelSnapshot model, String resource,
                                             AiVisualizationDtos.Open open, ReviewMode mode) {
        // A reference image and an editor screenshot cannot be substituted for one another.
        String target = "guide".equals(open.action()) ? "reference:" + resource : resource;
        return new AiReviewImages.Scope(ctx.actorId(), ctx.organizationId(), ctx.proxyOrganizationId(),
                ctx.deployment().revision(), model, target, open.canvasType(), open.draftRevision(), mode == ReviewMode.ORIGINAL);
    }

    /** The caller verified a creation or palette receipt. Never request pixels before a successful probe. */
    public AiVisualizationDtos.ReviewAccess prepareReview(String session, String version, String execution,
            ModelSnapshot expected, String resource, AiVisualizationDtos.Open open, AiVisualizationDtos.ReviewThumbnail thumbnail) {
        var probe = new AiReviewImages.Probe();
        var prompt = probe.prompt();
        var scope = new AiDataScope(session, version, AiPromptFingerprint.of(prompt), false, null);
        try (Context ctx = foreground("development-assistant", scope, true)) {
            var mode = reviewMode(ctx, expected);
            if (mode == ReviewMode.DISABLED || "guide".equals(open.action()) && mode != ReviewMode.ORIGINAL)
                return AiVisualizationDtos.ReviewAccess.textOnly();
            var owner = reviewScope(ctx, expected, resource, open, mode);
            if (thumbnail != null) {
                if (thumbnail.reference() && (!"create".equals(open.action()) || open.creative() == null
                        || open.creative().reference() == null)) throw AiErrors.error("scope_changed");
                return reviewImages.stage(owner, execution, thumbnail);
            }
            return reviewImages.negotiate(owner, execution, () -> {
                var attempt = stream(ctx, prompt, 1);
                attempt.recovery().usage().stage("vision");
                return attempt;
            }, probe, json);
        }
    }

    public interface StreamHandle extends AutoCloseable {
        AiAdmission.Ticket admitForeground();
        ModelSnapshot model();
        AiRecovery recovery();
        String executionId();
        long deadline();
        void verifyDelivery();
        default void finishAudit(String status) { if (recovery().audit() != null) recovery().audit().end(status); }
        default void finishAudit(String status, String cancellationReason, String failureCode, TaskDiagnostics details) {
            if (recovery().audit() != null) recovery().audit().end(status, cancellationReason, failureCode, details);
        }
        @Override void close();
    }
    // A provider can echo its Authorization key across frames. Hold only a matching prefix until
    // the next delta disambiguates it. Never put the key into author events or conversation history.
    private static final class ConversationText {
        private final String key;
        private final java.util.function.Consumer<String> output;
        private String pending = "";

        ConversationText(String key, java.util.function.Consumer<String> output) {
            this.key = key;
            this.output = output;
        }

        private String redact(String value) { return value.replace(key, "[SYSTEM_SECRET_REDACTED]"); }

        void append(String delta) {
            String value = redact(pending + delta);
            int kept = Math.min(value.length(), key.length() - 1);
            while (kept > 0 && !value.regionMatches(value.length() - kept, key, 0, kept)) kept--;
            int end = value.length() - kept;
            pending = value.substring(end);
            if (end > 0) output.accept(value.substring(0, end));
        }

        String finish() {
            String tail = pending;
            pending = "";
            if (!tail.isEmpty()) output.accept(tail);
            return tail;
        }

        AiToolProtocol.Step finish(AiToolProtocol.Step step, String carried) {
            if (step.calls().isEmpty()) finish();
            for (var call : step.calls()) {
                if (call.id().contains(key) || call.arguments().contains(key)) throw AiErrors.error("response_invalid");
            }
            return new AiToolProtocol.Step(redact(carried + step.text()), step.calls());
        }
    }

    public final class Streaming implements StreamHandle {
        private final Context context;
        private Prompt prompt;
        private AiConfigurationManage.Connection connection;
        private final CoreAiSetting settings;
        private Runnable verify;
        private final Runnable delivery;
        private AiTransport.Stream stream;
        private boolean exploring, grouping, reportScopeReviewed, planRetried, sectionsReviewed, dataReviewed, reviewCorrected, delegated, closed;
        private int drawingAttempts;
        private final ModelSnapshot model;
        private final AiRecovery recovery;
        private Streaming(Context context, Prompt prompt, AiConfigurationManage.Connection connection, CoreAiSetting settings, Runnable verify, Runnable delivery, ModelSnapshot model, Integer maxRequests) {
            this.stream = transport.stream(true); this.model = model;
            // Retain the accepted request budget throughout all technical retries.
            this.recovery = maxRequests == null ? context.snapshot().recovery() : new AiRecovery(settings, maxRequests);
            if (audit != null) recovery.audit(auditSession(context, model, settings.getRevision(), recovery, settings.getAuditRetentionDays()));
            this.context = context; this.prompt = prompt; this.connection = connection; this.settings = settings; this.verify = verify; this.delivery = delivery;
        }
        public String executionId() { return context.executionId(); }
        public ModelSnapshot model() { return model; }
        public AiRecovery recovery() { return recovery; }
        public long deadline() { return context.deadline(); }
        public AiAdmission.Ticket admitForeground() { return admit(context); }
        public void verifyDelivery() { delivery.run(); }
        public synchronized void start(Runnable progress, java.util.function.Consumer<String> delta, Runnable completed, java.util.function.Consumer<Throwable> failed) {
            start(null, context.deadline(), progress, delta, completed, failed);
        }
        public int inputLimit() { return settings.getMaxInputChars(); }

        /** One optional preflight, sharing this execution's authorization, model, deadline and usage. */
        public synchronized void explore(Prompt input, long deadline, Runnable progress, java.util.function.Consumer<String> delta,
                                         Runnable completed, java.util.function.Consumer<Throwable> failed) {
            if (connection == null || exploring || !"development-assistant".equals(context.feature()))
                throw AiErrors.error("cancelled");
            exploring = true;
            startDelegate(input, deadline, progress, delta, completed, failed);
        }

        /** Optional field pairing shares the original authorization, admission ticket, audit and turn budget. */
        public synchronized void groupMeasures(Prompt input, long deadline, boolean scopeReview, Runnable progress,
                                               java.util.function.Consumer<String> delta, Runnable completed,
                                               java.util.function.Consumer<Throwable> failed) {
            if (closed || !exploring || connection == null || reportScopeReviewed || (!scopeReview && grouping))
                throw AiErrors.error("cancelled");
            if (scopeReview) reportScopeReviewed = true;
            else grouping = true;
            startDelegate(input, deadline, progress, delta, completed, failed, BRIEF_CHARS);
        }

        /** Re-authorize the enriched content request under the same admission ticket. */
        public synchronized void resumePlan(Prompt input, Runnable progress, java.util.function.Consumer<String> delta,
                                            Runnable completed, java.util.function.Consumer<Throwable> failed) {
            if (!exploring || connection == null || closed) throw AiErrors.error("cancelled");
            connection = null;
            prompt = null;
            verify = null;
            startDelegate(input, context.deadline(), progress, delta, completed, failed);
        }

        /** One smaller, independently buffered plan before any review or illustration.
         * Reuse the accepted ticket, authorization, model, request counter and deadline. */
        public synchronized void retryPlan(Prompt input, boolean wholeReply, Runnable progress,
                                           java.util.function.Consumer<String> delta,
                                           Runnable completed, java.util.function.Consumer<Throwable> failed) {
            if (!exploring || connection != null || closed || planRetried || dataReviewed || delegated || drawingAttempts != 0)
                throw AiErrors.error("cancelled");
            planRetried = true;
            startDelegate(input, context.deadline(), progress, delta, completed, failed,
                    AiTransport.PlanBuffer.DEFAULT_LIMIT, wholeReply);
        }

        // Limit only the relevant JSON contract. A short art brief should never
        // consume the space reserved for an entire page of native components.
        private static final int BRIEF_CHARS = 4096;
        private static final int DRAWING_CHARS = 24576;

        public synchronized void startPlan(AiVisualizationDtos.Open open, Runnable progress,
                                           java.util.function.Consumer<String> delta, Runnable completed,
                                           java.util.function.Consumer<Throwable> failed) {
            int limit = AiTransport.PlanBuffer.DEFAULT_LIMIT;
            if (open != null && "illustrate".equals(open.action())) {
                boolean patch = open.illustration() != null && open.illustration().region() != null;
                limit = patch ? DRAWING_CHARS : BRIEF_CHARS;
            }
            start(null, context.deadline(), progress, delta, completed, failed, limit);
        }

        public synchronized void startReview(String resource, AiVisualizationDtos.Open open, Runnable progress,
                                             java.util.function.Consumer<String> delta, Runnable completed,
                                             java.util.function.Consumer<Throwable> failed) {
            var mode = reviewMode(context, model);
            var scope = reviewScope(context, model, resource, open, mode);
            if ("guide".equals(open.action()) && "reference".equals(open.purpose())) {
                if (mode != ReviewMode.ORIGINAL || open.creative() == null) throw AiErrors.error("scope_changed");
                var image = reviewImages.take(scope, open.creative().previewId());
                start(image, context.deadline(), progress, delta, completed, failed);
                return;
            }
            if (!"check".equals(open.action()) || mode == ReviewMode.DISABLED) throw AiErrors.error("scope_changed");
            var render = open.checkLayout().render();
            String before = render.designer() == null ? null : render.designer().beforeId();
            AiReviewImages.Image image;
            if (render.referenceId() != null) {
                image = reviewImages.againstReference(scope, render.referenceId(), before, render.previewId());
            } else {
                image = before == null ? reviewImages.take(scope, render.previewId())
                        : reviewImages.compare(scope, before, render.previewId());
            }
            // Both capture modes use the same execution and idle limits as text.
            start(image, context.deadline(), progress, delta, completed, failure -> {
                // An oversized answer does not invalidate a verified model's vision capability.
                // The designer may request one smaller revision using fresh, authorized frames.
                String code = AiErrors.taskCode(failure);
                boolean retryDesign = render.designer() != null && ("response_limit".equals(code) || "output_limit".equals(code));
                if (!"cancelled".equals(code) && !retryDesign) reviewImages.coolDown(model);
                failed.accept(failure);
            });
        }
        synchronized void start(AiReviewImages.Image image, long deadline, Runnable progress, java.util.function.Consumer<String> delta,
                                Runnable completed, java.util.function.Consumer<Throwable> failed) {
            start(image, deadline, progress, delta, completed, failed, 0);
        }

        private void start(AiReviewImages.Image image, long deadline, Runnable progress, java.util.function.Consumer<String> delta,
                           Runnable completed, java.util.function.Consumer<Throwable> failed, int planLimit) {
            if (connection == null) throw AiErrors.error("cancelled");
            try {
                var text = new ConversationText(connection.key(), delta);
                var accepted = verify;
                Runnable guard = image == null ? accepted : () -> {
                    accepted.run();
                    var mode = reviewMode(context, model);
                    if (mode == ReviewMode.DISABLED || image.original() && mode != ReviewMode.ORIGINAL)
                        throw AiErrors.error("scope_changed");
                };
                stream.start(connection, settings, prompt, deadline, guard, progress,
                        context.background() ? delta : text::append, () -> { text.finish(); completed.run(); }, failed, recovery, image, planLimit);
            } finally { connection = null; prompt = null; verify = null; }
        }
        /** One optional, editorial reordering before validation of the final data bindings. */
        public synchronized void reviewSections(Prompt input, long deadline, Runnable progress,
                                                java.util.function.Consumer<String> delta, Runnable completed,
                                                java.util.function.Consumer<Throwable> failed) {
            if (sectionsReviewed || dataReviewed || delegated || !"development-assistant".equals(context.feature()))
                throw AiErrors.error("cancelled");
            sectionsReviewed = true;
            startDelegate(input, deadline, progress, delta, completed, failed, BRIEF_CHARS);
        }

        /** Only a rejected role assignment may be retried once, before layout.
         * Both requests share the original model, identity, deadline and usage budget. */
        public synchronized void reviewData(Prompt input, long deadline, boolean correction, Runnable progress,
                                            java.util.function.Consumer<String> delta, Runnable completed,
                                            java.util.function.Consumer<Throwable> failed) {
            if (correction != dataReviewed || reviewCorrected || delegated || !"development-assistant".equals(context.feature()))
                throw AiErrors.error("cancelled");
            dataReviewed = true;
            reviewCorrected = correction;
            startDelegate(input, deadline, progress, delta, completed, failed);
        }

        /** Run one server-authored follow-up under the accepted model, identity, audit and request budget. */
        public synchronized void delegate(Prompt input, long deadline, Runnable progress, java.util.function.Consumer<String> delta,
                                          Runnable completed, java.util.function.Consumer<Throwable> failed) {
            if (delegated) throw AiErrors.error("cancelled");
            delegated = true;
            startDelegate(input, deadline, progress, delta, completed, failed);
        }

        /** At most two artwork placements. Each gets a draft, a format retry, optional layer assignment and two reviews.
         * The existing total request, deadline, authorisation and cancellation limits still apply. */
        public synchronized void illustrate(Prompt input, long deadline, Runnable progress, java.util.function.Consumer<String> delta,
                                            Runnable completed, java.util.function.Consumer<Throwable> failed) {
            // A standalone picture has one slot; a page can have a header and a backdrop.
            if (closed || context.background() || context.snapshot() == null || !"development-assistant".equals(context.feature()))
                throw AiErrors.error("cancelled");
            // Optional artwork can exhaust its own review budget. Keep the
            // verified draft and page instead of reporting a user cancellation.
            if (drawingAttempts >= (delegated ? 10 : 5)) throw AiErrors.error("step_limit");
            drawingAttempts++;
            startDelegate(input, deadline, progress, delta, completed, failed, DRAWING_CHARS);
        }

        private void startDelegate(Prompt input, long deadline, Runnable progress, java.util.function.Consumer<String> delta,
                                   Runnable completed, java.util.function.Consumer<Throwable> failed) {
            startDelegate(input, deadline, progress, delta, completed, failed, AiTransport.PlanBuffer.DEFAULT_LIMIT);
        }

        private void startDelegate(Prompt input, long deadline, Runnable progress, java.util.function.Consumer<String> delta,
                                   Runnable completed, java.util.function.Consumer<Throwable> failed, int planLimit) {
            startDelegate(input, deadline, progress, delta, completed, failed, planLimit, false);
        }

        private void startDelegate(Prompt input, long deadline, Runnable progress, java.util.function.Consumer<String> delta,
                                   Runnable completed, java.util.function.Consumer<Throwable> failed, int planLimit,
                                   boolean wholeReply) {
            if (closed || context.background() || context.snapshot() == null) throw AiErrors.error("cancelled");
            progress.run();
            recovery.usage().requireRemaining();
            var accepted = resolve(context, settings);
            Prompt child = AiPromptPolicy.constrain(input, accepted.getModelIdentifier(), settings.getMaxOutputTokens(),
                    settings.getMaxInputChars(), json, accepted.getOutputTokenParameter());
            var original = context.scope();
            var scope = new AiDataScope(original.reference(), original.permissionVersion(), AiPromptFingerprint.of(child), false, null);
            // The shared admission ticket tracks the whole turn. Keep the shorter stage deadline for transport.
            long stageDeadline = Math.min(context.deadline(), deadline);
            Context childContext = new Context(context.executionId(), context.feature(), context.actorId(), context.organizationId(), false,
                    stageDeadline, null, context.proxyBinding(), null, null, scope,
                    context.deployment(), context.usageRevision(), context.snapshot());
            Runnable recheck = () -> { resolve(childContext, settings); inspect(childContext, child); };
            var childConnection = new AiConfigurationManage.Connection(accepted.getId(), accepted.getConfigRevision(), accepted.getProvider(),
                    accepted.getBaseUrl(), secrets.decrypt(accepted.getKeyEnvelope(), accepted.getId()), accepted.getModelIdentifier());
            stream = wholeReply ? transport.planReply() : transport.stream(true);
            stream.start(childConnection, settings, child, stageDeadline, recheck, progress, delta, completed, failed, recovery, null, planLimit);
        }
        @Override public synchronized void close() {
            closed = true;
            stream.close();
            // A background attempt owns its audit outcome, even when transport closes before commit.
            if (!context.background()) { context.close(); finishAudit("CANCELLED"); }
            connection = null; prompt = null; verify = null;
        }
    }
    public Streaming stream(String feature, AiDataScope scope, Prompt input) {
        return stream(foreground(feature, scope, true), input, null);
    }
    public Streaming streamTask(String feature, String taskId, AiDataScope scope, Prompt input) {
        return stream((Context) task(feature, taskId, scope), input, null);
    }
    public Streaming streamTask(String feature, String taskId, AiDataScope scope, Prompt input, long deadline) {
        return stream((Context) task(feature, taskId, scope, deadline), input, null);
    }
    public Streaming streamTask(String feature, String taskId, AiDataScope scope, Prompt input, long deadline, int maxRequests) {
        return stream((Context) task(feature, taskId, scope, deadline), input, maxRequests);
    }
    public Streaming streamTask(String feature, String taskId, AiDataScope scope, Prompt input, long deadline, int maxRequests, String executionId) {
        return stream(task(feature, taskId, scope, deadline, executionId), input, maxRequests);
    }
    private Streaming stream(Context request, Prompt input, Integer maxRequests) {
        String feature = request.feature(); AiDataScope scope = request.scope();
        caller(request);
        if (TransactionSynchronizationManager.isActualTransactionActive()) throw AiErrors.error("transaction_active");
        if (!feature(feature).supportsStreaming() || scope.samples()) throw AiErrors.unsupported("operation_unavailable");
        CoreAiSetting original = settings(request);
        CoreAiModel model = resolve(request, original);
        Prompt prompt = AiPromptPolicy.constrain(input, model.getModelIdentifier(), original.getMaxOutputTokens(), original.getMaxInputChars(), json, model.getOutputTokenParameter());
        if (scope.inputFingerprint() != null && !AiPromptFingerprint.of(prompt).equals(scope.inputFingerprint())) throw AiErrors.error("scope_changed");
        inspect(request, prompt);
        // Detached immutable authorization coordinates; never copy RequestAttributes into a worker.
        Context detached = new Context(request.executionId(), request.feature(), request.actorId(), request.organizationId(), request.background(),
                request.deadline(), null, request.proxyBinding(), request.taskId(), request.taskVersion(), request.scope(), request.deployment(), request.usageRevision(), request.snapshot());
        var settings = json.convertValue(original, CoreAiSetting.class);
        var modelId = model.getId();
        var configRevision = model.getConfigRevision(); var credentialRevision = model.getCredentialRevision();
        Runnable verify = () -> { inspect(detached, prompt); resolve(detached, original, true); };
        Runnable delivery = () -> resolve(detached, original, false);
        var connection = new AiConfigurationManage.Connection(model.getId(), model.getConfigRevision(), model.getProvider(), model.getBaseUrl(),
                secrets.decrypt(model.getKeyEnvelope(), model.getId()), model.getModelIdentifier());
        // Only detached setting values enter admission; no JPA/request-bound entity crosses threads.
        return new Streaming(detached, prompt, connection, settings, verify, delivery, new ModelSnapshot(modelId, configRevision, credentialRevision, model.getModelIdentifier()), maxRequests);
    }
    /** Same execution/model snapshot across the entire bounded dialogue. No request or managed entity crosses threads. */
    public final class ToolStreaming implements StreamHandle {
        private final Context context;
        private final CoreAiSetting settings;
        private final Long modelId, configRevision, credentialRevision, settingRevision;
        private final AiToolProtocol.Budget budget;
        private final AiRecovery recovery;
        private final String modelIdentifier;
        private AiTransport.ToolStream active;
        private ConversationText authorText;
        private AiConfigurationManage.Connection connection;
        private volatile boolean closed;
        private ToolStreaming(Context context, CoreAiSetting settings, CoreAiModel model, int maxCallsPerReply, int maxModelRequests) {
            this.context = context; this.settings = settings; this.modelIdentifier = model.getModelIdentifier();
            modelId = model.getId(); configRevision = model.getConfigRevision(); credentialRevision = model.getCredentialRevision(); settingRevision = settings.getRevision();
            connection = new AiConfigurationManage.Connection(model.getId(), model.getConfigRevision(), model.getProvider(), model.getBaseUrl(),
                    secrets.decrypt(model.getKeyEnvelope(), model.getId()), model.getModelIdentifier());
            budget = new AiToolProtocol.Budget(settings.getMaxOutputTokens(), maxCallsPerReply);
            recovery = new AiRecovery(settings, maxModelRequests);
            if (audit != null) recovery.audit(auditSession(context, model(), settingRevision, recovery, settings.getAuditRetentionDays()));
        }
        public String executionId() { return context.executionId(); }
        public long deadline() { return context.deadline(); }
        public AiAdmission.Ticket admitForeground() { return admit(context); }
        private CoreAiModel verify(boolean deadline) {
            return resolve(context, settings, deadline);
        }
        public AiRecovery recovery() { return recovery; }
        public ModelSnapshot model() { return new ModelSnapshot(modelId, configRevision, credentialRevision, modelIdentifier); }
        public void verifyDelivery() { verify(false); }
        public void verifyStep() { verify(true); }
        public String finishText() {
            return authorText.finish();
        }
        public AiToolProtocol.Message continuation(AiToolProtocol.Step step) {
            // A withheld suffix belongs to the next visible text, where it can still complete a key.
            String visible = step.text().substring(0, step.text().length() - authorText.pending.length());
            return new AiToolProtocol.Message("assistant", visible, step.calls(), null);
        }
        public synchronized void checkArguments(Map<String, String> arguments) {
            if (closed) throw AiErrors.error("cancelled");
            if (arguments.values().stream().anyMatch(value -> value.contains(connection.key())))
                throw AiErrors.error("response_invalid");
        }
        public void result(String result) { budget.result(result); }
        public void send(AiToolProtocol.Input input, Runnable progress, java.util.function.Consumer<String> delta,
                                      java.util.function.Consumer<AiToolProtocol.Step> completed, java.util.function.Consumer<Throwable> failed) {
            if (closed) throw AiErrors.error("cancelled"); progress.run();
            recovery.usage().requireRemaining();
            var model = verify(true);
            var feature = (AiToolConversationFeature) feature(context.feature()); feature.authorizeToolInput(context, input);
            int allocation = budget.output;
            var payload = AiToolProtocol.payload(input);
            payload.putObject("stream_options").put("include_usage", true);
            payload.put("model", model.getModelIdentifier()); payload.put("stream", true); payload.put("n", 1);
            if (allocation > 0) payload.put("MAX_COMPLETION_TOKENS".equals(model.getOutputTokenParameter()) ? "max_completion_tokens" : "max_tokens", allocation);
            String serialized = payload.toString();
            // Conservative complete JSON count includes definitions, roles, ids, history, arguments, results and escaping.
            if (settings.getMaxInputChars() > 0 && serialized.codePointCount(0, serialized.length()) > settings.getMaxInputChars()
                    || serialized.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 4 * 1024 * 1024) throw AiErrors.error("input_limit");
            String fingerprint = AiToolProtocol.fingerprint(input);
            Runnable recheck = () -> {
                progress.run(); verify(true); feature.authorizeToolInput(context, input);
                if (!fingerprint.equals(AiToolProtocol.fingerprint(input))) throw AiErrors.error("scope_changed");
            };
            synchronized (this) {
                if (closed) throw AiErrors.error("cancelled"); progress.run();
                active = transport.toolStream();
                if (authorText == null) authorText = new ConversationText(connection.key(), delta);
                var text = authorText;
                String carried = text.pending;
                active.start(connection, settings, payload, context.deadline(), allocation, budget, recheck, progress,
                        context.background() ? delta : text::append,
                        context.background() ? completed : step -> completed.accept(text.finish(step, carried)), failed, recovery);
            }
        }
        public synchronized void close() {
            closed = true;
            if (active != null) active.close();
            active = null; connection = null; authorText = null;
            if (!context.background()) { context.close(); finishAudit("CANCELLED"); }
        }
    }
    public ToolStreaming streamTools(String feature, AiDataScope scope, AiToolProtocol.Input input) {
        return streamTools(feature, scope, input, 1);
    }
    public ToolStreaming streamTools(String feature, AiDataScope scope, AiToolProtocol.Input input, int maxCallsPerReply) {
        return streamTools(foreground(feature, scope, true), input, maxCallsPerReply, null);
    }
    public ToolStreaming streamTaskTools(String feature, String taskId, AiDataScope scope, AiToolProtocol.Input input) {
        return streamTools((Context) task(feature, taskId, scope), input, 1, null);
    }
    public ToolStreaming streamTaskTools(String feature, String taskId, AiDataScope scope, AiToolProtocol.Input input, long deadline) {
        return streamTools((Context) task(feature, taskId, scope, deadline), input, 1, null);
    }
    public ToolStreaming streamTaskTools(String feature, String taskId, AiDataScope scope, AiToolProtocol.Input input, long deadline, int maxModelRequests) {
        return streamTools((Context) task(feature, taskId, scope, deadline), input, 1, maxModelRequests);
    }
    public ToolStreaming streamTaskTools(String feature, String taskId, AiDataScope scope, AiToolProtocol.Input input, long deadline, int maxModelRequests, String executionId) {
        return streamTools(task(feature, taskId, scope, deadline, executionId), input, 1, maxModelRequests);
    }
    private ToolStreaming streamTools(Context request, AiToolProtocol.Input input, int maxCallsPerReply, Integer acceptedMaxModelRequests) {
        String feature = request.feature(); AiDataScope scope = request.scope(); caller(request);
        if (TransactionSynchronizationManager.isActualTransactionActive()) throw AiErrors.error("transaction_active");
        if (!(feature(feature) instanceof AiToolConversationFeature toolFeature) || !toolFeature.supportsStreaming() || scope.samples()) throw AiErrors.unsupported("operation_unavailable");
        if (scope.inputFingerprint() == null || !scope.inputFingerprint().equals(AiToolProtocol.fingerprint(input))) throw AiErrors.error("scope_changed");
        var original = settings(request); var model = resolve(request, original); toolFeature.authorizeToolInput(request, input);
        Context detached = new Context(request.executionId(), request.feature(), request.actorId(), request.organizationId(), request.background(),
                request.deadline(), null, request.proxyBinding(), request.taskId(), request.taskVersion(), request.scope(), request.deployment(), request.usageRevision(), request.snapshot());
        return new ToolStreaming(detached, json.convertValue(original, CoreAiSetting.class), model, maxCallsPerReply,
                acceptedMaxModelRequests == null ? original.getMaxModelRequests() : acceptedMaxModelRequests);
    }
    private void inspect(Context context, Prompt prompt) {
        java.util.List<org.springframework.ai.chat.messages.Message> messages = prompt.getInstructions().stream().map(message ->
                switch (message.getMessageType()) {
                    case USER -> (org.springframework.ai.chat.messages.Message) new org.springframework.ai.chat.messages.UserMessage(message.getText());
                    case SYSTEM -> new org.springframework.ai.chat.messages.SystemMessage(message.getText());
                    case ASSISTANT -> new org.springframework.ai.chat.messages.AssistantMessage(message.getText());
                    default -> throw AiErrors.unsupported("message_unavailable");
                }).toList();
        try {
            var detached = json.readValue(json.writeValueAsBytes(prompt.getOptions()), org.springframework.ai.openai.OpenAiChatOptions.class);
            feature(context.feature()).authorizeInput(context, new Prompt(messages, detached));
        } catch (java.io.IOException e) { throw AiErrors.error("invalid"); }
    }
    private String binding() { return "" + V3UserUtil.getUid() + ":" + (V3UserUtil.getProxy().isProxy() ? V3UserUtil.getProxy().getProxyOid() : "none"); }
    private void caller(Context c) {
        if (c.background()) return;
        if (RequestContextHolder.getRequestAttributes() != c.request() || V3UserUtil.getLink() != null
                || !Objects.equals(V3UserUtil.getUid(), c.actorId()) || !Objects.equals(binding(), c.proxyBinding())) throw AiErrors.error("forbidden");
    }
    private AiFeature feature(String code) {
        AiFeature f = features.get(code); if (f == null) throw AiErrors.error("forbidden"); return f;
    }
    private CoreAiModel resolve(Context c, CoreAiSetting s) { return resolve(c, s, true); }
    private CoreAiModel resolve(Context c, CoreAiSetting s, boolean enforceDeadline) {
        if (c.snapshot().usage() != null) return access.withAcceptedUsage(c.snapshot().usage(), () -> resolveAuthorized(c, s, enforceDeadline));
        if (c.background()) return new AiIdentityScope(access).call(new AiAccess.Identity(c.actorId(), c.organizationId(),
                c.proxyOrganizationId(), c.deployment()), () -> resolveAuthorized(c, s, enforceDeadline));
        return resolveAuthorized(c, s, enforceDeadline);
    }
    private CoreAiModel resolveAuthorized(Context c, CoreAiSetting s, boolean enforceDeadline) {
        var life = c.snapshot().lifecycle;
        if (life.externalTask && life.backgroundSlot != null) life.backgroundSlot.check();
        var ticket = life.ticket;
        if (enforceDeadline && ticket != null) ticket.check();
        if (enforceDeadline && (ticket == null || ticket.startedAt() != 0) && System.currentTimeMillis() >= c.deadline()) throw AiErrors.error("execution_timeout");
        if ((c.background() || ticket == null) && c.usageRevision() != null && !Objects.equals(c.usageRevision(), usageRevision(configuration.currentUsageEpoch(), organizationPolicy(c.organizationId())))) throw AiErrors.error("scope_changed");
        AiFeature feature = feature(c.feature());
        if (c.background()) {
            if (!Boolean.TRUE.equals(configuration.live(c.snapshot().model().getId()).getEnabled())) throw AiErrors.error("model_unavailable");
            AiFeature.TaskIdentity now = feature.taskIdentity(c.taskId());
            if (now == null || !Objects.equals(now.actorId(), c.actorId()) || !Objects.equals(now.organizationId(), c.organizationId())
                    || !Objects.equals(now.identityVersion(), c.taskVersion()) || !Objects.equals(now.proxyOrganizationId(), c.proxyOrganizationId())) throw AiErrors.error("forbidden");
        }
        Long proxy = c.proxyOrganizationId();
        access.verify(new AiAccess.Identity(c.actorId(), c.organizationId(), proxy, c.deployment()), false);
        feature.authorize(c);
        if (!Boolean.TRUE.equals(s.getEnabled())) throw AiErrors.error("disabled");
        if (c.scope().samples()) {
            if (c.background() || !Boolean.TRUE.equals(s.getAllowSamples())) throw AiErrors.error("samples_denied");
            feature.checkSampleConfirmation(c);
        }
        return c.snapshot().model();
    }
    private CoreAiOrgPolicy organizationPolicy(Long organization) {
        return organization == null ? null : policies.findById(organization).orElse(null);
    }
    private String usageRevision(CoreAiSetting settings, CoreAiOrgPolicy policy) {
        return usageRevision(settings.getUsageEpoch(), policy);
    }
    private String usageRevision(Long epoch, CoreAiOrgPolicy policy) {
        Long organizationEpoch = policy == null ? 0L : policy.getUsageEpoch();
        if (epoch == null || organizationEpoch == null) throw AiErrors.error("scope_changed");
        return epoch + ":" + organizationEpoch;
    }
    public String usageRevision(AiAccess.Identity owner) {
        access.verify(owner, false);
        CoreAiSetting settings = configuration.setting();
        // Enablement and the shutdown fence must come from the same read, never a cross-request cache.
        return usageRevision(settings, enabledPolicy(owner.organization(), settings));
    }
    public void verifyUsage(AiAccess.Identity owner) {
        access.verify(owner, false);
        enabledPolicy(owner.organization(), configuration.setting());
    }
    private CoreAiOrgPolicy enabledPolicy(Long organization, CoreAiSetting settings) {
        if (!Boolean.TRUE.equals(settings.getEnabled())) throw AiErrors.error("disabled");
        CoreAiOrgPolicy policy = organizationPolicy(organization);
        if (policy != null && "DISABLED".equals(policy.getMode())) throw AiErrors.error("organization_disabled");
        return policy;
    }
    public void verifyTaskExecution(AiAccess.Identity owner, Long modelId) {
        verifyUsage(owner);
        // A disabled or deleted model revokes background use. Ordinary model edits apply to future attempts.
        if (modelId != null && !Boolean.TRUE.equals(configuration.live(modelId).getEnabled())) throw AiErrors.error("model_unavailable");
    }
    public void verifyTaskAdmission(AiAccess.Identity owner) {
        access.verify(owner, false);
        var settings = configuration.setting();
        resolveModel(settings, enabledPolicy(owner.organization(), settings));
    }
    private CoreAiModel resolveModel(CoreAiSetting settings, CoreAiOrgPolicy policy) {
        Long selected = policy != null && "SPECIFIED".equals(policy.getMode()) ? policy.getModelId() : settings.getDefaultModelId();
        return configuration.executionModel(selected);
    }
}

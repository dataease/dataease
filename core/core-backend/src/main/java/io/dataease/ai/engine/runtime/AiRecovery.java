package io.dataease.ai.engine.runtime;

import io.dataease.ai.dao.entity.CoreAiSetting;
import io.dataease.ai.support.AiErrors;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** Attempt-scoped recovery: counters/deadline never reset between model or tool steps. */
public final class AiRecovery {
    public record Progress(String stepId, String stepKind, int technicalRetries, int corrections, String reason) { }
    private final AiModelUsage usage;
    public AiModelUsage usage() { return usage; }
    private int stepLimit, attemptLimit, delay;
    private boolean frozen;
    private int retries, retriesReserved, corrections;
    private io.dataease.api.ai.runtime.AiExecutionLink link;
    public void link(io.dataease.api.ai.runtime.AiExecutionLink link) {
        synchronized (usage) {
            synchronized (this) {
                if (usage.modelRequests() != 0 || this.link != null) throw AiErrors.error("conflict");
                this.link = java.util.Objects.requireNonNull(link);
            }
        }
    }
    public synchronized io.dataease.api.ai.runtime.AiExecutionLink link() { return link; }
    public io.dataease.api.ai.config.AiConfigDtos.Recovery policy() { return new io.dataease.api.ai.config.AiConfigDtos.Recovery(stepLimit, attemptLimit, delay); }
    private Progress progress = new Progress(null, null, 0, 0, null);
    private java.util.function.Consumer<Progress> observer;
    public AiRecovery(CoreAiSetting settings) { this(settings, settings.getMaxModelRequests()); }
    AiRecovery(CoreAiSetting settings, int maxModelRequests) {
        this.usage = new AiModelUsage(maxModelRequests);
        stepLimit = settings.getRecoveryStepRetries(); attemptLimit = settings.getRecoveryAttemptRetries(); delay = settings.getRecoveryInitialDelayMillis();
    }
    /** A trusted lifecycle may install the policy captured at acceptance, before any step is published. */
    public synchronized void freeze(io.dataease.api.ai.config.AiConfigDtos.Recovery policy) {
        if (frozen || progress.stepId() != null) throw AiErrors.error("conflict");
        if (policy == null || policy.stepRetries() < 0 || policy.stepRetries() > 5 || policy.attemptRetries() < 0 || policy.attemptRetries() > 5
                || policy.initialDelayMillis() < 100 || policy.initialDelayMillis() > 10000) throw AiErrors.error("configuration_unavailable");
        stepLimit = policy.stepRetries(); attemptLimit = policy.attemptRetries(); delay = policy.initialDelayMillis(); frozen = true;
    }
    private io.dataease.ai.audit.AiAuditManage.Session audit;
    public synchronized void audit(io.dataease.ai.audit.AiAuditManage.Session audit) { this.audit = audit; }
    public synchronized io.dataease.ai.audit.AiAuditManage.Session audit() { return audit; }
    public <T> T tool(String callId, String name, java.util.Map<String, String> arguments, Supplier<T> work) {
        var capture = audit(); return capture == null ? work.get() : capture.tool(callId, name, arguments, work);
    }
    public synchronized Progress progress() { return progress; }
    public synchronized void observe(java.util.function.Consumer<Progress> observer) {
        java.util.Objects.requireNonNull(observer);
        this.observer = this.observer == null ? observer : this.observer.andThen(observer);
    }
    private synchronized void publish(String step, String kind, String reason) {
        progress = new Progress(step, kind, retries, corrections, reason);
        if (observer != null) observer.accept(progress);
    }
    public synchronized boolean correct(String canonical) {
        if (corrections >= 2) return false;
        corrections++; publish(progress.stepId(), progress.stepKind(), "model_correction"); return true;
    }
    public <T> T execute(String kind, long deadline, Runnable guard, BooleanSupplier delivered, Supplier<T> work) {
        return attempts(kind, deadline, guard, delivered, dispatch -> { dispatch.run(); return work.get(); });
    }
    <T> T model(long deadline, Runnable guard, BooleanSupplier delivered, java.util.function.Function<AiModelUsage.Request, T> work) {
        return attempts("MODEL", deadline, guard, delivered, dispatch -> work.apply(usage.new Request(dispatch)));
    }
    private static void awaitProgress(CompletableFuture<Void> write, long deadline) {
        if (write == null) return;
        try { write.get(deadline - System.currentTimeMillis(), TimeUnit.MILLISECONDS); }
        catch (InterruptedException stopped) { Thread.currentThread().interrupt(); throw AiErrors.error("cancelled"); }
        catch (TimeoutException expired) { throw AiErrors.error("execution_timeout"); }
        catch (ExecutionException failure) {
            if (failure.getCause() instanceof AiErrors.Failure known) throw known;
            throw AiErrors.error("configuration_unavailable");
        }
    }
    private <T> T attempts(String kind, long deadline, Runnable guard, BooleanSupplier delivered, java.util.function.Function<Runnable, T> work) {
        Runnable dispatch = () -> {};
        var pending = new AtomicReference<CompletableFuture<Void>>();
        String step = UUID.randomUUID().toString(); int retry = 0;
        publish(step, kind, null);
        while (true) {
            guard.run();
            try {
                try {
                    return work.apply(dispatch);
                } finally {
                    // Finish this write before a later step or terminal result can overtake it.
                    awaitProgress(pending.getAndSet(null), deadline);
                }
            }
            catch (RuntimeException failure) {
                String code = failure instanceof AiErrors.Failure known ? known.safeCode() : AiTransport.connectionFailure(failure);
                synchronized (this) {
                    if (delivered.getAsBoolean() || !Set.of("model_idle_timeout", "connection_failed", "provider_rate_limit", "provider_unavailable").contains(code)
                            || retry >= stepLimit || retriesReserved >= attemptLimit || System.currentTimeMillis() >= deadline) throw failure;
                    retry++; retriesReserved++;
                }
                if ("MODEL".equals(kind)) usage.requireRemaining();
                long vendor = failure instanceof AiErrors.Failure known ? known.retryAfterMillis() : 0;
                long wait = Math.max(vendor, Math.min(30000L, (long) delay << Math.min(retry - 1, 4)) + ThreadLocalRandom.current().nextLong(101));
                long until = Math.min(deadline, System.currentTimeMillis() + wait);
                while (System.currentTimeMillis() < until) {
                    guard.run();
                    try { Thread.sleep(Math.min(50, Math.max(1, until - System.currentTimeMillis()))); }
                    catch (InterruptedException stopped) { Thread.currentThread().interrupt(); throw AiErrors.error("cancelled"); }
                }
                guard.run();
                if (System.currentTimeMillis() >= deadline) throw AiErrors.error("execution_timeout");
                dispatch = () -> {
                    synchronized (this) {
                        retries++;
                        if (!"MODEL".equals(kind) || observer == null) {
                            publish(step, kind, code);
                            return;
                        }
                        // The HTTP dispatch callback counts an actual retry. Never wait for a task row lock here.
                        var sent = new Progress(step, kind, retries, corrections, code);
                        progress = sent;
                        var notify = observer;
                        pending.set(CompletableFuture.runAsync(() -> notify.accept(sent), Thread::startVirtualThread));
                    }
                };
            }
        }
    }
}

package io.dataease.ai.retention;

import io.dataease.ai.dao.entity.*;
import io.dataease.ai.audit.AiTaskAudit;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.persistence.*;
import java.util.Set;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Bounded repeatable sweeps. Each delivery or audit execution commits independently; failures retry next sweep. */
@Component
public class AiRetentionCleanup {
    private static final String ENDED = "('COMPLETED','FAILED','CANCELLED','INTERRUPTED')";
    private static final Set<String> AUDIT_ENDED = Set.of("COMPLETED", "PARTIAL", "FAILED", "CANCELLED", "INTERRUPTED", "REJECTED");
    private final AiTaskAudit taskAudit;
    private long taskCursor;
    private final EntityManager em;
    private final TransactionTemplate tx;
    private volatile boolean ready;
    public AiRetentionCleanup(EntityManager em, PlatformTransactionManager manager) {
        this.em = em; taskAudit = new AiTaskAudit(em, new ObjectMapper()); tx = new TransactionTemplate(manager); tx.setTimeout(5);
        tx.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }
    @EventListener(ApplicationReadyEvent.class)
    public void ready() { ready = true; }
    @Scheduled(fixedDelay = 60000, initialDelay = 60000)
    public void scheduled() {
        if (!ready) return;
        try { clean(); }
        catch (RuntimeException unavailable) { org.slf4j.LoggerFactory.getLogger(getClass()).warn("AI retention cleanup pending; next sweep will retry"); }
    }
    /** Formal job entry, also usable by isolated acceptance; deliberately has no user-facing route. */
    public void clean() {
        long now = System.currentTimeMillis();
        recoverTaskAudits(now);
        recoverAudits(now);
        var deliveries = em.createQuery("select a.id from CoreAiTaskAttempt a where a.status in " + ENDED + " and a.finishedAt is not null and a.deliveryExpiresAt<=:now and a.deliveryPurgedAt is null order by a.id", Long.class)
                .setParameter("now", now).setMaxResults(100).getResultList();
        for (var id : deliveries) tx.executeWithoutResult(status -> {
            // Same lock order as acceptance/retry/terminal paths. No active state or resource claim is mutated.
            em.find(CoreAiTaskSchedule.class, 1L, LockModeType.PESSIMISTIC_WRITE);
            var initial = em.find(CoreAiTaskAttempt.class, id);
            if (initial == null) return;
            var task = em.find(CoreAiTask.class, initial.getTaskId(), LockModeType.PESSIMISTIC_WRITE);
            int changed = em.createQuery("update CoreAiTaskAttempt a set a.resultJson=null, a.deliveryPurgedAt=:now, a.noticeAckAt=coalesce(a.noticeAckAt,:now) where a.id=:id and a.status in " + ENDED + " and a.finishedAt is not null and a.deliveryExpiresAt<=:now and a.deliveryPurgedAt is null")
                    .setParameter("id", id).setParameter("now", now).executeUpdate();
            if (changed != 1 || task == null) return;
            Long needed = em.createQuery("select count(a) from CoreAiTaskAttempt a where a.taskId=:task and (a.status not in " + ENDED + " or a.finishedAt is null or a.deliveryExpiresAt is null or a.deliveryExpiresAt>:now)", Long.class)
                    .setParameter("task", task.getId()).setParameter("now", now).getSingleResult();
            if (needed == 0) em.createQuery("update CoreAiTask t set t.inputJson='{}',t.contextJson='{}',t.ownerJson='{}' where t.id=:id")
                    .setParameter("id", task.getId()).executeUpdate();
            em.clear();
        });
        var audits = em.createQuery("select e.id from CoreAiAuditExecution e where e.finishedAt is not null and e.status in :ended and e.retentionExpiresAt<=:now order by e.id", String.class)
                .setParameter("ended", AUDIT_ENDED).setParameter("now", now).setMaxResults(100).getResultList();
        if (!audits.isEmpty()) {
            // A historical exact link can outlive a missing attempt.executionId. Bind it before
            // retiring its body, even when the bounded repair page has not reached that attempt.
            var unbound = em.createQuery("select a.id from CoreAiTaskAttempt a, CoreAiAuditExecution e where e.id in :ids "
                            + "and a.executionId is null and e.taskId=str(a.taskId) and e.attemptId=str(a.id)", Long.class)
                    .setParameter("ids", audits).getResultList();
            for (var id : unbound) tx.executeWithoutResult(status -> taskAudit.sync(id, true));
        }
        for (var id : audits) tx.executeWithoutResult(status -> {
            var row = em.find(CoreAiAuditExecution.class, id, LockModeType.PESSIMISTIC_WRITE);
            if (row == null || row.getFinishedAt() == null || row.getRetentionExpiresAt() == null || row.getRetentionExpiresAt() > now || !AUDIT_ENDED.contains(row.getStatus())) return;
            // A linked running/queued attempt is protected even if malformed audit timestamps claim expiry.
            if (row.getAttemptId() != null && !em.createQuery("select a.id from CoreAiTaskAttempt a where str(a.id)=:id and (a.status not in " + ENDED + " or a.finishedAt is null)", Long.class)
                    .setParameter("id", row.getAttemptId()).setMaxResults(1).getResultList().isEmpty()) return;
            if (em.find(CoreAiAuditRetired.class, id) == null) { var retired = new CoreAiAuditRetired(); retired.setId(id); em.persist(retired); }
            // Children before parent in one transaction; a tombstone stops late entries and gap repair.
            em.createQuery("delete from CoreAiAuditRequest r where r.executionId=:id").setParameter("id", id).executeUpdate();
            em.createQuery("delete from CoreAiAuditEntry e where e.executionId=:id").setParameter("id", id).executeUpdate();
            em.remove(row); em.flush(); em.clear();
        });
        purgeTaskDiagnostics(now);
        removeUnlinkedRequests(now);
        removeUnlinkedDrafts(now);
    }
    private void removeUnlinkedDrafts(long now) {
        // The first save can race a pending audit write. Give it the same grace as request links.
        String orphan = "d.createdAt<=:before and not exists (select e.id from CoreAiAuditExecution e where e.datasetRef=d.draftKey)";
        long before = now - java.util.concurrent.TimeUnit.DAYS.toMillis(1);
        var keys = em.createQuery("select d.draftKey from CoreAiAuditDraft d where " + orphan + " order by d.createdAt, d.draftKey", String.class)
                .setParameter("before", before).setMaxResults(100).getResultList();
        if (!keys.isEmpty()) tx.executeWithoutResult(status ->
                em.createQuery("delete from CoreAiAuditDraft d where d.draftKey in :keys and " + orphan)
                        .setParameter("keys", keys).setParameter("before", before).executeUpdate());
    }
    private void purgeTaskDiagnostics(long now) {
        // Terminal facts survive delivery cleanup. The repair payload is bounded by audit retention.
        String expired = "a.auditDiagnostics is not null and a.finishedAt is not null and a.status in " + ENDED
                + " and (exists (select r.id from CoreAiAuditRetired r where r.id=a.executionId)"
                + " or (a.finishedAt + cast(coalesce(a.auditRetentionDays,1) as long)*86400000L<=:now"
                + " and not exists (select e.id from CoreAiAuditExecution e where e.id=a.executionId)))";
        var ids = em.createQuery("select a.id from CoreAiTaskAttempt a where " + expired + " order by a.id", Long.class)
                .setParameter("now", now).setMaxResults(100).getResultList();
        if (!ids.isEmpty()) tx.executeWithoutResult(status ->
                em.createQuery("update CoreAiTaskAttempt a set a.auditDiagnostics=null where a.id in :ids and " + expired)
                        .setParameter("ids", ids).setParameter("now", now).executeUpdate());
    }

    private void removeUnlinkedRequests(long now) {
        // A request may be accepted before a worker captures evidence. Only sweep settled orphan associations.
        String orphan = "r.createdAt<=:before and not exists (select e.id from CoreAiAuditExecution e "
                + "where e.id=r.executionId or (e.taskId=r.taskId and e.attemptId=r.attemptId)) "
                + "and not exists (select a.id from CoreAiTaskAttempt a where str(a.id)=r.attemptId "
                + "and (a.status not in " + ENDED + " or a.finishedAt + cast(coalesce(a.auditRetentionDays,1) as long)*86400000L>:now))";
        long before = now - java.util.concurrent.TimeUnit.DAYS.toMillis(1);
        var ids = em.createQuery("select r.id from CoreAiAuditRequest r where " + orphan + " order by r.createdAt, r.id", String.class)
                .setParameter("now", now).setParameter("before", before).setMaxResults(100).getResultList();
        if (!ids.isEmpty()) tx.executeWithoutResult(status ->
                em.createQuery("delete from CoreAiAuditRequest r where r.id in :ids and " + orphan)
                        .setParameter("ids", ids).setParameter("now", now).setParameter("before", before).executeUpdate());
    }
    private void recoverTaskAudits(long now) {
        // Keyset paging lets malformed historical coordinates coexist with recoverable later attempts.
        var ids = em.createQuery("""
                select a.id from CoreAiTaskAttempt a
                where a.id>:cursor and not exists (select r.id from CoreAiAuditRetired r where r.id=a.executionId)
                and (
                    (not exists (select e.id from CoreAiAuditExecution e where e.id=a.executionId)
                        and ((a.finishedAt is null and a.auditRetentionDays is not null)
                            or (a.finishedAt + cast(coalesce(a.auditRetentionDays,1) as long)*86400000L>:now
                                and (a.auditRetentionDays is not null or a.status<>'COMPLETED' or a.errorCode is not null
                                    or (a.resultJson is not null and a.deliveryPurgedAt is null
                                        and (a.deliveryExpiresAt is null or a.deliveryExpiresAt>:now))))
                            or (a.executionId is null and exists (select old.id from CoreAiAuditExecution old
                                where old.taskId=str(a.taskId) and old.attemptId=str(a.id)))))
                    or exists (select e.id from CoreAiAuditExecution e where e.id=a.executionId
                        and e.taskId=str(a.taskId) and e.attemptId=str(a.id)
                        and (e.retentionExpiresAt is null or e.retentionExpiresAt>:now)
                        and ((a.finishedAt is null and a.status='RUNNING' and e.status='QUEUED')
                            or (a.finishedAt is not null and (a.status='INTERRUPTED' or a.finishedAt<=:settled)
                                and (e.finishedAt is null or e.finishedAt<>a.finishedAt
                                    or (e.status<>a.status and e.status<>'PARTIAL')
                                    or (a.errorCode is not null and e.failureCode is null)
                                    or (a.auditDiagnostics is not null and e.taskDiagnostics is null)
                                    or (a.auditRetentionDays is null and a.resultJson is not null and e.recoveredAt is null
                                        and e.resourceReference like 'datasource-semantics:%')
                                    or exists (select s.id from CoreAiAuditEntry s where s.executionId=e.id and s.finishedAt is null))))))
                order by a.id
                """, Long.class).setParameter("cursor", taskCursor).setParameter("now", now)
                .setParameter("settled", now - 5000).setMaxResults(100).getResultList();
        for (Long id : ids) {
            taskCursor = id;
            tx.executeWithoutResult(status -> taskAudit.sync(id, true));
        }
        if (ids.size() < 100) taskCursor = 0;
    }

    private void recoverAudits(long now) {
        // Other executions remain bounded by their frozen deadline.
        var ids = em.createQuery("select e.id from CoreAiAuditExecution e where e.finishedAt is null and e.deadline<=:settled "
                        + "and not exists (select a.id from CoreAiTaskAttempt a where a.executionId=e.id) order by e.id", String.class)
                .setParameter("settled", now - 5000).setMaxResults(100).getResultList();
        for (String id : ids) tx.executeWithoutResult(status -> {
            var row = em.find(CoreAiAuditExecution.class, id, LockModeType.PESSIMISTIC_WRITE);
            if (row == null || row.getFinishedAt() != null || row.getDeadline() == null || row.getDeadline() > now) return;
            if (!em.createQuery("select a.id from CoreAiTaskAttempt a where a.executionId=:execution", Long.class)
                    .setParameter("execution", id).setMaxResults(1).getResultList().isEmpty()) return;
            if (row.getRetentionDays() == null || row.getRetentionDays() < 1) return;
            long finished = row.getDeadline();
            boolean waited = "QUEUED".equals(row.getStatus());
            row.setStatus(waited ? "FAILED" : "INTERRUPTED");
            if (waited) row.setFailureCode("interactive_queue_timeout");
            row.setFinishedAt(finished);
            row.setRetentionExpiresAt(finished + java.util.concurrent.TimeUnit.DAYS.toMillis(row.getRetentionDays()));
            row.setIncomplete(true); row.setRecoveredAt(now);
            taskAudit.closeOpenSteps(id, finished);
            em.flush();
        });
    }
}

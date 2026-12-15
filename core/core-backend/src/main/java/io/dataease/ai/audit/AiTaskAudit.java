package io.dataease.ai.audit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.ai.dao.entity.CoreAiAuditExecution;
import io.dataease.ai.dao.entity.CoreAiAuditRetired;
import io.dataease.ai.dao.entity.CoreAiTask;
import io.dataease.ai.dao.entity.CoreAiTaskAttempt;
import io.dataease.ai.engine.conversation.AiConversationScene;
import io.dataease.ai.security.identity.AiAccess;
import io.dataease.ai.security.identity.AiDeploymentMode;
import io.dataease.api.ai.audit.AiAuditApi.TaskDiagnostics;
import io.dataease.api.ai.task.AiTaskDtos.Submit;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/** Projects committed task facts. Callers own a short audit transaction separate from task writes. */
public final class AiTaskAudit {
    private final EntityManager em;
    private final ObjectMapper json;

    public AiTaskAudit(EntityManager em, ObjectMapper json) {
        this.em = em;
        this.json = json;
    }

    public void sync(long attemptId, boolean recovery) {
        var attempt = em.find(CoreAiTaskAttempt.class, attemptId, LockModeType.PESSIMISTIC_WRITE);
        if (attempt == null) return;
        var task = em.find(CoreAiTask.class, attempt.getTaskId());
        var owner = owner(task);
        if (owner == null) return;

        String executionId = attempt.getExecutionId();
        if (executionId == null) {
            // Before stable IDs were assigned at acceptance, model-free attempts had no ID.
            // Only an exact persisted attempt association can identify an earlier execution.
            var links = em.createQuery("select e.id from CoreAiAuditExecution e where e.attemptId=:id", String.class)
                    .setParameter("id", Long.toString(attemptId)).setMaxResults(2).getResultList();
            if (links.size() > 1) return;
            executionId = links.isEmpty() ? UUID.randomUUID().toString() : links.getFirst();
        }
        var row = em.find(CoreAiAuditExecution.class, executionId, LockModeType.PESSIMISTIC_WRITE);
        if (em.find(CoreAiAuditRetired.class, executionId) != null) return;
        long now = System.currentTimeMillis();
        if (row != null) {
            if (!matches(row, attempt, owner)) return;
            if (attempt.getExecutionId() == null) attempt.setExecutionId(executionId);
            if (row.getRetentionExpiresAt() != null && row.getRetentionExpiresAt() <= now) return;
        }
        boolean newRow = row == null;
        boolean legacyAttempt = attempt.getAuditRetentionDays() == null;
        Integer frozen = newRow ? null : row.getRetentionDays();
        if (frozen == null) frozen = attempt.getAuditRetentionDays();
        // One day is the minimum configurable retention. A legacy attempt cannot prove a longer policy.
        int days = frozen == null ? 1 : frozen;
        if (days < 1 || days > 3650) return;
        Long finished = attempt.getFinishedAt();
        if (finished != null && newRow && finished <= now - TimeUnit.DAYS.toMillis(days)) return;
        if (newRow) {
            // Only legacy IDs can disagree with a separately recorded execution. A missing ID was checked above.
            if (legacyAttempt && attempt.getExecutionId() != null
                    && !em.createQuery("select e.id from CoreAiAuditExecution e where e.attemptId=:attempt", String.class)
                    .setParameter("attempt", Long.toString(attemptId)).setMaxResults(1).getResultList().isEmpty()) return;
            row = newExecution(executionId, task, attempt, owner);
        }
        String status = attempt.getStatus();
        var legacy = legacyAttempt && finished != null ? legacySummary(row, attempt) : null;
        var diagnostics = finished == null ? null : read(attempt.getAuditDiagnostics(), TaskDiagnostics.class);
        if (finished != null) {
            if (!Set.of("COMPLETED", "FAILED", "CANCELLED", "INTERRUPTED").contains(status)) return;
            if (partial(status, attempt, diagnostics, legacy, row.getStatus())) status = "PARTIAL";
            if (newRow && legacyAttempt && "COMPLETED".equals(status)) return;
        }
        if (newRow) em.persist(row);
        if (attempt.getExecutionId() == null) attempt.setExecutionId(executionId);
        row.setRetentionDays(days);
        row.setStartedAt(attempt.getCreatedAt());
        row.setRunStartedAt(attempt.getStartedAt());
        row.setDeadline(attempt.getDeadline() == null ? attempt.getQueueDeadline() : attempt.getDeadline());
        if (row.getModelId() == null) {
            row.setModelId(attempt.getModelId());
            row.setModelRevision(attempt.getModelRevision());
            row.setCredentialRevision(attempt.getCredentialRevision());
            row.setModelIdentifier(attempt.getModelIdentifier());
        }
        if (finished == null) {
            if (row.getFinishedAt() == null) row.setStatus(attempt.getStatus());
            return;
        }
        String code = attempt.getErrorCode();
        if (code == null && legacy != null) code = legacy.path("errorCode").textValue();
        if (code != null && code.matches("[a-z][a-z0-9_]{0,63}")) row.setFailureCode(code);
        if (diagnostics != null) row.setTaskDiagnostics(attempt.getAuditDiagnostics());
        boolean terminalChanged = !finished.equals(row.getFinishedAt()) || !status.equals(row.getStatus());
        row.setStatus(status);
        if (row.getRetentionExpiresAt() == null) row.setRetentionExpiresAt(finished + TimeUnit.DAYS.toMillis(days));
        row.setFinishedAt(finished);
        if (!"COMPLETED".equals(status) || recovery && terminalChanged) row.setIncomplete(true);
        if (recovery || "INTERRUPTED".equals(status)) {
            row.setRecoveredAt(now);
            if (row.getLastSequence() != null && row.getLastSequence() == 0 && attempt.getStartedAt() != null
                    && (attempt.getModelId() != null || newRow && attempt.getAuditRetentionDays() == null)) {
                // With no capture after owner loss the number of actual sends is unknown.
                row.setGapCount(Math.max(row.getGapCount() == null ? 0L : row.getGapCount(), 1L));
                row.setIncomplete(true);
            }
            if (closeOpenSteps(executionId, finished) > 0) row.setIncomplete(true);
        }
    }

    private CoreAiAuditExecution newExecution(String executionId, CoreAiTask task, CoreAiTaskAttempt attempt, AiAccess.Identity owner) {
        var row = new CoreAiAuditExecution();
        row.setId(executionId);
        row.setFeature("background-assistance");
        row.setActorId(owner.actor());
        row.setOrganizationId(owner.organization());
        row.setProxyOrganizationId(owner.proxy());
        row.setDeploymentMode(owner.deployment().mode().name());
        row.setTaskId(task.getId().toString());
        row.setAttemptId(attempt.getId().toString());
        row.setSourceAttemptId(Objects.toString(attempt.getSourceAttemptId(), null));
        row.setAttemptNumber(attempt.getAttemptNumber());
        row.setIncomplete(false);
        row.setLastSequence(0);
        row.setGapCount(0L);
        reference(row, task);
        return row;
    }

    private boolean partial(String status, CoreAiTaskAttempt attempt, TaskDiagnostics diagnostics,
                            JsonNode legacy, String recordedStatus) {
        if (!Set.of("COMPLETED", "FAILED").contains(status)) return false;
        if ("PARTIAL".equals(recordedStatus) || diagnostics != null && diagnostics.partialResult()) return true;
        if ("COMPLETED".equals(status)) {
            return attempt.getErrorCode() != null || legacy != null && legacy.path("failed").intValue() > 0;
        }
        return legacy != null && (legacy.path("written").intValue() > 0 || legacy.path("skipped").intValue() > 0);
    }

    private JsonNode legacySummary(CoreAiAuditExecution row, CoreAiTaskAttempt attempt) {
        if (row.getResourceReference() == null || !row.getResourceReference().startsWith("datasource-semantics:")
                || attempt.getResultJson() == null || attempt.getDeliveryPurgedAt() != null
                || attempt.getDeliveryExpiresAt() != null && attempt.getDeliveryExpiresAt() <= System.currentTimeMillis()) return null;
        var result = read(attempt.getResultJson(), JsonNode.class);
        if (result == null) return null;
        String type = result.path("type").asText();
        var body = read(result.path("text").textValue(), JsonNode.class);
        if ("BUSINESS_FAILURE".equals(type) && body != null) body = read(body.path("summary").textValue(), JsonNode.class);
        else if (!"BUSINESS_SUMMARY".equals(type)) return null;
        if (body == null) return null;
        for (var key : Set.of("written", "skipped", "failed")) {
            var count = body.path(key);
            if (!count.isIntegralNumber() || !count.canConvertToInt() || count.intValue() < 0) return null;
        }
        return body;
    }

    public int closeOpenSteps(String executionId, long finished) {
        return em.createQuery("update CoreAiAuditEntry e set e.status='INTERRUPTED',e.finishedAt=:finished,e.incomplete=true,e.errorCode='interrupted' "
                        + "where e.executionId=:execution and e.finishedAt is null")
                .setParameter("finished", finished).setParameter("execution", executionId).executeUpdate();
    }

    public record Diagnostic(String id, long expiresAt) { }

    /** An execution ID assigned at acceptance alone does not attest to retained evidence. */
    public Diagnostic diagnostic(CoreAiTask task, CoreAiTaskAttempt attempt) {
        if (attempt.getExecutionId() == null) return null;
        try {
            var owner = owner(task);
            var row = em.find(CoreAiAuditExecution.class, attempt.getExecutionId());
            if (row == null || owner == null || !matches(row, attempt, owner)
                    || !attempt.getExecutionId().equals(row.getId()) || row.getRetentionExpiresAt() == null
                    || row.getRetentionExpiresAt() <= System.currentTimeMillis()) return null;
            return new Diagnostic(row.getId(), row.getRetentionExpiresAt());
        } catch (RuntimeException unavailable) {
            return null;
        }
    }

    private boolean matches(CoreAiAuditExecution row, CoreAiTaskAttempt attempt, AiAccess.Identity owner) {
        return attempt.getTaskId().toString().equals(row.getTaskId()) && attempt.getId().toString().equals(row.getAttemptId())
                && Objects.equals(owner.actor(), row.getActorId()) && Objects.equals(owner.organization(), row.getOrganizationId())
                && Objects.equals(owner.proxy(), row.getProxyOrganizationId())
                && owner.deployment().mode().name().equals(row.getDeploymentMode());
    }

    private AiAccess.Identity owner(CoreAiTask task) {
        if (task == null || task.getActorId() == null || task.getOwnerBinding() == null) return null;
        var identity = read(task.getOwnerJson(), AiAccess.Identity.class);
        if (identity == null || identity.deployment() == null) {
            if (!"{}".equals(task.getOwnerJson())) return null;
            // Delivery purges its JSON independently. The immutable idempotency binding retains this scope.
            var parts = task.getOwnerBinding().split(":", 5);
            if (parts.length != 5 || parts[4].isEmpty()) return null;
            try {
                identity = new AiAccess.Identity(Long.valueOf(parts[0]), nullableId(parts[1]), nullableId(parts[2]),
                        new AiDeploymentMode.State(AiDeploymentMode.Mode.valueOf(parts[3]), parts[4]));
            } catch (IllegalArgumentException invalid) { return null; }
        }
        if (!task.getActorId().equals(identity.actor()) || !task.getOwnerBinding().equals(AiAccess.binding(identity))
                || identity.proxy() != null && !Objects.equals(identity.proxy(), identity.organization())
                || !identity.deployment().organizations() && (!Long.valueOf(1L).equals(identity.actor()) || identity.organization() != null)) return null;
        return identity;
    }

    private Long nullableId(String value) { return "null".equals(value) ? null : Long.valueOf(value); }

    private void reference(CoreAiAuditExecution row, CoreAiTask task) {
        var input = read(task.getInputJson(), Submit.class);
        var resource = read(task.getContextJson(), AiConversationScene.Context.class);
        if (input == null || input.scene() == null || resource == null) return;
        String reference = reference(input.scene(), resource);
        if (reference.length() > 1000) row.setIncomplete(true);
        row.setResourceReference(reference.substring(0, Math.min(reference.length(), 1000)));
    }

    public static String reference(String scene, AiConversationScene.Context resource) {
        String reference = scene + ":" + Objects.toString(resource.resourceId(), "") + "@" + resource.revision();
        // The semantic selection is still unverified when the audit row is created.
        if ("datasource-semantics".equals(scene) || resource.selectedTables() == null) return reference;
        return reference + ":tables=" + resource.selectedTables();
    }

    private <T> T read(String value, Class<T> type) {
        if (value == null) return null;
        try { return json.readValue(value, type); }
        catch (JsonProcessingException invalid) { return null; }
    }
}

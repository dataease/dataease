package io.dataease.ai.audit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.ai.dao.entity.CoreAiAuditExecution;
import io.dataease.ai.support.AiErrors;
import io.dataease.api.ai.audit.AiAuditApi.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;

import java.math.BigInteger;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Evidence projections used inside the audit authorization and retention checks. */
final class AiAuditEvidence {
    private final EntityManager em;
    private final ObjectMapper json;

    AiAuditEvidence(EntityManager em, ObjectMapper json) {
        this.em = em;
        this.json = json;
    }

    EntryPage entries(CoreAiAuditExecution execution, EntrySearch search) {
        int page = search.page() == null ? 1 : search.page();
        int pageSize = search.pageSize() == null ? 20 : search.pageSize();
        long offset = (page - 1L) * pageSize;
        if (page < 1 || pageSize < 1 || pageSize > 100 || offset > Integer.MAX_VALUE) {
            throw AiErrors.error("invalid");
        }
        long total = em.createQuery("select count(e) from CoreAiAuditEntry e where e.executionId=:execution", Long.class)
                .setParameter("execution", execution.getId()).getSingleResult();
        var items = offset >= total ? List.<EntryMetadata>of() : em.createQuery("""
                select e.id as id, e.sequence as sequence, e.stepId as stepId, e.previousEntryId as previousEntryId,
                       p.sequence as previousSequence, e.kind as kind, e.toolName as toolName, e.technicalRetries as technicalRetries,
                       e.corrections as corrections, e.recoveryReason as recoveryReason, e.startedAt as startedAt,
                       e.finishedAt as finishedAt, e.status as status, e.errorCode as errorCode, e.incomplete as incomplete,
                       e.captureTruncated as captureTruncated, e.validationFailed as validationFailed,
                       e.modelId as modelId, e.modelRevision as modelRevision, e.credentialRevision as credentialRevision,
                       e.settingRevision as settingRevision, e.modelIdentifier as modelIdentifier, e.usageJson as usageJson
                from CoreAiAuditEntry e
                left join CoreAiAuditEntry p on p.id=e.previousEntryId and p.executionId=e.executionId
                where e.executionId=:execution order by e.sequence, e.id
                """, Tuple.class).setParameter("execution", execution.getId()).setFirstResult((int) offset)
                .setMaxResults(pageSize).getResultList().stream().map(this::metadata).toList();
        return new EntryPage(items, total, page, pageSize, missingEntries(execution, total));
    }

    private EntryMetadata metadata(Tuple row) {
        Long start = row.get("startedAt", Long.class);
        Long end = row.get("finishedAt", Long.class);
        String kind = row.get("kind", String.class);
        TokenUsage usage = null;
        if ("MODEL".equals(kind)) {
            var count = new UsageCount();
            count.add(kind, reported(row.get("usageJson", String.class)));
            usage = count.result(end != null);
        }
        return new EntryMetadata(row.get("id", Long.class), row.get("sequence", Integer.class), row.get("stepId", String.class),
                row.get("previousEntryId", Long.class), row.get("previousSequence", Integer.class), kind, row.get("toolName", String.class),
                row.get("technicalRetries", Integer.class), row.get("corrections", Integer.class), row.get("recoveryReason", String.class),
                start, end, duration(start, end), row.get("status", String.class), row.get("errorCode", String.class),
                row.get("incomplete", Boolean.class), row.get("captureTruncated", Boolean.class), row.get("validationFailed", Boolean.class),
                row.get("modelId", Long.class), row.get("modelRevision", Long.class), row.get("credentialRevision", Long.class),
                row.get("settingRevision", Long.class), row.get("modelIdentifier", String.class), usage);
    }

    EntryEvidence evidence(String executionId, long entryId) {
        return em.createQuery("""
                select e.requestBody as requestBody, e.responseBody as responseBody, e.usageJson as usageJson
                from CoreAiAuditEntry e where e.executionId=:execution and e.id=:entry
                """, Tuple.class).setParameter("execution", executionId).setParameter("entry", entryId)
                .getResultList().stream().findFirst()
                .map(row -> new EntryEvidence(row.get("requestBody", String.class), row.get("responseBody", String.class),
                        row.get("usageJson", String.class))).orElseThrow(() -> AiErrors.error("forbidden"));
    }

    Map<String, TokenUsage> usage(List<CoreAiAuditExecution> executions) {
        if (executions.isEmpty()) return Map.of();
        var counts = new HashMap<String, UsageCount>();
        executions.forEach(execution -> counts.put(execution.getId(), new UsageCount()));
        try (var rows = em.createQuery("""
                select e.executionId as executionId, e.kind as kind, e.usageJson as usageJson
                from CoreAiAuditEntry e where e.executionId in :executions
                """, Tuple.class).setParameter("executions", counts.keySet()).getResultStream()) {
            rows.forEach(row -> {
                String kind = row.get("kind", String.class);
                var tokens = "MODEL".equals(kind) ? reported(row.get("usageJson", String.class)) : null;
                counts.get(row.get("executionId", String.class)).add(kind, tokens);
            });
        }
        var result = new HashMap<String, TokenUsage>();
        for (var execution : executions) {
            var count = counts.get(execution.getId());
            boolean settled = execution.getFinishedAt() != null
                    && !"RUNNING".equals(execution.getStatus())
                    && (execution.getGapCount() == null || execution.getGapCount() == 0)
                    && missingEntries(execution, count.entries) == 0;
            result.put(execution.getId(), count.result(settled));
        }
        return result;
    }

    private record ReportedTokens(BigInteger value, boolean complete) { }

    private ReportedTokens reported(String usageJson) {
        if (usageJson == null) return null;
        try {
            var report = json.readTree(usageJson);
            if (report == null || !report.isObject()) return null;
            BigInteger total = tokens(report.get("total_tokens"));
            if (total != null) return new ReportedTokens(total, true);
            BigInteger prompt = tokens(report.get("prompt_tokens"));
            BigInteger response = tokens(report.get("completion_tokens"));
            if (prompt != null && response != null) return new ReportedTokens(prompt.add(response), true);
            if (prompt != null || response != null) return new ReportedTokens(prompt != null ? prompt : response, false);
        } catch (JsonProcessingException malformed) {
            // Historical usage can be missing or malformed.
        }
        return null;
    }

    private static BigInteger tokens(JsonNode node) {
        return node != null && node.isIntegralNumber() && node.bigIntegerValue().signum() >= 0 ? node.bigIntegerValue() : null;
    }

    private static long missingEntries(CoreAiAuditExecution execution, long count) {
        return execution.getLastSequence() == null ? 0 : Math.max(0, execution.getLastSequence() - count);
    }

    static Long duration(Long start, Long end) {
        return start == null || end == null || start < 0 || end < start ? null : end - start;
    }

    private static final class UsageCount {
        private long entries;
        private long requests;
        private long reports;
        private long complete;
        private BigInteger total = BigInteger.ZERO;

        void add(String kind, ReportedTokens tokens) {
            entries++;
            if (!"MODEL".equals(kind)) return;
            requests++;
            if (tokens == null) return;
            reports++;
            if (tokens.complete()) complete++;
            total = total.add(tokens.value());
        }

        TokenUsage result(boolean settled) {
            if (reports == 0) return new TokenUsage(UsageCoverage.UNKNOWN, null, requests, reports);
            return new TokenUsage(settled && complete == requests ? UsageCoverage.COMPLETE : UsageCoverage.PARTIAL,
                    total, requests, reports);
        }
    }
}

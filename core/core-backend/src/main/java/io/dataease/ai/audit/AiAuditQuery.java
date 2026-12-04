package io.dataease.ai.audit;

import io.dataease.ai.dao.entity.CoreAiAuditExecution;
import io.dataease.ai.security.identity.AiAccess;
import io.dataease.ai.support.AiErrors;
import io.dataease.api.ai.audit.AiAuditApi.Page;
import io.dataease.api.ai.audit.AiAuditApi.Search;
import io.dataease.api.ai.audit.AiAuditApi.Summary;
import io.dataease.api.ai.audit.AiAuditApi.TokenUsage;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

final class AiAuditQuery {
    private static final long DEFAULT_RANGE = Duration.ofDays(7).toMillis();
    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;
    private static final int ORGANIZATION_BATCH = 500;

    private final EntityManager em;
    private final AiAccess access;

    private final AiAuditEvidence evidence;

    AiAuditQuery(EntityManager em, AiAccess access, AiAuditEvidence evidence) {
        this.em = em;
        this.access = access;
        this.evidence = evidence;
    }

    Page list(AiAccess.Identity identity, Search search) {
        access.audit(identity, identity.organization());
        var window = Window.of(search);
        var cb = em.getCriteriaBuilder();
        var organizations = allowedOrganizations(identity, window, cb);

        var count = cb.createQuery(Long.class);
        var counted = count.from(CoreAiAuditExecution.class);
        count.select(cb.count(counted)).where(filters(cb, counted, window), scope(cb, counted, organizations));
        long total = em.createQuery(count).getSingleResult();

        List<Summary> items = List.of();
        if (window.offset() < total) {
            var query = cb.createQuery(CoreAiAuditExecution.class);
            var row = query.from(CoreAiAuditExecution.class);
            query.select(row).where(filters(cb, row, window), scope(cb, row, organizations))
                    .orderBy(cb.desc(cb.<Long>coalesce(row.get("startedAt"), row.get("finishedAt"))), cb.desc(row.get("id")));
            var rows = em.createQuery(query).setFirstResult(window.offset()).setMaxResults(window.pageSize()).getResultList();
            var usage = evidence.usage(rows);
            items = rows.stream().map(execution -> summary(execution, usage.get(execution.getId()))).toList();
        }

        // Recheck the whole authorized set: the response contains a count even for organizations beyond this page.
        access.audit(identity, identity.organization());
        organizations.forEach(organization -> access.audit(identity, organization));
        return new Page(items, total, window.page(), window.pageSize());
    }

    private List<Long> allowedOrganizations(AiAccess.Identity identity, Window window, CriteriaBuilder cb) {
        if (!identity.deployment().organizations()) return java.util.Collections.singletonList(null);

        var query = cb.createQuery(Long.class);
        var row = query.from(CoreAiAuditExecution.class);
        query.select(row.get("organizationId")).distinct(true).where(filters(cb, row, window));
        var allowed = new ArrayList<Long>();
        for (Long organization : em.createQuery(query).getResultList()) {
            try {
                access.audit(identity, organization);
                allowed.add(organization);
            } catch (AiErrors.Failure denied) {
                if (!"forbidden".equals(denied.safeCode())) throw denied;
            }
        }
        return allowed;
    }

    private static Predicate filters(CriteriaBuilder cb, Root<CoreAiAuditExecution> row, Window window) {
        Path<Long> started = row.get("startedAt");
        Path<Long> finished = row.get("finishedAt");
        Path<Long> expires = row.get("retentionExpiresAt");
        // An attempt can finish before its first exchange. Its end is the available timestamp for browsing.
        var timestamp = cb.coalesce(started, finished);
        return cb.and(cb.greaterThanOrEqualTo(timestamp, window.from()), cb.lessThan(timestamp, window.before()),
                cb.or(cb.isNull(finished), cb.isNull(expires), cb.greaterThan(expires, window.now())));
    }

    private static Predicate scope(CriteriaBuilder cb, Root<CoreAiAuditExecution> row, List<Long> organizations) {
        Path<Long> organization = row.get("organizationId");
        var clauses = new ArrayList<Predicate>();
        if (organizations.contains(null)) clauses.add(cb.isNull(organization));
        var ids = organizations.stream().filter(java.util.Objects::nonNull).toList();
        for (int i = 0; i < ids.size(); i += ORGANIZATION_BATCH) {
            clauses.add(organization.in(ids.subList(i, Math.min(i + ORGANIZATION_BATCH, ids.size()))));
        }
        return cb.or(clauses.toArray(Predicate[]::new));
    }

    static Summary summary(CoreAiAuditExecution row, TokenUsage usage) {
        return new Summary(row.getId(), row.getTaskId(), row.getAttemptId(), row.getSourceAttemptId(), row.getAttemptNumber(),
                row.getActorId(), row.getOrganizationId(), row.getProxyOrganizationId(), row.getFeature(), row.getResourceReference(),
                row.getDeploymentMode(), row.getModelId(), row.getModelRevision(), row.getCredentialRevision(), row.getSettingRevision(),
                row.getModelIdentifier(), row.getStartedAt(), row.getFinishedAt(), row.getRetentionExpiresAt(), row.getStatus(),
                row.getIncomplete(), row.getGapCount(), row.getLastSequence(),
                AiAuditEvidence.duration(row.getStartedAt(), row.getFinishedAt()), usage);
    }

    private record Window(int page, int pageSize, int offset, long from, long before, long now) {
        private static Window of(Search search) {
            long now = System.currentTimeMillis();
            int page = search.page() == null ? 1 : search.page();
            int pageSize = search.pageSize() == null ? DEFAULT_PAGE_SIZE : search.pageSize();
            long offset = (page - 1L) * pageSize;
            long before = search.startedBefore() == null ? now + 1 : search.startedBefore();
            long from = search.startedFrom() == null ? Math.max(0, before - DEFAULT_RANGE) : search.startedFrom();
            if (page < 1 || pageSize < 1 || pageSize > MAX_PAGE_SIZE || offset > Integer.MAX_VALUE
                    || before < 1 || from < 0 || from >= before) throw AiErrors.error("invalid");
            return new Window(page, pageSize, (int) offset, from, before, now);
        }
    }
}

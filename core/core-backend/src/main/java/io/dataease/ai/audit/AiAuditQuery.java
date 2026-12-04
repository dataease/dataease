package io.dataease.ai.audit;

import io.dataease.ai.dao.entity.CoreAiAuditExecution;
import io.dataease.ai.security.identity.AiAccess;
import io.dataease.ai.support.AiErrors;
import io.dataease.api.ai.audit.AiAuditApi.FilterOptions;
import io.dataease.api.ai.audit.AiAuditApi.Option;
import io.dataease.api.ai.audit.AiAuditApi.Page;
import io.dataease.api.ai.audit.AiAuditApi.Search;
import io.dataease.api.ai.audit.AiAuditApi.Summary;
import io.dataease.api.ai.audit.AiAuditApi.TokenUsage;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;

final class AiAuditQuery {
    private static final long DEFAULT_RANGE = Duration.ofDays(7).toMillis();
    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;
    private static final int IN_BATCH = 500;
    private static final String GLOBAL = "global";
    // Only these trusted capability/scene pairs have a recorded datasource selection.
    private static final Map<String, List<String>> DATASOURCE_SCENES = Map.of(
            "development-assistant", List.of("sql", "dataset-sql", "dataset-calc-field"),
            "background-assistance", List.of("sql", "dataset-sql", "dataset-calc-field",
                    "structure-mutex", "datasource-semantics", "datasource-relations"));

    private final EntityManager em;
    private final AiAccess access;
    private final AiAuditNames names;

    private final AiAuditEvidence evidence;

    AiAuditQuery(EntityManager em, AiAccess access, AiAuditNames names, AiAuditEvidence evidence) {
        this.em = em;
        this.access = access;
        this.names = names;
        this.evidence = evidence;
    }

    Page list(AiAccess.Identity identity, Search search) {
        access.audit(identity, identity.organization());
        var window = Window.of(search);
        var cb = em.getCriteriaBuilder();
        var organizations = allowedOrganizations(identity, window, cb);
        Function<Root<CoreAiAuditExecution>, Predicate> visible = row ->
                cb.and(retainedInWindow(cb, row, window), scope(cb, row, organizations));
        var filters = Filters.of(search);
        Function<Root<CoreAiAuditExecution>, Predicate> selected = row ->
                cb.and(visible.apply(row), selected(cb, row, filters));

        Set<Long> actorMatches = null;
        Map<Long, AiAuditNames.Actor> actors = Map.of();
        if (filters.actorName() != null || filters.actorAccount() != null) {
            actors = actors(identity, distinct(Long.class, row -> row.get("actorId"), selected));
            actorMatches = actors.entrySet().stream()
                    .filter(e -> matches(e.getValue().name(), filters.actorName())
                            && matches(e.getValue().account(), filters.actorAccount()))
                    .map(Map.Entry::getKey).collect(Collectors.toSet());
        }

        var matchedActors = actorMatches;
        Function<Root<CoreAiAuditExecution>, Predicate> withActors = row -> matchedActors == null
                ? selected.apply(row) : cb.and(selected.apply(row), in(cb, row.get("actorId"), matchedActors));
        Set<String> resourceMatches = null;
        Map<String, String> resources = Map.of();
        if (filters.resourceName() != null) {
            resources = resources(distinct(String.class, row -> resourceId(cb, row), withActors));
            resourceMatches = resources.entrySet().stream().filter(e -> matches(e.getValue(), filters.resourceName()))
                    .map(Map.Entry::getKey).collect(Collectors.toSet());
        }

        var matchedResources = resourceMatches;
        Function<Root<CoreAiAuditExecution>, Predicate> matched = row -> matchedResources == null
                ? withActors.apply(row) : cb.and(withActors.apply(row), in(cb, resourceId(cb, row), matchedResources));
        var count = cb.createQuery(Long.class);
        var counted = count.from(CoreAiAuditExecution.class);
        count.select(cb.count(counted)).where(matched.apply(counted));
        long total = em.createQuery(count).getSingleResult();

        List<CoreAiAuditExecution> rows = List.of();
        if (window.offset() < total) {
            var query = cb.createQuery(CoreAiAuditExecution.class);
            var row = query.from(CoreAiAuditExecution.class);
            query.select(row).where(matched.apply(row)).orderBy(order(cb, row, filters));
            rows = em.createQuery(query).setFirstResult(window.offset()).setMaxResults(window.pageSize()).getResultList();
        }

        var organizationNames = organizationNames(identity, organizations);
        var options = options(cb, visible, organizationNames, identity.deployment().organizations());
        var actorNames = actorMatches == null ? actors(identity, ids(rows, CoreAiAuditExecution::getActorId)) : actors;
        var resourceNames = resourceMatches == null ? resources(ids(rows, AiAuditQuery::resourceId)) : resources;
        var usage = evidence.usage(rows);
        var items = rows.stream().map(row -> summary(row, actorNames, organizationNames, resourceNames, usage.get(row.getId()))).toList();

        // Recheck the full scope because the response contains totals and options beyond this page.
        access.audit(identity, identity.organization());
        organizations.forEach(organization -> access.audit(identity, organization));
        return new Page(items, total, window.page(), window.pageSize(), options);
    }

    private List<Long> allowedOrganizations(AiAccess.Identity identity, Window window, CriteriaBuilder cb) {
        if (!identity.deployment().organizations()) return java.util.Collections.singletonList(null);

        var query = cb.createQuery(Long.class);
        var row = query.from(CoreAiAuditExecution.class);
        query.select(row.get("organizationId")).distinct(true).where(retainedInWindow(cb, row, window));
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

    private FilterOptions options(CriteriaBuilder cb, Function<Root<CoreAiAuditExecution>, Predicate> visible,
            Map<Long, String> organizationNames, boolean workspaces) {
        var query = cb.createTupleQuery();
        var row = query.from(CoreAiAuditExecution.class);
        query.multiselect(row.get("organizationId"), feature(cb, row), row.get("modelId"),
                row.get("modelIdentifier"), row.get("status")).distinct(true).where(visible.apply(row));
        var organizations = new TreeMap<String, Option>();
        var models = new TreeMap<String, Option>();
        var features = new TreeSet<String>();
        var statuses = new TreeSet<String>();
        for (var option : em.createQuery(query).getResultList()) {
            var organization = option.get(0, Long.class);
            if (workspaces) {
                var id = Objects.toString(organization, GLOBAL);
                organizations.putIfAbsent(id, new Option(id, lookup(organizationNames, organization)));
            }
            var feature = option.get(1, String.class);
            if (feature != null) features.add(feature);
            var modelId = option.get(2, Long.class);
            var identifier = option.get(3, String.class);
            if (modelId != null) {
                var model = new Option(modelId.toString(), identifier);
                models.merge(model.id(), model, (first, second) ->
                        first.label() == null || second.label() != null && second.label().compareTo(first.label()) < 0
                                ? second : first);
            }
            var status = option.get(4, String.class);
            if (status != null) statuses.add(status);
        }
        return new FilterOptions(List.copyOf(organizations.values()), List.copyOf(features),
                List.copyOf(models.values()), List.copyOf(statuses));
    }

    private <T> Set<T> distinct(Class<T> type, Function<Root<CoreAiAuditExecution>, Expression<T>> field,
            Function<Root<CoreAiAuditExecution>, Predicate> scope) {
        var cb = em.getCriteriaBuilder();
        var query = cb.createQuery(type);
        var row = query.from(CoreAiAuditExecution.class);
        var value = field.apply(row);
        query.select(value).distinct(true).where(scope.apply(row), cb.isNotNull(value));
        return Set.copyOf(em.createQuery(query).getResultList());
    }

    private static Predicate retainedInWindow(CriteriaBuilder cb, Root<CoreAiAuditExecution> row, Window window) {
        Path<Long> finished = row.get("finishedAt");
        Path<Long> expires = row.get("retentionExpiresAt");
        var timestamp = timestamp(cb, row);
        return cb.and(cb.greaterThanOrEqualTo(timestamp, window.from()), cb.lessThan(timestamp, window.before()),
                cb.or(cb.isNull(finished), cb.isNull(expires), cb.greaterThan(expires, window.now())));
    }

    private static Expression<Long> timestamp(CriteriaBuilder cb, Root<CoreAiAuditExecution> row) {
        // Before the first exchange an attempt can only have an end timestamp.
        return cb.coalesce(row.get("startedAt"), row.get("finishedAt"));
    }

    private static Predicate scope(CriteriaBuilder cb, Root<CoreAiAuditExecution> row, List<Long> organizations) {
        Path<Long> organization = row.get("organizationId");
        var ids = organizations.stream().filter(Objects::nonNull).toList();
        var scope = in(cb, organization, ids);
        return organizations.contains(null) ? cb.or(cb.isNull(organization), scope) : scope;
    }

    private static Predicate in(CriteriaBuilder cb, Expression<?> field, java.util.Collection<?> ids) {
        var values = new ArrayList<>(ids);
        var clauses = new ArrayList<Predicate>();
        for (int i = 0; i < values.size(); i += IN_BATCH) {
            clauses.add(field.in(values.subList(i, Math.min(i + IN_BATCH, values.size()))));
        }
        return cb.or(clauses.toArray(Predicate[]::new));
    }

    private static Predicate selected(CriteriaBuilder cb, Root<CoreAiAuditExecution> row, Filters f) {
        var clauses = new ArrayList<Predicate>();
        if (f.organizationId() != null) {
            clauses.add(GLOBAL.equals(f.organizationId()) ? cb.isNull(row.get("organizationId"))
                    : cb.equal(row.get("organizationId"), Long.valueOf(f.organizationId())));
        }
        if (f.feature() != null) clauses.add(cb.equal(feature(cb, row), f.feature()));
        if (f.modelId() != null) clauses.add(cb.equal(row.get("modelId"), f.modelId()));
        if (f.status() != null) clauses.add(cb.equal(row.get("status"), f.status()));
        if (f.resourceId() != null) clauses.add(cb.equal(resourceId(cb, row), f.resourceId()));
        return cb.and(clauses.toArray(Predicate[]::new));
    }

    private static List<Order> order(CriteriaBuilder cb, Root<CoreAiAuditExecution> row, Filters filters) {
        var time = timestamp(cb, row);
        if (!filters.duration()) return List.of(filters.ascending() ? cb.asc(time) : cb.desc(time), cb.desc(row.get("id")));

        Path<Long> started = row.get("startedAt");
        Path<Long> finished = row.get("finishedAt");
        var valid = cb.and(cb.isNotNull(started), cb.isNotNull(finished), cb.ge(started, 0L), cb.ge(finished, started));
        var missing = cb.<Integer>selectCase().when(valid, 0).otherwise(1);
        var elapsed = cb.<Long>selectCase().when(valid, cb.diff(finished, started)).otherwise(cb.nullLiteral(Long.class));
        return List.of(cb.asc(missing), filters.ascending() ? cb.asc(elapsed) : cb.desc(elapsed),
                cb.desc(time), cb.desc(row.get("id")));
    }

    private static Expression<String> feature(CriteriaBuilder cb, Root<CoreAiAuditExecution> row) {
        var display = cb.<String>selectCase();
        DATASOURCE_SCENES.forEach((capability, scenes) -> scenes.forEach(scene ->
                display.when(scene(cb, row, capability, scene), cb.literal(scene))));
        return display.otherwise(row.get("feature"));
    }

    private static Predicate scene(CriteriaBuilder cb, Root<CoreAiAuditExecution> row, String capability, String scene) {
        return cb.and(cb.equal(row.get("feature"), capability), cb.like(row.get("resourceReference"), scene + ":%"));
    }

    private static Expression<String> resourceId(CriteriaBuilder cb, Root<CoreAiAuditExecution> row) {
        var scenes = new ArrayList<Predicate>();
        DATASOURCE_SCENES.forEach((capability, codes) -> codes.forEach(code -> scenes.add(scene(cb, row, capability, code))));
        Path<String> reference = row.get("resourceReference");
        var first = cb.locate(reference, ":");
        var last = cb.locate(reference, "@");
        var selected = cb.and(cb.or(scenes.toArray(Predicate[]::new)), cb.gt(last, cb.sum(first, 1)));
        return cb.<String>selectCase().when(selected, cb.substring(reference, cb.sum(first, 1), cb.diff(cb.diff(last, first), 1)))
                .otherwise(cb.nullLiteral(String.class));
    }

    private static String resourceId(CoreAiAuditExecution row) {
        var reference = row.getResourceReference();
        if (reference == null || row.getFeature() == null) return null;
        int colon = reference.indexOf(':');
        int separator = reference.indexOf('@');
        if (colon < 0 || separator <= colon + 1
                || !DATASOURCE_SCENES.getOrDefault(row.getFeature(), List.of()).contains(reference.substring(0, colon))) return null;
        var id = reference.substring(colon + 1, separator);
        return id.matches("[1-9][0-9]{0,18}") ? id : null;
    }

    private static <T> Set<T> ids(List<CoreAiAuditExecution> rows, Function<CoreAiAuditExecution, T> id) {
        return rows.stream().map(id).filter(Objects::nonNull).collect(Collectors.toSet());
    }

    private Map<Long, AiAuditNames.Actor> actors(AiAccess.Identity identity, Set<Long> ids) {
        return names == null ? Map.of() : names.actors(identity, ids);
    }

    private Map<Long, String> organizationNames(AiAccess.Identity identity, List<Long> ids) {
        return names == null ? Map.of() : names.organizations(identity,
                ids.stream().filter(Objects::nonNull).collect(Collectors.toSet()));
    }

    private Map<String, String> resources(Set<String> ids) {
        return names == null ? Map.of() : names.resources(ids);
    }

    Summary namedSummary(AiAccess.Identity identity, CoreAiAuditExecution row) {
        var rows = List.of(row);
        var organizations = java.util.Collections.singletonList(row.getOrganizationId());
        return summary(row, actors(identity, ids(rows, CoreAiAuditExecution::getActorId)),
                organizationNames(identity, organizations),
                resources(ids(rows, AiAuditQuery::resourceId)), evidence.usage(rows).get(row.getId()));
    }

    private static boolean matches(String label, String query) {
        return query == null || label != null && label.toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT));
    }

    private static <K, V> V lookup(Map<K, V> values, K id) {
        return id == null ? null : values.get(id);
    }

    private static Summary summary(CoreAiAuditExecution row, Map<Long, AiAuditNames.Actor> actors,
            Map<Long, String> organizations, Map<String, String> resources, TokenUsage usage) {
        var actor = lookup(actors, row.getActorId());
        var resourceId = resourceId(row);
        return new Summary(row.getId(), row.getTaskId(), row.getAttemptId(), row.getSourceAttemptId(), row.getAttemptNumber(),
                row.getActorId(), row.getOrganizationId(), row.getProxyOrganizationId(), row.getFeature(), row.getResourceReference(),
                row.getDeploymentMode(), row.getModelId(), row.getModelRevision(), row.getCredentialRevision(), row.getSettingRevision(),
                row.getModelIdentifier(), row.getStartedAt(), row.getFinishedAt(), row.getRetentionExpiresAt(), row.getStatus(),
                row.getIncomplete(), row.getGapCount(), row.getLastSequence(), actor == null ? null : actor.name(),
                actor == null ? null : actor.account(), lookup(organizations, row.getOrganizationId()), resourceId,
                lookup(resources, resourceId), AiAuditEvidence.duration(row.getStartedAt(), row.getFinishedAt()), usage);
    }

    private record Filters(String actorName, String actorAccount, String resourceName, String resourceId,
            String organizationId, String feature, Long modelId, String status, boolean duration, boolean ascending) {
        static Filters of(Search search) {
            String sort = term(search.sortBy(), 16);
            String direction = term(search.sortDirection(), 8);
            if (sort != null && !List.of("time", "duration").contains(sort)
                    || direction != null && !List.of("asc", "desc").contains(direction)) throw AiErrors.error("invalid");
            String organization = term(search.organizationId(), 24);
            if (!GLOBAL.equals(organization)) id(organization);
            String resource = term(search.resourceId(), 24);
            id(resource);
            return new Filters(term(search.actorName(), 256), term(search.actorAccount(), 256), term(search.resourceName(), 256),
                    resource, organization, term(search.feature(), 100), id(term(search.modelId(), 24)), term(search.status(), 24),
                    "duration".equals(sort), "asc".equals(direction));
        }

        private static Long id(String value) {
            if (value == null) return null;
            if (value.matches("[1-9][0-9]{0,18}")) {
                try { return Long.valueOf(value); }
                catch (NumberFormatException ignored) { }
            }
            throw AiErrors.error("invalid");
        }

        private static String term(String value, int max) {
            if (value == null || value.isBlank()) return null;
            var stripped = value.strip();
            if (stripped.length() > max) throw AiErrors.error("invalid");
            return stripped;
        }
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

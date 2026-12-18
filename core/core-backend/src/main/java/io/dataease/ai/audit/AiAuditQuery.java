package io.dataease.ai.audit;

import io.dataease.ai.dao.entity.CoreAiAuditEntry;
import io.dataease.ai.dao.entity.CoreAiAuditDraft;
import io.dataease.ai.dao.entity.CoreAiAuditExecution;
import io.dataease.ai.dao.entity.CoreAiModel;
import io.dataease.ai.security.identity.AiAccess;
import io.dataease.ai.support.AiErrors;
import io.dataease.api.ai.audit.AiAuditApi.FilterOptions;
import io.dataease.api.ai.audit.AiAuditApi.Option;
import io.dataease.api.ai.audit.AiAuditApi.Page;
import io.dataease.api.ai.audit.AiAuditApi.Resource;
import io.dataease.api.ai.audit.AiAuditApi.Search;
import io.dataease.api.ai.audit.AiAuditApi.Summary;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import jakarta.persistence.criteria.AbstractQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Collectors;

final class AiAuditQuery {
    record ScopedPage(Page page, Set<Long> organizations, long nextExpiry) { }

    private static final long DEFAULT_RANGE = Duration.ofDays(7).toMillis();
    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;
    private static final int IN_BATCH = 500;
    // Leave room for the window, fixed predicates and Hibernate's optional IN padding.
    private static final int SQL_ID_BUDGET = 1000;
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

    ScopedPage list(AiAccess.Identity identity, Search search) {
        access.verify(identity, false);
        var window = Window.of(search);
        var cb = em.getCriteriaBuilder();
        var expiries = firstExpiryByOrganization(identity, window, cb);
        var organizations = access.auditOrganizations(identity, expiries.keySet());
        // Deleted model options can depend on records outside the list dates.
        long nextExpiry = organizations.stream().map(expiries::get).filter(Objects::nonNull)
                .mapToLong(Long::longValue).min().orElse(Long.MAX_VALUE);
        var partitions = partitions(organizations);
        var filters = Filters.of(search);
        BiFunction<CriteriaQuery<?>, Root<CoreAiAuditExecution>, Predicate> selected = (query, row) ->
                cb.and(retainedInWindow(cb, row, window), selected(cb, query, row, filters));

        Set<Long> actorMatches = null;
        Map<Long, AiAuditNames.Actor> actors = Map.of();
        if (filters.actorName() != null || filters.actorAccount() != null) {
            actors = actors(identity, distinct(Long.class, row -> row.get("actorId"), partitions, selected));
            actorMatches = actors.entrySet().stream()
                    .filter(e -> matches(e.getValue().name(), filters.actorName())
                            && matches(e.getValue().account(), filters.actorAccount()))
                    .map(Map.Entry::getKey).collect(Collectors.toSet());
        }

        var matchedActors = actorMatches;
        Set<String> resourceMatches = null;
        Set<String> datasetMatches = null;
        Map<String, Resource> sources = Map.of();
        Map<String, Resource> datasets = Map.of();
        if (filters.resourceName() != null) {
            var resourceScope = selected;
            if (matchedActors != null && size(matchedActors) + size(organizations) <= SQL_ID_BUDGET) {
                resourceScope = (query, row) -> cb.and(selected.apply(query, row), in(cb, row.get("actorId"), matchedActors));
            }
            sources = datasources(distinct(String.class, row -> resourceId(cb, row), partitions, resourceScope));
            datasets = datasets(distinct(String.class, row -> row.get("datasetRef"), partitions, resourceScope));
            resourceMatches = matchingResources(sources, filters.resourceName());
            datasetMatches = matchingResources(datasets, filters.resourceName());
        }

        var matches = new NameMatches(actorMatches, resourceMatches, datasetMatches);
        var page = matches.empty() || organizations.isEmpty() ? new Results(List.of(), 0)
                : size(organizations) + size(actorMatches) + size(resourceMatches) + size(datasetMatches) <= SQL_ID_BUDGET
                    ? pageInDatabase(cb, window, filters, selected, organizations, matches)
                    : scanPage(cb, window, filters, selected, organizations, matches);
        var rows = page.rows();

        var organizationNames = organizationNames(identity, organizations);
        var models = configuredModels();
        var options = options(cb, window, partitions, organizationNames, identity.deployment().organizations(),
                modelOptions(cb, window, partitions, models));
        var actorNames = actorMatches == null ? actors(identity, ids(rows, CoreAiAuditExecution::getActorId)) : actors;
        var resourceNames = resourceMatches == null ? datasources(ids(rows, AiAuditQuery::resourceId)) : sources;
        var datasetNames = datasetMatches == null ? datasets(ids(rows, CoreAiAuditExecution::getDatasetRef)) : datasets;
        var stats = evidence.statistics(rows);
        var items = rows.stream().map(row -> {
            var model = lookup(models, row.getModelId());
            return summary(row, actorNames, organizationNames, resourceNames, datasetNames,
                    model == null ? null : model.label(), stats.get(row.getId()));
        }).toList();

        return new ScopedPage(new Page(items, page.total(), window.page(), window.pageSize(), options), organizations, nextExpiry);
    }

    private static Set<String> matchingResources(Map<String, Resource> resources, String term) {
        return resources.entrySet().stream().filter(e -> matches(e.getValue().name(), term))
                .map(Map.Entry::getKey).collect(Collectors.toSet());
    }

    private record NameMatches(Set<Long> actors, Set<String> resources, Set<String> datasets) {
        boolean empty() {
            return actors != null && actors.isEmpty() || resources != null && resources.isEmpty() && datasets.isEmpty();
        }
    }

    private record Results(List<CoreAiAuditExecution> rows, long total) { }

    private Results pageInDatabase(CriteriaBuilder cb, Window window, Filters filters,
            BiFunction<CriteriaQuery<?>, Root<CoreAiAuditExecution>, Predicate> selected,
            Set<Long> organizations, NameMatches names) {
        BiFunction<CriteriaQuery<?>, Root<CoreAiAuditExecution>, Predicate> matched = (query, row) -> {
            var predicate = cb.and(selected.apply(query, row), scope(cb, row, organizations));
            if (names.actors() != null) predicate = cb.and(predicate, in(cb, row.get("actorId"), names.actors()));
            if (names.resources() != null) predicate = cb.and(predicate, cb.or(
                    in(cb, resourceId(cb, row), names.resources()), in(cb, row.get("datasetRef"), names.datasets())));
            return predicate;
        };
        var count = cb.createQuery(Long.class);
        var counted = count.from(CoreAiAuditExecution.class);
        count.select(cb.count(counted)).where(matched.apply(count, counted));
        long total = em.createQuery(count).getSingleResult();

        if (window.offset() >= total) return new Results(List.of(), total);
        var query = cb.createQuery(CoreAiAuditExecution.class);
        var row = query.from(CoreAiAuditExecution.class);
        query.select(row).where(matched.apply(query, row)).orderBy(order(cb, row, filters));
        return new Results(em.createQuery(query).setFirstResult(window.offset()).setMaxResults(window.pageSize()).getResultList(), total);
    }

    private Results scanPage(CriteriaBuilder cb, Window window, Filters filters,
            BiFunction<CriteriaQuery<?>, Root<CoreAiAuditExecution>, Predicate> selected,
            Set<Long> organizations, NameMatches names) {
        var scan = cb.createTupleQuery();
        var candidate = scan.from(CoreAiAuditExecution.class);
        var predicate = selected.apply(scan, candidate);
        if (organizations.size() <= SQL_ID_BUDGET) predicate = cb.and(predicate, scope(cb, candidate, organizations));
        scan.multiselect(candidate.get("id"), candidate.get("organizationId"), candidate.get("actorId"),
                        names.resources() == null ? cb.nullLiteral(String.class) : resourceId(cb, candidate), candidate.get("datasetRef"))
                .where(predicate).orderBy(order(cb, candidate, filters));

        var pageIds = new ArrayList<String>();
        long total = 0;
        // Scalar results keep the persistence context bounded and retain the database's exact sort order.
        try (var stream = em.createQuery(scan).setHint("org.hibernate.fetchSize", IN_BATCH).getResultStream()) {
            var rows = stream.iterator();
            while (rows.hasNext()) {
                var row = rows.next();
                if (!organizations.contains(row.get(1, Long.class))
                        || names.actors() != null && !names.actors().contains(row.get(2, Long.class))
                        || names.resources() != null && !names.resources().contains(row.get(3, String.class))
                            && !names.datasets().contains(row.get(4, String.class))) continue;
                if (total >= window.offset() && pageIds.size() < window.pageSize()) pageIds.add(row.get(0, String.class));
                total++;
            }
        }

        if (pageIds.isEmpty()) return new Results(List.of(), total);
        var query = cb.createQuery(CoreAiAuditExecution.class);
        var row = query.from(CoreAiAuditExecution.class);
        query.select(row).where(selected.apply(query, row), row.get("id").in(pageIds)).orderBy(order(cb, row, filters));
        var rows = em.createQuery(query).getResultList().stream()
                .filter(execution -> organizations.contains(execution.getOrganizationId())).toList();
        return new Results(rows, total);
    }

    private Map<Long, Long> firstExpiryByOrganization(AiAccess.Identity identity, Window window, CriteriaBuilder cb) {
        var query = cb.createTupleQuery();
        var row = query.from(CoreAiAuditExecution.class);
        Path<Long> organization = row.get("organizationId");
        var steps = query.subquery(Integer.class);
        var step = steps.from(CoreAiAuditEntry.class);
        steps.select(cb.literal(1)).where(modelStep(cb, step, row), deletedModel(cb, steps, step.get("modelId")));
        var retained = cb.and(retained(cb, row, window), cb.or(inWindow(cb, row, window),
                deletedModel(cb, query, row.get("modelId")), cb.exists(steps)));
        if (!identity.deployment().organizations()) retained = cb.and(retained, cb.isNull(organization));
        var expiry = cb.<Long>selectCase().when(cb.isNotNull(row.get("finishedAt")), row.<Long>get("retentionExpiresAt"))
                .otherwise(cb.nullLiteral(Long.class));
        query.multiselect(organization, cb.min(expiry)).where(retained).groupBy(organization);
        var result = new HashMap<Long, Long>();
        for (var item : em.createQuery(query).getResultList()) {
            result.put(item.get(0, Long.class), item.get(1, Long.class));
        }
        return result;
    }

    private FilterOptions options(CriteriaBuilder cb, Window window, List<Set<Long>> partitions,
            Map<Long, String> organizationNames, boolean workspaces, List<Option> models) {
        var organizations = new TreeMap<String, Option>();
        var features = new TreeSet<String>();
        var statuses = new TreeSet<String>();
        for (var partition : partitions) {
            var query = cb.createTupleQuery();
            var row = query.from(CoreAiAuditExecution.class);
            query.multiselect(row.get("organizationId"), feature(cb, row), row.get("status")).distinct(true)
                    .where(retainedInWindow(cb, row, window), scope(cb, row, partition));
            for (var option : em.createQuery(query).getResultList()) {
                var organization = option.get(0, Long.class);
                if (workspaces) {
                    var id = Objects.toString(organization, GLOBAL);
                    organizations.putIfAbsent(id, new Option(id, lookup(organizationNames, organization)));
                }
                var feature = option.get(1, String.class);
                if (feature != null) features.add(feature);
                var status = option.get(2, String.class);
                if (status != null) statuses.add(status);
            }
        }
        return new FilterOptions(List.copyOf(organizations.values()), List.copyOf(features),
                models, List.copyOf(statuses));
    }

    private Map<Long, Option> configuredModels() {
        var models = new TreeMap<Long, Option>();
        var rows = em.createQuery("select m.id, m.name, m.modelIdentifier from CoreAiModel m where m.deletedAt is null", Tuple.class)
                .getResultList();
        for (var row : rows) {
            var id = row.get(0, Long.class);
            models.put(id, new Option(id.toString(), row.get(1, String.class), row.get(2, String.class), false));
        }
        return models;
    }

    private static Predicate deletedModel(CriteriaBuilder cb, AbstractQuery<?> query, Path<Long> id) {
        var configured = query.subquery(Long.class);
        var model = configured.from(CoreAiModel.class);
        configured.select(model.get("id")).where(model.get("deletedAt").isNull());
        return cb.and(id.isNotNull(), id.in(configured).not());
    }

    private List<Option> modelOptions(CriteriaBuilder cb, Window window, List<Set<Long>> partitions,
            Map<Long, Option> configured) {
        var models = new TreeMap<Long, Set<String>>();
        // Keep different revisions distinct even when the database compares their identifiers as equal.
        for (var partition : partitions) {
            var executions = cb.createTupleQuery();
            var row = executions.from(CoreAiAuditExecution.class);
            executions.multiselect(row.get("modelId"), row.get("modelIdentifier"), row.get("modelRevision")).distinct(true)
                    .where(retained(cb, row, window), scope(cb, row, partition), deletedModel(cb, executions, row.get("modelId")));
            collectModels(models, executions);

            var steps = cb.createTupleQuery();
            var execution = steps.from(CoreAiAuditExecution.class);
            var step = steps.from(CoreAiAuditEntry.class);
            steps.multiselect(step.get("modelId"), step.get("modelIdentifier"), step.get("modelRevision")).distinct(true)
                    .where(retained(cb, execution, window), scope(cb, execution, partition),
                            modelStep(cb, step, execution), deletedModel(cb, steps, step.get("modelId")));
            collectModels(models, steps);
        }
        var options = new ArrayList<>(configured.values());
        models.forEach((id, identifiers) -> {
            if (!configured.containsKey(id)) {
                var label = identifiers.isEmpty() ? id.toString() : String.join(" · ", identifiers);
                options.add(new Option(id.toString(), label, null, true));
            }
        });
        return options;
    }

    private void collectModels(Map<Long, Set<String>> models, CriteriaQuery<Tuple> query) {
        for (var model : em.createQuery(query).getResultList()) {
            var identifiers = models.computeIfAbsent(model.get(0, Long.class), id -> new TreeSet<>());
            var identifier = model.get(1, String.class);
            if (identifier != null && !identifier.isBlank()) identifiers.add(identifier);
        }
    }

    private <T> Set<T> distinct(Class<T> type, Function<Root<CoreAiAuditExecution>, Expression<T>> field,
            List<Set<Long>> partitions, BiFunction<CriteriaQuery<?>, Root<CoreAiAuditExecution>, Predicate> selected) {
        var cb = em.getCriteriaBuilder();
        var found = new HashSet<T>();
        for (var partition : partitions) {
            var query = cb.createQuery(type);
            var row = query.from(CoreAiAuditExecution.class);
            var value = field.apply(row);
            query.select(value).distinct(true).where(selected.apply(query, row), scope(cb, row, partition), cb.isNotNull(value));
            found.addAll(em.createQuery(query).getResultList());
        }
        return found;
    }

    private static Predicate retained(CriteriaBuilder cb, Root<CoreAiAuditExecution> row, Window window) {
        Path<Long> finished = row.get("finishedAt");
        Path<Long> expires = row.get("retentionExpiresAt");
        return cb.or(cb.isNull(finished), cb.isNull(expires), cb.greaterThan(expires, window.now()));
    }

    private static Predicate retainedInWindow(CriteriaBuilder cb, Root<CoreAiAuditExecution> row, Window window) {
        return cb.and(inWindow(cb, row, window), retained(cb, row, window));
    }

    private static Predicate inWindow(CriteriaBuilder cb, Root<CoreAiAuditExecution> row, Window window) {
        var timestamp = timestamp(cb, row);
        return cb.and(cb.greaterThanOrEqualTo(timestamp, window.from()), cb.lessThan(timestamp, window.before()));
    }

    private static Expression<Long> timestamp(CriteriaBuilder cb, Root<CoreAiAuditExecution> row) {
        // Before the first exchange an attempt can only have an end timestamp.
        return cb.coalesce(row.get("startedAt"), row.get("finishedAt"));
    }

    private static Predicate scope(CriteriaBuilder cb, Root<CoreAiAuditExecution> row, Set<Long> organizations) {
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

    private static int size(Set<?> ids) {
        return ids == null ? 0 : ids.size();
    }

    private static List<Set<Long>> partitions(Set<Long> organizations) {
        if (organizations.isEmpty()) return List.of();
        if (organizations.size() <= SQL_ID_BUDGET) return List.of(organizations);
        var values = new ArrayList<>(organizations);
        var partitions = new ArrayList<Set<Long>>();
        for (int i = 0; i < values.size(); i += SQL_ID_BUDGET) {
            partitions.add(new HashSet<>(values.subList(i, Math.min(i + SQL_ID_BUDGET, values.size()))));
        }
        return partitions;
    }

    private static Predicate modelStep(CriteriaBuilder cb, Root<CoreAiAuditEntry> step, Root<CoreAiAuditExecution> row) {
        return cb.and(cb.equal(step.get("executionId"), row.get("id")), cb.equal(step.get("kind"), "MODEL"));
    }

    private static Predicate selected(CriteriaBuilder cb, CriteriaQuery<?> query, Root<CoreAiAuditExecution> row, Filters f) {
        var clauses = new ArrayList<Predicate>();
        if (f.organizationId() != null) {
            clauses.add(GLOBAL.equals(f.organizationId()) ? cb.isNull(row.get("organizationId"))
                    : cb.equal(row.get("organizationId"), Long.valueOf(f.organizationId())));
        }
        if (f.feature() != null) clauses.add(cb.equal(feature(cb, row), f.feature()));
        if (f.modelId() != null) {
            var models = query.subquery(Integer.class);
            var step = models.from(CoreAiAuditEntry.class);
            models.select(cb.literal(1)).where(modelStep(cb, step, row), cb.equal(step.get("modelId"), f.modelId()));
            clauses.add(cb.or(cb.equal(row.get("modelId"), f.modelId()), cb.exists(models)));
        }
        if (f.status() != null) clauses.add(cb.equal(row.get("status"), f.status()));
        if (f.resourceId() != null) {
            var linked = query.subquery(Integer.class);
            var draft = linked.from(CoreAiAuditDraft.class);
            linked.select(cb.literal(1)).where(cb.equal(draft.get("draftKey"), row.get("datasetRef")),
                    cb.equal(draft.get("datasetId"), Long.valueOf(f.resourceId())));
            clauses.add(cb.or(cb.equal(resourceId(cb, row), f.resourceId()),
                    cb.equal(row.get("datasetRef"), f.resourceId()), cb.exists(linked)));
        }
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

    private Map<Long, String> organizationNames(AiAccess.Identity identity, Set<Long> ids) {
        return names == null ? Map.of() : names.organizations(identity,
                ids.stream().filter(Objects::nonNull).collect(Collectors.toSet()));
    }

    private Map<String, Resource> datasources(Set<String> ids) {
        return names == null ? Map.of() : names.datasources(ids);
    }

    private Map<String, Resource> datasets(Set<String> refs) {
        if (names == null || refs.isEmpty()) return Map.of();
        var drafts = new ArrayList<String>();
        var ids = new HashSet<String>();
        for (String ref : refs) {
            if (ref.length() == 64) drafts.add(ref);
            else ids.add(ref);
        }
        var saved = new HashMap<String, String>();
        for (int start = 0; start < drafts.size(); start += IN_BATCH) {
            var batch = drafts.subList(start, Math.min(start + IN_BATCH, drafts.size()));
            for (var link : em.createQuery("select d from CoreAiAuditDraft d where d.draftKey in :keys", CoreAiAuditDraft.class)
                    .setParameter("keys", batch).getResultList()) {
                saved.put(link.getDraftKey(), link.getDatasetId().toString());
            }
        }
        ids.addAll(saved.values());
        var byId = names.datasets(ids);
        var result = new HashMap<>(byId);
        for (String key : drafts) {
            var id = saved.get(key);
            result.put(key, id == null ? new Resource(null, null, "UNSAVED", null) : byId.get(id));
        }
        return result;
    }

    Summary namedSummary(AiAccess.Identity identity, CoreAiAuditExecution row) {
        var rows = List.of(row);
        var organizations = Collections.singleton(row.getOrganizationId());
        var name = row.getModelId() == null ? null : em.createQuery(
                "select m.name from CoreAiModel m where m.deletedAt is null and m.id=:id", String.class)
                .setParameter("id", row.getModelId()).getResultList().stream().findFirst().orElse(null);
        return summary(row, actors(identity, ids(rows, CoreAiAuditExecution::getActorId)),
                organizationNames(identity, organizations),
                datasources(ids(rows, AiAuditQuery::resourceId)), datasets(ids(rows, CoreAiAuditExecution::getDatasetRef)), name,
                evidence.statistics(rows).get(row.getId()));
    }

    private static boolean matches(String label, String query) {
        return query == null || label != null && label.toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT));
    }

    private static <K, V> V lookup(Map<K, V> values, K id) {
        return id == null ? null : values.get(id);
    }

    private Summary summary(CoreAiAuditExecution row, Map<Long, AiAuditNames.Actor> actors,
            Map<Long, String> organizations, Map<String, Resource> sources, Map<String, Resource> datasets, String modelName,
            AiAuditEvidence.Statistics stats) {
        var actor = lookup(actors, row.getActorId());
        var resourceId = resourceId(row);
        var source = lookup(sources, resourceId);
        return new Summary(row.getId(), row.getTaskId(), row.getAttemptId(), row.getSourceAttemptId(), row.getAttemptNumber(),
                row.getActorId(), row.getOrganizationId(), row.getProxyOrganizationId(), row.getFeature(), row.getResourceReference(),
                row.getDeploymentMode(), row.getModelId(), row.getModelRevision(), row.getCredentialRevision(), row.getSettingRevision(),
                row.getModelIdentifier(), row.getStartedAt(), row.getFinishedAt(), row.getRetentionExpiresAt(), row.getStatus(),
                row.getIncomplete(), row.getGapCount(), row.getLastSequence(), actor == null ? null : actor.name(),
                actor == null ? null : actor.account(), lookup(organizations, row.getOrganizationId()), resourceId,
                source == null ? null : source.name(), AiAuditEvidence.duration(row.getStartedAt(), row.getFinishedAt()),
                stats.usage(), stats.modelCount(), row.getCancellationReason(), row.getFailureCode(), row.getRunStartedAt(),
                evidence.taskDiagnostics(row), modelName, lookup(datasets, row.getDatasetRef()), source);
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

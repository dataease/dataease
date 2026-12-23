package io.dataease.ai.audit;

import io.dataease.ai.dao.entity.CoreAiAuditEntry;
import io.dataease.ai.dao.entity.CoreAiAuditDraft;
import io.dataease.ai.dao.entity.CoreAiAuditExecution;
import io.dataease.ai.dao.entity.CoreAiAuditRequest;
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
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.hibernate.dialect.MySQLDialect;
import org.hibernate.dialect.SQLServerDialect;
import org.hibernate.engine.spi.SessionFactoryImplementor;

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
        // Both model filters include retained calls outside the list dates.
        long nextExpiry = organizations.stream().map(expiries::get).filter(Objects::nonNull)
                .mapToLong(Long::longValue).min().orElse(Long.MAX_VALUE);
        var partitions = partitions(organizations);
        var filters = Filters.of(search);
        BiFunction<CriteriaQuery<?>, Root<CoreAiAuditExecution>, Predicate> selected = (query, row) ->
                cb.and(retainedInWindow(cb, row, window), selected(cb, query, row, filters));

        String keyword = filters.keyword();
        Set<Long> actorMatches = null;
        Map<Long, AiAuditNames.Actor> actors = Map.of();
        if (filters.actorName() != null || filters.actorAccount() != null || keyword != null) {
            actors = actors(identity, distinct(Long.class, row -> row.get("actorId"), partitions, selected));
            if (filters.actorName() != null || filters.actorAccount() != null) {
                actorMatches = actors.entrySet().stream()
                        .filter(e -> matches(e.getValue().name(), filters.actorName())
                                && matches(e.getValue().account(), filters.actorAccount()))
                        .map(Map.Entry::getKey).collect(Collectors.toSet());
            }
        }
        Set<Long> keywordActors = null;
        if (keyword != null) {
            keywordActors = actors.entrySet().stream()
                    .filter(e -> contains(e.getValue().name(), keyword) || contains(e.getValue().account(), keyword))
                    .map(Map.Entry::getKey).collect(Collectors.toSet());
        }

        var matchedActors = actorMatches;
        var sources = names == null ? null : names.datasources();
        var datasets = names == null ? null : names.datasets();
        Set<String> sourceMatches = null;
        Set<String> datasetMatches = null;
        Set<String> keywordSources = null;
        Set<String> keywordDatasets = null;
        if (filters.resourceName() != null || keyword != null) {
            var resourceScope = selected;
            if (matchedActors != null && size(matchedActors) + size(organizations) <= SQL_ID_BUDGET) {
                resourceScope = (query, row) -> cb.and(selected.apply(query, row), in(cb, row.get("actorId"), matchedActors));
            }
            var sourceIds = distinct(String.class, row -> resourceId(cb, row), partitions, resourceScope);
            var refs = distinct(String.class, row -> row.get("datasetRef"), partitions, resourceScope);
            if (filters.resourceName() != null) {
                sourceMatches = sources == null ? Set.of() : sources.matching(sourceIds, filters.resourceName(), filters.resourceId());
                datasetMatches = datasets == null ? Set.of() : datasets.matching(refs, filters.resourceName(), filters.resourceId());
            }
            if (keyword != null) {
                keywordSources = sources == null ? Set.of() : sources.matching(sourceIds, keyword, null);
                keywordDatasets = datasets == null ? Set.of() : datasets.matching(refs, keyword, null);
                if (sourceIds.contains(keyword) && !keywordSources.contains(keyword)) {
                    keywordSources = new HashSet<>(keywordSources);
                    keywordSources.add(keyword);
                }
                if (refs.contains(keyword) && !keywordDatasets.contains(keyword)) {
                    keywordDatasets = new HashSet<>(keywordDatasets);
                    keywordDatasets.add(keyword);
                }
            }
        }

        Set<String> keywordExecutions = null;
        Set<String> keywordTasks = null;
        if (keyword != null) {
            keywordExecutions = new HashSet<>(Set.of(keyword));
            keywordTasks = new HashSet<>(Set.of(keyword));
            if (keyword.matches("[0-9a-f]{32}")) {
                var request = em.find(CoreAiAuditRequest.class, keyword);
                if (request != null) {
                    if (request.getExecutionId() != null) keywordExecutions.add(request.getExecutionId());
                    else if (request.getTaskId() != null) keywordExecutions.addAll(em.createQuery(
                                    "select e.id from CoreAiAuditExecution e where e.taskId=:task and e.attemptId=:attempt",
                                    String.class)
                            .setParameter("task", request.getTaskId())
                            .setParameter("attempt", request.getAttemptId())
                            .getResultList());
                }
            }
        }

        var matches = new NameMatches(actorMatches, sourceMatches, datasetMatches,
                keywordExecutions, keywordTasks, keywordActors, keywordSources, keywordDatasets);
        var page = matches.empty() || organizations.isEmpty() ? new Results(List.of(), 0)
                : size(organizations) + size(actorMatches) + size(sourceMatches) + size(datasetMatches)
                    + size(keywordExecutions) + size(keywordTasks) + size(keywordActors)
                    + size(keywordSources) + size(keywordDatasets) <= SQL_ID_BUDGET
                    ? pageInDatabase(cb, window, filters, selected, organizations, matches)
                    : scanPage(cb, window, filters, selected, organizations, matches);
        var rows = page.rows();

        var organizationNames = organizationNames(identity, organizations);
        var models = configuredModels();
        var options = options(cb, window, partitions, organizationNames, identity.deployment().organizations(), models);
        var actorNames = actorMatches == null ? actors(identity, ids(rows, CoreAiAuditExecution::getActorId)) : actors;
        Map<String, Resource> resourceNames = sources == null ? Map.of() : sources.resolve(ids(rows, AiAuditQuery::resourceId));
        Map<String, Resource> datasetNames = datasets == null ? Map.of() : datasets.resolve(ids(rows, CoreAiAuditExecution::getDatasetRef));
        var stats = evidence.statistics(rows);
        var items = rows.stream().map(row -> {
            var model = lookup(models, row.getModelId());
            return summary(row, actorNames, organizationNames, resourceNames, datasetNames,
                    model == null ? null : model.label(), stats.get(row.getId()));
        }).toList();

        return new ScopedPage(new Page(items, page.total(), window.page(), window.pageSize(), options), organizations, nextExpiry);
    }

    private record NameMatches(Set<Long> actors, Set<String> sources, Set<String> datasets,
            Set<String> keywordExecutions, Set<String> keywordTasks, Set<Long> keywordActors,
            Set<String> keywordSources, Set<String> keywordDatasets) {
        boolean empty() {
            return actors != null && actors.isEmpty() || sources != null && sources.isEmpty() && datasets.isEmpty();
        }

        boolean includesResource(String sourceId, String datasetRef) {
            return sources == null || sourceId != null && sources.contains(sourceId)
                    || datasetRef != null && datasets.contains(datasetRef);
        }

        boolean includesKeyword(String executionId, String taskId, Long actorId, String sourceId, String datasetRef) {
            return keywordExecutions == null
                    || keywordExecutions.contains(executionId)
                    || keywordTasks.contains(taskId)
                    || actorId != null && keywordActors.contains(actorId)
                    || sourceId != null && keywordSources.contains(sourceId)
                    || datasetRef != null && keywordDatasets.contains(datasetRef);
        }
    }

    private record Results(List<CoreAiAuditExecution> rows, long total) { }

    private Results pageInDatabase(CriteriaBuilder cb, Window window, Filters filters,
            BiFunction<CriteriaQuery<?>, Root<CoreAiAuditExecution>, Predicate> selected,
            Set<Long> organizations, NameMatches names) {
        BiFunction<CriteriaQuery<?>, Root<CoreAiAuditExecution>, Predicate> matched = (query, row) -> {
            var predicate = cb.and(selected.apply(query, row), scope(cb, row, organizations));
            if (names.actors() != null) predicate = cb.and(predicate, in(cb, row.get("actorId"), names.actors()));
            if (names.sources() != null) predicate = cb.and(predicate, cb.or(
                    in(cb, resourceId(cb, row), names.sources()), in(cb, row.get("datasetRef"), names.datasets())));
            if (names.keywordExecutions() != null) predicate = cb.and(predicate, keywordPredicate(cb, row, names));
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
                        names.sources() == null && names.keywordSources() == null
                                ? cb.nullLiteral(String.class) : resourceId(cb, candidate),
                        names.datasets() == null && names.keywordDatasets() == null
                                ? cb.nullLiteral(String.class) : candidate.get("datasetRef"),
                        candidate.get("taskId"))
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
                        || !names.includesResource(row.get(3, String.class), row.get(4, String.class))
                        || !names.includesKeyword(row.get(0, String.class), row.get(5, String.class),
                                row.get(2, Long.class), row.get(3, String.class), row.get(4, String.class))) continue;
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
        steps.select(cb.literal(1)).where(modelStep(cb, step, row), hasModel(cb, step));
        var retained = cb.and(retained(cb, row, window),
                cb.or(inWindow(cb, row, window), hasModel(cb, row), cb.exists(steps)));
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
            Map<Long, String> organizationNames, boolean workspaces, Map<Long, Option> configured) {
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
        var identifiers = new TreeSet<String>();
        var models = modelOptions(cb, window, partitions, configured, identifiers);
        return new FilterOptions(List.copyOf(organizations.values()), List.copyOf(features),
                models, List.copyOf(statuses), List.copyOf(identifiers));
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

    private static Predicate hasModel(CriteriaBuilder cb, Path<?> row) {
        return cb.or(cb.isNotNull(row.get("modelId")), cb.isNotNull(row.get("modelIdentifier")));
    }

    // Use the same case-sensitive comparison for DISTINCT and equality on both audit tables.
    private Expression<String> modelIdentifier(Path<?> source) {
        Path<String> value = source.get("modelIdentifier");
        var factory = em.getEntityManagerFactory().unwrap(SessionFactoryImplementor.class);
        var dialect = factory.getJdbcServices().getDialect();
        if (dialect instanceof MySQLDialect) return factory.getCriteriaBuilder().collate(value, "utf8mb4_bin");
        if (dialect instanceof SQLServerDialect) return factory.getCriteriaBuilder().collate(value, "Latin1_General_100_BIN2");
        return value;
    }

    private List<Option> modelOptions(CriteriaBuilder cb, Window window, List<Set<Long>> partitions,
            Map<Long, Option> configured, Set<String> identifiers) {
        var history = new TreeMap<Long, Set<String>>();
        for (var partition : partitions) {
            var executions = cb.createTupleQuery();
            var row = executions.from(CoreAiAuditExecution.class);
            executions.where(retained(cb, row, window), scope(cb, row, partition), hasModel(cb, row));
            collectModels(executions, row, identifiers, history);

            var steps = cb.createTupleQuery();
            var execution = steps.from(CoreAiAuditExecution.class);
            var step = steps.from(CoreAiAuditEntry.class);
            steps.where(retained(cb, execution, window), scope(cb, execution, partition),
                    modelStep(cb, step, execution), hasModel(cb, step));
            collectModels(steps, step, identifiers, history);
        }
        history.keySet().removeAll(configured.keySet());
        var options = new ArrayList<>(configured.values());
        var deleted = new HashMap<Long, Tuple>();
        for (var partition : partitions(history.keySet())) {
            var query = cb.createTupleQuery();
            var model = query.from(CoreAiModel.class);
            query.multiselect(model.get("id"), model.get("nameKey"), model.get("name"),
                            model.get("modelIdentifier"), model.get("deletedAt"))
                    .where(in(cb, model.get("id"), partition), cb.isNotNull(model.get("deletedAt")));
            for (var row : em.createQuery(query).getResultList()) {
                deleted.put(row.get(0, Long.class), row);
            }
        }
        history.forEach((id, values) -> {
            var model = deleted.get(id);
            boolean named = model != null && CoreAiModel.retiredNameKey(id).equals(model.get(1));
            var label = named ? model.get(2, String.class) : values.isEmpty() ? id.toString() : String.join(" · ", values);
            options.add(new Option(id.toString(), label, named ? model.get(3, String.class) : null,
                    true, model == null ? null : model.get(4, Long.class)));
        });
        return options;
    }

    private void collectModels(CriteriaQuery<Tuple> query, Path<?> source,
            Set<String> identifiers, Map<Long, Set<String>> history) {
        query.multiselect(source.get("modelId"), modelIdentifier(source)).distinct(true);
        for (var model : em.createQuery(query).getResultList()) {
            var id = model.get(0, Long.class);
            var identifier = model.get(1, String.class);
            var values = id == null ? null : history.computeIfAbsent(id, key -> new TreeSet<>());
            if (identifier != null && !identifier.isBlank()) {
                identifiers.add(identifier);
                if (values != null) values.add(identifier);
            }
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

    private Predicate matchesModel(CriteriaBuilder cb, Path<?> source, Filters filters) {
        var id = filters.modelId();
        var identifier = filters.modelIdentifier();
        if (identifier == null) return cb.equal(source.get("modelId"), id);
        var matches = cb.equal(modelIdentifier(source), identifier);
        return id == null ? matches : cb.and(cb.equal(source.get("modelId"), id), matches);
    }

    private Predicate selected(CriteriaBuilder cb, CriteriaQuery<?> query, Root<CoreAiAuditExecution> row, Filters f) {
        var clauses = new ArrayList<Predicate>();
        if (f.organizationId() != null) {
            clauses.add(GLOBAL.equals(f.organizationId()) ? cb.isNull(row.get("organizationId"))
                    : cb.equal(row.get("organizationId"), Long.valueOf(f.organizationId())));
        }
        if (f.feature() != null) clauses.add(cb.equal(feature(cb, row), f.feature()));
        if (f.modelId() != null || f.modelIdentifier() != null) {
            var models = query.subquery(Integer.class);
            var step = models.from(CoreAiAuditEntry.class);
            models.select(cb.literal(1)).where(modelStep(cb, step, row), matchesModel(cb, step, f));
            clauses.add(cb.or(matchesModel(cb, row, f), cb.exists(models)));
        }
        if (f.status() != null) clauses.add(cb.equal(row.get("status"), f.status()));
        if (f.resourceId() != null) {
            var drafts = query.subquery(String.class);
            var link = drafts.from(CoreAiAuditDraft.class);
            drafts.select(link.get("draftKey")).where(cb.equal(link.get("datasetId"), Long.valueOf(f.resourceId())));
            clauses.add(cb.or(cb.equal(resourceId(cb, row), f.resourceId()), cb.equal(row.get("datasetRef"), f.resourceId()),
                    row.get("datasetRef").in(drafts)));
        }
        return cb.and(clauses.toArray(Predicate[]::new));
    }

    private static Predicate keywordPredicate(CriteriaBuilder cb, Root<CoreAiAuditExecution> row, NameMatches names) {
        var clauses = new ArrayList<Predicate>();
        if (!names.keywordExecutions().isEmpty()) clauses.add(row.get("id").in(names.keywordExecutions()));
        if (!names.keywordTasks().isEmpty()) clauses.add(row.get("taskId").in(names.keywordTasks()));
        if (!names.keywordActors().isEmpty()) clauses.add(row.get("actorId").in(names.keywordActors()));
        if (!names.keywordSources().isEmpty()) clauses.add(resourceId(cb, row).in(names.keywordSources()));
        if (!names.keywordDatasets().isEmpty()) clauses.add(row.get("datasetRef").in(names.keywordDatasets()));
        return clauses.isEmpty() ? cb.disjunction() : cb.or(clauses.toArray(Predicate[]::new));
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

    Summary namedSummary(AiAccess.Identity identity, CoreAiAuditExecution row,
                         Map<String, Resource> sources, Map<String, Resource> datasets) {
        var rows = List.of(row);
        var organizations = Collections.singleton(row.getOrganizationId());
        var name = row.getModelId() == null ? null : em.createQuery(
                "select m.name from CoreAiModel m where m.deletedAt is null and m.id=:id", String.class)
                .setParameter("id", row.getModelId()).getResultList().stream().findFirst().orElse(null);
        var source = resourceId(row);
        var dataset = row.getDatasetRef();
        if (names != null && source != null && !sources.containsKey(source))
            sources.putAll(names.datasources().resolve(Set.of(source)));
        if (names != null && dataset != null && !datasets.containsKey(dataset))
            datasets.putAll(names.datasets().resolve(Set.of(dataset)));
        return summary(row, actors(identity, ids(rows, CoreAiAuditExecution::getActorId)),
                organizationNames(identity, organizations), sources, datasets, name, evidence.statistics(rows).get(row.getId()));
    }

    private static boolean matches(String label, String query) {
        return query == null || label != null && label.toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT));
    }

    private static boolean contains(String label, String query) {
        return label != null && label.toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT));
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
            String organizationId, String feature, Long modelId, String modelIdentifier, String status,
            boolean duration, boolean ascending, String keyword) {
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
                    resource, organization, term(search.feature(), 100), id(term(search.modelId(), 24)),
                    exactIdentifier(search.modelIdentifier()), term(search.status(), 24),
                    "duration".equals(sort), "asc".equals(direction), term(search.keyword(), 256));
        }

        private static String exactIdentifier(String value) {
            if (value == null || value.isBlank()) return null;
            if (value.length() > 256) throw AiErrors.error("invalid");
            return value;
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

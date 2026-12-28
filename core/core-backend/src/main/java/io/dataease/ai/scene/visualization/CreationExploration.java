package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import io.dataease.ai.support.AiErrors;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Metric;
import io.dataease.ai.support.AiPromptResources;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.exception.ErrorResponses;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.Semaphore;

import static io.dataease.ai.scene.visualization.AiVisualizationScene.json;

/** Optional analysis before a first page. Existing edits and already reviewed proposals do not probe again. */
@Component
final class CreationExploration {
    private static final String PROMPT = "visualization-analysis.md";
    private static final String SCOPE = AiPromptResources.section(PROMPT, "数据范围");
    static final String INSTRUCTION = AiPromptResources.section(PROMPT, "单独规划") + "\n  " + SCOPE;
    static final String RECOVERY = AiPromptResources.section(PROMPT, "制图时补充") + "\n- " + SCOPE;
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(CreationExploration.class);
    private static final int QUERY_LIMIT = 16;
    private final Semaphore permits = new Semaphore(4);
    private final CreationQueries queries;

    CreationExploration(CreationQueries queries) {
        this.queries = queries;
    }

    static String input(String request, String metadata) {
        JsonNode context = AiVisualizationScene.answerObject(metadata);
        var input = new LinkedHashMap<String, Object>();
        input.put("request", request);
        input.put("today", LocalDate.now().toString());
        if (context.has("verifiedScope")) input.put("verifiedScope", context.get("verifiedScope"));
        if (context.has("selectedDatasetIds")) input.put("selectedDatasetIds", context.path("selectedDatasetIds"));
        // The full chart catalog is still sent to the content planner. This optional pass only needs
        // field identities, roles and business semantics, not the editor or its previous configuration.
        var sources = new ArrayList<Map<String, Object>>();
        for (var source : context.path("datasets")) {
            var fields = new ArrayList<List<Object>>();
            for (var field : source.path("fields")) {
                var tuple = new ArrayList<Object>();
                tuple.add(field.path("id").asText());
                tuple.add(field.path("name").asText());
                tuple.add(field.path("type").asInt());
                tuple.add(field.path("role").asText());
                if (field.path("aggregated").asBoolean()) tuple.add("aggregated");
                if (field.path("recordCount").asBoolean()) tuple.add("recordCount");
                if (field.has("confirmedMeaning")) tuple.add(field.path("confirmedMeaning").asText());
                else if (field.has("description")) tuple.add(field.path("description").asText());
                fields.add(tuple);
            }
            sources.add(Map.of("id", source.path("id").asText(), "name", source.path("name").asText(), "fields", fields));
        }
        input.put("datasets", sources);
        return json(input);
    }

    void verify(Map<String, String> policies) {
        policies.forEach((id, previous) -> {
            if (!previous.equals(queries.rowPolicy(id))) throw AiErrors.error("scope_changed");
        });
    }

    CreationFindings execute(List<CreationAnalysisPlan> plans, Map<String, String> policies, long deadline,
                             Runnable active, AiVisualizationScene.ExplorationProgress progress) {
        long now = System.currentTimeMillis();
        var budget = new Budget(active, Math.min(deadline - 4000, now + Math.clamp((deadline - now) / 4, 5500, 20000)));
        if (!permits.tryAcquire()) return budget.finish(plans.size());
        try {
            if (!plans.isEmpty() && budget.available()) progress.profile();
            // Give each source a chance to profile and total its own metrics before spending its share on drill-down.
            for (var plan : plans) {
                active.run();
                if (!budget.available()) break;
                var obs = new CreationObservations(plan);
                if (read(obs, policies, budget, plans.size(), reader -> obs.collect(reader, progress)))
                    budget.observations.add(obs);
            }
            active.run();
            verify(policies);
            return budget.finish(plans.size());
        } finally {
            permits.release();
        }
    }

    CreationFindings confirm(CreationFindings previous, Map<CreationObservations, List<Metric>> extra,
                              Map<String, String> policies, long deadline, Runnable active,
                              AiVisualizationScene.ExplorationProgress progress) {
        var budget = new Budget(active, Math.min(deadline - 4000, System.currentTimeMillis() + 5500));
        budget.count = previous.queries();
        if (extra.isEmpty() || !budget.available() || !permits.tryAcquire()) return previous;
        try {
            progress.confirm();
            for (var entry : extra.entrySet()) {
                active.run();
                if (!budget.available()) break;
                var obs = entry.getKey();
                read(obs, policies, budget, 1, reader -> obs.confirm(reader, entry.getValue()));
            }
            active.run();
            verify(policies);
            var current = previous.observations().stream().map(obs -> {
                if (!obs.limitations.contains("changed")) return obs;
                var expired = new CreationObservations(obs.plan);
                expired.limitations.add("changed");
                return expired;
            }).toList();
            return new CreationFindings(current, budget.count, previous.elapsedMillis() + budget.elapsed(), previous.expected());
        } finally {
            permits.release();
        }
    }

    @FunctionalInterface
    private interface Observation { void run(CreationQueries.Reader reader) throws Exception; }

    private boolean read(CreationObservations obs, Map<String, String> policies, Budget budget,
                         int sources, Observation observation) {
        String id = obs.plan.dataset().id();
        String policy = queries.rowPolicy(id);
        var first = policies.putIfAbsent(id, policy);
        if (first != null && !first.equals(policy)) throw AiErrors.error("scope_changed");
        try {
            var reader = queries.open(obs.plan);
            if (reader == null) return false;
            observation.run(budget.bound(reader, sources));
        } catch (Budget.Exhausted stopped) {
            obs.limitations.add("budget");
        } catch (AiErrors.Failure error) {
            if (!"visualization_no_results".equals(error.safeCode())) throw error;
            obs.limitations.add("unavailable");
        } catch (Exception failure) {
            if (failure instanceof DEException denied && ErrorResponses.category(denied) == ErrorCategory.FORBIDDEN)
                throw AiErrors.error("forbidden");
            if (failure instanceof InterruptedException || Thread.currentThread().isInterrupted()) {
                Thread.currentThread().interrupt();
                throw AiErrors.error("cancelled");
            }
            // A provider failure in one optional source is not a statement about the other datasets.
            LOG.warn("Creation analysis unavailable for source {}, failure={}", obs.plan.alias(), failure.getClass().getSimpleName());
            obs.limitations.add("unavailable");
        }
        return true;
    }

    private static final class Budget {
        private static final class Exhausted extends Exception { }
        private final Runnable active;
        private final long stop;
        private final long start = System.nanoTime();
        private final List<CreationObservations> observations = new ArrayList<>();
        private int count;

        Budget(Runnable active, long stop) {
            this.active = active;
            this.stop = stop;
        }

        boolean available() { return count < QUERY_LIMIT && System.currentTimeMillis() < stop; }

        CreationQueries.Reader bound(CreationQueries.Reader reader, int sources) {
            int limit = count + QUERY_LIMIT / sources;
            return (axes, metrics, cap) -> {
                active.run();
                if (!available() || count >= limit) throw new Exhausted();
                count++;
                return reader.aggregate(axes, metrics, cap);
            };
        }

        long elapsed() { return (System.nanoTime() - start) / 1_000_000; }

        CreationFindings finish(int expected) {
            return new CreationFindings(List.copyOf(observations), count, elapsed(), expected);
        }
    }
}

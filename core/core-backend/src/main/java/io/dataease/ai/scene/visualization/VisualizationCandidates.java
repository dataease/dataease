package io.dataease.ai.scene.visualization;

import io.dataease.api.ai.conversation.AiVisualizationDtos.*;
import java.util.*;
import io.dataease.ai.support.AiErrors;

import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.items;

/** Exact catalog label retrieval. This orders authorized metadata without interpreting the request. */
final class VisualizationCandidates {
    static final int LIMIT = 8;

    static Set<String> references(Open request) {
        Set<String> included = new HashSet<>();
        for (var component : items(request.components(), 128)) {
            if (!"modify".equals(request.action()) || Objects.equals(request.targetId(), component.id()))
                included.add(component.datasetId());
        }
        if (request.plan() != null) {
            for (var chart : items(request.plan().charts(), 64)) included.add(chart.datasetId());
            for (var change : items(request.plan().changes(), 384)) {
                if (NativeComponentAdditions.OP.equals(change.op()) && change.values() != null
                        && change.values().get(NativeComponentAdditions.BINDINGS) instanceof Map<?,?> binding
                        && binding.get("datasetId") instanceof String id && id.matches("[1-9][0-9]{0,18}")) included.add(id);
                if (NativeChartBindings.ADD_QUERY.equals(change.op()) && change.values() != null
                        && change.values().get(NativeChartBindings.CONDITIONS) instanceof List<?> rows && rows.size() <= 64) {
                    for (var row : rows) {
                        if (row instanceof Map<?,?> fields && fields.get("datasetId") instanceof String id
                                && id.matches("[1-9][0-9]{0,18}")) included.add(id);
                    }
                }
            }
        }
        included.remove(null);
        included.remove("");
        return included;
    }

    static boolean readsCreationBindings(Open request) {
        return request.nativeReads() != null && request.nativeReads().contains(
                new NativeRead("canvasStyleData", null, "creationBindings"));
    }

    static boolean mentions(String text, String name) {
        return name != null && !name.isBlank()
                && text.toLowerCase(Locale.ROOT).contains(name.toLowerCase(Locale.ROOT));
    }

    static List<Long> named(Map<Long, String> visible, String search) {
        String text = Objects.toString(search, "");
        return visible.entrySet().stream().filter(e -> mentions(text, e.getValue()))
                .map(Map.Entry::getKey).sorted().toList();
    }

    /** Keep the current canvas and exact-name hits even outside the initial directory page. */
    static List<Long> shortlist(Map<Long, String> visible, List<Long> required, String search) {
        var included = new TreeSet<>(required);
        included.addAll(named(visible, search));
        if (included.size() > 128) throw AiErrors.error("input_limit");
        visible.keySet().stream().sorted().filter(id -> !included.contains(id))
                .limit(Math.max(0, 32 - included.size())).forEach(included::add);
        return List.copyOf(included);
    }

    // Match catalog labels only. Field semantics and request intent remain decisions for the model.
    static int relevance(String search, String name, String confirmed) {
        if (mentions(search, name)) return 2;
        if (confirmed != null && !confirmed.isBlank()) {
            for (var label : confirmed.split("[\\s,，、;；|\"\\[\\]]+")) {
                if (label.length() >= 2 && mentions(search, label)) return 1;
            }
        }
        return 0;
    }

    private static int relevance(String text, Dataset ds) {
        return ds.fields().stream().mapToInt(f -> relevance(text, f.name(), f.semantic())).sum();
    }

    static VisualizationCatalog.Snapshot choose(VisualizationCatalog.Snapshot all, Open request, Collection<Long> required) {
        String text = Objects.toString(request.purpose(), "");
        var included = new HashSet<String>();
        // Unavailable historical bindings must not occupy the slots for usable candidates.
        var existing = new HashSet<String>();
        required.stream().map(String::valueOf).forEach(existing::add);
        for (var ds : all.datasets()) {
            if (existing.contains(ds.id()) || mentions(text, ds.name())) included.add(ds.id());
        }
        // Keep ID order for equal scores and the final revision vector. Never let a large
        // existing canvas prevent discovery of a newly requested dataset.
        var scores = new HashMap<String, Integer>();
        for (var ds : all.datasets()) scores.put(ds.id(), relevance(text, ds));
        all.datasets().stream().filter(ds -> !included.contains(ds.id()) && scores.get(ds.id()) > 0)
                .sorted(Comparator.comparingInt((Dataset ds) -> scores.get(ds.id())).reversed())
                .limit(Math.min(LIMIT, Math.max(0, 128 - included.size())))
                .forEach(ds -> included.add(ds.id()));
        for (var ds : all.datasets()) {
            if (included.size() >= LIMIT) break;
            included.add(ds.id());
        }
        var datasets = new ArrayList<Dataset>();
        var revisions = new ArrayList<String>();
        for (int i = 0; i < all.datasets().size(); i++) {
            if (included.contains(all.datasets().get(i).id())) {
                datasets.add(all.datasets().get(i));
                revisions.add(all.revisions().get(i));
            }
        }
        return new VisualizationCatalog.Snapshot(List.copyOf(datasets), List.copyOf(revisions));
    }

    private VisualizationCandidates() { }
}

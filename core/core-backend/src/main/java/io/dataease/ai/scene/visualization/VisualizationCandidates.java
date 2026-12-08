package io.dataease.ai.scene.visualization;

import io.dataease.api.ai.conversation.AiVisualizationDtos.*;
import java.util.*;
import io.dataease.ai.support.AiErrors;

import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.items;

/** Exact catalog label retrieval. This orders authorized metadata without interpreting the request. */
final class VisualizationCandidates {
    private static final int LIMIT = 8;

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

    static VisualizationCatalog.Snapshot choose(VisualizationCatalog.Snapshot all, Open request, Collection<Long> required) {
        String text = Objects.toString(request.purpose(), "");
        var included = new HashSet<String>();
        required.stream().map(String::valueOf).forEach(included::add);
        for (var ds : all.datasets()) if (mentions(text, ds.name())) included.add(ds.id());
        // Prioritize exact field-name hits among the fetched, permission-filtered metadata.
        // The model still sees their roles and decides which dataset/fields match the request.
        var ordered = all.datasets().stream().sorted(Comparator.comparing((Dataset ds) ->
                ds.fields().stream().noneMatch(f -> mentions(text, f.name())))).toList();
        for (var ds : ordered) {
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

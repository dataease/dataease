package io.dataease.ai.scene.visualization;

import io.dataease.api.ai.conversation.AiVisualizationDtos.*;
import java.util.*;
import java.util.regex.Pattern;

import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.items;

/** Local shortlist over the already authorized catalog; scores never constitute a business mapping. */
final class VisualizationCandidates {
    private static final Pattern WORD = Pattern.compile("[a-z][a-z0-9]+|[\\p{IsHan}]{2,}");
    private static final int LIMIT = 8;
    private static final Pattern DATASET_REFERENCE = Pattern.compile(
            "(从|從|取自|基于|基於|数据集|資料集|(?i:\\bfrom|\\busing (?:the )?dataset))\\s*[「“\"]([^」”\"]{1,128})[」”\"]");

    private static final Pattern PLAIN_DATASET = Pattern.compile(
            "(?iu)(?:使用|采用|採用|指定|取自|基于|基於|using(?: the)?|from(?: the)?)\\s*(?:数据集|資料集|dataset)\\s*[：:]?\\s*"
                    + "([^「“\"，,。!！?？;；\\n]{1,128}?)(?=\\s*(?:[，,。!！?？;；]|$)|(?:中的|里的|來|来)(?:字段|欄位|绘|繪|制作|製作|生成|添加))");

    static String missingName(Open request, List<Dataset> catalog) {
        if (!items(request.datasetIds(), 128).isEmpty() || !Set.of("create", "add").contains(request.action())) return null;
        String purpose = Objects.toString(request.purpose(), "");
        var matcher = DATASET_REFERENCE.matcher(purpose);
        while (matcher.find()) {
            String requested = matcher.group(2).strip();
            if (catalog.stream().anyMatch(ds -> ds.name().equalsIgnoreCase(requested))) continue;
            // “Based on <chart>” selects that component's authorized dataset. Explicit dataset
            // references retain their existing missing-name behavior even if a chart is its namesake.
            String cue = matcher.group(1).toLowerCase(Locale.ROOT);
            boolean explicit = cue.contains("dataset") || Set.of("数据集","資料集").contains(cue)
                    || purpose.substring(matcher.end()).stripLeading().matches("(?is)^(?:数据集|資料集|dataset\\b).*");
            boolean chart = !explicit && "add".equals(request.action()) && items(request.components(),128).stream()
                    .anyMatch(c -> requested.equals(c.title()) && catalog.stream().anyMatch(ds -> ds.id().equals(c.datasetId())
                            && ds.fields().stream().map(Field::id).collect(java.util.stream.Collectors.toSet())
                            .containsAll(items(c.fieldIds(),64))));
            if (!chart) return requested;
        }
        var plain = PLAIN_DATASET.matcher(purpose);
        while (plain.find()) {
            String requested = plain.group(1).strip();
            if (!requested.isEmpty() && catalog.stream().noneMatch(ds -> ds.name().equalsIgnoreCase(requested))) return requested;
        }
        return null;
    }

    static String similarNames(String requested, List<Dataset> catalog) {
        var clues = terms(requested);
        return catalog.stream().map(ds -> Map.entry(ds.name(), overlap(terms(ds.name()), clues)))
                .filter(entry -> entry.getValue() > 0)
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .map(Map.Entry::getKey).distinct().limit(3).collect(java.util.stream.Collectors.joining(" / "));
    }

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

    static List<Long> named(Map<Long, String> visible, String purpose) {
        String text = Objects.toString(purpose, "").toLowerCase(Locale.ROOT);
        var matches = visible.entrySet().stream().filter(e -> e.getValue() != null && e.getValue().length() >= 2
                && text.contains(e.getValue().toLowerCase(Locale.ROOT))).toList();
        var quoted = matches.stream().filter(e -> {
            String name = e.getValue().toLowerCase(Locale.ROOT);
            return text.contains("「" + name + "」") || text.contains("“" + name + "”") || text.contains("\"" + name + "\"");
        }).toList();
        return (quoted.isEmpty() ? matches : quoted).stream().map(Map.Entry::getKey).toList();
    }

    static List<String> byName(Map<Long, String> visible, Set<String> required, String purpose) {
        var included = new HashSet<>(required);
        var clues = terms(purpose);
        var rank = new TreeMap<Integer, List<String>>(Comparator.reverseOrder());
        visible.forEach((id, name) -> {
            int score = overlap(terms(name), clues);
            if (score > 0) rank.computeIfAbsent(score, unused -> new ArrayList<>()).add(id.toString());
        });
        appendRanked(rank, included, 32);
        if (included.stream().noneMatch(id -> visible.keySet().stream().anyMatch(key -> key.toString().equals(id)))
                && VisualizationChartDefaults.genericRequest(purpose))
            visible.keySet().stream().sorted().limit(32).map(String::valueOf).forEach(included::add);
        return List.copyOf(included);
    }

    private static void appendRanked(Map<Integer, List<String>> rank, Set<String> included, int limit) {
        for (var group : rank.values()) {
            if (included.size() + group.stream().filter(id -> !included.contains(id)).count() > limit) break;
            included.addAll(group);
        }
    }

    static VisualizationCatalog.Snapshot choose(VisualizationCatalog.Snapshot all, Open request) {
        var included = references(request);
        if ("create".equals(request.action()) || "add".equals(request.action()) || readsCreationBindings(request)) {
            Set<String> clues = terms(request.purpose());
            var rank = new TreeMap<Integer, List<String>>(Comparator.reverseOrder());
            for (var ds : all.datasets()) {
                int score = overlap(terms(ds.name()), clues) * 3;
                Set<String> fieldWords = new HashSet<>();
                ds.fields().forEach(f -> {
                    fieldWords.addAll(terms(f.name()));
                    fieldWords.addAll(terms(f.semantic()));
                });
                score += overlap(fieldWords, clues);
                if (score > 0 || all.datasets().size() <= LIMIT)
                    rank.computeIfAbsent(score, unused -> new ArrayList<>()).add(ds.id());
            }
            if (rank.size() > 1) rank.remove(0);
            appendRanked(rank, included, LIMIT);
        }
        if (all.datasets().stream().noneMatch(ds -> included.contains(ds.id()))
                && VisualizationChartDefaults.genericRequest(request.purpose())) {
            all.datasets().stream().filter(ds -> !ds.fields().isEmpty()).limit(LIMIT)
                    .map(Dataset::id).forEach(included::add);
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

    private static int overlap(Set<String> words, Set<String> clues) {
        words.retainAll(clues);
        return words.size();
    }
    private static Set<String> terms(String input) {
        var words = new HashSet<String>();
        var matcher = WORD.matcher(Objects.toString(input, "").toLowerCase(Locale.ROOT));
        while (matcher.find()) {
            String word = matcher.group();
            words.add(word);
            if (Character.UnicodeScript.of(word.codePointAt(0)) == Character.UnicodeScript.HAN) {
                var points = word.codePoints().toArray();
                for (int i = 1; i < points.length; i++) words.add(new String(points, i - 1, 2));
            }
        }
        return words;
    }
    private VisualizationCandidates() { }
}

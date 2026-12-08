package io.dataease.ai.scene.visualization;

import io.dataease.api.ai.conversation.AiVisualizationDtos.*;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Bounded suggestions built from authorized metadata. Only unqualified creation requests can silently use them. */
final class VisualizationChartDefaults {
    private static final Pattern SIMPLE = Pattern.compile(
            "(?iu)^\\s*(?:(?:麻烦|麻煩|请|請|能否|可以|给我|給我|帮我|幫我|我想|我需要|我要|再|在当前画布上|在当前仪表板上)\\s*)*"
                    + "(?:增加|添加|新增|加|创建|創建|生成|画|畫|制作|製作|做|建|插入)(?:一下|一个|一個|一张|一張|个|個|张|張)?"
                    + "(?:新的|新|普通|基础|基础的)?(图表|圖表|柱状图|柱狀圖|折线图|折線圖|饼图|餅圖|过滤组件|過濾組件|筛选组件|篩選組件|查询组件|查詢組件|过滤器|過濾器|筛选器|篩選器)(?:吧|试试|試試)?[。！!？?\\s]*$"
                    + "|^\\s*(?:please\\s+)?(?:add|create|insert|make)\\s+(?:me\\s+)?(?:a\\s+|an\\s+)?(?:new\\s+)?(chart|bar chart|line chart|pie chart|filter|filter control)[.!?\\s]*$");
    // Quoted, explicitly bound field identifiers only. A title or business metric can have a different display name.
    private static final Pattern LITERAL_FIELD = Pattern.compile(
            "(?iu)(?:使用|指定|采用|採用|选择|選擇|绑定|綁定|用|把|将|將|\\buse|\\bbind)\\s*(?:the\\s+)?"
                    + "(?:字段|欄位|field\\b|column\\b)\\s*[:：=]?\\s*[「『“\"']([^」』”\"'\\n]{1,128})[」』”\"']");
    private static final Pattern NEGATIVE_FIELD = Pattern.compile(
            "(?iu)(?:不|别|別|不要|不必|无需|無需|禁止|避免|不用|儘量不要|(?:do not|don't|never|avoid)\\s+)(?:再)?\\s*$");
    private static final Pattern EMPTY = Pattern.compile("(?iu)(?:空白|空的|空白的|空)(?:图表|圖表|柱状图|柱狀圖|折线图|折線圖|饼图|餅圖)|(?:暂时|暂|暫時|先)?不(?:绑定|綁定)(?:任何)?(?:数据|資料)|\\b(?:empty|blank|unbound)\\s+(?:chart|graph)\\b");
    private static final Pattern NOT_EMPTY = Pattern.compile("(?iu)(?:不要|不想|不是|无需|無需|不要创建).{0,8}(?:空白|空图|空圖)|(?:not|never|don't)\\b.{0,20}\\b(?:empty|blank|unbound)");
    private static final Set<String> AVAILABLE = Set.of("bar","line","pie","table-normal","indicator");
    private static final Set<String> SUMMARIES = Set.of("sum","avg","count","count_distinct","min","max");
    private VisualizationChartDefaults() { }

    static String genericKind(String purpose) {
        var match = SIMPLE.matcher(Objects.toString(purpose, ""));
        if (!match.matches()) return null;
        var kind = Objects.toString(match.group(1), Objects.toString(match.group(2), "")).toLowerCase(Locale.ROOT);
        return switch (kind) {
            case "图表", "圖表", "chart", "bar chart", "柱状图", "柱狀圖" -> "bar";
            case "line chart", "折线图", "折線圖" -> "line";
            case "pie chart", "饼图", "餅圖" -> "pie";
            default -> "VQuery";
        };
    }

    static String genericPair(String purpose) {
        String text = Objects.toString(purpose, "").strip().replaceFirst("^(?:同时|同時)", "");
        var clauses = Arrays.stream(text.split("(?iu)\\s*(?:[，,、]\\s*(?:并且|並且|同时|同時)?|并且|並且|同时|同時|以及|和|與|与|\\band\\b)\\s*"))
                .filter(s -> !s.isBlank()).toList();
        if (clauses.size() != 2) return null;
        var kinds = new ArrayList<String>();
        for (String clause : clauses) {
            String kind = genericKind(clause);
            if (kind == null) kind = genericKind("添加" + clause);
            if (kind == null) kind = genericKind("add " + clause);
            if (kind == null) return null;
            kinds.add(kind);
        }
        if (Collections.frequency(kinds, "VQuery") != 1) return null;
        return "VQuery".equals(kinds.getFirst()) ? kinds.getLast() : kinds.getFirst();
    }

    static boolean genericRequest(String purpose) { return genericKind(purpose) != null || genericPair(purpose) != null; }

    static String unavailableField(Open opening, List<Dataset> datasets) {
        if (!"add".equals(opening.action())) return null;
        String text = Objects.toString(opening.purpose(), "");
        var names = LITERAL_FIELD.matcher(text);
        while (names.find()) {
            if (NEGATIVE_FIELD.matcher(text.substring(Math.max(0, names.start() - 16), names.start())).find()) continue;
            String name = names.group(1).strip();
            if (!name.isEmpty() && datasets.stream().flatMap(ds -> ds.fields().stream()).noneMatch(f -> name.equalsIgnoreCase(f.name())))
                return name;
        }
        return null;
    }

    static boolean explicitlyEmpty(String purpose) {
        var text = Objects.toString(purpose, "");
        return EMPTY.matcher(text).find() && !NOT_EMPTY.matcher(text).find();
    }

    record Suggestion(NativeChange change, Chart chart) {}

    static Suggestion recommend(Open open, List<Dataset> datasets, List<String> denied, String type, String requestedDataset) {
        if (type == null || !AVAILABLE.contains(type)) return null;
        String request = Objects.toString(open.purpose(), "").toLowerCase(Locale.ROOT);
        var visible = Objects.requireNonNullElse(open.components(), List.<Component>of()).stream()
                .filter(c -> !denied.contains(c.id()) && !Boolean.FALSE.equals(c.filterTarget()) && c.datasetId() != null).toList();
        var rank = new HashMap<String,Integer>();
        for (var ds : datasets) {
            if (requestedDataset != null && !ds.id().equals(requestedDataset)) continue;
            var components = visible.stream().filter(c -> ds.id().equals(c.datasetId())).toList();
            int score = components.size();
            if (containsName(request, ds.name())) score += 1024;
            if (components.stream().anyMatch(c -> containsName(request, c.title()))) score += 512;
            score += 128 * (int)ds.fields().stream().filter(f -> containsName(request, f.name())).count();
            rank.put(ds.id(), score);
        }
        for (var ds : datasets.stream().filter(d -> rank.containsKey(d.id()))
                .sorted(Comparator.comparingInt((Dataset d) -> rank.get(d.id())).reversed().thenComparing(Dataset::id)).toList()) {
            var components = visible.stream().filter(c -> ds.id().equals(c.datasetId())).toList();
            var dimensions = slots(components, "/xAxis");
            var metrics = slots(components, "/yAxis");
            var fields = ds.fields().stream().filter(f -> !f.parameterized() && f.name() != null && !f.name().isBlank()).toList();
            var dim = fields.stream().filter(f -> !"-1".equals(f.id()) && !f.agg() && "d".equalsIgnoreCase(f.groupType()))
                    .max(Comparator.comparingInt(f -> (containsName(request, f.name()) ? 512 : 0)
                            + ("line".equals(type) && f.deType() == 1 ? 256 : 0)
                            + 4 * (int)dimensions.stream().filter(s -> f.id().equals(s.fieldId())).count()
                            + ("line".equals(type) || f.deType() == 0 ? 1 : 0))).orElse(null);
            if (dim == null && !"indicator".equals(type)) continue;
            var measure = fields.stream().filter(f -> "-1".equals(f.id()) || f.agg() || "q".equalsIgnoreCase(f.groupType())
                    && (f.deType() == 2 || f.deType() == 3))
                    .max(Comparator.comparingInt(f -> (containsName(request, f.name()) ? 512 : 0)
                            + 4 * (int)metrics.stream().filter(s -> f.id().equals(s.fieldId())).count()
                            + ("-1".equals(f.id()) ? 2 : 1))).orElse(dim);
            if (measure == null) continue;
            String aggregation = measure.agg() ? "none" : "-1".equals(measure.id()) ? "count" : metrics.stream()
                    .filter(s -> measure.id().equals(s.fieldId()) && s.aggregation() != null && SUMMARIES.contains(s.aggregation()))
                    .map(BoundField::aggregation).findFirst().orElse("count");
            var metric = new Metric(measure.id(), aggregation, null);
            var axes = new LinkedHashMap<String,Object>();
            axes.put("/yAxis",List.of(measure.id()));
            var binding = new LinkedHashMap<String,Object>();
            boolean single = "indicator".equals(type);
            String title = (single ? "" : dim.name() + " / ") + measure.name() + " (" + aggregation + ")";
            if (title.length() > 100) title = title.substring(0,100);
            var dims = single ? List.<Dimension>of() : List.of(new Dimension(dim.id(), null));
            if (!single) {
                axes.put("/xAxis",List.of(dim.id()));
                binding.put("dimensions",List.of(Map.of("fieldId",dim.id())));
            }
            binding.put("datasetId",ds.id());
            binding.put("axes",axes);
            binding.put("metrics",List.of(Map.of("fieldId",measure.id(),"aggregation",aggregation)));
            var change = new NativeChange(NativeComponentAdditions.OP,"componentData",null,Map.of("/component","UserView",
                    "/innerType",type,"/name",title,"/placement","auto",NativeComponentAdditions.BINDINGS,binding),null,null);
            var chart = new Chart("newChart",title,"table-normal".equals(type) ? "table" : type,ds.id(),dims,List.of(metric),List.of(),null,List.of());
            return new Suggestion(change, chart);
        }
        return null;
    }

    private static boolean containsName(String request, String name) {
        return name != null && !name.isBlank() && request.contains(name.toLowerCase(Locale.ROOT));
    }

    private static List<BoundField> slots(List<Component> components, String axis) {
        return components.stream().flatMap(c -> c.axes() == null ? Stream.empty() : c.axes().getOrDefault(axis,List.of()).stream()).toList();
    }
}

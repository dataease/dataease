package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.ai.support.AiErrors;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;

import java.util.*;
import java.util.function.Function;

/** Field semantics shared by a native creation operation and a chart-shaped add proposal. */
final class NativeChartSpec {
    private static final ObjectMapper JSON = new ObjectMapper().setSerializationInclusion(JsonInclude.Include.NON_NULL);
    private static final Map<String,Set<String>> OPTIONS = Map.of(
            "dimensions", Set.of("fieldId","dateStyle","sort"),
            "metrics", Set.of("fieldId","aggregation","unit","percentPoints","sort"),
            "filters", Set.of("fieldId","operator","values"));
    private static final Set<String> SUMMARIES = Set.of("sum","avg","min","max","count","count_distinct","none");
    private static final Set<String> PERIODS = Set.of("y","y_Q","y_M","y_W","y_M_d","H_m_s","y_M_d_H","y_M_d_H_m","y_M_d_H_m_s");

    // Some models return the single chart example at the root. Only re-envelope the
    // one unambiguous shape; the same validators still apply to every property.
    static void wrapSingleChart(ObjectNode reply) {
        if (reply.has("charts") || reply.has("changes") || reply.has("op") || reply.has("queries")
                || !reply.hasNonNull("type") || !reply.hasNonNull("datasetId") || !reply.hasNonNull("title")
                || !reply.path("dimensions").isArray() || !reply.path("metrics").isArray()) return;
        var chart = reply.putArray("charts").addObject();
        for (var key : List.of("key", "title", "type", "datasetId", "dimensions", "metrics", "filters", "basis", "limit", "sort", "/material")) {
            if (reply.has(key)) chart.set(key, reply.remove(key));
        }
        reply.putArray("queries");
    }

    // A follow-up can echo the editor shape for a portable chart. Canonicalize
    // only equivalent bindings. Do not drop filterSource, extra axes, placement
    // or any unknown property to make an invalid addition appear valid.
    static void portableAddition(ObjectNode reply, NativeComponentAdditions additions) {
        var changes = reply.path("changes");
        if (reply.has("charts") || reply.has("op") || !reply.path("queries").isEmpty()
                || !changes.isArray() || changes.size() != 1) return;
        var change = changes.get(0);
        var values = change.path("values");
        String type = values.path("/innerType").asText("");
        if (values instanceof ObjectNode props && values.path("/name").isTextual()
                && values.path("/name").equals(values.get("/title")) && additions.dataChart(type))
            props.remove("/title");
        if (!NativeComponentAdditions.OP.equals(change.path("op").asText())
                || !"componentData".equals(change.path("scope").asText()) || change.size() != 3
                || !"UserView".equals(values.path("/component").asText()) || values.size() != 4
                || !values.path("/name").isTextual() || !additions.dataChart(type)
                || !VisualizationPlanValidator.standardChart(type)) return;
        var binding = values.path("/bindings");
        var allowed = Set.of("datasetId", "axes", "dimensions", "metrics", "filters", "limit");
        if (!binding.isObject() || binding.properties().stream().anyMatch(p -> !allowed.contains(p.getKey())))
            return;
        var axes = binding.path("axes");
        if (!axes.isObject() || axes.size() != 2
                || !sameAxis(axes.path("/xAxis"), binding.path("dimensions"))
                || !sameAxis(axes.path("/yAxis"), binding.path("metrics"))) return;
        reply.remove("changes");
        var title = values.get("/name").textValue();
        if (!reply.has("name")) reply.put("name", title);
        if (!reply.has("theme")) reply.put("theme", "keep");
        if (!reply.has("layout")) reply.put("layout", "keep");
        if (!reply.has("queries")) reply.putArray("queries");
        var chart = reply.putArray("charts").addObject().put("key", "plot").put("title", title).put("type", type);
        binding.properties().forEach(p -> {
            if (!"axes".equals(p.getKey())) chart.set(p.getKey(), p.getValue());
        });
    }

    private static boolean sameAxis(JsonNode ids, JsonNode fields) {
        return ids.isArray() && ids.size() == 1 && ids.get(0).isTextual() && fields.isArray()
                && fields.size() == 1 && ids.get(0).equals(fields.get(0).get("fieldId"));
    }

    // A chart with additional required axes cannot be represented by one
    // dimension and one measure. Allow only one bound native chart, never a
    // second edit, a query, a free-form URL or an explicit placement.
    static boolean singleNativeAddition(ObjectNode reply, NativeComponentAdditions additions) {
        var changes = reply.path("changes");
        if (reply.has("op") || !reply.path("charts").isEmpty() || !changes.isArray() || changes.size() != 1) return false;
        var change = changes.get(0);
        var values = change.path("values");
        String type = values.path("/innerType").textValue();
        // The native toolbar lists rich text under UserView as well. A router
        // selecting a single view may still deliver one plain, unbound text block.
        if ("rich-text".equals(type) && additions.hasChart(type)) {
            var textKeys = Set.of("/component", "/innerType", "/text", "/fontSize", "/fontColor", "/fontWeight", "/name");
            return NativeComponentAdditions.OP.equals(change.path("op").textValue())
                    && "componentData".equals(change.path("scope").textValue()) && change.size() == 3
                    && "UserView".equals(values.path("/component").textValue()) && values.path("/text").isTextual()
                    && values.properties().stream().allMatch(entry -> textKeys.contains(entry.getKey()));
        }
        boolean scoped = type != null && additions.hasFilterSources() && additions.dataChart(type)
                && values.path("/bindings").path("filterSource").isTextual();
        if (!NativeComponentAdditions.OP.equals(change.path("op").textValue())
                || !"componentData".equals(change.path("scope").textValue()) || change.size() != 3
                || !"UserView".equals(values.path("/component").textValue())
                || !scoped && !additions.extendedChart(type)
                || !values.path("/bindings").path("axes").isObject()
                || values.path("/bindings").path("axes").isEmpty()) return false;
        var allowed = Set.of("/component", "/innerType", "/name", "/bindings");
        return values.properties().stream().allMatch(e -> allowed.contains(e.getKey()));
    }

    // Only physical display bounds are accepted. The model cannot inject a dynamic
    // field, a formatter or arbitrary native style paths into a chart binding.
    static Map<String, Number> numericRange(String type, Object raw) {
        boolean gauge = "gauge".equals(type);
        if (!(raw instanceof Map<?, ?> range) || !(range.get("max") instanceof Number max)
                || !Double.isFinite(max.doubleValue()) || max.doubleValue() <= 0
                || !(gauge || "liquid".equals(type)) || !Set.of("min", "max").containsAll(range.keySet()))
            throw new InvalidAnswer("只有仪表盘和水波图可写 /bindings.range。max 必须是正数，未指定上限时请省略 range。");
        if (!range.containsKey("min")) return Map.of("max", max);
        if (!(range.get("min") instanceof Number min) || !Double.isFinite(min.doubleValue())
                || min.doubleValue() >= max.doubleValue() || !gauge && min.doubleValue() != 0)
            throw new InvalidAnswer("仪表盘的 min 必须是小于 max 的数字，水波图的最小值只能为 0。");
        return Map.of("min", min, "max", max);
    }

    // A chart proposal can carry the native insertion's /material next to its bindings.
    // Extract names before alias decoding. Neither representation can supply a reference.
    static ObjectNode chartPictures(ObjectNode reply) {
        var raw = reply.remove("cardMaterials");
        if (raw != null && !raw.isObject()) throw NativeMaterialSelection.invalid();
        var names = raw == null ? JSON.createObjectNode() : (ObjectNode) raw;
        var keys = new HashSet<String>();
        for (var chart : reply.path("charts")) {
            if (!(chart instanceof ObjectNode node)) continue;
            String key = node.path("key").textValue();
            if (key != null) keys.add(key);
            var image = node.remove("/material");
            if (image == null) continue;
            if (key == null || !image.isObject() || image.size() != 1 || !image.path("materialName").isTextual()
                    || names.has(key) && !names.get(key).equals(image.get("materialName"))) {
                throw NativeMaterialSelection.invalid();
            }
            names.set(key, image.get("materialName"));
        }
        names.fieldNames().forEachRemaining(key -> {
            if (!keys.contains(key) || !names.path(key).isTextual()) throw NativeMaterialSelection.invalid();
        });
        return names;
    }

    // A mistyped alias in a single addition leaves nothing usable to preview. Let the
    // existing bounded retry correct it, without guessing fields or changing batch review.
    static void checkSingleChartAliases(ObjectNode reply, Map<String, String> aliases) {
        var charts = reply.path("charts");
        if (!charts.isArray() || charts.size() != 1 || !reply.path("questions").isEmpty()) return;
        var chart = charts.get(0);
        var dataset = chart.path("datasetId").textValue();
        if (dataset == null || !aliases.containsKey(dataset) || !chart.path("questions").isEmpty()) return;
        for (String axis : OPTIONS.keySet()) {
            for (var item : chart.path(axis)) {
                String id = item.path("fieldId").textValue();
                if (id != null && (!id.startsWith(dataset + "F") || !aliases.containsKey(id))) {
                    throw new InvalidAnswer("请从所选数据集的字段目录逐字复制 " + axis
                            + " 的完整 fieldId（包含数据集前缀与 F）。保留已确认的图表、筛选值和素材名称，返回完整方案。");
                }
            }
        }
    }

    static Map<String,Object> sourceAxes(Component c, Dataset ds, Function<String,String> alias) {
        var result = new LinkedHashMap<String,Object>();
        if (c.axes() == null || c.axes().size() > 16) return result;
        var fields = new HashMap<String,Field>();
        ds.fields().forEach(f -> fields.put(f.id(), f));
        for (var axis : c.axes().entrySet()) {
            if (!NativeChartBindings.axisPaths().contains(axis.getKey()) || "/sortPriority".equals(axis.getKey())) continue;
            var slots = new ArrayList<Map<String,String>>();
            for (var slot : VisualizationPlanValidator.items(axis.getValue(), 64)) {
                var field = fields.get(slot.fieldId());
                if (field == null) continue;
                String id = alias.apply(field.id());
                if (id == null) continue;
                var summary = new LinkedHashMap<String,String>();
                summary.put("fieldId",id);
                summary.put("name",field.name());
                if (slot.aggregation() != null && SUMMARIES.contains(slot.aggregation())) summary.put("aggregation",slot.aggregation());
                if (field.deType() == 1 && slot.dateStyle() != null && PERIODS.contains(slot.dateStyle())) summary.put("dateStyle",slot.dateStyle());
                slots.add(summary);
            }
            if (!slots.isEmpty()) result.put(axis.getKey(),slots);
        }
        return result;
    }

    static NativeChange fromChart(Chart chart) {
        Map<String,Object> binding = new LinkedHashMap<>();
        binding.put("datasetId",chart.datasetId());
        binding.put("axes",Map.of("/xAxis",List.of(chart.dimensions().getFirst().fieldId()),
                "/yAxis",List.of(chart.metrics().getFirst().fieldId())));
        binding.put("dimensions",maps(chart.dimensions()));
        binding.put("metrics",maps(chart.metrics()));
        if (chart.limit() != null) binding.put("limit", chart.limit());
        if (!chart.filters().isEmpty()) binding.put("filters",maps(chart.filters()));
        return new NativeChange(NativeComponentAdditions.OP,"componentData",null,
                Map.of("/component","UserView","/innerType",chart.type(),"/name",chart.title(),NativeComponentAdditions.BINDINGS,binding),null,null);
    }

    private static List<?> maps(List<?> values) {
        return JSON.convertValue(values,List.class);
    }

    /** Existing chart axes in the model context carry field objects. Normalize the same notation in a reply. */
    static String inlineAxisField(String axis, Map<?,?> row, Map<Object,Object> options) {
        if (!(row.get("fieldId") instanceof String id)) throw invalid();
        if (row.size() == 1) return id;
        String key = switch (axis) {
            case "/xAxis", "/xAxisExt" -> "dimensions";
            case "/yAxis", "/yAxisExt" -> "metrics";
            default -> throw invalid();
        };
        if (!(options.getOrDefault(key, List.of()) instanceof List<?> existing)) throw invalid();
        for (var entry : existing) {
            if (entry instanceof Map<?,?> prior && id.equals(prior.get("fieldId"))) {
                if (!prior.equals(row)) throw invalid();
                return id;
            }
        }
        var merged = new ArrayList<Object>(existing);
        merged.add(row);
        options.put(key, merged);
        return id;
    }

    static void options(Map<?,?> input, Map<String,Object> binding, Function<String,String> field, String type,
                        VisualizationPlanValidator validator, boolean modelResponse) {
        if (input.containsKey("limit")) {
            if (!(input.get("limit") instanceof Integer limit) || limit < 1 || limit > 1_000_000 || "indicator".equals(type))
                throw new InvalidAnswer("/bindings.limit 是 1 到 1000000 的整数行数，指标卡不要设置。");
            binding.put("limit", limit);
        }
        if (OPTIONS.keySet().stream().noneMatch(input::containsKey)) return;
        var axisIds = new HashSet<>();
        if (binding.get("axes") instanceof Map<?,?> axes)
            axes.values().forEach(ids -> axisIds.addAll((List<?>) ids));
        for (var setting : OPTIONS.entrySet()) {
            String key = setting.getKey();
            if (!input.containsKey(key)) continue;
            if (!(input.get(key) instanceof List<?> rows) || rows.size() > ("filters".equals(key) ? 32 : 16)) throw invalid();
            var converted = new ArrayList<Map<String,Object>>();
            var seen = new HashSet<String>();
            for (var row : rows) {
                if (!(row instanceof Map<?,?> entry) || !(entry.get("fieldId") instanceof String ref)) throw invalid();
                String id = field.apply(ref);
                if (id == null)
                    throw new InvalidAnswer("/bindings." + key + " 包含未知字段，请使用所属数据集的 fieldId 别名。");
                if (!"filters".equals(key) && !axisIds.contains(id))
                    throw new InvalidAnswer("/bindings." + key + " 中第 " + (converted.size() + 1)
                            + " 个字段未放入 axes。先在对应轴上绑定字段，再为同一个 fieldId 配置选项。"
                            + "若该轴放不下多个指标，核对 chartAxisGroups 后选用能容纳它们的图型。");
                if (!"filters".equals(key) && !seen.add(id))
                    throw new InvalidAnswer("/bindings." + key + " 对同一 fieldId 重复配置，请合并为一项。");
                var keys = new HashSet<>(entry.keySet());
                // Source axis descriptions include a display name. A model may echo that label next
                // to its authorized field alias; the receipt stores the field identity alone.
                if (modelResponse && !"filters".equals(key) && keys.remove("name")) {
                    var authorized = validator.field((String)binding.get("datasetId"), id);
                    if (!(entry.get("name") instanceof String name) || !name.equals(authorized.name())) {
                        throw new InvalidAnswer("显示名与授权的 fieldId 不匹配，只需使用字段别名。");
                    }
                }
                if (!setting.getValue().containsAll(keys)) {
                    throw new InvalidAnswer("/bindings." + key + " 每项只支持 " + new TreeSet<>(setting.getValue()) + "。");
                }
                var mapped = new LinkedHashMap<String,Object>();
                mapped.put("fieldId",id);
                for (String property : setting.getValue()) {
                    if ("fieldId".equals(property) || !entry.containsKey(property)) continue;
                    Object val = entry.get(property);
                    boolean valid = switch (property) {
                        case "sort" -> val instanceof String sort && VisualizationPlanValidator.SORTS.contains(sort);
                        case "percentPoints" -> val instanceof Boolean;
                        case "values" -> val instanceof List<?> values && values.size() <= 100 && values.stream().allMatch(String.class::isInstance);
                        default -> val instanceof String;
                    };
                    if (!valid && "sort".equals(property))
                        throw new InvalidAnswer("/bindings." + key + " 的 sort 只能用 asc、desc 或 none。");
                    if (!valid) throw new InvalidAnswer("/bindings." + key + " 中的 " + property
                            + " 格式不正确。percentPoints 用布尔值，values 用字符串数组，其余选项用字符串。");
                    mapped.put(property,val);
                }
                converted.add(mapped);
            }
            binding.put(key,converted);
        }
        if (validator == null) return; // Re-encoding a receipt already validated in its native field namespace.
        try {
            var chart = new Chart("native","native",type,(String)binding.get("datasetId"),
                    rows(binding,"dimensions",Dimension.class), rows(binding,"metrics",Metric.class),
                    rows(binding,"filters",Filter.class), null,List.of());
            var checked = "multi-scatter".equals(type) && "detail".equals(binding.get("pointMode"))
                    ? validator.detailPoints(chart, modelResponse) : validator.nativeFields(chart, modelResponse);
            if (binding.containsKey("dimensions")) binding.put("dimensions",maps(checked.dimensions()));
            if (binding.containsKey("metrics")) binding.put("metrics",maps(checked.metrics()));
            if (binding.containsKey("filters")) binding.put("filters",maps(checked.filters()));
        } catch (AiErrors.Failure | IllegalArgumentException invalidSpec) { throw invalid(); }
    }

    private static <T> List<T> rows(Map<String,Object> binding, String key, Class<T> type) {
        return JSON.convertValue(binding.getOrDefault(key,List.of()),JSON.getTypeFactory().constructCollectionType(List.class,type));
    }

    static InvalidAnswer invalid() {
        return new InvalidAnswer("用 addComponent 和 /bindings.axes 绑定原生图表。维度时间粒度放在 dimensions，"
                + "指标聚合、单位与 percentPoints 放在 metrics，固定条件放在 filters。字段只能用授权别名。");
    }
}

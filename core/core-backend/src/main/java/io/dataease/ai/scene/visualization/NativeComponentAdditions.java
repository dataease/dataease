package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.TextNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.AddableComponent;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Chart;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Dataset;
import io.dataease.api.ai.conversation.AiVisualizationDtos.DesignAsset;
import io.dataease.api.ai.conversation.AiVisualizationDtos.NativeChange;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Open;
import io.dataease.api.ai.conversation.AiVisualizationDtos.PageDesign;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Plan;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.util.*;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Pattern;

import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.items;

/** Intersects the actual toolbar with the server's native types and the authorized plugin registry. */
final class NativeComponentAdditions {
    static final String OP = "addComponent";
    static final String BINDINGS = "/bindings";
    private static final String KIND = "/component", TYPE = "/innerType", NAME = "/name", TEXT = "/text", MATERIAL = "/material";
    private static final Pattern USER_URL = Pattern.compile("https?://[^\\s<>\"'`，。！？；、【】（）「」“”]+", Pattern.CASE_INSENSITIVE);
    private static final Set<String> MEDIA_COMPONENTS = Set.of("Picture","DeFrame","DeVideo","DeStreamMedia");
    private static final Set<String> ORDINARY = Set.of("Picture", "DeVideo", "DeStreamMedia", "DeTabs", "DeFrame", "VQuery", "reuse");
    private static final Map<String, Set<String>> MATERIAL_TYPES = nativeMaterials();

    private static Map<String, Set<String>> nativeMaterials() {
        try (var input = new ClassPathResource("ai/visual-insertion-materials.json").getInputStream()) {
            return new ObjectMapper().readValue(input, new TypeReference<>() {});
        } catch (IOException e) {
            throw new IllegalStateException("Cannot load the native material palette", e);
        }
    }

    private record Key(String kind, String type) { }
    private record FilterSource(String id, String alias, String datasetId) { }
    private enum BindingMode { MODEL_RESPONSE, MODEL_CONTEXT, RECEIPT }
    private static final Set<String> BINDING_KEYS = Set.of(
            "datasetId", "axes", "dimensions", "metrics", "filters", "filterSource", "limit", "range", "pointMode");

    private final Map<Key, AddableComponent> directory = new LinkedHashMap<>();
    private final VisualizationPlanValidator validator;
    private final Set<String> pluginTypes = new HashSet<>();
    private final Map<String, Set<String>> fieldsByDataset = new HashMap<>();
    private final List<FilterSource> filterSources = new ArrayList<>();
    private final Set<String> filteredOnly = new HashSet<>();
    private final String request;
    private final Set<String> userUrls = new HashSet<>();
    private final Supplier<Set<String>> plugins;
    private final Function<String,String> material;
    private final BiFunction<String,String,Map<String,Object>> reuse;

    NativeComponentAdditions(Open open, List<Dataset> datasets, Supplier<Set<String>> plugins,
                             Function<String,String> material, BiFunction<String,String,Map<String,Object>> reuse) {
        request = Objects.toString(open.purpose(), "");
        var urls = USER_URL.matcher(request);
        while (urls.find()) {
            String token = urls.group();
            userUrls.add(token);
            // Markdown links may enclose an address in parentheses. A final sentence mark can
            // follow an unquoted address. Keep both literal and punctuated-text interpretations.
            String stripped = token.replaceFirst("[.,;!?]+$", "");
            int balance = 0;
            for (char c : stripped.toCharArray()) balance += c == '(' ? 1 : c == ')' ? -1 : 0;
            while (balance < 0 && stripped.endsWith(")")) {
                stripped = stripped.substring(0,stripped.length()-1);
                balance++;
            }
            userUrls.add(stripped);
        }
        this.validator = new VisualizationPlanValidator(datasets,open);
        this.plugins = plugins;
        this.material = material;
        this.reuse = reuse;
        if (open.addableComponents() == null || open.addableComponents().isEmpty()) return;
        for (var ds : datasets) {
            var fields = new HashSet<String>();
            ds.fields().forEach(field -> fields.add(field.id()));
            fieldsByDataset.put(ds.id(), fields);
        }
        // A fully filtered layer must not silently widen to all rows when adding a chart.
        // Queries and annotations are not data peers. Mixed layers can legitimately compare populations.
        var unrestricted = new HashSet<String>();
        for (var peer : items(open.components(), 128)) {
            if (peer.datasetId() == null || peer.hasFixedFilters() == null) continue;
            if (peer.hasFixedFilters()) filteredOnly.add(peer.datasetId());
            else unrestricted.add(peer.datasetId());
        }
        filteredOnly.removeAll(unrestricted);
        Set<String> availablePlugins = null;
        for (var item : items(open.addableComponents(), 512)) {
            NativeAxisRules.checkDirectory(item);
            if (!identifier(item.component()) || !identifier(item.innerType()) || !plain(item.label(), 160)) throw invalid();
            if (item.axes() != null && (items(item.axes(),32).size() != new HashSet<>(item.axes()).size()
                    || !NativeChartBindings.axisPaths().containsAll(item.axes()) || item.axes().contains("/sortPriority"))) throw invalid();
            boolean known = builtin(open.canvasType(), item.component(), item.innerType());
            if (!known && "UserView".equals(item.component())) {
                if (availablePlugins == null) availablePlugins = plugins.get();
                if (availablePlugins.contains(item.innerType())) {
                    pluginTypes.add(item.innerType());
                    known = true;
                }
            }
            if (known) directory.putIfAbsent(new Key(item.component(), item.innerType()), item);
        }
    }

    boolean canAddChart() {
        return directory.keySet().stream().anyMatch(key -> "UserView".equals(key.kind())
                && !Set.of("rich-text","picture-group").contains(key.type()));
    }

    Map<String,Map<String,String>> directory() {
        var result = new LinkedHashMap<String,Map<String,String>>();
        for (var item : directory.values())
            result.computeIfAbsent(item.component(), unused -> new LinkedHashMap<>()).put(item.innerType(), item.label());
        return result;
    }

    private static boolean builtin(String canvas, String component, String type) {
        if (component.equals(type) && ORDINARY.contains(component)) return true;
        if ("DeDecoration".equals(component) && "DePageHeader".equals(type)) return true;
        if ("UserView".equals(component)) return Set.of("rich-text", "picture-group").contains(type) || NativeVisualEdit.builtinChart(type);
        if (!"dataV".equals(canvas)) return false;
        if (Set.of("ScrollText", "DeTimeClock").contains(component)) return component.equals(type);
        return MATERIAL_TYPES.getOrDefault(component, Set.of()).contains(type);
    }

    private static boolean identifier(String id) { return id != null && id.matches("[a-zA-Z][a-zA-Z0-9_-]{0,79}"); }
    private static boolean plain(Object text, int max) {
        return text instanceof String s && !s.isBlank() && s.length() <= max
                && s.chars().noneMatch(c -> Character.isISOControl(c) && c != '\n' && c != '\t');
    }
    private static InvalidAnswer invalid() {
        return new InvalidAnswer("从当前 addableComponents 逐字复制 /component 和 /innerType 的组合，不用分类名或简称。只提交该组件支持的初始值。");
    }

    NativeChange fromModel(NativeChange change, Function<String,String> dataset, Function<String,String> field) {
        return convert(change, dataset, field, false);
    }

    NativeChange forModel(NativeChange change, Function<String,String> dataset, Function<String,String> field) {
        validateReceipt(change);
        var values = new LinkedHashMap<>(change.values());
        if ("reuse".equals(values.get(KIND))) {
            values.keySet().retainAll(Set.of(KIND,"/resourceName","/sourceName","/adaptTheme",NativeStructureEdits.PLACEMENT));
        } else {
            if (values.get(MATERIAL) instanceof Map<?,?> image) values.put(MATERIAL, Map.of("materialName", image.get("materialName")));
            if (values.containsKey(BINDINGS)) values.put(BINDINGS, bindings(values.get(BINDINGS), (String)values.get(TYPE), dataset, field, BindingMode.MODEL_CONTEXT));
        }
        return new NativeChange(OP, "componentData", null, values, null, null);
    }

    void validateReceipt(NativeChange change) {
        var checked = convert(change, Function.identity(), Function.identity(), true);
        if (!checked.equals(change)) throw new InvalidAnswer("The selected component source or material changed. Choose it again from the current editor.");
    }

    private NativeChange convert(NativeChange change, Function<String,String> dataset, Function<String,String> field, boolean receipt) {
        if (!OP.equals(change.op()) || !"componentData".equals(change.scope()) || change.id() != null
                || change.relativeTo() != null || change.place() != null || change.values() == null) throw invalid();
        var values = change.values();
        if (!(values.get(KIND) instanceof String kind)) throw invalid();
        NativeStructureEdits.placement(values);
        if ("reuse".equals(kind)) {
            var keys = new HashSet<>(Set.of(KIND,"/resourceName","/sourceName"));
            if (receipt) keys.addAll(Set.of("/resourceId","/sourceId","/sourceVersion"));
            if (values.containsKey(NativeStructureEdits.PLACEMENT)) keys.add(NativeStructureEdits.PLACEMENT);
            if (values.containsKey("/adaptTheme")) {
                if (!(values.get("/adaptTheme") instanceof Boolean)) throw invalid();
                keys.add("/adaptTheme");
            }
            if (!directory.containsKey(new Key(kind,kind)) || !values.keySet().equals(keys)
                    || !plain(values.get("/resourceName"),128) || !plain(values.get("/sourceName"),128)) throw invalid();
            var resolved = new LinkedHashMap<>(reuse.apply((String)values.get("/resourceName"),(String)values.get("/sourceName")));
            if (values.containsKey("/adaptTheme")) resolved.put("/adaptTheme", values.get("/adaptTheme"));
            if (values.containsKey(NativeStructureEdits.PLACEMENT)) resolved.put(NativeStructureEdits.PLACEMENT,values.get(NativeStructureEdits.PLACEMENT));
            return new NativeChange(OP, "componentData", null, resolved,null,null);
        }
        // Ordinary toolbar items have a single, identically named type. Do not guess
        // a chart/plugin type or relax the directory check for previously issued receipts.
        var declared = !receipt && ORDINARY.contains(kind) ? values.getOrDefault(TYPE, kind) : values.get(TYPE);
        if (!(declared instanceof String type) || !directory.containsKey(new Key(kind,type))
                || !Set.of(KIND,TYPE,NAME,TEXT,"/tabs","/fontSize","/fontColor","/fontWeight",MATERIAL,BINDINGS,"/url","/images","/carousel","/interval","/artwork",NativeStructureEdits.PLACEMENT).containsAll(values.keySet())) throw invalid();
        if (pluginTypes.contains(type) && !plugins.get().contains(type)) throw invalid();
        var result = new LinkedHashMap<String,Object>(values);
        result.put(TYPE, type);
        if (values.containsKey("/tabs") && (!"DeTabs".equals(kind) || !(values.get("/tabs") instanceof List<?> tabs)
                || tabs.isEmpty() || tabs.size() > 128 || tabs.stream().anyMatch(title -> !plain(title, 128))))
            throw new InvalidAnswer("仅新增 DeTabs 可使用 /tabs，按顺序提供 1 到 128 个非空的纯文本标题，每个最多 128 字。");
        boolean header = "DeDecoration".equals(kind) && "DePageHeader".equals(type);
        if (values.containsKey("/artwork") && (!header || !CreationDesignAgent.validArtwork(values.get("/artwork"))))
            throw invalid();
        if (values.containsKey(NAME) && !plain(values.get(NAME),100)) throw invalid();
        if (values.containsKey("/fontSize") && (!"rich-text".equals(type) || !values.containsKey(TEXT)
                || !(values.get("/fontSize") instanceof Integer size) || size < 8 || size > 144))
            throw new InvalidAnswer("仅带 /text 的富文本可以指定 /fontSize，须为 8 到 144 的整数。");
        if (values.containsKey("/fontColor") || values.containsKey("/fontWeight")) {
            if (!"rich-text".equals(type) || !values.containsKey(TEXT)
                    || values.containsKey("/fontColor") && (!(values.get("/fontColor") instanceof String color)
                    || !color.matches("#[0-9a-fA-F]{6}"))
                    || values.containsKey("/fontWeight") && (!(values.get("/fontWeight") instanceof String weight)
                    || !Set.of("normal", "bold").contains(weight)))
                throw new InvalidAnswer("只有富文本正文可设置 /fontColor（#RRGGBB）与 /fontWeight（bold 或 normal）。");
        }
        if (values.containsKey(TEXT) && (!Set.of("rich-text","ScrollText").contains(type) || !plain(values.get(TEXT),8192))) throw invalid();
        if (values.containsKey("/url")) {
            if (!MEDIA_COMPONENTS.contains(kind) || values.containsKey(MATERIAL)) throw invalid();
            mediaUrl(values.get("/url"), receipt);
        }
        if (values.containsKey("/images") || values.containsKey("/carousel") || values.containsKey("/interval")) {
            if (!"UserView".equals(kind) || !"picture-group".equals(type)) throw invalid();
            if (values.containsKey("/images")) {
                if (!(values.get("/images") instanceof List<?> images) || images.isEmpty() || images.size() > 10) throw invalid();
                for (var entry : images) {
                    if (!(entry instanceof Map<?,?> image) || !image.keySet().equals(Set.of("name","url"))
                            || !plain(image.get("name"),128)) throw invalid();
                    mediaUrl(image.get("url"), receipt);
                }
            }
            if (values.containsKey("/carousel") && !(values.get("/carousel") instanceof Boolean)) throw invalid();
            if (values.containsKey("/interval") && (!(values.get("/interval") instanceof Integer interval)
                    || interval < 1 || interval > 3600)) throw invalid();
        }
        if (values.containsKey(MATERIAL)) {
            var keys = receipt ? Set.of("materialName","reference") : Set.of("materialName");
            boolean chart = "UserView".equals(kind) && !Set.of("rich-text", "picture-group").contains(type);
            if (!(header || chart || "Picture".equals(kind)) || !(values.get(MATERIAL) instanceof Map<?,?> image) || !image.keySet().equals(keys)
                    || !plain(image.get("materialName"),128)) throw invalid();
            var name = (String) image.get("materialName");
            result.put(MATERIAL, Map.of("materialName", name, "reference", material.apply(name)));
        }
        if (values.containsKey(BINDINGS)) {
            if (!"UserView".equals(kind) || Set.of("rich-text","picture-group").contains(type)) throw invalid();
            result.put(BINDINGS, bindings(values.get(BINDINGS), type, dataset, field, receipt ? BindingMode.RECEIPT : BindingMode.MODEL_RESPONSE));
        }
        return new NativeChange(OP, "componentData", null, result, null, null);
    }

    private void mediaUrl(Object raw, boolean receipt) {
        if (!(raw instanceof String url) || !(url.regionMatches(true,0,"https://",0,8)
                || url.regionMatches(true,0,"http://",0,7)) || !NativeVisualEdit.safeLocation(url,false)
                || !receipt && !userUrls.contains(url))
            throw new InvalidAnswer("For media use an exact HTTP(S) address provided by the author, without embedded credentials. An empty component needs no URL.");
    }

    // Only a pending, server-owned plan can carry an earlier address into a refinement.
    void retainMedia(List<NativeChange> changes) {
        if (changes == null) return;
        for (var change : changes) {
            if (!OP.equals(change.op()) || change.values() == null) continue;
            if (change.values().get("/url") instanceof String url) userUrls.add(url);
            if (change.values().get("/images") instanceof List<?> images) {
                for (var row : images)
                    if (row instanceof Map<?,?> image && image.get("url") instanceof String url) userUrls.add(url);
            }
        }
    }

    List<Map<String,List<String>>> chartAxisGroups() {
        record Contract(List<String> axes, List<String> rules) { }
        var groups = new LinkedHashMap<Contract, List<String>>();
        directory.forEach((key, item) -> {
            if ("UserView".equals(key.kind()) && item.axes() != null) {
                var contract = new Contract(item.axes(), NativeAxisRules.describe(item));
                groups.computeIfAbsent(contract, unused -> new ArrayList<>()).add(item.innerType());
            }
        });
        return groups.entrySet().stream().<Map<String,List<String>>>map(group -> {
            var result = new LinkedHashMap<String, List<String>>();
            result.put("types", group.getValue());
            result.put("axes", group.getKey().axes());
            if (!group.getKey().rules().isEmpty()) result.put("rules", group.getKey().rules());
            return result;
        }).toList();
    }

    void validateChangedAxes(List<NativeChange> changes, Map<String, String> datasets, Map<String, String> chartTypes) {
        var sources = new HashMap<>(datasets);
        var types = new HashMap<>(chartTypes);
        var changed = new LinkedHashMap<String, Map<String, List<String>>>();
        for (var change : changes) {
            if (!"canvasViewInfo".equals(change.scope()) || !"set".equals(change.op())) continue;
            if (change.values().get("/tableId") instanceof String dataset) sources.put(change.id(), dataset);
            if (change.values().get("/type") instanceof String type) types.put(change.id(), type);
            change.values().forEach((path, value) -> {
                if (!"/sortPriority".equals(path) && NativeChartBindings.axisPaths().contains(path) && value instanceof List<?> ids)
                    changed.computeIfAbsent(change.id(), ignored -> new LinkedHashMap<>())
                            .put(path, ids.stream().map(String.class::cast).toList());
            });
        }
        // Check only explicit field writes. Switching the chart type alone uses the native adapter.
        changed.forEach((id, axes) -> NativeAxisRules.validate(directory.get(new Key("UserView", types.get(id))),
                axes, field -> validator.field(sources.get(id), field), false, false, null));
    }

    boolean dataChart(String type) {
        var entry = directory.get(new Key("UserView", type));
        return entry != null && (entry.axes() == null || !entry.axes().isEmpty());
    }

    boolean hasChart(String type) { return directory.containsKey(new Key("UserView",type)); }

    // Keep the one-chart prompt compact without hiding native charts behind the
    // seven portable page types. Derive names and constraints from this editor.
    Map<String, List<String>> singleChartTypes() {
        var types = new LinkedHashMap<String, List<String>>();
        directory.forEach((key, item) -> {
            if (!"UserView".equals(key.kind()) || !extendedChart(item.innerType())) return;
            var descriptor = new ArrayList<String>();
            descriptor.add(item.label());
            descriptor.addAll(NativeAxisRules.describe(item));
            types.put(item.innerType(), descriptor);
        });
        return types;
    }

    boolean extendedChart(String type) {
        if (type == null || VisualizationPlanValidator.standardChart(type)
                || Set.of("rich-text", "picture-group").contains(type)) return false;
        var entry = directory.get(new Key("UserView", type));
        return entry != null && entry.axes() != null && !entry.axes().isEmpty();
    }

    // A single chart has no page layout phase. Resolve its image before the preview is signed.
    Plan withChartPicture(Plan plan, JsonNode names, Plan pending) {
        if (plan.charts().size() != 1 || !plan.questions().isEmpty()) return plan;
        var chart = plan.charts().getFirst();
        if (!chart.questions().isEmpty()) return plan;
        DesignAsset picture;
        if (names != null && !names.isObject()) throw NativeMaterialSelection.invalid();
        if (names != null && !names.isEmpty()) {
            if (names.size() != 1) throw NativeMaterialSelection.invalid();
            picture = chartPicture(names, chart.key());
            if (picture == null) throw NativeMaterialSelection.invalid();
        } else if (pending != null && pending.design() != null && pending.charts().size() == 1) {
            picture = pending.design().cardImages().get(pending.charts().getFirst().key());
        } else return plan;
        return picture == null ? plan : plan.withDesign(new PageDesign(1, "plain", "balanced", 0, null,
                null, Map.of(), null, null, Map.of(chart.key(), picture)));
    }

    private DesignAsset chartPicture(JsonNode names, String key) {
        if (names == null || key == null || !names.has(key)) return null;
        String name = names.path(key).textValue();
        if (!plain(name, 128)) throw NativeMaterialSelection.invalid();
        return new DesignAsset(name, material.apply(name));
    }

    NativeChange normalize(Chart chart) {
        return normalize(chart, null);
    }

    NativeChange normalize(Chart chart, JsonNode names) {
        var entry = directory.get(new Key("UserView",chart.type()));
        if (entry == null || entry.axes() == null || !entry.axes().containsAll(List.of("/xAxis","/yAxis"))
                || chart.dimensions() == null || chart.dimensions().size() != 1
                || chart.metrics() == null || chart.metrics().size() != 1) throw NativeChartSpec.invalid();
        Chart verified;
        try { verified = validator.nativeFields(chart, true); }
        catch (io.dataease.ai.support.AiErrors.Failure invalid) { throw NativeChartSpec.invalid(); }
        var result = NativeChartSpec.fromChart(verified);
        var image = chartPicture(names, chart.key());
        if (image != null) {
            var values = new LinkedHashMap<>(result.values());
            values.put(MATERIAL, Map.of("materialName", image.materialName(), "reference", image.reference()));
            result = new NativeChange(result.op(), result.scope(), null, values, null, null);
        }
        validateReceipt(result);
        return result;
    }

    // Fixed predicates stay in the editor. Register only readable charts whose complete
    // predicate field set is available on this dataset. Never pass literals to the model.
    boolean registerFilterSource(String id, String alias, String datasetId, Set<String> fields) {
        if (fields.isEmpty() || !fieldsByDataset.getOrDefault(datasetId, Set.of()).containsAll(fields)) return false;
        filterSources.add(new FilterSource(id, alias, datasetId));
        return true;
    }

    boolean hasFilterSources() {
        return !filterSources.isEmpty();
    }

    void checkPortableScope(Chart chart) {
        if (!filteredOnly.contains(chart.datasetId()) || !items(chart.filters(), 64).isEmpty()
                || !items(chart.questions(), 12).isEmpty()) return;
        var peers = filterSources.stream().filter(source -> source.datasetId().equals(chart.datasetId())).toList();
        if (peers.isEmpty()) return;
        throw new InvalidAnswer("该数据集的原图都有固定统计范围。标准图也用 changes 提交 addComponent，"
                + "在 /bindings 写完整 axes、dimensions、metrics。"
                + scopeHint(peers));
    }

    private static String scopeHint(List<FilterSource> candidates) {
        return "作者没有更改统计范围时，filterSource 引用同源图别名 " + candidates.stream().map(FilterSource::alias).toList()
                + " 中的一项，filters 为 []。指定其他固定范围时直接写完整 filters。仅在作者明确要求全部记录时，"
                + "才写 filterSource 为 allRows、filters 为 []，在同一绑定的 allRowsQuote 中逐字摘录解除限制的原话。";
    }

    private void resolveFilterSource(Map<?, ?> input, Map<String, Object> result, BindingMode mode) {
        boolean encode = mode == BindingMode.MODEL_CONTEXT;
        Object dataset = encode ? input.get("datasetId") : result.get("datasetId");
        var candidates = filterSources.stream().filter(s -> s.datasetId().equals(dataset)).toList();
        if (input.containsKey("allRowsQuote") && (mode != BindingMode.MODEL_RESPONSE || !"allRows".equals(input.get("filterSource"))))
            throw new InvalidAnswer("allRowsQuote 只能用于本次新增且 filterSource 为 allRows 的绑定。");
        if (!input.containsKey("filterSource")) {
            if (mode == BindingMode.MODEL_RESPONSE && !candidates.isEmpty()
                    && (!(input.get("filters") instanceof List<?> filters) || filters.isEmpty()))
                throw new InvalidAnswer("同一数据集的已有图含固定条件。请核对统计范围。" + scopeHint(candidates));
            return;
        }
        if (!(input.get("filterSource") instanceof String ref) || candidates.isEmpty()
                || !(input.get("filters") instanceof List<?> filters) || !filters.isEmpty())
            throw new InvalidAnswer("filterSource 仅用于同源图的空 filters。另设固定条件时省略 filterSource。");
        if ("allRows".equals(ref) && mode == BindingMode.MODEL_RESPONSE) {
            if ((filteredOnly.contains(dataset) || input.containsKey("allRowsQuote"))
                    && (!(input.get("allRowsQuote") instanceof String quote)
                    || !VisualizationIntentRouter.quoted(TextNode.valueOf(quote), request)))
                throw new InvalidAnswer("新图将解除原图固定筛选。" + scopeHint(candidates));
            return;
        }
        var source = candidates.stream().filter(s -> ref.equals(mode == BindingMode.MODEL_RESPONSE ? s.alias() : s.id()))
                .findFirst().orElseThrow(() -> new InvalidAnswer("请选择同一数据集下有固定条件的已授权图表作为 filterSource。"));
        result.put("filterSource", encode ? source.alias() : source.id());
    }

    private Map<String,Object> bindings(Object value, String type, Function<String,String> dataset, Function<String,String> field, BindingMode mode) {
        boolean encode = mode == BindingMode.MODEL_CONTEXT;
        if (!(value instanceof Map<?,?> input)) throw invalid();
        for (var entry : input.entrySet()) {
            if (BINDING_KEYS.contains(entry.getKey())) continue;
            // An empty question list and the explanation from the chart envelope
            // carry no executable data. Never sign them or drop an actual question.
            if (mode == BindingMode.MODEL_RESPONSE) {
                if ("allRowsQuote".equals(entry.getKey())) continue;
                if ("questions".equals(entry.getKey()) && entry.getValue() instanceof List<?> qs && qs.isEmpty()) continue;
                if ("basis".equals(entry.getKey()) && entry.getValue() instanceof String text && text.length() <= 1600) continue;
            }
            throw new InvalidAnswer("/bindings 只接受 datasetId、axes、dimensions、metrics、filters、filterSource、limit、range 和 pointMode。"
                    + "需要提问时单独返回顶层 questions，不能和添加操作一起提交。");
        }
        if (!(input.get("datasetId") instanceof String token) || dataset.apply(token) == null)
            throw new InvalidAnswer("/bindings.datasetId 必须使用当前目录中的数据集别名，轴和筛选必须使用这个数据集的字段。");
        String source = dataset.apply(token);
        if (!encode && !fieldsByDataset.containsKey(source)) throw invalid();
        var result = new LinkedHashMap<String,Object>();
        result.put("datasetId", source);
        resolveFilterSource(input, result, mode);
        if (input.containsKey("range")) result.put("range", NativeChartSpec.numericRange(type, input.get("range")));
        Map<Object,Object> options = new LinkedHashMap<>(input);
        var mapped = new LinkedHashMap<String, List<String>>();
        var entry = directory.get(new Key("UserView", type));
        if (input.containsKey("axes")) {
            if (!(input.get("axes") instanceof Map<?,?> axes) || axes.containsKey("/sortPriority") || !NativeChartBindings.axisPaths().containsAll(axes.keySet())) throw invalid();
            var available = entry.axes();
            if (available != null && !available.containsAll(axes.keySet())) {
                var unsupported = new LinkedHashSet<>(axes.keySet());
                unsupported.removeAll(available);
                throw new InvalidAnswer(type + " 不支持轴 " + unsupported + "。可用轴 " + available
                        + "，角色与数量 " + NativeAxisRules.describe(entry)
                        + "。同轴多指标使用同一个数组，不要把指标放进堆叠维度。");
            }
            for (var axis : axes.entrySet()) {
                if (!(axis.getValue() instanceof List<?> refs) || refs.size() > 64) throw invalid();
                var ids = new ArrayList<String>();
                for (Object ref : refs) {
                    if (mode == BindingMode.MODEL_RESPONSE && ref instanceof Map<?,?> row) {
                        // A copied axis can include a display name from the directory.
                        // Only discard it after verifying that it belongs to the bound field.
                        if (row.containsKey("name")) {
                            if (!(row.get("fieldId") instanceof String alias)) throw invalid();
                            String fieldId = field.apply(alias);
                            if (fieldId == null || !fieldsByDataset.get(source).contains(fieldId)
                                    || !Objects.equals(row.get("name"), validator.field(source, fieldId).name())) throw invalid();
                            row = new LinkedHashMap<>(row);
                            row.remove("name");
                        }
                        ref = NativeChartSpec.inlineAxisField((String) axis.getKey(), row, options);
                    }
                    if (!(ref instanceof String alias)) throw invalid();
                    String id = field.apply(alias);
                    if (id == null || !encode && !fieldsByDataset.get(source).contains(id)) throw invalid();
                    ids.add(id);
                }
                mapped.put((String)axis.getKey(), ids);
            }
            result.put("axes", mapped);
        }
        boolean model = mode == BindingMode.MODEL_RESPONSE;
        if (input.containsKey("pointMode") || model && "multi-scatter".equals(type) && !mapped.isEmpty()) {
            Object points = input.get("pointMode");
            if (!"multi-scatter".equals(type) || !("grouped".equals(points) || "detail".equals(points)))
                throw new InvalidAnswer("仅多维散点图需要在 /bindings 给出 pointMode。每个分类对象一个点用 grouped，逐条明细用 detail。");
            if (!encode && "grouped".equals(points))
                NativeAxisRules.groupedPoints(mapped, id -> validator.field(source, id));
            result.put("pointMode", points);
        }
        NativeChartSpec.options(options, result, field, type, encode ? null : validator, model);
        if (result.containsKey("limit") && (mapped.values().stream().allMatch(List::isEmpty)
                || "metric-board".equals(type) && mapped.getOrDefault("/xAxis", List.of()).isEmpty())) {
            throw new InvalidAnswer("limit 只能用于已绑定的图表，未分组的指标看板没有可排名的行。");
        }
        if (!encode && !mapped.isEmpty()) {
            NativeAxisRules.validate(entry, mapped, id -> validator.field(source, id), true, model, result.get("metrics"));
            if ("metric-board".equals(type)) validateMetricBoard(source, mapped);
            NativeAxisRules.aggregates(entry, mapped, result.get("metrics"));
        }
        return result;
    }

    // Try only local binding checks. Do not replay the addition itself (asset and reuse lookups),
    // infer intent from the name, or silently change the requested chart type.
    List<String> compatibleCharts(NativeChange change, NativeChartBindings aliases) {
        var values = change.values();
        if (values == null || !"UserView".equals(values.get(KIND))
                || !(values.get(TYPE) instanceof String type)
                || !(values.get(BINDINGS) instanceof Map<?, ?> spec)
                || !(spec.get("axes") instanceof Map<?, ?> axes)
                || axes.values().stream().noneMatch(refs -> refs instanceof List<?> list && !list.isEmpty()))
            return List.of();
        if (hasChart(type) && (!dataChart(type) || acceptsBindings(spec, type, aliases))) return List.of();
        return directory.values().stream()
                .filter(item -> "UserView".equals(item.component()) && !pluginTypes.contains(item.innerType())
                        && item.axisRules() != null && !item.axisRules().isEmpty()
                        && item.axes().containsAll(axes.keySet()) && !item.innerType().equals(type))
                .sorted(Comparator.comparingInt(item -> item.axes().size()))
                .filter(item -> acceptsBindings(spec, item.innerType(), aliases))
                .limit(16).map(AddableComponent::innerType).toList();
    }

    private boolean acceptsBindings(Map<?, ?> spec, String type, NativeChartBindings aliases) {
        try {
            bindings(spec, type, aliases::nativeDataset, aliases::nativeField, BindingMode.MODEL_RESPONSE);
            return true;
        } catch (InvalidAnswer incompatible) {
            return false;
        }
    }

    private void validateMetricBoard(String dataset, Map<String, List<String>> axes) {
        var dimensions = axes.getOrDefault("/xAxis", List.of());
        var metrics = axes.getOrDefault("/yAxis", List.of());
        if (dimensions.isEmpty() && metrics.isEmpty()) return; // Explicit empty placeholder.
        if (dimensions.size() > 1 || metrics.isEmpty() || new HashSet<>(metrics).size() != metrics.size()
                || dimensions.stream().anyMatch(id -> !"d".equals(validator.field(dataset, id).groupType()))
                || metrics.stream().anyMatch(id -> !"q".equals(validator.field(dataset, id).groupType()))) {
            throw new InvalidAnswer("指标看板的 /yAxis 需要至少一个不重复的指标（role=q），/xAxis 可省略或绑定一个维度（role=d）。");
        }
    }
}

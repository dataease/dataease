package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.AddableComponent;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Chart;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Dataset;
import io.dataease.api.ai.conversation.AiVisualizationDtos.NativeChange;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Open;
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
    private enum BindingMode { MODEL_RESPONSE, MODEL_CONTEXT, RECEIPT }

    private final Map<Key, AddableComponent> directory = new LinkedHashMap<>();
    private final VisualizationPlanValidator validator;
    private final Set<String> pluginTypes = new HashSet<>();
    private final Map<String, Set<String>> fieldsByDataset = new HashMap<>();
    private final Set<String> userUrls = new HashSet<>();
    private final Supplier<Set<String>> plugins;
    private final Function<String,String> material;
    private final BiFunction<String,String,Map<String,Object>> reuse;

    NativeComponentAdditions(Open open, List<Dataset> datasets, Supplier<Set<String>> plugins,
                             Function<String,String> material, BiFunction<String,String,Map<String,Object>> reuse) {
        var urls = USER_URL.matcher(Objects.toString(open.purpose(),""));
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
        Set<String> availablePlugins = null;
        for (var item : items(open.addableComponents(), 512)) {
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
        return new InvalidAnswer("Choose a currently listed addableComponents entry with its exact component and innerType. Use only the supported creation values.");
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
        if (!(values.get(TYPE) instanceof String type) || !directory.containsKey(new Key(kind,type))
                || !Set.of(KIND,TYPE,NAME,TEXT,MATERIAL,BINDINGS,"/url","/images","/carousel","/interval",NativeStructureEdits.PLACEMENT).containsAll(values.keySet())) throw invalid();
        if (pluginTypes.contains(type) && !plugins.get().contains(type)) throw invalid();
        var result = new LinkedHashMap<String,Object>(values);
        if (values.containsKey(NAME) && !plain(values.get(NAME),100)) throw invalid();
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
            if (!"Picture".equals(kind) || !(values.get(MATERIAL) instanceof Map<?,?> image) || !image.keySet().equals(keys)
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
        var groups = new LinkedHashMap<List<String>,List<String>>();
        directory.forEach((key,item) -> {
            if ("UserView".equals(key.kind()) && item.axes() != null)
                groups.computeIfAbsent(item.axes(), unused -> new ArrayList<>()).add(item.innerType());
        });
        return groups.entrySet().stream().map(group -> Map.of("types",group.getValue(),"axes",group.getKey())).toList();
    }

    boolean dataChart(String type) {
        var entry = directory.get(new Key("UserView", type));
        return entry != null && (entry.axes() == null || !entry.axes().isEmpty());
    }

    boolean hasChart(String type) { return directory.containsKey(new Key("UserView",type)); }

    NativeChange normalize(Chart chart) {
        var entry = directory.get(new Key("UserView",chart.type()));
        if (entry == null || entry.axes() == null || !entry.axes().containsAll(List.of("/xAxis","/yAxis"))
                || chart.dimensions() == null || chart.dimensions().size() != 1
                || chart.metrics() == null || chart.metrics().size() != 1) throw NativeChartSpec.invalid();
        Chart verified;
        try { verified = validator.nativeFields(chart, true); }
        catch (io.dataease.ai.support.AiErrors.Failure invalid) { throw NativeChartSpec.invalid(); }
        var result = NativeChartSpec.fromChart(verified);
        validateReceipt(result);
        return result;
    }

    private Map<String,Object> bindings(Object value, String type, Function<String,String> dataset, Function<String,String> field, BindingMode mode) {
        boolean encode = mode == BindingMode.MODEL_CONTEXT;
        if (!(value instanceof Map<?,?> input) || !Set.of("datasetId","axes","dimensions","metrics","filters").containsAll(input.keySet())
                || !(input.get("datasetId") instanceof String token) || dataset.apply(token) == null) throw invalid();
        String source = dataset.apply(token);
        if (!encode && !fieldsByDataset.containsKey(source)) throw invalid();
        var result = new LinkedHashMap<String,Object>();
        result.put("datasetId", source);
        Map<Object,Object> options = new LinkedHashMap<>(input);
        if (input.containsKey("axes")) {
            if (!(input.get("axes") instanceof Map<?,?> axes) || axes.containsKey("/sortPriority") || !NativeChartBindings.axisPaths().containsAll(axes.keySet())) throw invalid();
            var available = directory.get(new Key("UserView",type)).axes();
            if (available != null && !available.containsAll(axes.keySet())) throw NativeChartSpec.invalid();
            var mapped = new LinkedHashMap<String,List<String>>();
            for (var axis : axes.entrySet()) {
                if (!(axis.getValue() instanceof List<?> refs) || refs.size() > 64) throw invalid();
                var ids = new ArrayList<String>();
                for (Object ref : refs) {
                    if (mode == BindingMode.MODEL_RESPONSE && ref instanceof Map<?,?> row) {
                        ref = NativeChartSpec.inlineAxisField((String) axis.getKey(), row, options);
                    }
                    if (!(ref instanceof String alias)) throw invalid();
                    String id = field.apply(alias);
                    if (id == null || !encode && !fieldsByDataset.get(source).contains(id)) throw invalid();
                    ids.add(id);
                }
                mapped.put((String)axis.getKey(), ids);
            }
            if (!encode && "metric-board".equals(type)) validateMetricBoard(source, mapped);
            result.put("axes", mapped);
        }
        NativeChartSpec.options(options, result, field, type, encode ? null : validator, mode == BindingMode.MODEL_RESPONSE);
        return result;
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

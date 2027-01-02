package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.net.URI;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.*;

/** A single active native container. Trusted field definitions serve both the prompt and the patch validator. */
final class NativeVisualEdit {
    private static final String PAGE = "canvasStyleData", COMPONENT = "componentData", VIEW = "canvasViewInfo";
    private static final String RESOURCE = "dvInfo";
    private static boolean pageTarget(String scope) { return PAGE.equals(scope) || RESOURCE.equals(scope); }
    private static final String GEOMETRY = "geometry";
    private static final Set<String> GRID = Set.of("/x", "/y", "/sizeX", "/sizeY");
    private static final Set<String> RECT = Set.of("/style/left", "/style/top", "/style/width", "/style/height");
    private static final Pattern ARRAY_INDEX = Pattern.compile("/(?:0|[1-9][0-9]{0,3})(?=/|$)");
    private static final Pattern SERIES_COLOR = Pattern.compile("(/customAttr/basicStyle/(?:seriesColor|subSeriesColor))/([0-9]{1,4})/color");
    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z][A-Za-z0-9_-]{0,63}");
    private static final String CARD_PICTURE = "/commonBackground/outerImage";
    private static final String CARD_BORDER = "/commonBackground/innerImage";
    private static final String CARD_MODE = "/commonBackground/backgroundType";
    private static final String CARD_ENABLE = "/commonBackground/backgroundImageEnable";
    private static final Set<String> CARD_PATHS = Set.of(CARD_PICTURE, CARD_BORDER, CARD_MODE, CARD_ENABLE);
    private static final Set<String> NATIVE_BORDERS = java.util.stream.IntStream.rangeClosed(1, 9)
            .mapToObj(number -> "board/board_" + number + ".svg").collect(Collectors.toUnmodifiableSet());
    private static final Pattern HEX = Pattern.compile("#(?:[0-9a-fA-F]{3,4}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})");
    private static final Pattern RGB = Pattern.compile("rgba?\\(\\s*([0-9]{1,3})\\s*,\\s*([0-9]{1,3})\\s*,\\s*([0-9]{1,3})(?:\\s*,\\s*(0(?:\\.\\d+)?|1(?:\\.0+)?|\\.\\d+))?\\s*\\)");
    private static final ObjectMapper JSON = new ObjectMapper();

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record FieldDef(String scope, String path, String kind, String group, String description,
                    List<String> canvasTypes, List<String> componentTypes, List<String> chartTypes,
                    Double min, Double max, List<String> options) {
        boolean fits(String canvas, NativeItem item) {
            return (canvasTypes == null || canvasTypes.contains(canvas))
                    && (componentTypes == null || item != null && componentTypes.contains(item.kind()))
                    && (chartTypes == null || item != null && chartTypes.contains(item.chartType()));
        }
        boolean rowList() {
            return "rows".equals(kind) || "groupRows".equals(kind);
        }
        String requirement() {
            if ("enum".equals(kind) && options != null && !options.isEmpty()) {
                int limit = Math.min(16, options.size());
                return "可选值" + (options.size() > limit ? "包括 " : "为 ") + options.subList(0, limit);
            }
            if ("number".equals(kind) || "integer".equals(kind))
                return kind + (min == null ? "" : "，最小值 " + min) + (max == null ? "" : "，最大值 " + max);
            return kind + ("string".equals(kind) && max != null ? "，长度不超过 " + max.intValue() : "");
        }
        boolean accepts(Object value) {
            if (path.endsWith("/innerImage")) return value instanceof String name
                    && (name.isEmpty() || NATIVE_BORDERS.contains(name));
            return switch (kind) {
                case "boolean" -> value instanceof Boolean;
                case "integer", "number" -> value instanceof Number n && Double.isFinite(n.doubleValue())
                        && (!"integer".equals(kind) || n.doubleValue() == n.intValue())
                        && (min == null || n.doubleValue() >= min) && (max == null || n.doubleValue() <= max);
                case "enum" -> value instanceof String s && options != null && options.contains(s);
                case "color" -> color(value);
                case "colors" -> value instanceof List<?> list && !list.isEmpty() && list.size() <= 64
                        && list.stream().allMatch(NativeVisualEdit::color);
                case "string" -> plain(value) && (max == null || ((String) value).length() <= max);
                case "richTextSelection" -> NativeRichText.accepts(value);
                case "areaMappings" -> value instanceof List<?> rows && rows.size() <= 128 && !rows.isEmpty()
                        && rows.stream().allMatch(row -> row instanceof Map<?,?> m && m.keySet().equals(Set.of("name","value"))
                        && plain(m.get("name")) && plain(m.get("value")) && !m.get("value").toString().isBlank()
                        && !Set.of("__proto__","prototype","constructor").contains(m.get("name")));
                case "resourceName" -> value instanceof String s && plain(s) && !s.isBlank() && s.strip().length() <= 64;
                case "stringOrNumber" -> plain(value) || finite(value);
                case "subjectTemplate", "canvasTarget" -> plain(value);
                case "url", "asset" -> safeLocation(value, "asset".equals(kind));
                case "numbers" -> value instanceof List<?> list && list.size() <= 128
                        && list.stream().allMatch(NativeVisualEdit::finite);
                case "strings", "fieldIds" -> value instanceof List<?> list && list.size() <= 64
                        && list.stream().allMatch(v -> plain(v) && (options == null || options.contains(v)));
                case "orderValues" -> value instanceof List<?> list && list.size() <= 128 && list.stream().allMatch(v -> v == null || scalar(v));
                case "scalarList" -> scalar(value) || value instanceof List<?> list && list.size() <= 128
                        && list.stream().allMatch(NativeVisualEdit::scalar);
                case "outerParams", "filterTree" -> value instanceof Map<?, ?>;
                case "pivotFormulas", "jumps", "linkages", "queryConditions", "rows", "groupRows" -> value instanceof List<?> list && list.size() <= 128;
                case "bindingsListMap" -> value instanceof Map<?, ?> map && map.size() <= 128
                        && map.entrySet().stream().allMatch(e -> plain(e.getKey()) && e.getValue() instanceof List<?> list
                        && list.size() <= 64 && list.stream().allMatch(NativeVisualEdit::plain));
                case "bindingsMap" -> value instanceof Map<?, ?> map && map.size() <= 128
                        && map.entrySet().stream().allMatch(entry -> plain(entry.getKey()) && plain(entry.getValue()));
                default -> false;
            };
        }
    }
    private static boolean finite(Object value) {
        return value instanceof Number n && Double.isFinite(n.doubleValue());
    }
    private static boolean plain(Object value) {
        return value instanceof String s && s.length() <= 2048
                && s.chars().noneMatch(c -> Character.isISOControl(c) && c != '\n' && c != '\t');
    }
    private static boolean scalar(Object value) {
        return plain(value) || finite(value) || value instanceof Boolean;
    }
    static boolean safeLocation(Object value, boolean asset) {
        if (!(value instanceof String s) || s.length() > 2048 || s.indexOf('\\') >= 0 || !s.equals(s.strip())) return false;
        if (s.isEmpty()) return true;
        try {
            URI uri = URI.create(s);
            if (uri.getScheme() == null) {
                if (uri.getRawAuthority() != null || s.startsWith("//")) return false;
                return uri.getPath() != null && (s.startsWith("/") || asset && s.matches("[A-Za-z0-9_-]+/[^:]*"))
                        && Arrays.stream(uri.getPath().split("/")).noneMatch(".."::equals);
            }
            return Set.of("http", "https").contains(uri.getScheme().toLowerCase(Locale.ROOT))
                    && uri.getHost() != null && uri.getRawUserInfo() == null;
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }
    static boolean color(Object value) {
        if (!(value instanceof String s) || s.length() > 64) return false;
        if (HEX.matcher(s).matches() || "transparent".equals(s)) return true;
        var m = RGB.matcher(s);
        return m.matches() && (s.startsWith("rgba(") == (m.group(4) != null))
                && Integer.parseInt(m.group(1)) <= 255 && Integer.parseInt(m.group(2)) <= 255 && Integer.parseInt(m.group(3)) <= 255;
    }
    private static boolean chartColor(Object value) {
        // The native series renderer applies alpha separately and accepts three-channel colors.
        return value instanceof String s && color(s)
                && (s.startsWith("rgb(") || s.startsWith("#") && (s.length() == 4 || s.length() == 7));
    }
    private static final Map<String, Map<String, FieldDef>> FIELDS = loadFields();
    static boolean acceptsPresentation(FieldDef control, Object value) {
        var field = FIELDS.getOrDefault(control.scope(), Map.of()).get(control.path());
        return field != null && field.accepts(value);
    }

    static boolean builtinChart(String type) {
        return FIELDS.get(VIEW).get("/type").options().contains(type);
    }
    private static Map<String, Map<String, FieldDef>> loadFields() {
        var groups = new LinkedHashMap<String, Map<String, FieldDef>>();
        for (String file : List.of("visual-edit-fields.json", "visual-edit-controls.json", "visual-component-controls.json")) {
            try (var input = new ClassPathResource("ai/" + file).getInputStream()) {
                for (var node : JSON.readTree(input).required("fields")) {
                    FieldDef field = JSON.treeToValue(node, FieldDef.class);
                    var section = groups.computeIfAbsent(field.scope(), unused -> new LinkedHashMap<>());
                    if (section.putIfAbsent(field.path(), field) != null)
                        throw new IllegalStateException("Duplicate native field " + field.scope() + field.path());
                }
            } catch (IOException e) {
                throw new IllegalStateException("Cannot load " + file, e);
            }
        }
        return groups;
    }
    private record Target(String scope, String id) { }
    private record Cell(FieldDef field, Object current) { }
    private record PaletteKey(Target target, String path) { }
    private record IndexedPalette(List<Object> colors, BitSet written) { }
    private final Open open;
    private final NativeComponentAdditions additions;
    private static final NativeRead CREATION_BINDINGS = new NativeRead(PAGE, null, "creationBindings");
    private final NativeChartBindings bindings;
    private static final AtomicLong NEXT_MODEL_REVISION = new AtomicLong();
    // This short alias is unique to a live, server-owned context. The execution receipt separately
    // binds the complete opening snapshot, resource, draft version and user for application.
    private final String modelRevision = nextModelRevision();

    private static String nextModelRevision() {
        long sequence = NEXT_MODEL_REVISION.getAndIncrement();
        var suffix = new StringBuilder();
        do {
            // Alphabetic aliases stay readable and avoid provider redaction of long numbers.
            suffix.append((char) ('a' + sequence % 26));
            sequence = sequence / 26 - 1;
        } while (sequence >= 0);
        return "draft-" + suffix.reverse();
    }

    private final Map<String, String> modelIds = new HashMap<>();
    private final Map<String, String> nativeIds = new HashMap<>();
    private final Map<String, NativeItem> items = new LinkedHashMap<>();
    private final Map<String, Component> components;
    private final Map<String, GridItem> grid;
    private final Set<String> denied;
    Function<String,String> materialSelector = name -> { throw NativeMaterialSelection.invalid(); };
    Map<String, Object> pictureChoices = Map.of();
    final NativeSubjectTemplates subjects;
    private final Map<String,Object> outerParams;
    final NativeCanvasTargets targets;
    final Map<String,Map<String,Object>> jumpSources = new LinkedHashMap<>();
    Function<String,Map<String,Object>> describeJumpSource = id -> Map.of();
    private final String currentResource;
    private final Map<String, Set<String>> seriesNames;
    private final Map<Target, Map<String, Cell>> catalog = new LinkedHashMap<>();
    private final Set<NativeRead> expanded = new LinkedHashSet<>();
    private final Map<String, NativeMetricDisplay> metricDisplays = new HashMap<>();

    NativeVisualEdit(Open open, List<String> unavailable, Map<String, Set<String>> seriesNames) {
        this(open, unavailable, seriesNames, List.of());
    }

    NativeVisualEdit(Open open, List<String> unavailable, Map<String, Set<String>> seriesNames, List<Dataset> sources) {
        this(open, unavailable, seriesNames, sources, List.of());
    }

    NativeVisualEdit(Open open, List<String> unavailable, Map<String, Set<String>> seriesNames, List<Dataset> sources,
                     List<NativeSubjectTemplates.Subject> templates) {
        this(open, unavailable, seriesNames, sources, templates, new NativeCanvasTargets(List.of()), null);
    }

    NativeVisualEdit(Open open, List<String> unavailable, Map<String, Set<String>> seriesNames, List<Dataset> sources,
                     List<NativeSubjectTemplates.Subject> templates, NativeCanvasTargets targets, String currentResource) {
        this(open, unavailable, seriesNames, sources, templates, targets, currentResource, Map.of());
    }

    NativeVisualEdit(Open open, List<String> unavailable, Map<String, Set<String>> seriesNames, List<Dataset> sources,
                     List<NativeSubjectTemplates.Subject> templates, Map<String,Object> outerParams) {
        this(open, unavailable, seriesNames, sources, templates, new NativeCanvasTargets(List.of()), null, outerParams);
    }

    NativeVisualEdit(Open open, List<String> unavailable, Map<String, Set<String>> seriesNames, List<Dataset> sources,
                     List<NativeSubjectTemplates.Subject> templates, NativeCanvasTargets targets, String currentResource,
                     Map<String,Object> outerParams) {
        this(open, unavailable, seriesNames, sources, templates, targets, currentResource, outerParams, null);
    }

    NativeVisualEdit(Open open, List<String> unavailable, Map<String, Set<String>> seriesNames, List<Dataset> sources,
                     List<NativeSubjectTemplates.Subject> templates, NativeCanvasTargets targets, String currentResource,
                     Map<String,Object> outerParams, NativeComponentAdditions additions) {
        this.additions = additions;
        this.targets = targets;
        this.currentResource = currentResource;
        this.outerParams = outerParams;
        this.subjects = new NativeSubjectTemplates(templates);
        this.bindings = new NativeChartBindings(sources);
        this.bindings.externalParameters(outerParams);
        this.open = open;
        var edit = open.nativeEdit();
        check(("layout".equals(open.action()) || VisualizationChartRevision.applies(open)) && edit != null && Set.of("dataV","dashboard").contains(open.canvasType()));
        text(open.draftRevision(), 160);
        check(edit.width() > 0 && edit.height() > 0 && Double.isFinite(edit.width()) && Double.isFinite(edit.height()));
        this.seriesNames = seriesNames;
        components = open.components() == null ? Map.of() : open.components().stream().collect(Collectors.toMap(Component::id, Function.identity()));
        var excluded = new HashSet<>(unavailable);
        for (var item : items(edit.items(), 128)) {
            if (!"UserView".equals(item.kind()) || seriesNames.containsKey(item.id())) continue;
            Component component = components.get(item.id());
            boolean staticMedia = component != null && ("rich-text".equals(item.chartType()) || "picture-group".equals(item.chartType()))
                    && (component.datasetId() == null || component.datasetId().isBlank())
                    && (component.fieldIds() == null || component.fieldIds().isEmpty());
            if (!staticMedia) excluded.add(item.id());
        }
        denied = Set.copyOf(excluded);
        check(open.targetId() == null || open.targetId().isEmpty() || components.containsKey(open.targetId()));
        if (open.dashboardGrid() != null) {
            check(open.dashboardGrid().items() != null);
            unique(items(open.dashboardGrid().items(), 128), GridItem::id);
        }
        grid = open.dashboardGrid() == null ? Map.of() : open.dashboardGrid().items().stream()
                .collect(Collectors.toMap(GridItem::id, Function.identity()));
        check(VisualizationChartRevision.applies(open) || "dashboard".equals(open.canvasType()) == (open.dashboardGrid() != null));
        if (open.dashboardGrid() != null) check(open.dashboardGrid().columns() > 0 && grid.keySet().equals(components.keySet()));
        index(PAGE, null, edit.canvas());
        index(RESOURCE, null, edit.resource());
        for (var item : items(edit.items(), 128)) {
            check(components.containsKey(item.id()) && items.putIfAbsent(item.id(), item) == null);
            // Long native IDs can resemble personal identifiers to a model provider's redaction layer.
            String alias = "c" + items.size();
            modelIds.put(item.id(), alias);
            nativeIds.put(alias, item.id());
            check(item.kind() != null && IDENTIFIER.matcher(item.kind()).matches());
            check(item.chartType() == null || item.chartType().isEmpty() || IDENTIFIER.matcher(item.chartType()).matches());
            if (item.chartType() != null && !item.chartType().isEmpty()) check(item.chartType().equals(components.get(item.id()).type()));
            index(COMPONENT, item, item.values());
            if (grid.containsKey(item.id())) {
                var g = grid.get(item.id());
                var geometry = Map.of("/x", g.x(), "/y", g.y(), "/sizeX", g.sizeX(), "/sizeY", g.sizeY());
                var accepted = catalog.get(new Target(COMPONENT, item.id()));
                geometry.forEach((path, value) -> accepted.put(path, new Cell(FIELDS.get(COMPONENT).get(path), value)));
            }
            index(VIEW, item, item.view());
        }
        check(items.keySet().equals(components.keySet()));
        for (var read : items(open.nativeReads(), 512)) {
            check(hasGroup(read));
            expanded.add(read);
        }
        for (var item : items.values()) {
            if (additions != null && "compose".equals(specialist()) && VisualizationTaskPlanner.requested(open, "add")
                    && !denied.contains(item.id()) && "UserView".equals(item.kind())
                    && Boolean.TRUE.equals(components.get(item.id()).hasFixedFilters())) {
                var filter = catalog.getOrDefault(new Target(VIEW, item.id()), Map.of()).get("/customFilter");
                if (filter != null) additions.registerFilterSource(item.id(), modelIds.get(item.id()),
                        components.get(item.id()).datasetId(), NativeFilterTree.fixedFields(filter.current()));
            }
            if (!writable(item.id()) || !seriesNames.containsKey(item.id())) continue;
            var display = NativeMetricDisplay.from(item, components.get(item.id()), sources, formatValues(item.id()));
            if (display != null) metricDisplays.put(item.id(), display);
        }
    }

    ChartOrderReview orderReview(Plan page) {
        if (!VisualizationChartRevision.applies(open) || open.plan() != null || !writable(open.targetId())) return null;
        return ChartOrderReview.forEdit(page, components.get(open.targetId()), bindings.sources(), formatValues(open.targetId()));
    }

    Plan reviewedOrder(Plan page, JsonNode reading, String request) {
        var edit = page.changes().getFirst();
        var ordered = ChartOrderReview.orderedEdit(edit, reading, request);
        if (edit == ordered) return page;
        try {
            var verified = validateChanges(List.of(ordered));
            return verified.isEmpty() ? page : VisualizationChartRevision.plan(page, verified);
        } catch (InvalidAnswer unsupported) {
            // A plugin may expose only a restricted subset of the order options.
            return page;
        }
    }

    private Map<String,Object> formatValues(String id) {
        var values = new LinkedHashMap<String,Object>();
        catalog.getOrDefault(new Target(VIEW, id), Map.of()).forEach((path, cell) -> values.put(path, cell.current()));
        return values;
    }

    // Seed only a new, single metric with the unanimous unscaled unit of at
    // least two authorized peers. An explicit unit (including "") takes priority.
    void inheritMetricUnit(JsonNode binding) {
        var metrics = binding.path("metrics");
        if (!metrics.isArray() || metrics.size() != 1 || !(metrics.get(0) instanceof ObjectNode metric)
                || metric.has("unit") || metric.has("percentPoints") || !metric.path("fieldId").isTextual()
                || !binding.path("datasetId").isTextual() || !metric.path("aggregation").isTextual()) return;
        String field = metric.path("fieldId").textValue(), dataset = binding.path("datasetId").textValue();
        String aggregation = metric.path("aggregation").textValue();
        String unit = null;
        int matches = 0;
        for (var peer : metricDisplays.values()) {
            var chart = components.get(peer.id());
            if (!dataset.equals(bindings.datasetAlias(chart.datasetId())) || !field.equals(bindings.fieldAlias(peer.fieldId()))
                    || !aggregation.equals(chart.axes().get("/yAxis").getFirst().aggregation())) continue;
            if (!(peer.divisor() instanceof Number divisor) || divisor.doubleValue() != 1
                    || !NativeNumberFormat.plainUnit(peer.suffix()) || unit != null && !unit.equals(peer.suffix())) return;
            unit = peer.suffix();
            matches++;
        }
        if (matches >= 2) metric.put("unit", unit);
    }

    private void index(String scope, NativeItem item, Map<String, Object> values) {
        String id = item == null ? null : item.id();
        var accepted = new LinkedHashMap<String, Cell>();
        catalog.put(new Target(scope, id), accepted);
        if (values == null) return;
        check(values.size() <= 4096);
        for (var entry : values.entrySet()) {
            String path = entry.getKey();
            check(path != null && path.length() <= 160);
            String pattern = ARRAY_INDEX.matcher(path).replaceAll("/*");
            if (path.contains("*")) continue;
            var field = FIELDS.getOrDefault(scope, Map.of()).get(pattern);
            if (field == null || !field.fits(open.canvasType(), item)) continue;
            if (VisualizationChartRevision.applies(open) && !VisualizationChartRevision.allowedField(scope, path, field.group())) continue;
            if (id != null && denied.contains(id) && !(scope.equals(COMPONENT) && GEOMETRY.equals(field.group()))) continue;
            Object value = entry.getValue();
            if (NativeRichText.SELECTION.equals(path)) {
                accepted.put(path, new Cell(field, NativeRichText.isProjection(value) ? value : null));
                continue;
            }
            if (field.rowList() && !NativeVisualRows.indices(value)) continue;
            // Retain the field as editable even when a legacy value has a different shape.
            accepted.put(path, new Cell(field, value == null || !field.accepts(value) ? null : value));
        }
    }

    private boolean hasGroup(NativeRead read) {
        if (read == null || read.scope() == null || read.section() == null
                || read.id() != null && denied.contains(read.id())) return false;
        if (CREATION_BINDINGS.equals(read)) return !VisualizationChartRevision.applies(open) && additions != null && additions.canAddChart();
        var fields = catalog.get(new Target(read.scope(), read.id()));
        return fields != null && fields.values().stream().anyMatch(f -> f.field().group().equals(read.section()));
    }
    String dialogueId(String id) {
        return denied.contains(id) ? null : modelIds.get(id);
    }

    boolean writable(String id) {
        var c = components.get(id);
        return c != null && !denied.contains(id) && !Boolean.TRUE.equals(c.locked());
    }
    private boolean restoresEditableState(NativeChange change) {
        if (denied.contains(change.id()) || !"set".equals(change.op()) || !COMPONENT.equals(change.scope())
                || change.values() == null || change.values().isEmpty()) return false;
        return change.values().entrySet().stream().allMatch(entry -> switch (entry.getKey()) {
            case "/isLock", "/freeze" -> Boolean.FALSE.equals(entry.getValue());
            case "/isShow" -> Boolean.TRUE.equals(entry.getValue());
            default -> false;
        });
    }
    private static final Pattern QUERY_DESCRIPTION = Pattern.compile("/propValue/[0-9]+/(name|displayType|multiple|field/id|dataset/id|checkedFieldsMap|defaultValueCheck)");

    boolean interactionSpecialist() {
        return open.route() != null && "interactions".equals(open.route().specialist());
    }

    private boolean filterSpecialist() {
        return open.route() != null && "filters".equals(open.route().specialist());
    }

    private List<Component> batchFilterTargets(NativeFilterSuggestions suggestions) {
        if (!filterSpecialist() || !VisualizationTaskPlanner.requested(open, "add")) return List.of();
        return components.values().stream().filter(suggestions::eligible).toList();
    }

    // Standalone filter edits and append requests share a directory. Candidates are
    // suggestions only. A replacement is still a complete, validated native set.
    private boolean standaloneQuery() {
        if (!filterSpecialist() || open.route().taskPlan() != null || open.plan() != null) return false;
        return items.values().stream().filter(i -> "VQuery".equals(i.kind()) && writable(i.id())
                && !denied.contains(i.id()) && i.values() != null).count() == 1;
    }

    private Set<String> stagedRestrictions(String id) {
        if (!NativeQueryReuse.added(items.get(id)) || !Boolean.TRUE.equals(components.get(id).hasFixedFilters()))
            return Set.of();
        var cell = catalog.getOrDefault(new Target(VIEW, id), Map.of()).get("/customFilter");
        return cell == null ? Set.of() : NativeFilterTree.fixedFields(cell.current());
    }

    void checkFilterScope(List<NativeChange> changes, boolean quotedScope, boolean firstProposal) {
        if (!filterSpecialist()) return;
        // Never silently remove old fields while adding a new one, including after a
        // correction to an unrelated part of the reply. Prior plans keep their own scope.
        if (!quotedScope && open.plan() == null && changes != null) {
            for (var change : changes) {
                if (NativeChartBindings.ADD_QUERY.equals(change.op()) && standaloneQuery())
                    throw new InvalidAnswer("本层已有可编辑查询栏。请核对本轮要求，优先对其 set 并按原顺序保留已有条件，"
                            + "不要再次添加同一查询栏。确需独立查询栏时请在顶层 filterScopeQuote 逐字引用本轮另建要求。");
                if ("set".equals(change.op()) && change.values() != null
                        && change.values().get(NativeChartBindings.CONDITIONS) instanceof List<?> rows
                        && NativeQueryReuse.replacesFields(items.get(change.id()), rows))
                    throw new InvalidAnswer("本次设置新增了字段却遗漏了原条件。追加时先按顺序保留各行 {\"index\":原序号}，再添加新行。"
                            + "确需替换原字段时，在 filterScopeQuote 逐字引用本轮替换要求。");
            }
        }
        // Ask once about missed additions instead of widening a deliberate restriction.
        if (!firstProposal) return;
        var suggestions = new NativeFilterSuggestions(open, bindings.sources(), List.copyOf(denied));
        if (changes == null || changes.isEmpty()) {
            if (VisualizationTaskPlanner.requested(open, "filters")
                    && !NativeQueryReuse.pageWideBeforeAdd(items, batchFilterTargets(suggestions)).isEmpty())
                throw new InvalidAnswer("已有查询仍未覆盖新图。请核对本轮要求，整页可查询时对原查询栏使用 set，"
                        + "将 pageWideBeforeAdd 中各行扩展为 {\"index\":原序号,\"targets\":\"all\"}，保留其他行。"
                        + "有明确局部范围时只按授权范围配置，不要重复添加原有条件。");
            if ((VisualizationTaskPlanner.requested(open, "appendFilters") || changes != null && standaloneQuery())
                    && !suggestions.appendCandidates(bindings::datasetAlias, bindings::fieldAlias).isEmpty())
                throw new InvalidAnswer("仍有可用的未选字段。核对本轮请求：若需要查询组件或补充查询条件，未点名字段时请直接从 appendCandidates "
                        + "选合适的字段，用 set 提出可预览的修改，/conditions 按原序保留每一个 index，再追加新行。"
                        + "若仅修改某项、点名的条件已经存在或无法绑定，不得擅自添加其他字段，按实际情况说明或澄清。");
            return;
        }
        for (var change : changes) {
            if (change.values() == null || !(change.values().get(NativeChartBindings.CONDITIONS) instanceof List<?> rows)) continue;
            for (int i = 0; i < rows.size(); i++) {
                if (!(rows.get(i) instanceof Map<?, ?> row) || row.containsKey("retainIndex")
                        || !(row.get("targets") instanceof Map<?, ?> targets) || targets.isEmpty()) continue;
                if (targets.entrySet().stream().allMatch(e -> e.getKey() instanceof String id
                        && stagedRestrictions(id).contains(e.getValue())))
                    throw new InvalidAnswer("/conditions[" + i + "] 的目标图表已将该字段设为固定统计范围。"
                            + "请核对作者要求的交互字段，移除把固定限制误当成查询项或默认值的行，保留真正要求的条件及作用范围。"
                            + "只在作者明确要求同时按该字段查询时继续保留。");
            }
        }
        if (!quotedScope && open.plan() == null) {
            var charts = components.values().stream().filter(suggestions::eligible).toList();
            for (var change : changes) {
                if (change.id() == null || change.values() == null
                        || !(change.values().get(NativeChartBindings.CONDITIONS) instanceof List<?> rows)) continue;
                var partial = NativeQueryReuse.retainedPartial(items.get(change.id()), rows, charts);
                if (!partial.isEmpty())
                    throw new InvalidAnswer("原栏中 index " + partial + " 仍只关联部分图表。请逐一核对作者本轮点名的查询字段，"
                            + "若其中已有的字段也要求全页联动，用 {\"index\":原序号,\"targets\":\"all\"} 更新该行。"
                            + "未要求扩大范围的旧条件继续只写 index，保留本轮新增的字段。");
            }
        }
        var hints = NativeQueryReuse.pageWideBeforeAdd(items, batchFilterTargets(suggestions));
        if (hints.isEmpty()) return;
        for (var change : changes) {
            if (change.id() == null || !hints.containsKey(change.id()) || change.values() == null
                    || !(change.values().get(NativeChartBindings.CONDITIONS) instanceof List<?> rows)) continue;
            for (var row : rows) {
                if (row instanceof Map<?, ?> kept && kept.get("index") instanceof Integer index
                        && hints.get(change.id()).contains(index))
                    throw new InvalidAnswer("原全页条件仍只覆盖旧图。核对本轮范围，如需整页可查询，"
                            + "将 pageWideBeforeAdd 对应的行改为 {\"index\":原序号,\"targets\":\"all\"}，保留其他改动。"
                            + "作者明确要求只筛部分图表或不改变绑定时，保持所要求的范围。");
            }
        }
    }

    // Send field metadata and native bindings only. No row values, saved defaults or URLs.
    private Map<String,Object> interactionContext(Map<String,Object> data) {
        boolean filters = filterSpecialist();
        var suggestions = new NativeFilterSuggestions(open, bindings.sources(), List.copyOf(denied));
        var pageWide = NativeQueryReuse.pageWideBeforeAdd(items, batchFilterTargets(suggestions));
        if (filters && (VisualizationTaskPlanner.requested(open, "appendFilters") || standaloneQuery()))
            data.put("appendCandidates", suggestions.appendCandidates(bindings::datasetAlias, bindings::fieldAlias));
        var summary = new ArrayList<Map<String,Object>>();
        var sources = new HashSet<String>();
        for (var item : items.values()) {
            if (denied.contains(item.id())) continue;
            boolean query = "VQuery".equals(item.kind());
            if (query ? !filters : !"UserView".equals(item.kind())) continue;
            var component = components.get(item.id());
            var info = new LinkedHashMap<String,Object>();
            info.put("id", modelIds.get(item.id()));
            info.put("kind", item.kind());
            info.put("locked", !writable(item.id()));
            if (component.title() != null) info.put("title", optional(component.title(), 100));
            if (filters && !query && NativeQueryReuse.added(item)) info.put("addedInBatch", true);
            if (query && writable(item.id()) && pageWide.containsKey(item.id()))
                info.put("pageWideBeforeAdd", pageWide.get(item.id()));
            if (!query) {
                if (bindings.datasetAlias(component.datasetId()) == null) continue;
                sources.add(component.datasetId());
                info.put("datasetId", bindings.datasetAlias(component.datasetId()));
                info.put("chartType", item.chartType());
                info.put("axes", bindings.sourceAxes(component));
                if (filters) {
                    info.put("filterTarget", suggestions.eligible(component));
                    var fixed = stagedRestrictions(item.id()).stream().map(bindings::fieldAlias)
                            .filter(Objects::nonNull).toList();
                    if (!fixed.isEmpty()) info.put("fixedFilterFields", fixed);
                }
            }
            var values = new LinkedHashMap<String,Object>();
            String scope = query ? COMPONENT : VIEW;
            catalog.get(new Target(scope, item.id())).forEach((path, cell) -> {
                if (filters ? !query || !(NativeChartBindings.CONDITIONS.equals(path) || QUERY_DESCRIPTION.matcher(path).matches())
                        : !VisualizationTaskPlanner.interactionPath(open, path)) return;
                values.put(path, NativeJumpRules.RULES.equals(path) ? jumpSources.getOrDefault(item.id(), Map.of()).get("rules")
                        : bindings.convert(scope, path, cell.current(), true, this::dialogueId));
            });
            if (!values.isEmpty()) info.put("values", values);
            summary.add(info);
        }
        data.put("items", summary);
        data.put("bindingSources", bindings.sources().stream().filter(ds -> sources.contains(ds.id())).map(ds ->
                Map.of("id", bindings.datasetAlias(ds.id()), "name", ds.name(), "fields", ds.fields().stream()
                        .filter(f -> !filters || NativeChartBindings.queryField(f))
                        .map(f -> Map.of("id", bindings.fieldAlias(f.id()), "name", f.name(), "role", Objects.toString(f.groupType(), ""),
                                "type", f.deType(), "agg", f.agg())).toList())).toList());
        if (!filters && !jumpSources.isEmpty()) {
            data.put("canvasTargets", targets.directory(open.purpose()));
            var sourcesByChart = new LinkedHashMap<String,Object>();
            jumpSources.forEach((id, value) -> sourcesByChart.put(modelIds.get(id), value));
            data.put("chartJumpSources", sourcesByChart);
        }
        if (open.plan() != null && open.plan().changes() != null) {
            var previous = validateChanges(open.plan().changes());
            if (!previous.isEmpty()) data.put("previousChanges", previous.stream().map(c -> translate(c, true)).toList());
        }
        return data;
    }

    // Native chartClick starts at drillFields[0] and advances to the next field. Some
    // providers return just the descendants. Only a single starting axis is unambiguous.
    static NativeChange completeDrillPath(NativeChange change, Component component) {
        if (!"set".equals(change.op()) || !VIEW.equals(change.scope()) || change.values() == null
                || !(change.values().get("/drillFields") instanceof List<?> ids) || ids.isEmpty()) return change;
        var origins = component == null || component.axes() == null ? List.<String>of()
                : component.axes().getOrDefault("/xAxis", List.of()).stream().map(BoundField::fieldId).distinct().toList();
        if (origins.contains(ids.getFirst())) {
            response(ids.size() >= 2, "下钻路径需给出起始维度和至少一个下级维度。");
            return change;
        }
        response(origins.size() == 1 && !ids.contains(origins.getFirst()),
                "下钻首项须为该图 /xAxis 的实际起始维度，多维图请明确从哪个维度下钻。");
        var path = new ArrayList<Object>();
        path.add(origins.getFirst());
        path.addAll(ids);
        var values = new LinkedHashMap<>(change.values());
        values.put("/drillFields", path);
        return new NativeChange(change.op(), change.scope(), change.id(), values,
                change.relativeTo(), change.place(), change.bindingMap());
    }

    private void requireInteractionScope(List<NativeChange> proposed) {
        if (interactionSpecialist()) {
            proposed.replaceAll(change -> completeDrillPath(change, components.get(change.id())));
            NativeJumpRules.requireInteractions(proposed);
            for (var change : proposed) {
                if (change.values().get(NativeJumpRules.RULES) instanceof List<?> rules && !rules.isEmpty()) {
                    var id = change.id();
                    response(id != null && writable(id) && seriesNames.containsKey(id)
                            && hasGroup(new NativeRead(VIEW, id, NativeCanvasTargets.GROUP)), "请使用已保存且支持跳转的来源图表。");
                    // canvasTargets is a shared page picker. A different source may have triggered the read.
                    // Always verify the actual chart's clickable fields against its own authorized snapshot.
                    var source = jumpSources.get(id);
                    if (source == null) source = describeJumpSource.apply(id);
                    response(source.get("clickFields") instanceof Collection<?> clicks && rules.stream()
                            .allMatch(row -> row instanceof Map<?,?> rule && clicks.contains(rule.get("source"))),
                            "请使用实际来源图表的 clickFields 中的字段名称。");
                }
                if (!change.values().containsKey("/drillFields")) continue;
                var component = components.get(change.id());
                var dataset = bindings.sources().stream().filter(ds -> component != null && ds.id().equals(component.datasetId()))
                        .findFirst().orElseThrow(() -> new InvalidAnswer("请从当前图表的数据集中选择下钻维度。"));
                response(change.values().get("/drillFields") instanceof List<?> ids && new HashSet<>(ids).size() == ids.size()
                        && ids.stream().allMatch(id -> dataset.fields().stream().anyMatch(f -> f.id().equals(id)
                        && "d".equals(f.groupType()) && !f.agg())), "下钻必须使用当前图表数据集中不重复的维度。");
            }
        }
        if (!filterSpecialist()) return;
        var suggestions = new NativeFilterSuggestions(open, bindings.sources(), List.copyOf(denied));
        for (int index = 0; index < proposed.size(); index++) {
            var change = proposed.get(index);
            boolean addition = NativeChartBindings.ADD_QUERY.equals(change.op());
            response(COMPONENT.equals(change.scope()) && change.values() != null && (addition
                    || "set".equals(change.op()) && change.id() != null && items.containsKey(change.id())
                    && "VQuery".equals(items.get(change.id()).kind()) && change.values().size() == 1)
                    && change.values().get(NativeChartBindings.CONDITIONS) instanceof List<?> rows && !rows.isEmpty(),
                    "changes[" + index + "] 只能用 addQuery 新建查询栏，或 set 已有 VQuery 的 /conditions。"
                            + "图表只作为条件的 targets，不能再对目标图表写入查询设置。保留有效条件和其他操作。");
            for (var raw : (List<?>) change.values().get(NativeChartBindings.CONDITIONS)) {
                if (!(raw instanceof Map<?,?> row) || row.containsKey("index")) continue;
                response(row.get("targets") instanceof Map<?,?> targets && !targets.isEmpty() && targets.keySet().stream()
                        .allMatch(id -> components.containsKey(id) && suggestions.eligible(components.get(id))),
                        "仅可绑定 filterTarget 为 true 的当前图表，每个条件至少指定一个目标。");
            }
        }
    }

    String specialist() {
        return open.route() == null ? "" : Objects.toString(open.route().specialist(), "");
    }

    // First pass of a compound edit: skip pixel geometry, styles and per-chart repetitions of
    // the field dictionary. A follow-up read still uses the regular authorized projection.
    private Map<String, Object> compositionContext(Map<String, Object> data) {
        var summary = new ArrayList<Map<String, Object>>();
        var groups = new TreeMap<String, Set<String>>();
        for (var item : items.values()) {
            String id = item.id();
            if (denied.contains(id)) continue;
            var component = components.get(id);
            var info = new LinkedHashMap<String, Object>();
            info.put("id", modelIds.get(id));
            info.put("kind", item.kind());
            if (component.title() != null) info.put("title", optional(component.title(), 100));
            if (!writable(id)) info.put("locked", true);
            else if (NativeStructureEdits.canDelete(component)) info.put("deletable", true);
            if (item.chartType() != null) info.put("chartType", item.chartType());
            if (component.datasetId() != null && bindings.datasetAlias(component.datasetId()) != null) {
                info.put("datasetId", bindings.datasetAlias(component.datasetId()));
                info.put("axes", bindings.sourceAxes(component));
                if (Boolean.TRUE.equals(component.hasFixedFilters())) {
                    info.put("hasFixedFilters", true);
                    var cell = catalog.getOrDefault(new Target(VIEW, id), Map.of()).get("/customFilter");
                    // The editor projection contains only field references, operators and paths.
                    if (cell != null && cell.current() != null)
                        info.put("fixedFilterFields", bindings.convert(VIEW, "/customFilter", cell.current(), true, this::dialogueId));
                }
                var title = catalog.get(new Target(VIEW, id)).get("/title");
                if (title != null && !Objects.equals(title.current(), component.title())) info.put("viewTitle", title.current());
                if (metricDisplays.containsKey(id)) info.put("metricDisplay", metricDisplays.get(id).description());
            }
            summary.add(info);
        }
        for (var entry : catalog.entrySet()) {
            var target = entry.getKey();
            if (target.id() != null && !writable(target.id())) continue;
            var names = groups.computeIfAbsent(target.scope(), ignored -> new TreeSet<>());
            for (var cell : entry.getValue().values()) names.add(cell.field().group());
        }
        data.put("items", summary);
        data.put("availableGroups", groups);
        data.put("bindingSources", bindings.directory());
        if (additions != null && additions.canAddChart()) {
            var charts = new VisualizationComposition(additions.directory().get("UserView"));
            charts.describe(data, additions, VisualizationTaskPlanner.requested(open, "add"));
        } else if (additions != null && VisualizationTaskPlanner.requested(open, "add")) {
            data.put("addableComponents", additions.directory());
        } else {
            var path = FIELDS.get(VIEW).get("/type");
            if (path != null) data.put("chartTypes", path.options());
        }
        return data;
    }

    private Map<String,Object> styleValues(String scope, String id) {
        var values = new LinkedHashMap<String,Object>();
        catalog.getOrDefault(new Target(scope, id), Map.of()).forEach((path, cell) -> {
            if (VisualizationPresentation.style(cell.field()) || CARD_PATHS.contains(path))
                values.put(path, CARD_PICTURE.equals(path) || CARD_BORDER.equals(path) ? null : cell.current());
        });
        return values;
    }

    private boolean styleChange(JsonNode change) {
        String scope = change.path("scope").asText("");
        if (!Set.of(COMPONENT, VIEW, PAGE).contains(scope)) return false;
        String id = PAGE.equals(scope) ? null : nativeId(change.path("id").asText(""));
        if (id == null ? change.has("id") : !writable(id)) return false;
        if ("formatMetric".equals(change.path("op").asText()))
            return VIEW.equals(scope) && metricDisplays.containsKey(id);
        if (!"set".equals(change.path("op").asText()) || !change.path("values").isObject()) return false;
        var permitted = styleValues(scope, id);
        var paths = change.path("values").fieldNames();
        while (paths.hasNext()) {
            var path = paths.next();
            if (!permitted.containsKey(path)) return false;
            if (CARD_PICTURE.equals(path) && !change.path("values").path(path).path("materialName").isTextual())
                return false;
        }
        return true;
    }

    private List<String> writableChartTitles() {
        return items.values().stream()
                .filter(item -> "UserView".equals(item.kind()) && writable(item.id()))
                .filter(item -> catalog.getOrDefault(new Target(VIEW, item.id()), Map.of()).values().stream()
                        .anyMatch(cell -> "title".equals(cell.field().group()) && VisualizationPresentation.style(cell.field())))
                .map(item -> modelIds.get(item.id())).toList();
    }

    private Map<String,Object> presentationContext(Map<String,Object> data) {
        boolean mobile = "mobile".equals(specialist());
        var summary = new ArrayList<Map<String,Object>>();
        if (!mobile) data.put("canvas", styleValues(PAGE, null));
        else {
            check("dashboard".equals(open.canvasType()));
            data.put("columns", 72);
            data.put("enabled", mobileEnabled());
        }
        for (var item : items.values()) {
            String id = item.id();
            if (denied.contains(id) || mobile && (item.values() == null || !item.values().containsKey("/mx"))) continue;
            var c = components.get(id);
            var info = new LinkedHashMap<String,Object>();
            info.put("id", modelIds.get(id));
            info.put("locked", !writable(id));
            info.put("kind", item.kind());
            info.put("title", optional(c.title(), 100));
            if (item.chartType() != null) info.put("chartType", item.chartType());
            if (mobile) {
                var position = new LinkedHashMap<String,Object>();
                for (var path : List.of("/inMobile","/mx","/my","/mSizeX","/mSizeY","/x","/y"))
                    if (item.values().containsKey(path)) position.put(path, item.values().get(path));
                info.put("position", position);
            } else if (writable(id)) {
                if ("DePageHeader".equals(item.chartType()))
                    data.put("DePageHeader", "页头用 componentData 的 /propValue/title、caption 修改可见标题、副标题。"
                            + "pattern 取 landscape 山水、city 城市、flow 流线、geometry 几何，intensity 取 0 到 100，"
                            + "titleSize 取 40 到 180，night 表示深色。block 为 standard、ribbon 色带、centered 居中，icon 为 bars、trend、compass、none，motion 为 off、glow 柔光、scan 流光，motionPaused 暂停或继续。/style/color0 是强调色，/style/color1 是文字颜色。");
                var styles = styleValues(COMPONENT, id);
                if (styles.containsKey(CARD_PICTURE)) data.putAll(pictureChoices);
                info.put(COMPONENT, styles);
                info.put(VIEW, styleValues(VIEW, id));
                if (metricDisplays.containsKey(id)) info.put("metricDisplay", metricDisplays.get(id).description());
                if (item.colorThreshold() != null) info.put("hasThreshold", item.colorThreshold());
            }
            summary.add(info);
        }
        data.put("items", summary);
        return data;
    }

    private boolean mobileEnabled() {
        var cell = catalog.get(new Target(RESOURCE, null)).get("/mobileLayout");
        return cell != null && Boolean.TRUE.equals(cell.current());
    }

    private VisualizationRebinding rebinding() {
        return new VisualizationRebinding(bindings, items, components, this::writable);
    }

    Map<String, Object> context() {
        var data = new LinkedHashMap<String, Object>();
        data.put("revision", modelRevision);
        data.put("canvasType", open.canvasType());
        data.put("selection", Objects.toString(modelIds.get(open.targetId()), ""));
        data.put("width", open.nativeEdit().width());
        data.put("height", open.nativeEdit().height());
        if (open.dashboardGrid() != null) data.put("columns", open.dashboardGrid().columns());
        if (interactionSpecialist() || filterSpecialist()) return interactionContext(data);
        if ("compose".equals(specialist())) {
            if (open.datasetIds() != null && !open.datasetIds().isEmpty()) {
                data.put("selectedDatasetIds", open.datasetIds().stream().map(bindings::datasetAlias)
                        .filter(Objects::nonNull).distinct().toList());
            }
            if (open.plan() == null && (expanded.isEmpty() || expanded.equals(Set.of(CREATION_BINDINGS)))) {
                if (!expanded.isEmpty()) data.put("loaded", List.of(CREATION_BINDINGS));
                return compositionContext(data);
            }
        }
        if ("rebind".equals(specialist())) return rebinding().context(data, this::dialogueId);
        if (Set.of("mobile","style").contains(specialist())) return presentationContext(data);
        var definitions = new LinkedHashSet<FieldDef>();
        var available = new LinkedHashMap<String, Object>();
        data.put("canvas", project(new Target(PAGE, null), available, definitions));
        if (!catalog.get(new Target(RESOURCE, null)).isEmpty()) {
            data.put("resource", project(new Target(RESOURCE, null), available, definitions));
        }
        var summary = new ArrayList<Map<String, Object>>();
        for (var item : items.values()) {
            var component = components.get(item.id());
            var info = new LinkedHashMap<String, Object>();
            info.put("id", modelIds.get(item.id()));
            boolean accessible = !denied.contains(item.id());
            info.put("locked", !writable(item.id()));
            info.put("deletable", writable(item.id()) && NativeStructureEdits.canDelete(component));
            info.put("movable", writable(item.id()) && (!grid.containsKey(item.id()) || grid.get(item.id()).movable()));
            if (accessible) {
                info.put("kind", item.kind());
                if ("dataV".equals(open.canvasType()) && NativeScreenLayers.decoration(item.kind(), item.chartType())) info.put("decoration", true);
                var display = metricDisplays.get(item.id());
                if (display != null) info.put("metricDisplay", display.description());
                var axes = bindings.sourceAxes(component);
                if (!axes.isEmpty()) info.put("axes",axes);
                if ("UserView".equals(item.kind()) && component.hasFixedFilters() != null)
                    info.put("hasFixedFilters",component.hasFixedFilters());
                if (item.chartType() != null) info.put("chartType", item.chartType());
                if (item.colorThreshold() != null && seriesNames.containsKey(item.id())) info.put("colorThreshold", item.colorThreshold());
                if (component.title() != null) info.put("title", optional(component.title(), 100));
            }
            var values = project(new Target(COMPONENT, item.id()), available, definitions);
            info.put("values", values);
            var view = project(new Target(VIEW, item.id()), available, definitions);
            if (!view.isEmpty()) info.put("view", view);
            if (accessible && item.chartType() != null && seriesNames.containsKey(item.id())
                    && catalog.get(new Target(VIEW, item.id())).containsKey("/customAttr/basicStyle/colors")) {
                long overrides = catalog.get(new Target(VIEW, item.id())).keySet().stream()
                        .filter(path -> SERIES_COLOR.matcher(path).matches()).count();
                info.put("seriesColorOverrides", overrides);
            }
            if (accessible && item.series() != null && seriesNames.containsKey(item.id())) {
                var series = new LinkedHashMap<String,String>();
                for (var entry : item.series().entrySet()) {
                    // A grouped series can contain a row value. Only expose a name already present in authorized field metadata.
                    if (entry.getKey() != null && SERIES_COLOR.matcher(entry.getKey()).matches() && view.containsKey(entry.getKey())
                            && entry.getValue() != null && seriesNames.get(item.id()).contains(entry.getValue())) {
                        series.put(entry.getKey(), text(entry.getValue(), 128));
                    }
                }
                if (!series.isEmpty()) info.put("series",series);
            }
            summary.add(info);
        }
        data.put("items", summary);
        var candidates = new NativeFilterSuggestions(open,bindings.sources(),List.copyOf(denied))
                .modelDirectory(bindings::datasetAlias,bindings::fieldAlias);
        if (!VisualizationChartRevision.applies(open) && !candidates.isEmpty()) data.put("filterCandidates",candidates);
        if (additions != null && !VisualizationChartRevision.applies(open)) {
            var menu = additions.directory();
            if (!menu.isEmpty()) data.put("addableComponents", menu);
        }
        if (VisualizationChartRevision.applies(open) || expanded.contains(CREATION_BINDINGS) || expanded.stream().anyMatch(read -> "bindings".equals(read.section()))) {
            data.put("bindingSources", bindings.directory());
            if (expanded.contains(CREATION_BINDINGS) && additions != null) data.put("chartAxisGroups",additions.chartAxisGroups());
        }
        if (expanded.contains(NativeOuterParameters.READ)) {
            data.put("externalParameters",NativeOuterParameters.modelSummary(outerParams,this::dialogueId,bindings::fieldAlias));
            if (!bindings.externalVariableNames().isEmpty()) data.put("externalDatasetParameters",bindings.externalVariableNames());
        }
        if (expanded.contains(NativeSubjectTemplates.READ)) data.put("subjectTemplates", subjects.directory());
        if (expanded.stream().anyMatch(r -> NativeCanvasTargets.GROUP.equals(r.section()))) {
            data.put("canvasTargets", targets.directory(open.purpose()));
            if (!jumpSources.isEmpty()) {
                var sources = new LinkedHashMap<String,Object>();
                jumpSources.forEach((id,details) -> sources.put(modelIds.get(id), details));
                data.put("chartJumpSources", sources);
            }
        }
        data.put("available", available);
        data.put("fields", definitions);
        if (definitions.stream().anyMatch(field -> CARD_PICTURE.equals(field.path()))) data.putAll(pictureChoices);
        if (!expanded.isEmpty()) data.put("loaded", expanded.stream()
                .map(r -> new NativeRead(r.scope(), r.id() == null ? null : modelIds.get(r.id()), r.section())).toList());
        if (open.plan() != null && open.plan().changes() != null) {
            var previous = validateChanges(open.plan().changes());
            if (!previous.isEmpty()) data.put("previousChanges", previous.stream()
                    .map(change -> translate(change, true)).toList());
        }
        if (open.layout() != null && !"keep".equals(open.layout())) data.put("layoutPreference", open.layout());
        if (open.theme() != null && !"keep".equals(open.theme())) data.put("themePreference", open.theme());
        return data;
    }
    @SuppressWarnings("unchecked")
    private Map<String,Object> project(Target target, Map<String,Object> available, Set<FieldDef> defs) {
        var fields = catalog.get(target);
        var values = new LinkedHashMap<String,Object>();
        var groups = new TreeSet<String>();
        boolean accessible = target.id() == null || !denied.contains(target.id());
        boolean singleChart = accessible && VIEW.equals(target.scope()) && VisualizationChartRevision.applies(open);
        fields.forEach((path,cell) -> {
            String group = cell.field().group();
            if (GEOMETRY.equals(group) || "chartType".equals(group)
                    || (singleChart && ("/title".equals(path) || "/customAttr/basicStyle/colors".equals(path)))
                    || expanded.contains(new NativeRead(target.scope(), target.id(), group))) {
                boolean location = Set.of("url", "asset", "orderValues").contains(cell.field().kind());
                if (NativeRichText.SELECTION.equals(path)) {
                    values.put(path, NativeRichText.excerpt(cell.current()));
                } else if (NativeRichText.CONTENT.equals(path)) {
                    values.put(path, null);
                } else if (NativeJumpRules.RULES.equals(path)) {
                    // Stored URLs and client-supplied rows never enter the model context.
                    values.put(path,jumpSources.getOrDefault(target.id(),Map.of()).get("rules"));
                } else if (NativeCanvasTargets.screenPath(path)) {
                    values.put(path, cell.current() instanceof String id && targets.target(id) != null ? targets.convert(id, true) : null);
                } else {
                    values.put(path, location || NativeSubjectTemplates.PATH.equals(path) || NativeOuterParameters.PATH.equals(path) ? null : bindings.convert(target.scope(), path, cell.current(), true, this::dialogueId));
                }
                if (accessible) defs.add(cell.field());
            } else if (accessible) {
                groups.add(group);
            }
        });
        if (PAGE.equals(target.scope()) && hasGroup(CREATION_BINDINGS) && !expanded.contains(CREATION_BINDINGS))
            groups.add(CREATION_BINDINGS.section());
        if (!groups.isEmpty()) {
            if (target.id() == null) available.put(target.scope(), groups);
            else ((Map<String,Object>) available.computeIfAbsent(target.scope(), k -> new LinkedHashMap<>())).put(modelIds.get(target.id()), groups);
        }
        return values;
    }

    String nativeId(String alias) {
        String id = nativeIds.get(alias);
        response(id != null, "Choose the exact component identifier from items.");
        return id;
    }

    private NativeChange translate(NativeChange change, boolean encode) {
        if (VisualizationChartRevision.OP.equals(change.op())) {
            if (!encode) throw VisualizationChartRevision.invalid();
            var values = change.values();
            var source = new NativeChange("addComponent", COMPONENT, null, Map.of("/component","UserView",
                    "/innerType", values.get("/type"), "/bindings", values.get("/bindings")), null, null);
            var binding = additions.forModel(source, bindings::datasetAlias, bindings::fieldAlias).values().get("/bindings");
            return new NativeChange(change.op(), VIEW, dialogueId(change.id()),
                    Map.of("/type", values.get("/type"), "/bindings", binding), null, null);
        }
        if (NativeComponentAdditions.OP.equals(change.op())) {
            response(additions != null, "This editor has no component creation catalog.");
            if (encode) return additions.forModel(change, bindings::datasetAlias, bindings::fieldAlias);
            var addition = additions.fromModel(change, bindings::nativeDataset, bindings::nativeField);
            if ("compose".equals(specialist()) && addition.values().get(NativeComponentAdditions.BINDINGS) instanceof Map<?, ?> binding)
                VisualizationComposition.validateBindings(open, bindings.sources(), binding);
            return addition;
        }
        Function<String, String> translateId = encode ? modelIds::get : this::nativeId;
        Map<String, Object> values = null;
        if (change.values() != null) {
            var converted = new LinkedHashMap<String, Object>();
            change.values().forEach((path, value) -> converted.put(path,
                    encode && NativeRichText.CONTENT.equals(path) ? null
                            : NativeJumpRules.RULES.equals(path) ? NativeJumpRules.convert(value, targets, encode)
                            : NativeCanvasTargets.screenPath(path) ? ("".equals(value) ? "" : targets.convert(value, encode))
                            : PAGE.equals(change.scope()) && NativeSubjectTemplates.PATH.equals(path) ? subjects.convert(value, encode)
                            : bindings.convert(change.scope(), path, encode ? NativeMaterialSelection.convert(path, value, materialSelector, true) : value, encode, encode ? this::dialogueId : this::nativeId)));
            if (encode && NativeChartBindings.ADD_QUERY.equals(change.op())) converted.remove(NativeChartBindings.INCLUDE_NEW);
            values = converted;
        }
        return new NativeChange(change.op(), change.scope(), change.id() == null ? null : translateId.apply(change.id()),
                values, change.relativeTo() == null ? null : translateId.apply(change.relativeTo()), change.place());
    }

    NativeChange chartForModel(NativeChange candidate) {
        return translate(candidate, true);
    }

    String datasetForModelAlias(String alias) {
        return bindings.nativeDataset(alias);
    }

    Plan answer(JsonNode node, String name) throws com.fasterxml.jackson.core.JsonProcessingException {
        response(node.isObject() && node.path("v").isIntegralNumber() && node.path("v").canConvertToInt() && node.path("v").intValue() == 1
                && node.path("revision").isTextual() && modelRevision.equals(node.path("revision").textValue()),
                "Return v=1 and revision=\"" + modelRevision + "\".");
        var status = node.path("status").asText("");
        if (VisualizationTaskPlanner.followUpStyle(open))
            response(!"unchanged".equals(status), "请用 propose 给出目标组件和要求的样式值，由编辑器逐项比较，即使已有值相同也提供。");
        if ("rebind".equals(specialist()) && "propose".equals(status)) {
            var agent = rebinding();
            var changes = agent.withVerifiedFields(validateChanges(agent.changes(node), true));
            response(!changes.isEmpty(), "请映射实际绑定的来源，或说明缺少的字段。");
            return new Plan(name, "keep", "keep", List.of(), List.of(), List.of(), List.of(), null, null, changes, null);
        }
        if ("mobile".equals(specialist()) && "propose".equals(status)) {
            boolean root = items.values().stream().anyMatch(i -> i.values() != null && i.values().containsKey("/inMobile"));
            response(!node.has("appendRows") || root && mobileEnabled(),
                    "仅已启用独立手机布局的页面可追加行。首次编排时返回完整 rows 和 hidden。");
            var proposed = VisualizationPresentation.mobile(node, items, this::nativeId, this::writable, root);
            var changes = validateChanges(proposed, true);
            response(!changes.isEmpty(), "当前手机布局已一致，请返回 unchanged。");
            return new Plan(name, "keep", "keep", List.of(), List.of(), List.of(), List.of(), null, null, changes, null);
        }
        if (Set.of("mobile","style","rebind").contains(specialist()))
            response(!"needContext".equals(status), "专项仅使用已提供的目录。");
        String payload = switch (status) {
            case "propose" -> "changes";
            case "needContext" -> "reads";
            case "unchanged" -> "reason";
            case "clarify" -> "question";
            default -> throw new InvalidAnswer("Unknown edit status.");
        };
        var layers = NativeScreenLayers.read(node, "dataV".equals(open.canvasType()) && "propose".equals(status)
                && specialist().isEmpty() && !VisualizationChartRevision.applies(open), alias -> {
            String id = nativeIds.get(alias);
            return id == null || denied.contains(id) ? null : id;
        });
        response(node.size() == (layers.explicit() ? 5 : 4) && node.hasNonNull(payload),
                "Use v, revision, status and the corresponding payload. Only explicit screen overlays may add overlayPairs.");
        var body = node.get(payload);
        List<NativeChange> changes = null;
        List<NativeRead> reads = null;
        List<String> questions = List.of(), advice = List.of();
        if (status.equals("propose")) {
            if (body.isArray()) body.forEach(NativeVisualEdit::keepInactiveBackground);
            if ("style".equals(specialist())) {
                body = VisualizationPresentation.styleChanges(body, this::styleChange, writableChartTitles());
                for (var change : body) {
                    if (!COMPONENT.equals(change.path("scope").asText())) continue;
                    var target = new Target(COMPONENT, nativeId(change.path("id").asText()));
                    VisualizationPresentation.correctStyleOptions((ObjectNode) change.get("values"),
                            catalog.get(target).values().stream().map(Cell::field).toList());
                }
            }
            response(body.isArray() && !body.isEmpty() && body.size() <= 384, "Provide a nonempty, bounded changes list.");
            var filterOptions = filterSpecialist() ? new NativeFilterSuggestions(open, bindings.sources(), List.copyOf(denied)) : null;
            if (filterOptions != null) {
                for (var change : body) {
                    // In a compound draft the layout specialist owns the final placement.
                    // Reserving a top row here would move the header before that step even
                    // sees the original layout. The original instruction is sent to both.
                    if (NativeChartBindings.ADD_QUERY.equals(change.path("op").asText())
                            && VisualizationTaskPlanner.requested(open, "arrange")
                            && change.get("values") instanceof ObjectNode values
                            && values.path(NativeStructureEdits.PLACEMENT).isTextual())
                        values.remove(NativeStructureEdits.PLACEMENT);
                    if (!"set".equals(change.path("op").asText()) || !change.path("id").isTextual()) continue;
                    var query = items.get(nativeId(change.path("id").asText()));
                    NativeQueryReuse.normalizeTargetMaps(change.path("values"), query);
                    NativeQueryReuse.expand(change.path("values").path(NativeChartBindings.CONDITIONS), query, bindings);
                }
                filterOptions.expandTargets(body, bindings::datasetAlias, this::dialogueId);
            }
            var proposed = new ArrayList<NativeChange>();
            String formattedUnit = null;
            // An explicit chart/layer name takes priority regardless of operation order.
            var renamed = new HashSet<String>();
            for (JsonNode n : body) {
                if ("set".equals(n.path("op").asText())
                        && (n.path("values").has("/title") || n.path("values").has("/name")))
                    renamed.add(n.path("id").asText());
            }
            for (int index = 0; index < body.size(); index++) {
                JsonNode n = body.get(index);
                if ("formatMetric".equals(n.path("op").asText())) {
                    response(n.size() == (n.has("keepTitle") ? 5 : 4) && VIEW.equals(n.path("scope").asText())
                                    && (!n.has("keepTitle") || n.get("keepTitle").isBoolean()),
                            "Use formatMetric on a chart with metricDisplay. Optional keepTitle must be boolean.");
                    String id = nativeId(n.path("id").asText());
                    var display = metricDisplays.get(id);
                    response(display != null, "Choose a chart with metricDisplay, or read the chart's native formatter groups.");
                    var format = NativeNumberFormat.read(n.path("values"));
                    formattedUnit = format.displayUnit();
                    var cells = formatValues(id);
                    if (n.path("keepTitle").asBoolean() || renamed.contains(n.path("id").asText())) cells.remove("/title");
                    proposed.add(display.change(items.get(id), components.get(id), cells, format));
                    continue;
                }
                if (NativeComponentAdditions.OP.equals(n.path("op").asText())) {
                    response(n.size() == 3, "Use only op, scope and values to add a component.");
                    var addition = JSON.treeToValue(n, NativeChange.class);
                    try {
                        proposed.add(translate(addition, false));
                    } catch (InvalidAnswer invalid) {
                        String problem = "changes[" + index + "] 新增组件未通过校验。" + invalid.getMessage();
                        var compatible = additions == null ? List.<String>of() : additions.compatibleCharts(addition, bindings);
                        if (!compatible.isEmpty()) {
                            if ("compose".equals(specialist()))
                                compatible = new VisualizationComposition(additions.directory().get("UserView")).chartLabels(compatible);
                            problem += " 当前字段、轴和聚合可用的图型包括 " + compatible
                                    + "。按作者要求的方向与用途优先从中选 /innerType，保留其他正确操作。";
                        }
                        throw new InvalidAnswer(problem);
                    }
                    continue;
                }
                if (NativeChartBindings.ADD_QUERY.equals(n.path("op").asText())) {
                    response(n.size() == 3, "Use only op, scope and values for a new query component.");
                    var addition = JSON.treeToValue(n, NativeChange.class);
                    NativeChartBindings.requireQueryAddition(addition);
                    proposed.add(translate(addition, false));
                    continue;
                }
                if (NativeStructureEdits.DELETE.equals(n.path("op").asText())) {
                    response(n.isObject() && n.size() == 3 && COMPONENT.equals(n.path("scope").asText()) && n.path("id").isTextual(),
                            "Use only op=delete, scope=componentData and the current deletable component id.");
                    proposed.add(translate(JSON.treeToValue(n, NativeChange.class), false));
                    continue;
                }
                boolean set = n.path("op").asText().equals("set");
                response(n.isObject() && n.path("scope").isTextual() && n.path("op").isTextual()
                        && (pageTarget(n.path("scope").asText()) ? !n.has("id") : n.path("id").isTextual()),
                        "changes[" + index + "] 请核对 op、scope 和已有目标 id，页面级操作不带 id。");
                response(set ? n.path("values").isObject() && n.size() == (n.has("id") ? 4 : 3)
                        : n.size() == 5 && n.path("relativeTo").isTextual() && n.path("place").isTextual(),
                        "changes[" + index + "] " + (set ? "set 只接受 op、scope、目标 id 和 values 对象，页面级操作省略 id。"
                                : "重排只接受 op、scope、目标 id、relativeTo 和 place。"));
                if (set && VIEW.equals(n.path("scope").asText())) {
                    var target = new Target(VIEW, nativeId(n.path("id").asText()));
                    var item = items.get(target.id());
                    if (item != null && catalog.containsKey(target))
                        VisualizationPresentation.normalizeLabels((ObjectNode) n.get("values"), item.chartType(),
                                catalog.get(target).keySet());
                }
                proposed.add(translate(JSON.treeToValue(n, NativeChange.class), false));
            }
            if (filterOptions != null && VisualizationTaskPlanner.requested(open, "appendFilters")) {
                var queries = items.values().stream().filter(i -> "VQuery".equals(i.kind()) && writable(i.id())
                        && !denied.contains(i.id()) && i.values() != null).toList();
                var targets = batchFilterTargets(filterOptions);
                var pageWide = NativeQueryReuse.pageWideBeforeAdd(items, targets);
                var chartIds = targets.stream().map(Component::id).collect(Collectors.toSet());
                proposed.replaceAll(change -> VisualizationTaskPlanner.appendFilters(change, queries, pageWide, chartIds));
            } else if (filterSpecialist()) {
                proposed.replaceAll(change -> NativeQueryReuse.merge(change, items.get(change.id())));
            }
            requireInteractionScope(proposed);
            changes = validateChanges(DashboardAdditionGrid.resolveTop(open, proposed), true, layers);
            if (interactionSpecialist() && VisualizationTaskPlanner.requested(open, "create")
                    && VisualizationTaskPlanner.requested(open, "link"))
                changes = VisualizationTaskPlanner.creationLinks(changes, components);
            if (changes.isEmpty() && formattedUnit != null && proposed.size() == 1) {
                var chart = components.get(proposed.getFirst().id());
                var message = io.dataease.i18n.Translator.get("i18n_ai_unit_unchanged", chart.title(), formattedUnit);
                return new Plan(name, "keep", "keep", List.of(), List.of(), List.of(), List.of(message), null, null, List.of(), null);
            }
            response(!changes.isEmpty(), "No field or layer actually changed. Supply the required edits or return unchanged with the current value.");
        } else if (status.equals("needContext")) {
            response(body.isArray() && !body.isEmpty() && body.size() <= 512,"Request specific available groups.");
            var requested = new LinkedHashSet<NativeRead>();
            for (JsonNode n : body) {
                response(n.isObject() && n.path("scope").isTextual() && n.path("section").isTextual()
                        && (pageTarget(n.path("scope").asText()) ? n.size() == 2 : n.size() == 3 && n.path("id").isTextual()),
                        "Use scope, section and the component ID for each requested instance.");
                var read = new NativeRead(n.path("scope").textValue(), n.has("id") ? nativeId(n.path("id").textValue()) : null,
                        n.path("section").textValue());
                response(hasGroup(read), "Choose a section and target from available.");
                if (!GEOMETRY.equals(read.section()) && !expanded.contains(read)) requested.add(read);
            }
            if (interactionSpecialist() || filterSpecialist())
                response(interactionSpecialist() && requested.stream().allMatch(r -> VIEW.equals(r.scope()) && NativeCanvasTargets.GROUP.equals(r.section())),
                        "筛选和联动字段已提供，仅跳转可补读具体图表的 canvasTargets。");
            response(!requested.isEmpty(), "Requested groups are already loaded. Use their current values to answer.");
            reads = List.copyOf(requested);
        } else {
            response(body.isTextual(), "Return a plain-text reason or question.");
            String message = text(body.textValue(), 1000);
            if (status.equals("clarify")) questions = List.of(message);
            else {
                advice = List.of(message);
                changes = List.of();
            }
        }
        return new Plan(name, "keep", "keep", List.of(), List.of(), questions, advice, null, null, changes, reads);
    }

    private static void response(boolean ok, String diagnostic) {
        if (!ok) throw new InvalidAnswer(diagnostic);
    }
    List<NativeChange> validateChanges(List<NativeChange> proposed) {
        return validateChanges(proposed, false);
    }

    private List<NativeChange> validateChanges(List<NativeChange> proposed, boolean modelOutput) {
        // Previously delivered plans have already passed geometric validation and are compared to the signed receipt.
        return validateChanges(proposed, modelOutput, modelOutput ? new NativeScreenLayers() : null);
    }

    private List<NativeChange> validateChanges(List<NativeChange> proposed, boolean modelOutput, NativeScreenLayers layers) {
        response(proposed.size() <= 384, "Too many changes.");
        for (var change : proposed) {
            response(change != null && change.op() != null, "Missing operation.");
            VisualizationChartRevision.requireEdit(open, change, modelOutput);
            if (VisualizationChartRevision.applies(open) && change.values().containsKey("/type")) {
                response(change.values().get("/type") instanceof String type && additions != null && additions.dataChart(type)
                        && !Set.of("rich-text", "picture-group").contains(type), "Choose an available data chart type.");
            }
        }
        if (proposed.stream().anyMatch(c -> VisualizationChartRevision.OP.equals(c.op()))) {
            var ordered = new ArrayList<NativeChange>();
            var segment = new ArrayList<NativeChange>();
            for (var change : proposed) {
                if (VisualizationChartRevision.OP.equals(change.op())) {
                    ordered.addAll(validateChanges(segment, false));
                    segment.clear();
                    VisualizationChartRevision.validate(change, open, additions);
                    ordered.add(change);
                } else {
                    segment.add(change);
                }
            }
            ordered.addAll(validateChanges(segment, false));
            return ordered;
        }
        var materials = new HashMap<String,String>();
        var writes = new LinkedHashMap<Target, Map<String,Object>>();
        var indexedPalettes = new HashMap<PaletteKey, IndexedPalette>();
        var order = new ArrayList<>(items.keySet());
        var result = new ArrayList<NativeChange>();
        int total = 0;
        var removed = NativeStructureEdits.check(proposed,items.size(),id -> writable(id) && NativeStructureEdits.canDelete(components.get(id)));
        order.removeAll(removed);
        for (var change : proposed) {
            response(change != null && change.scope() != null, "Missing target.");
            if (NativeStructureEdits.DELETE.equals(change.op())) {
                result.add(change);
                continue;
            }
            if (NativeComponentAdditions.OP.equals(change.op())) {
                response(additions != null, "The editor cannot add another component here.");
                additions.validateReceipt(change);
                result.add(change);
                continue;
            }
            if (NativeChartBindings.ADD_QUERY.equals(change.op())) {
                NativeChartBindings.requireQueryAddition(change);
                // Validate stored proposals as well as freshly decoded model output.
                response(bindings.convert(COMPONENT, NativeChartBindings.CONDITIONS,
                        change.values().get(NativeChartBindings.CONDITIONS), true, this::dialogueId) != null,
                        "Use authorized query fields and chart targets.");
                result.add(change);
                continue;
            }
            var target = new Target(change.scope(), change.id());
            var allowed = catalog.get(target);
            response(allowed != null && (target.id() == null || writable(target.id()) || restoresEditableState(change)), "Target is outside the editable scope or locked.");
            if ("reorder".equals(change.op())) {
                int from = order.indexOf(change.id());
                int pivot = order.indexOf(change.relativeTo());
                response(COMPONENT.equals(change.scope()) && from >= 0 && pivot >= 0 && from != pivot
                        && !denied.contains(change.relativeTo()) && change.values() == null && change.place() != null
                        && Set.of("before","after").contains(change.place()), "Reorder requires two known siblings and a before/after position.");
                order.remove(from);
                int dest = order.indexOf(change.relativeTo()) + ("after".equals(change.place()) ? 1 : 0);
                order.add(dest, change.id());
                if (from != dest) result.add(change);
                continue;
            }
            response("set".equals(change.op()) && change.values() != null && !change.values().isEmpty()
                    && change.relativeTo() == null && change.place() == null, "Use a set operation with one or more fields.");
            var next = writes.computeIfAbsent(target, ignored -> {
                var values = new LinkedHashMap<String,Object>();
                result.add(new NativeChange("set", target.scope(), target.id(), values, null, null));
                return values;
            });
            for (var entry : change.values().entrySet()) {
                response(++total <= 2048, "Too many field updates.");
                var path = entry.getKey();
                response(path != null && path.startsWith("/") && path.length() <= 160, "Use a declared field path.");
                var cell = allowed.get(path);
                if (cell == null && writePaletteIndex(target, allowed, path, entry.getValue(), next, indexedPalettes)) continue;
                if (cell == null && modelOutput && (path.startsWith("/bindings") || path.startsWith("/metricDisplay")))
                    throw new InvalidAnswer("已有图不能直接 set /bindings 或 /metricDisplay。已有图固定条件用 "
                            + "canvasViewInfo 的 /customFilter，按 logic、items、fieldId、term、value 逐图配置。"
                            + "已有图指标单位用独立的 formatMetric 操作。其他属性按目录读取后再写。修正所有同类操作。");
                response(cell != null, "Field is unavailable on this target. Read its declared sections.");
                if (NativeSubjectTemplates.PATH.equals(path)) subjects.convert(entry.getValue(), true);
                if (NativeOuterParameters.PATH.equals(path)) NativeOuterParameters.validateSnapshot(outerParams,entry.getValue());
                if (NativeCanvasTargets.screenPath(path) && !"".equals(entry.getValue())) {
                    var targetPage = entry.getValue() instanceof String id ? targets.target(id) : null;
                    response(targetPage != null && open.canvasType().equals(targetPage.type()) && !targetPage.id().equals(currentResource),
                            "Select a different accessible page of the same canvas type for this embedded page.");
                }
                Object selectedValue = NativeMaterialSelection.convert(path, entry.getValue(), name -> materials.computeIfAbsent(name,materialSelector), false);
                if (modelOutput && CARD_BORDER.equals(path)) selectedValue = nativeBorder(selectedValue);
                if (modelOutput && path.endsWith("/unit") && allowed.containsKey(path + "Language")) {
                    selectedValue = NativeNumberFormat.divisor(selectedValue);
                }
                if (!cell.field().accepts(selectedValue)
                        && !(selectedValue != entry.getValue() && NativeMaterialSelection.resolved(selectedValue)))
                    throw new InvalidAnswer(target.scope() + (target.id() == null ? "" : " " + modelIds.get(target.id()))
                            + " 的 " + path + " 取值无效。该属性要求 " + cell.field().requirement()
                            + "。请仅修正错误属性，保留其他有效改动。");
                if (NativeRichText.SELECTION.equals(path))
                    response(NativeRichText.matches(cell.current(), selectedValue),
                            "Select exact editable text. Use its occurrence (starting at 1) when it appears more than once.");
                if ("colors".equals(cell.field().kind())) {
                    response(!indexedPalettes.containsKey(new PaletteKey(target, path)), "Use either the palette array or its indices, never both.");
                    var palette = (List<?>) entry.getValue();
                    var existing = cell.current() instanceof List<?> list ? list : List.of();
                    for (int index = 0; index < palette.size(); index++) {
                        // A receipt may preserve an untouched legacy color when a different entry changed.
                        response(chartColor(palette.get(index)) || index < existing.size() && Objects.equals(palette.get(index), existing.get(index)),
                                "New palette colors require three-channel RGB or three/six-digit hex.");
                    }
                }
                if (SERIES_COLOR.matcher(path).matches())
                    response(chartColor(entry.getValue()), "Series colors require three-channel RGB or three/six-digit hex.");
                var fixed = change.id() == null ? null : grid.get(change.id());
                response(fixed == null || fixed.movable() || !COMPONENT.equals(change.scope()) || !GRID.contains(path),
                        "Grid item " + modelIds.get(change.id()) + " is fixed.");
                Object value = cell.field().rowList() ? NativeVisualRows.normalize(path, cell.current(), selectedValue)
                        : normalized(selectedValue);
                if (next.putIfAbsent(path, value) != null)
                    throw new InvalidAnswer(change.scope() + (change.id() == null ? "" : " " + modelIds.get(change.id()))
                            + " 的 " + path + " 写入重复。请合并同一目标的设置，每个属性只保留一个值。");
            }
        }
        var chartSources = new HashMap<String, String>();
        var originalFilters = new HashMap<String, Object>();
        var chartTypes = new HashMap<String, String>();
        var conditionValues = new HashMap<String, Map<String, Object>>();
        for (var item : items.values()) {
            if (denied.contains(item.id()) || removed.contains(item.id())) continue;
            if ("UserView".equals(item.kind())) {
                chartSources.put(item.id(), components.get(item.id()).datasetId());
                chartTypes.put(item.id(), item.chartType());
                if (item.view() != null) originalFilters.put(item.id(), item.view().get("/customFilter"));
            }
            if ("VQuery".equals(item.kind()) && item.values() != null) conditionValues.put(item.id(), item.values());
        }
        NativeJumpRules.separate(result);
        bindings.validate(result, chartSources, chartTypes, conditionValues, originalFilters);
        if (additions != null) additions.validateChangedAxes(result, chartSources, chartTypes);
        NativeMobileLayout.validate(items.values().stream().filter(item -> !removed.contains(item.id())).toList(), result);
        validateGeometry(writes, removed, result, layers, order);
        boolean deferStyle = modelOutput && "compose".equals(specialist()) && VisualizationTaskPlanner.requested(open, "style");
        boolean verifyStyle = modelOutput && VisualizationTaskPlanner.followUpStyle(open);
        // Finish all indexed writes before comparing against the draft and binding the native receipt.
        for (var entry : writes.entrySet()) {
            var cells = catalog.get(entry.getKey());
            if (modelOutput && COMPONENT.equals(entry.getKey().scope())) {
                var values = entry.getValue();
                if (values.containsKey("/propValue/pattern") && !values.containsKey(CARD_PICTURE)
                        && !values.containsKey(CARD_BORDER) && cells.containsKey(CARD_MODE) && cells.containsKey(CARD_ENABLE)
                        && "outerImage".equals(cells.get(CARD_MODE).current())) values.putIfAbsent(CARD_ENABLE, false);
                bindCardBackground(values, cells);
            }
            normalizeUnitSuffixes(entry.getValue(), cells, modelOutput);
            var paths = entry.getValue().keySet();
            response(!(paths.contains(NativeRichText.SELECTION) && paths.contains(NativeRichText.CONTENT)),
                    "Apply a rich text selection or replace the entire document in this revision.");
            for (String path : paths) {
                if (cells.get(path).field().rowList() && paths.stream().anyMatch(p -> p.startsWith(path + "/")))
                    throw NativeVisualRows.invalid();
            }
            // A newly enabled item is appended automatically unless the complete mobile rectangle survives.
            boolean addingMobile = Boolean.TRUE.equals(entry.getValue().get("/inMobile"))
                    && Boolean.FALSE.equals(cells.get("/inMobile").current());
            // Give the style step the original values. Otherwise a content step that
            // repeats a font change makes the requested follow-up look like a no-op.
            if (deferStyle) paths.removeIf(path -> VisualizationPresentation.style(cells.get(path).field()));
            // Keep validated desired values in the signed follow-up. The native writer
            // skips equal values, but the preceding edits still need a complete receipt.
            if (verifyStyle) continue;
            entry.getValue().entrySet().removeIf(field -> !NativeJumpRules.RULES.equals(field.getKey())
                    && !(addingMobile && Set.of("/mx","/my","/mSizeX","/mSizeY").contains(field.getKey()))
                    && Objects.equals(normalized(cells.get(field.getKey()).current()), field.getValue()));
        }
        return result.stream().filter(change -> change.values() == null || !change.values().isEmpty()).toList();
    }

    // A mode switch may contain a redundant null for the other selector. Do not
    // erase the author's choice or retry the whole edit because of that placeholder.
    static void keepInactiveBackground(JsonNode change) {
        if (!"set".equals(change.path("op").asText()) || !COMPONENT.equals(change.path("scope").asText())
                || !(change.path("values") instanceof ObjectNode values)) return;
        if (values.path(CARD_PICTURE).path("materialName").isTextual()) {
            if (values.path(CARD_BORDER).isNull()) values.remove(CARD_BORDER);
            if (values.path("/commonBackground/innerImageColor").isNull()) values.remove("/commonBackground/innerImageColor");
        } else if (values.hasNonNull(CARD_BORDER) && values.path(CARD_PICTURE).isNull()) {
            values.remove(CARD_PICTURE);
        }
    }

    // Some models wrap a native border filename like an image selection. Never look it
    // up as a material. Only an existing board can become a signed border reference.
    static String nativeBorder(Object value) {
        if (value instanceof Map<?, ?> item && item.keySet().equals(Set.of("materialName")))
            value = item.get("materialName");
        if (value instanceof String name) {
            if (name.isEmpty() || NATIVE_BORDERS.contains(name)) return name;
            if (NATIVE_BORDERS.contains("board/" + name)) return "board/" + name;
        }
        throw new InvalidAnswer("请用内置边框路径字符串，例如 board/board_3.svg。素材库图片应写在 outerImage。");
    }

    private static void bindCardBackground(Map<String, Object> values, Map<String, Cell> cells) {
        boolean picture = NativeMaterialSelection.resolved(values.get(CARD_PICTURE));
        boolean border = values.get(CARD_BORDER) instanceof String name && !name.isEmpty();
        if (!picture && !border) return;
        response(!picture || !border, "背景图片和边框只能同时启用一种。");
        String mode = picture ? "outerImage" : "innerImage";
        response(cells.containsKey(CARD_MODE) && cells.containsKey(CARD_ENABLE)
                && mode.equals(values.getOrDefault(CARD_MODE, mode)), "请检查卡片的背景类型。");
        // The editor keeps the inactive selection. Switching back must recover the same asset.
        if (picture) {
            values.remove(CARD_BORDER);
            values.remove("/commonBackground/innerImageColor");
        } else {
            values.remove(CARD_PICTURE);
        }
        values.put(CARD_MODE, mode);
        values.put(CARD_ENABLE, true);
    }

    private static void normalizeUnitSuffixes(Map<String, Object> changes, Map<String, Cell> cells, boolean modelOutput) {
        var groups = new HashSet<String>();
        for (String path : changes.keySet()) {
            if (path.endsWith("/unit") || path.endsWith("/unitLanguage") || path.endsWith("/suffix"))
                groups.add(path.substring(0, path.lastIndexOf('/') + 1));
        }
        for (String root : groups) {
            String unit = root + "unit", language = root + "unitLanguage", suffix = root + "suffix";
            if (!cells.containsKey(unit) || !cells.containsKey(language) || !cells.containsKey(suffix)) continue;
            var type = cells.get(root + "type");
            if (type != null && "percent".equals(changes.getOrDefault(root + "type", type.current()))) continue;
            Object scale = changes.getOrDefault(unit, cells.get(unit).current());
            Object lang = changes.getOrDefault(language, cells.get(language).current());
            Object raw = changes.getOrDefault(suffix, cells.get(suffix).current());
            String value = raw instanceof String text ? text : "";
            String base = NativeNumberFormat.baseSuffix(scale, lang, value);
            boolean duplicate = !base.equals(value);
            if (duplicate) {
                // Normalize before issuing the preview, never when verifying a delivered proposal.
                response(modelOutput && cells.get(suffix).field().accepts(base), "Use a suffix without a repeated unit magnitude.");
                changes.put(suffix, base);
            }
            // Keep a chosen Chinese scale when the same chart is opened in an English UI.
            String explicit = root + "explicitUnitLanguage";
            if (modelOutput && (duplicate || changes.containsKey(unit) || changes.containsKey(language))
                    && ("ch".equals(lang) || lang == null) && scale != null && NativeNumberFormat.divisor(scale) > 1
                    && cells.containsKey(explicit) && cells.get(explicit).field().accepts(true))
                changes.putIfAbsent(explicit, true);
        }
    }

    private boolean writePaletteIndex(Target target, Map<String, Cell> allowed, String path, Object value,
                                      Map<String,Object> writes, Map<PaletteKey,IndexedPalette> palettes) {
        int slash = path.lastIndexOf('/');
        String parent = path.substring(0, slash);
        var cell = allowed.get(parent);
        if (cell == null || !"colors".equals(cell.field().kind())) return false;
        String segment = path.substring(slash + 1);
        response(segment.matches("0|[1-9][0-9]?") && cell.current() instanceof List<?>,
                "Use a zero-based index from the existing palette, or set the whole palette array.");
        int index = Integer.parseInt(segment);
        var original = (List<?>) cell.current();
        response(index < original.size(), "Palette index is outside its existing array. Use an existing index or set the whole array.");
        response(chartColor(value), "Palette entries require three-channel RGB or three/six-digit hex.");
        var key = new PaletteKey(target, parent);
        var palette = palettes.get(key);
        if (palette == null) {
            response(!writes.containsKey(parent), "Use either the palette array or its indices, never both.");
            palette = new IndexedPalette(new ArrayList<>(original), new BitSet(original.size()));
            palettes.put(key, palette);
            writes.put(parent, palette.colors());
        }
        response(!palette.written().get(index), "Set each palette index once per target.");
        palette.written().set(index);
        palette.colors().set(index, value);
        return true;
    }
    private static Object normalized(Object value) {
        if (value instanceof Number n && n.doubleValue() == Math.rint(n.doubleValue())
                && n.doubleValue() >= Integer.MIN_VALUE && n.doubleValue() <= Integer.MAX_VALUE) return n.intValue();
        return value;
    }
    private void validateGeometry(Map<Target, Map<String,Object>> writes, Set<String> removed, List<NativeChange> operations,
                                  NativeScreenLayers layers, List<String> order) {
        if (open.dashboardGrid() != null) {
            var affected = new ArrayList<GridItem>();
            var explicit = new LinkedHashSet<String>();
            for (var item : open.dashboardGrid().items()) {
                if (removed.contains(item.id())) continue;
                var changes = writes.getOrDefault(new Target(COMPONENT, item.id()), Map.of());
                if (!Collections.disjoint(changes.keySet(), GRID)) explicit.add(item.id());
                affected.add(new GridItem(item.id(), coordinate(changes, "/x", item.x()), coordinate(changes, "/y", item.y()),
                        coordinate(changes, "/sizeX", item.sizeX()), coordinate(changes, "/sizeY", item.sizeY()),
                        item.movable() && writable(item.id()), item.indicator()));
            }
            if (operations.stream().anyMatch(DashboardAdditionGrid::exact)) {
                DashboardAdditionGrid.verifyRectangles(open.dashboardGrid().columns(), affected, operations, id -> modelIds.getOrDefault(id, "new component"));
            } else if (!explicit.isEmpty() || !removed.isEmpty() || operations.stream().anyMatch(c ->
                    NativeComponentAdditions.OP.equals(c.op()) || NativeChartBindings.ADD_QUERY.equals(c.op()))) {
                var proposal = new DashboardGrid(open.dashboardGrid().columns(), affected);
                try { DashboardGridLayout.resolve(proposal, "keep", List.of()); }
                catch (DashboardGridLayout.Conflict conflict) { throw gridDiagnostic(proposal, explicit, conflict); }
            }
            return;
        }
        response(operations.stream().noneMatch(DashboardAdditionGrid::exact), "Exact grid placement requires a dashboardGrid.");
        var page = writes.getOrDefault(new Target(PAGE,null), Map.of());
        double width = ((Number)page.getOrDefault("/width",open.nativeEdit().width())).doubleValue();
        double height = ((Number)page.getOrDefault("/height",open.nativeEdit().height())).doubleValue();
        boolean resize = width != open.nativeEdit().width() || height != open.nativeEdit().height();
        if (!resize && (layers == null || !layers.explicit()) && writes.entrySet().stream()
                .noneMatch(e -> COMPONENT.equals(e.getKey().scope()) && !Collections.disjoint(e.getValue().keySet(), RECT))) return;
        var before = new LinkedHashMap<String,VisualizationArrangement.Rect>();
        var after = new LinkedHashMap<String,VisualizationArrangement.Rect>();
        for (var item : items.values()) {
            String id = item.id();
            if (removed.contains(id)) continue;
            var target = new Target(COMPONENT, id);
            var change = writes.getOrDefault(target, Map.of());
            var original = rectangle(target, Map.of());
            var next = rectangle(target, change);
            if (resize || !Collections.disjoint(change.keySet(), RECT)) {
                response(next != null && next.width() > 0 && next.height() > 0 && next.x() >= 0 && next.y() >= 0
                                && next.x() + next.width() <= width + 1e-6 && next.y() + next.height() <= height + 1e-6,
                        "Screen item " + modelIds.get(id) + " is outside the current design area.");
            }
            if (layers == null || next == null) continue;
            if (!NativeScreenLayers.decoration(item.kind(), item.chartType())) for (var other : after.entrySet()) {
                String sibling = other.getKey();
                var peer = items.get(sibling);
                if (NativeScreenLayers.decoration(peer.kind(), peer.chartType()) || layers.allows(id, sibling)) continue;
                response(NativeScreenLayers.safe(original, before.get(sibling), next, other.getValue()),
                        "大屏组件 " + modelIds.get(id) + " 与 " + modelIds.get(sibling)
                                + " 会新增内容遮挡。请分开摆放，只有作者明确要求叠放时才提供 overlayPairs。");
            }
            before.put(id, original);
            after.put(id, next);
        }
        if (layers != null) layers.order(order, after, this::writable, Function.identity(), operations);
    }

    private VisualizationArrangement.Rect rectangle(Target target, Map<String,Object> changes) {
        var values = new HashMap<String,Double>();
        for (String path : RECT) {
            var cell = catalog.get(target).get(path);
            var value = changes.getOrDefault(path, cell == null ? null : cell.current());
            if (!(value instanceof Number n) || !Double.isFinite(n.doubleValue())) return null;
            values.put(path, n.doubleValue());
        }
        return new VisualizationArrangement.Rect(values.get("/style/left"), values.get("/style/top"),
                values.get("/style/width"), values.get("/style/height"));
    }
    private InvalidAnswer gridDiagnostic(DashboardGrid proposal, Set<String> explicit, DashboardGridLayout.Conflict conflict) {
        String targets = conflict.ids().stream().map(modelIds::get).collect(Collectors.joining(", "));
        String reason = "Grid " + conflict.reason() + " for " + targets + ". ";
        if (!"overlap".equals(conflict.reason())) {
            return new InvalidAnswer(reason + "Return the whole corrected proposal within the grid bounds.");
        }
        List<DashboardPlacement> shifted;
        try { shifted = DashboardGridLayout.shiftBlockers(proposal, explicit); }
        catch (DashboardGridLayout.Conflict unsatisfied) {
            return new InvalidAnswer(reason + "Keeping all proposed and locked rectangles leaves a conflict. Review which "
                    + "positions the author actually requested. If they cannot coexist, explain the constraint and clarify.");
        }
        String retain = proposal.items().stream().filter(item -> explicit.contains(item.id()))
                .map(item -> modelIds.get(item.id()) + "=[" + item.x() + "," + item.y() + "," + item.sizeX() + "," + item.sizeY() + "]")
                .collect(Collectors.joining(", "));
        String additional = shifted.stream().map(item -> modelIds.get(item.id()) + " /y=" + item.y())
                .collect(Collectors.joining(", "));
        return new InvalidAnswer(reason + "A validated disjoint candidate preserves these proposed [x,y,sizeX,sizeY] rectangles: "
                + retain + ". Also set componentData " + additional + ". All other rectangles stay in place. "
                + "Check this candidate against the author's request, then return a complete proposal preserving the requested "
                + "layout and style, or clarify a genuine conflict. Do not discard a requested move to avoid an overlap.");
    }

    private static int coordinate(Map<String,Object> values, String path, int current) {
        return ((Number)values.getOrDefault(path,current)).intValue();
    }
}

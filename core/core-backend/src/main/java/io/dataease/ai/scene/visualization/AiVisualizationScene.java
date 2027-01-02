package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene;
import io.dataease.ai.support.AiErrors;
import io.dataease.ai.support.AiPromptResources;
import io.dataease.api.ai.conversation.AiConversationDtos;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;
import io.dataease.api.ai.runtime.AiPromptFingerprint;
import io.dataease.i18n.Translator;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Collectors;

import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.*;

@Component
public class AiVisualizationScene implements AiConversationScene {
    private static final String CHART_BINDINGS = AiPromptResources.read("visualization-chart-bindings.md");
    private static final String PAGE_QUERY = AiPromptResources.read("visualization-page-query.md");
    private static final String INSTRUCTIONS = pageInstructions("visualization-design.md");
    private static final String ADD_CHART = pageInstructions("visualization-add-chart.md");
    private static final String CREATE_CONTENT = pageInstructions("visualization-create-content.md");
    private static final String COMPACT_CREATE_CONTENT = CREATE_CONTENT.replace(
            AiPromptResources.section("visualization-create-content.md", "数据和阅读顺序"),
            AiPromptResources.section("visualization-planning.md", "图表精简重试"));
    private static final String ANNUAL_CONTROLS = AiPromptResources.section("visualization-planning.md", "年度取数与查询");
    private static final String REPORT_RULES = screenRules("分区组合大屏");
    private static final String COMPACT_REPORT_RULES = screenRules("分区精简重试");
    private static final String REPORT_REVIEW = screenRules("分区内容核对");
    private static final String LANDSCAPE_CONTENT = CREATE_CONTENT + "\n" + REPORT_RULES;
    private static final String REPORT_CONTENT = bindPageFields(
            AiPromptResources.section("visualization-screen.md", "分区内容规划")) + "\n" + REPORT_RULES;
    private static final String DASHBOARD_LAYOUT = AiPromptResources.read("dashboard-layout.md");
    private static final String PAGE_CHECK = AiPromptResources.read("visualization-page-check.md");
    private static final String ART_REVIEW = "\n" + AiPromptResources.section("visualization-render-review.md", "装饰与可读性");
    private static final String RENDER_REVIEW = AiPromptResources.section("visualization-render-review.md", "评审指令") + ART_REVIEW;
    private static final String IMAGE_REVIEW = AiPromptResources.section("visualization-render-review.md", "缩略图补充评审");
    private static final String IMAGE_OBSERVE = IMAGE_REVIEW.replace("{{decision}}",
            AiPromptResources.section("visualization-render-review.md", "图片评审无候选"));
    private static final String IMAGE_REPAIR = IMAGE_REVIEW.replace("{{decision}}",
            AiPromptResources.section("visualization-render-review.md", "图片评审候选") + ART_REVIEW);
    private static final String DESIGN_PROPOSAL = AiPromptResources.section("visualization-render-review.md", "整页自主设计");
    private static final String DESIGN_COMPARISON = AiPromptResources.section("visualization-render-review.md", "前后对比");
    private static final String PAGE_REVIEW = AiPromptResources.read("visualization-page-review.md");
    private static final String ARRANGEMENT_PRESET = AiPromptResources.read("canvas-arrangement-preset.md");
    private static final String ARRANGEMENT = AiPromptResources.read("canvas-arrangement.md");
    private static final String DASHBOARD_GEOMETRY = AiPromptResources.section("canvas-arrangement-rules.md", "仪表板");
    private static final String SCREEN_GEOMETRY = AiPromptResources.section("canvas-arrangement-rules.md", "大屏");
    private static final String BATCH_GEOMETRY = AiPromptResources.section("canvas-arrangement-rules.md", "整页候选");
    private static final String SCREEN_ROW_WIDTHS = AiPromptResources.section("canvas-arrangement-rules.md", "大屏等宽");
    private static final String BATCH_INTERACTIONS = AiPromptResources.section("visualization-batch-interactions.md", "当前步骤");
    private static final String BATCH_DRILL = AiPromptResources.section("visualization-batch-interactions.md", "下钻");
    private static final String BATCH_LINK = AiPromptResources.section("visualization-batch-interactions.md", "联动");
    private static final String NATIVE_EDIT = AiPromptResources.read("native-visual-edit.md");
    private static final String CHART_REVISION = AiPromptResources.read("visualization-modify.md");
    private static final Map<String, String> EDIT_INSTRUCTIONS = Map.of(
            "compose", AiPromptResources.read("visualization-compose.md"),
            "mobile", AiPromptResources.read("visualization-mobile.md"),
            "style", AiPromptResources.read("visualization-style.md"),
            "filters", AiPromptResources.read("visualization-filters.md"),
            "interactions", AiPromptResources.read("visualization-interactions.md"),
            "rebind", AiPromptResources.read("visualization-rebind.md"));
    private static final ObjectMapper JSON = new ObjectMapper()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY);
    private final VisualizationCatalog catalog;
    @jakarta.annotation.Resource
    private VisualizationJumpEdits jumps;
    @jakarta.annotation.Resource
    private NativePivotFormulas pivotFormulas;
    @jakarta.annotation.Resource
    private NativeComponentReuse componentReuse;

    @jakarta.annotation.Resource
    private CreationExploration exploration;

    private record Draft(Open opening, VisualizationCatalog.Destination destination, VisualizationCatalog.Snapshot snapshot,
                         Map<String, String> aliases, List<String> unresolved, Map<String, String> rowPolicies,
                         Map<String, CreationGuidance.Choice> guidance) implements SceneState {
        Draft(Open opening, VisualizationCatalog.Destination destination, VisualizationCatalog.Snapshot snapshot,
              Map<String, String> aliases, List<String> unresolved) {
            this(opening, destination, snapshot, aliases, unresolved, new java.util.concurrent.ConcurrentHashMap<>(), Map.of());
        }
    }

    private static String screenRules(String heading) {
        return "## " + heading + "\n\n" + AiPromptResources.section("visualization-screen.md", heading);
    }

    private static String pageInstructions(String resource) {
        return bindPageFields(AiPromptResources.read(resource));
    }

    private static String bindPageFields(String instructions) {
        return instructions.replace("{{chartBindings}}", CHART_BINDINGS).replace("{{pageQuery}}", PAGE_QUERY);
    }

    public AiVisualizationScene(VisualizationCatalog catalog) { this.catalog = catalog; }
    @Override public String code() { return "visualization-design"; }
    @Override public SharedPrompt sharedPrompt() { return SharedPrompt.VISUALIZATION; }
    @Override public boolean structuredAnswer() { return true; }
    @Override public boolean editorConversation() { return true; }
    @Override public List<Resource> resources() { return List.of(); }
    @Override public Context resolve(String resourceId, String input) { throw AiErrors.error("invalid"); }
    @Override public boolean applicable(AiConversationDtos.Result result) {
        var plan = result.visualization();
        return plan != null && plan.guidance() == null && plan.route() == null && plan.dataPreparation() == null && plan.questions().isEmpty() && plan.contextReads() == null
                && (plan.charts() == null || plan.charts().stream().allMatch(c -> c.questions() == null || c.questions().isEmpty()))
                && (plan.changes() == null || !plan.changes().isEmpty());
    }

    // A general add route can also produce exactly one chart, including
    // after a retry with inherited filters. Determine the actual chart from
    // the validated proposal, never from the routing specialist alone.
    private static boolean standaloneAddition(Open open) {
        return "add".equals(open.action()) && (open.route() == null || open.route().taskPlan() == null)
                && open.nativeEdit() == null && open.plan() == null && open.chartChoice() == null && open.filterChoice() == null;
    }

    private static boolean compactChart(Open open) {
        var route = open.route();
        // With several selected datasets the author may want one chart per source.
        // Keep the existing multi-add and single-preview paths available to the model.
        if (open.datasetIds() != null && open.datasetIds().size() > 1) return false;
        return standaloneAddition(open) && route != null && "chart".equals(route.specialist())
                && route.placementIntent() == null && !Boolean.TRUE.equals(route.rearrange());
    }

    @Override public Context resolve(AiConversationDtos.Open request) {
        Open initial = request.visualization();
        check(initial != null && request.preview() == null && request.calcField() == null
                && request.isCross() == null && request.systemVariableNames() == null
                && Objects.toString(request.sql(), "").isBlank());
        String action = initial.action();
        IllustrationDirection.validate(initial);
        CreationBrief.validate(initial);
        check(initial.checkFindings() == null && initial.checkLayout() == null || "check".equals(action));
        check(!Boolean.TRUE.equals(initial.presetOnly()) || "arrange".equals(action));
        VisualizationChartRevision.requireScope(initial);
        if (initial.chartChoice() != null) {
            var choice = initial.chartChoice();
            check((Set.of("add", "layout").contains(action) || VisualizationChartRevision.applies(initial)) && initial.filterChoice() == null
                    && initial.plan() == null && initial.dialogue() != null && !initial.dialogue().isEmpty());
            var last = initial.dialogue().getLast();
            check(last != null && "previous".equals(last.state()) && choice.proof() != null && choice.proof().equals(last.proof()));
            VisualizationCatalog.id(choice.datasetId());
            key(choice.type());
            check(choice.dimensions() != null && choice.metrics() != null);
            var dimensions = items(choice.dimensions(), 16);
            var metrics = items(choice.metrics(), 16);
            check("table-info".equals(choice.type()) ? !dimensions.isEmpty() && metrics.isEmpty() : !metrics.isEmpty());
        }
        if (initial.filterChoice()!=null) {
            var selection = initial.filterChoice();
            NativeFilterSuggestions.selectionFields(selection);
            boolean applied = selection.componentId() != null;
            check(applied == (selection.conditions() != null));
            if (applied) {
                key(selection.componentId());
                check(!items(selection.conditions(), 64).isEmpty());
            }
            check(Set.of("layout","add").contains(action) && initial.dialogue()!=null && !initial.dialogue().isEmpty()
                    && selection.proof()!=null && selection.proof().equals(initial.dialogue().getLast().proof())
                    && (applied ? "applied" : "previous").equals(initial.dialogue().getLast().state()));
        }
        if (initial.creationFrame() != null) {
            check(CreationPlanRevision.inEditor(initial));
            CreationSurface.of(initial.canvasType(), initial.creationFrame());
        }
        if (CreationPlanRevision.inEditor(initial)) CreationPlanRevision.requireBlankEditor(initial);
        var destination = catalog.destination(initial, request.resourceId());
        if ("guide".equals(action)) {
            var snapshot = items(initial.datasetIds(), 128).isEmpty()
                    ? new VisualizationCatalog.Snapshot(List.of(), List.of()) : catalog.candidates(initial);
            var choices = new LinkedHashMap<String, CreationGuidance.Choice>();
            var metadata = CreationGuidance.metadata(initial, snapshot.datasets(), choices);
            var state = new Draft(initial, destination, snapshot, Map.of(), List.of(), Map.of(), Map.copyOf(choices));
            var revision = AiPromptFingerprint.of(new Prompt(json(List.of(destination, snapshot, initial.purpose(), metadata))));
            return new Context(request.resourceId(), destination.name(), revision, CreationGuidance.instruction(initial.purpose()),
                    null, false, null, new Input(state, metadata, null, null));
        }
        if ("check".equals(action)) {
            var snapshot = catalog.candidates(initial);
            var check = new VisualizationPageCheck(initial, snapshot.datasets());
            var state = new Draft(initial, destination, snapshot, Map.of(), check.denied());
            var review = new LinkedHashMap<>(check.context());
            if (initial.creative() != null) review.put("creative", CreationGuidance.creative(initial, Map.of(), JSON));
            String metadata = json(review);
            String revision = AiPromptFingerprint.of(new Prompt(json(List.of(destination, snapshot, metadata))));
            var layout = initial.checkLayout();
            String prompt = layout != null && layout.render() != null ? RENDER_REVIEW
                    : layout != null && Boolean.TRUE.equals(layout.modelFirst()) ? PAGE_REVIEW : PAGE_CHECK;
            if (layout != null && layout.render() != null && layout.render().previewId() != null) {
                var designer = layout.render().designer();
                if (designer == null) prompt = items(layout.render().options(), 64).isEmpty() ? IMAGE_OBSERVE : IMAGE_REPAIR;
                else prompt = designer.beforeId() == null ? DESIGN_PROPOSAL : DESIGN_COMPARISON;
            }
            if (initial.creative() != null) prompt += "\n\n" + CreationBrief.REVIEW;
            if (layout != null && layout.render() != null && layout.render().referenceId() != null) {
                prompt += "\n\n" + CreationBrief.section("参考图对照");
                prompt += layout.render().designer().beforeId() == null
                        ? "\n本轮两幅主图，从上到下为参照、当前效果。"
                        : "\n本轮三幅主图，从上到下为参照、修改前 before、修改后 after。只在后两幅之间选择。";
            }
            return new Context(request.resourceId(), destination.name(), revision, prompt, null, false, null,
                    new Input(state, metadata, null, null));
        }
        if ("arrange".equals(action)) {
            var arrangement = new VisualizationArrangement(initial);
            var geometry = arrangement.context(null);
            var metadata = json(geometry);
            var empty = new VisualizationCatalog.Snapshot(List.of(), List.of());
            var state = new Draft(initial, destination, empty, Map.of(), List.of());
            String revision = AiPromptFingerprint.of(new Prompt(json(List.of(destination, metadata))));
            return new Context(request.resourceId(), destination.name(), revision, arrangementInstruction(initial, geometry),
                    null, false, null, new Input(state, metadata, null, null));
        }
        if ("illustrate".equals(action)) {
            var snapshot = catalog.routeCandidates(initial);
            var agent = catalog.illustrator(request.resourceId(), initial, snapshot.datasets());
            String metadata = json(agent.context());
            var state = new Draft(initial, destination, snapshot, Map.of(), agent.excluded());
            String revision = AiPromptFingerprint.of(new Prompt(json(List.of(destination, snapshot, metadata))));
            return new Context(request.resourceId(), destination.name(), revision, agent.instruction(),
                    null, false, null, new Input(state, metadata, null, null));
        }
        if ("route".equals(action)) {
            var snapshot = catalog.routeCandidates(initial);
            var unavailable = new ArrayList<String>();
            var metadata = VisualizationIntentRouter.context(initial, snapshot.datasets(), unavailable);
            var state = new Draft(initial, destination, snapshot, Map.of(), List.copyOf(unavailable));
            String revision = AiPromptFingerprint.of(new Prompt(json(List.of(destination, snapshot))));
            return new Context(request.resourceId(), destination.name(), revision, VisualizationIntentRouter.instruction(initial),
                    null, false, null, new Input(state, json(metadata), null, null));
        }
        check(initial.routeContext() == null);
        var routeHint = VisualizationIntentRouter.hint(initial);
        var selected = items(initial.datasetIds(), 128);
        optional(initial.purpose(), 30000);
        boolean inspecting = "layout".equals(action) || "check".equals(action);
        boolean dashboardLayout = DashboardLayoutSuggestion.applies(initial);
        check(initial.nativeEdit() != null || initial.nativeReads() == null);
        var snapshot = catalog.candidates(initial);
        var modelDatasets = VisualizationDataAgent.modelOrder(snapshot.datasets(), selected);
        var additions = new NativeComponentAdditions(initial, snapshot.datasets(), catalog::chartPlugins,
                NativeMaterialSelection.inEditorLocale(name -> catalog.namedMaterial(request.resourceId(),initial.canvasType(),name)),
                (resource, component) -> componentReuse.resolve(request.resourceId(), initial.canvasType(), resource, component));
        var validator = new VisualizationPlanValidator(snapshot.datasets(), initial);
        var components = items(initial.components(), 128);
        unique(components, io.dataease.api.ai.conversation.AiVisualizationDtos.Component::id);
        var data = new LinkedHashMap<String, Object>();
        data.put("action", action);
        if (!routeHint.isEmpty()) data.put("routeIntent", routeHint);
        if (selected.isEmpty() && !dashboardLayout)
            data.put("candidateScope", "从已授权的候选数据集和字段中选择最符合本次需求的一组，优先考虑画布已有的绑定。");
        data.put("canvasType", initial.canvasType());
        data.put("layout", choice(initial.layout(), LAYOUTS, "keep"));
        data.put("theme", choice(initial.theme(), Set.of("create", "add").contains(action) ? CREATION_THEMES : THEMES, "keep"));
        data.put("selection", Objects.toString(initial.targetId(), ""));
        var safeComponents = new ArrayList<Map<String, Object>>();
        var unresolved = new ArrayList<String>();
        var referencedFields = new HashMap<String, Set<String>>();
        var seriesNames = new HashMap<String, Set<String>>();
        for (var c : components) {
            NativeStructureEdits.validateLocalMembers(c);
            var info = new LinkedHashMap<String, Object>();
            info.put("id", key(c.id()));
            info.put("type", optional(c.type(), 64));
            info.put("locked", Boolean.TRUE.equals(c.locked()));
            // Unavailable bindings are only identified as unresolved; no client-supplied labels or field IDs escape.
            var source = snapshot.datasets().stream().filter(ds -> ds.id().equals(c.datasetId())).findFirst();
            var boundFields = items(c.fieldIds(), 64);
            if (source.isPresent() && source.get().fields().stream().map(Field::id).collect(
                    Collectors.toSet()).containsAll(boundFields)) {
                info.put("title", optional(c.title(), 100));
                if (initial.nativeEdit() != null) {
                    seriesNames.put(c.id(), source.get().fields().stream().filter(field -> boundFields.contains(field.id()))
                            .map(Field::name).filter(Objects::nonNull).collect(Collectors.toSet()));
                }
                if (!dashboardLayout) {
                    info.put("datasetId", c.datasetId());
                    info.put("fieldIds", boundFields);
                    var axes = NativeChartSpec.sourceAxes(c,source.get(),java.util.function.Function.identity());
                    if (!axes.isEmpty()) info.put("axes",axes);
                    if (c.hasFixedFilters() != null) info.put("hasFixedFilters",c.hasFixedFilters());
                    if ("add".equals(action) && Boolean.TRUE.equals(c.hasFixedFilters()) && !axes.isEmpty()) {
                        // The add context includes all referenced filter fields, never their values.
                        // Scope aliases are local to this layer, including on a new conversation.
                        var ref = "s" + (safeComponents.size() + 1);
                        if (additions.registerFilterSource(c.id(), ref, c.datasetId(), Set.copyOf(boundFields)))
                            info.put("filterSource", ref);
                    }
                    referencedFields.computeIfAbsent(c.datasetId(), ignored -> new HashSet<>()).addAll(boundFields);
                }
            } else if (initial.nativeEdit() != null && "rich-text".equals(c.type()) && boundFields.isEmpty()
                    && (c.datasetId() == null || c.datasetId().isBlank())) {
                // A static native text box has no query or dataset to authorize.
                seriesNames.put(c.id(), Set.of());
            } else if (c.datasetId() != null && !c.datasetId().isBlank() || !boundFields.isEmpty()) {
                info.remove("type");
                info.put("unavailable", true);
                unresolved.add(c.id());
            }
            if (!unresolved.contains(c.id())) {
                if (NativeStructureEdits.canDelete(c) && !info.containsKey("title")) info.put("title", optional(c.title(),100));
                if (c.top() != null && Double.isFinite(c.top()) && c.top() >= 0 && c.top() <= 1_000_000) info.put("top",c.top());
            }
            info.put("deletable", !unresolved.contains(c.id()) && NativeStructureEdits.canDelete(c));
            if (c.fontSize() != null && c.fontSize() > 0 && c.fontSize() <= 300) info.put("fontSize", c.fontSize());
            safeComponents.add(info);
        }
        if (initial.nativeEdit() != null) {
            if (VisualizationChartRevision.applies(initial)) {
                check(!unresolved.contains(initial.targetId()) && seriesNames.containsKey(initial.targetId()));
            }
            var templates = NativeSubjectTemplates.requested(initial) ? catalog.subjects() : List.<NativeSubjectTemplates.Subject>of();
            var slots = initial.nativeEdit().canvas();
            boolean supportsExternal = slots != null && slots.containsKey(NativeOuterParameters.PATH);
            if (supportsExternal) check(request.resourceId().matches("[1-9][0-9]{0,18}"));
            boolean readsExternal = initial.nativeReads() != null && initial.nativeReads().contains(NativeOuterParameters.READ);
            if (initial.plan() != null && initial.plan().changes() != null)
                readsExternal |= initial.plan().changes().stream().anyMatch(c -> c.values() != null && c.values().containsKey(NativeOuterParameters.PATH));
            Map<String,Object> external = Map.of();
            if (supportsExternal && readsExternal) {
                var boundSources = components.stream().filter(c -> !unresolved.contains(c.id())).map(io.dataease.api.ai.conversation.AiVisualizationDtos.Component::datasetId)
                        .filter(Objects::nonNull).collect(Collectors.toSet());
                var visibleSources = snapshot.datasets().stream().filter(d -> boundSources.contains(d.id())).toList();
                external = catalog.outerParams(VisualizationCatalog.id(request.resourceId()),visibleSources);
            }
            var edit = new NativeVisualEdit(initial, unresolved, seriesNames, modelDatasets, templates,
                    NativeCanvasTargets.requested(initial) ? catalog.canvasTargets() : new NativeCanvasTargets(List.of()), request.resourceId(), external, additions);
            edit.materialSelector = NativeMaterialSelection.inEditorLocale(name -> catalog.namedMaterial(request.resourceId(), initial.canvasType(), name));
            if ("style".equals(edit.specialist()) || initial.nativeReads() != null && initial.nativeReads().stream()
                    .anyMatch(read -> "componentData".equals(read.scope()) && "background".equals(read.section()))) {
                var theme = initial.nativeEdit().canvas().get("/dashboard/themeColor");
                edit.pictureChoices = catalog.editorPictures(request.resourceId(), initial,
                        "dark".equals(theme) || theme == null && "dataV".equals(initial.canvasType()));
            }
            edit.describeJumpSource = id -> jumps.describe(VisualizationCatalog.id(request.resourceId()), id);
            if (initial.nativeReads() != null) for (var read : initial.nativeReads()) {
                if (NativeCanvasTargets.GROUP.equals(read.section()) && "canvasViewInfo".equals(read.scope())
                        && read.id() != null && seriesNames.containsKey(read.id()) && !edit.jumpSources.containsKey(read.id())) {
                    edit.jumpSources.put(read.id(), edit.describeJumpSource.apply(read.id()));
                }
            }
            var metadata = new LinkedHashMap<>(edit.context());
            if (edit.interactionSpecialist() && !edit.jumpSources.isEmpty())
                metadata.put("jumpDestinations", jumps.destinations(edit.targets, initial.purpose()));
            if (!routeHint.isEmpty()) metadata.put("routeIntent", routeHint);
            String input = json(metadata);
            if (input.length() > 160_000) throw AiErrors.error("input_limit");
            var state = new Draft(initial, destination, snapshot, Map.of(), List.copyOf(unresolved));
            String revision = AiPromptFingerprint.of(new Prompt(json(List.of(destination, snapshot))));
            String instructions = VisualizationChartRevision.applies(initial) ? CHART_REVISION
                    : EDIT_INSTRUCTIONS.getOrDefault(edit.specialist(), NATIVE_EDIT);
            if (initial.route() != null && initial.route().taskPlan() != null) {
                if (edit.interactionSpecialist()) instructions = batchInteractionInstruction(initial);
                if (VisualizationTaskPlanner.followUpStyle(initial))
                    instructions += "\n本步只给出样式目标。前一步已经完成的改名、类型或其他内容不影响样式判断。"
                            + "用 propose 逐项列出要求的样式目标值，即使当前值相同也照常列出，由编辑器核对。"
                            + "不能只返回 unchanged 或文字说明。";
                if ("compose".equals(edit.specialist())) {
                    instructions += "\n当前步骤只输出 " + VisualizationTaskPlanner.stepOperations(initial.route())
                            + " 对应的操作。新增图表将在下一步获得别名，本步不写联动、下钻或查询栏。";
                    if (VisualizationComposition.separateQueryStep(initial))
                        instructions += "\n本轮另有查询步骤。默认值和预选范围全部交给该步骤，不能替代图表固定条件。"
                                + "新图沿用原有口径时用 /bindings 中的 filterSource 指向同源原图，filters 写 []。"
                                + "若作者独立指定新的固定统计范围，在顶层 fixedFilterQuote 摘录原话，不能用默认值作为依据。";
                    if (VisualizationTaskPlanner.requested(initial, "style"))
                        instructions += "\n本轮另有样式步骤。本步只改标题文字 /title、图表类型和其他内容，"
                                + "不要读取或写入字号、颜色等样式，也不要为只涉及样式的图表输出 set。";
                }
                instructions += "\n本轮按同一个计划分工。只处理 routeIntent.specialist 负责的部分，以本步目录为准。"
                        + "仅在本步骤所需的关键信息缺失时提问，不因其他步骤的要求澄清或重复制作。";
            }
            return new Context(request.resourceId(), destination.name(), revision, instructions, null, false, null,
                    new Input(state, input, edit, additions));
        }
        if ("modify".equals(action)) {
            var target = validator.target();
            check(!unresolved.contains(target.id()) && !Boolean.TRUE.equals(target.locked()) && snapshot.datasets().stream().anyMatch(ds -> ds.id().equals(target.datasetId())));
        }
        data.put("components", safeComponents);
        boolean singleChart = compactChart(initial) && additions.canAddChart();
        if (singleChart) {
            data.put("nativeCharts", additions.singleChartTypes());
            if (additions.hasChart("rich-text")) data.put("plainTextAvailable", true);
        }
        if ("add".equals(action) && !singleChart) {
            var menu = additions.directory();
            if (!menu.isEmpty()) {
                data.put("addableComponents",menu);
                data.put("chartAxisGroups",additions.chartAxisGroups());
                if (additions.canAddChart()) {
                    boolean dark = "dark".equals(initial.theme())
                            || !"light".equals(initial.theme()) && "dataV".equals(initial.canvasType());
                    data.putAll(catalog.editorPictures(request.resourceId(), initial, dark));
                }
            }
        }
        if (dashboardLayout) {
            DashboardLayoutSuggestion.addContext(initial, data, unresolved);
            data.put("name", destination.name());
        } else if ("add".equals(action) && "dashboard".equals(initial.canvasType()) && initial.dashboardGrid() != null) {
            DashboardLayoutSuggestion.addGrid(initial, data, unresolved);
            if (singleChart) data.remove("dashboardGrid");
            else {
                var slots = DashboardChartSlots.slots(initial, unresolved);
                if (!slots.isEmpty()) data.put("availableChartSlots", slots);
            }
        } else {
            check(initial.dashboardGrid() == null);
        }
        var pendingChanges = initial.plan() == null ? null : initial.plan().changes();
        boolean pendingAdditions = "add".equals(action) && pendingChanges != null && !pendingChanges.isEmpty()
                && pendingChanges.size() <= 384
                && pendingChanges.stream().allMatch(change -> change != null && structural(change.op()));
        if (initial.plan() != null && !inspecting && !pendingAdditions) {
            // A previous whole-page proposal can supply context even when the active task is modifying one chart.
            var page = new Open("create", initial.canvasType(), selected, null, initial.draftRevision(), null, null, List.of(), null);
            data.put("previousPlan", new VisualizationPlanValidator(snapshot.datasets(), page).validate(initial.plan(), false));
        }
        var aliases = new LinkedHashMap<String, String>();
        var compact = new ArrayList<Map<String, Object>>();
        var datasetTokens = new HashMap<String, String>();
        int datasetNumber = 0;
        for (var ds : modelDatasets) {
            if (inspecting && !referencedFields.containsKey(ds.id())) continue;
            String token = "D" + (++datasetNumber);
            aliases.put(token, ds.id());
            datasetTokens.put(ds.id(), token);
            var fields = new ArrayList<Map<String, Object>>();
            int fieldNumber = 0;
            for (var field : ds.fields()) {
                if (inspecting && !referencedFields.get(ds.id()).contains(field.id())) continue;
                String fieldToken = token + "F" + (++fieldNumber);
                aliases.put(fieldToken, field.id());
                var visible = new LinkedHashMap<String, Object>();
                visible.put("id", fieldToken);
                visible.put("name", field.name());
                visible.put("type", field.deType());
                if (field.deType() == 1 && field.type() != null) {
                    String storage = field.type().toUpperCase(Locale.ROOT);
                    if (storage.startsWith("DATETIME") || storage.startsWith("TIMESTAMP"))
                        visible.put("timeOfDay", true);
                }
                visible.put("role", field.groupType());
                if (field.agg()) visible.put("aggregated", true);
                if (field.percentPoints() != null) visible.put("percentPoints", field.percentPoints());
                if ("-1".equals(field.id())) visible.put("recordCount", true);
                if (!field.description().isEmpty()) visible.put("description", field.description());
                if (!field.semantic().isEmpty()) visible.put("confirmedMeaning", field.semantic());
                fields.add(visible);
            }
            compact.add(Map.of("id", token, "name", ds.name(), "fields", fields));
        }
        // Previous plans and component summaries use native IDs; rewrite these for this request's catalog.
        var state = new Draft(initial, destination, snapshot, Map.copyOf(aliases), List.copyOf(unresolved));
        ObjectNode authorData = JSON.valueToTree(data);
        if ("create".equals(action)) {
            CreationPlanRevision.describeChartTypes(authorData, initial.plan());
            // A blank editor has no prior composition to preserve. The wire defaults
            // are not author preferences and must not override the visual brief.
            if (initial.plan() == null) {
                if ("keep".equals(authorData.path("layout").asText())) authorData.remove("layout");
                if ("keep".equals(authorData.path("theme").asText())) authorData.remove("theme");
            }
        }
        encode(authorData, aliases);
        if (CreationBrief.initial(initial)) {
            if (initial.creative() != null) authorData.set("creative", CreationGuidance.creative(initial, aliases, JSON));
            var preferences = new LinkedHashMap<String, Object>();
            IllustrationDirection.describe(preferences, initial.illustration());
            if (!preferences.isEmpty()) authorData.set("stylePreferences", JSON.valueToTree(preferences));
            if (initial.creationFrame() != null) authorData.set("frame", JSON.valueToTree(initial.creationFrame()));
        }
        if (!dashboardLayout) authorData.set("datasets", JSON.valueToTree(compact));
        // The catalog is ordered by native ID for revision checks. Preserve the author's
        // selection order independently, so references to the first or second dataset work.
        if (!selected.isEmpty() && Set.of("create", "add").contains(action)) {
            var tokens = selected.stream().distinct().map(datasetTokens::get).toList();
            if (tokens.stream().anyMatch(Objects::isNull)) throw AiErrors.error("scope_changed");
            authorData.set("selectedDatasetIds", JSON.valueToTree(tokens));
        }
        if ("add".equals(action) && !singleChart) {
            var reverse = new HashMap<String,String>();
            aliases.forEach((alias,id)->reverse.put(id,alias));
            var options = new NativeFilterSuggestions(initial,snapshot.datasets(),unresolved).modelDirectory(reverse::get,reverse::get);
            if (!options.isEmpty()) authorData.set("filterCandidates",JSON.valueToTree(options));
        }
        if (pendingAdditions) {
            validateStructure(state,pendingChanges);
            var reverse = new HashMap<String,String>();
            aliases.forEach((alias,id) -> reverse.put(id,alias));
            var previous = pendingChanges.stream().map(change -> NativeChartBindings.ADD_QUERY.equals(change.op())
                    ? queryChange(state,change,true) : !addition(change.op()) ? change
                    : additions.forModel(change,reverse::get,reverse::get)).toList();
            if (previous.size() == 1 && addition(previous.getFirst().op())) {
                String key = NativeChartBindings.ADD_QUERY.equals(previous.getFirst().op()) ? "previousAddQuery" : "previousAddComponent";
                authorData.set(key, JSON.valueToTree(previous.getFirst()));
            } else {
                authorData.set("previousAdditions", JSON.valueToTree(previous));
            }
        }
        String input = json(authorData);
        if (input.length() > 160_000) throw AiErrors.error("input_limit");
        String revision = AiPromptFingerprint.of(new Prompt(json(List.of(destination, snapshot))));
        String operation = switch (action) {
            case "add" -> Boolean.TRUE.equals(routeHint.get("rearrange"))
                    ? "本轮执行批量编辑的内容步骤。用 changes 完整描述作者要求的增删或替换，图表绑定真实可用的数据集与字段，每个新增项的 /placement 取 auto。布局助手将用同一批组件的最终目录处理排布。"
                    : "本轮任务是添加作者要求的组件。仅在添加基础图表且作者没有指定位置、尺寸或布局时使用单图 Plan。"
                    + "如果上下文提供 dashboardGrid，且作者要求放置或调整布局，用 addComponent 返回核实过的图表绑定，并在 /placement 中填写网格坐标与尺寸。其他组件需要移动时，一并写进同一个 changes 数组。"
                    + "添加交互式过滤或查询组件时，按上文的 addQuery 结构返回。"
                    + "普通查询组件可用 /conditions=[] 让编辑器自动匹配合适的字段和目标图表。添加其他原生组件时，"
                    + "从 addableComponents 中选择完全匹配的条目。用同一个 changes 数组描述多个操作。若还要删除允许删除的现有组件，保留待添加项，并为该批次中的每个新增项指定 /placement。";
            case "modify" -> "本轮任务是修改选中的图表。只返回一张图表，key 使用该组件的 ID。"
                    + "沿用该图表当前的数据集，不生成查询组件或页面修改，不设置 fontSize。";
            case "layout" -> "本轮只调整布局，不生成图表或查询组件。";
            case "check" -> "本轮只检查页面，按本轮回答语言给出建议，省略图表和查询组件。";
            default -> "本轮任务是创建新页面。";
        };
        String instructions = "create".equals(action) ? CREATE_CONTENT
                : singleChart ? ADD_CHART : dashboardLayout ? DASHBOARD_LAYOUT : INSTRUCTIONS + "\n" + operation;
        if (ScreenReportCompiler.supported(initial) && !CreationBrief.referenceCharts(initial))
            instructions = LANDSCAPE_CONTENT;
        if (CreationBrief.initial(initial)) instructions += "\n\n" + CreationBrief.CONTENT;
        if (CreationBrief.placed(initial)) instructions += "\n\n" + CreationBrief.section("参考编排");
        if ("add".equals(action) && additions.hasFilterSources())
            instructions += "\n组件目录中的 filterSource 是编辑器可直接复用的固定筛选，条件值保留在本地。"
                    + "同源原图都有固定范围且作者未要求改变时，优先沿用最相关图。按标题、轴与数据集匹配，不猜条件。"
                    + "此时标准图也用 changes 中的 addComponent，/component 为 UserView，写 /innerType、/name，"
                    + "在 /bindings 提供同源 datasetId、axes、dimensions、metrics、filters:[] 和该图的 filterSource（例如 s1）。"
                    + "不复制临时查询、联动或下钻。仅作者明确要求解除限制时，原生绑定的 filterSource 填 allRows，并在同一 /bindings 的 allRowsQuote 逐字引用原话。"
                    + "另设明确条件写 filters，省略 filterSource。";
        instructions += VisualizationDataAgent.instruction(initial);
        return new Context(request.resourceId(), destination.name(), revision, instructions, null, false, null,
                new Input(state, input, null, additions));
    }

    private record Input(Draft draft, String metadata, NativeVisualEdit nativeEdit, NativeComponentAdditions additions, String dialogue,
                         List<VisualizationCatalog.Snapshot> dialogueScopes, Plan selectedDraft, Plan pending, Proof chartOrigin,
                         IllustrationAgent.Previous previousArt, VisualizationMemory memory) implements SceneState {
        Input(Draft draft, String metadata, NativeVisualEdit nativeEdit, NativeComponentAdditions additions) {
            this(draft, metadata, nativeEdit, additions, null, List.of(), null, null, null, null, VisualizationMemory.EMPTY);
        }
    }

    public record CompletedTurn(Context source, String request, Plan answer, DialogueTurn reference,
                                boolean applied, CreationAnalysis report) {
        public CompletedTurn(Context source, String request, Plan answer, DialogueTurn reference) {
            this(source, request, answer, reference, false, null);
        }
    }

    /** Only the bounded author-visible exchange and the authorization dependencies survive projection. */
    public Context withDialogue(Context current, List<CompletedTurn> history) {
        var input = (Input) current.sceneState();
        if ("arrange".equals(input.draft().opening().action())) return arrangementDialogue(current, input, history);
        Plan selected = null;
        Proof chartOrigin = null;
        if (input.draft().opening().filterChoice() != null || input.draft().opening().chartChoice() != null) {
            if (history.isEmpty()) throw AiErrors.error("scope_changed");
            var previous = history.getLast();
            if (input.draft().opening().chartChoice() == null) {
                selected = selectedFilter(current, input, previous);
            } else {
                var source = (Input) previous.source().sceneState();
                chartOrigin = source.chartOrigin() == null ? previous.reference().proof() : source.chartOrigin();
                try {
                    selected = selectedChart(current, input, history, chartOrigin);
                } catch (InvalidAnswer staleBinding) {
                    // A manual choice is not a new model turn. A stale proposal
                    // cannot be repaired by retrying the same opening request.
                    throw AiErrors.error("scope_changed");
                }
            }
        }
        boolean carriesChoice = VisualizationChartRevision.lastRevision(input.draft().opening().plan()) != null;
        boolean revisingPage = CreationPlanRevision.inEditor(input.draft().opening()) && input.draft().opening().plan() != null;
        if ((carriesChoice || revisingPage) && history.isEmpty()) throw AiErrors.error("scope_changed");
        if (history.isEmpty()) return current;
        Plan pending = null;
        var exchanges = new ArrayDeque<Map<String, Object>>();
        var scopes = new LinkedHashSet<VisualizationCatalog.Snapshot>();
        IllustrationAgent.Previous previousArt = null;
        VisualizationMemory memory = VisualizationMemory.EMPTY;
        int size = 2; // surrounding JSON array
        for (var item : history.reversed()) {
            Input source = (Input) item.source().sceneState();
            if ("check".equals(input.draft.opening().action()) && (!"check".equals(source.draft.opening().action())
                    || !Objects.equals(input.draft.opening().draftRevision(), source.draft.opening().draftRevision()))) continue;
            if (!current.resourceId().equals(item.source().resourceId())
                    || !input.draft.opening().canvasType().equals(source.draft.opening().canvasType())) continue;
            // A delivered reply may mention evidence inherited from earlier turns. Carry their
            // authorization dependencies (never their prompts), including after the old receipt is released.
            var requiredScopes = new LinkedHashSet<>(source.dialogueScopes());
            requiredScopes.add(source.draft.snapshot());
            requiredScopes.remove(input.draft.snapshot());
            requiredScopes.removeAll(scopes);
            if (scopes.size() + requiredScopes.size() > 8) continue;
            var summary = VisualizationDialogue.summarize(source.draft.opening(), source.draft.snapshot().datasets(),
                    source.draft.aliases(), source.draft.unresolved(), source.nativeEdit(), input.draft.opening(),
                    input.draft.unresolved(), input.nativeEdit(), item.request(), item.answer(), item.reference());
            if (summary.isEmpty()) continue;
            int required = json(summary).length() + (exchanges.isEmpty() ? 0 : 1);
            if (size + required > 8192 && exchanges.isEmpty()) {
                summary = VisualizationDialogue.essential(summary);
                required = json(summary).length();
            }
            if (size + required > 8192) break;
            if (previousArt == null && "illustrate".equals(input.draft().opening().action())
                    && item.reference().illustrationChoice() != null) {
                var offer = item.answer().illustrationFor(item.reference().illustrationBackdrop());
                if (offer != null) previousArt = new IllustrationAgent.Previous(offer, item.reference().illustrationChoice());
            }
            if ("pending".equals(item.reference().state()) && item.answer().equals(input.draft.opening().plan())) {
                if (revisingPage && (!CreationPlanRevision.inEditor(source.draft().opening())
                        || !input.draft().destination().equals(source.draft().destination())
                        || !input.draft().opening().draftRevision().equals(source.draft().opening().draftRevision()))) {
                    throw AiErrors.error("scope_changed");
                }
                if (input.additions() != null) input.additions().retainMedia(item.answer().changes());
                if (carriesChoice) {
                    if (!Objects.equals(input.draft().opening().draftRevision(), source.draft().opening().draftRevision())
                            || !VisualizationChartRevision.applies(input.draft().opening())
                            || !VisualizationChartRevision.applies(source.draft().opening())
                            || !Objects.equals(input.draft().opening().targetId(), source.draft().opening().targetId())) {
                        throw AiErrors.error("scope_changed");
                    }
                }
                pending = item.answer();
            }
            var currentDraft = input.draft();
            // The editor clears its picker after apply. Only a still-current, checked
            // snapshot may bridge this reset. Explicitly changing selections breaks continuity.
            var selectedNow = items(currentDraft.opening().datasetIds(), 128);
            var oldSelection = items(source.draft().opening().datasetIds(), 128);
            boolean pickerReset = selectedNow.isEmpty() && item.applied() && "applied".equals(item.reference().state())
                    && Boolean.TRUE.equals(item.reference().currentSnapshot());
            if (memory == VisualizationMemory.EMPTY && currentDraft.destination().equals(source.draft().destination())
                    && (selectedNow.equals(oldSelection) || pickerReset)) {
                boolean samePending = pending == item.answer() && Objects.equals(currentDraft.opening().draftRevision(),
                        source.draft().opening().draftRevision());
                memory = VisualizationMemory.from(currentDraft.opening(), currentDraft.snapshot(), currentDraft.aliases(),
                        source.draft().snapshot(), item, samePending);
                if (memory != VisualizationMemory.EMPTY)
                    currentDraft.rowPolicies().putAll(source.draft().rowPolicies());
            }
            exchanges.addFirst(summary);
            size += required;
            scopes.addAll(requiredScopes);
        }
        if (input.draft().opening().chartChoice() != null) {
            // Each adjusted chart already carries its original receipt's authorization dependencies.
            var source = (Input) history.getLast().source().sceneState();
            scopes.add(source.draft().snapshot());
            scopes.addAll(source.dialogueScopes());
            scopes.remove(input.draft().snapshot());
            if (scopes.size() > 8) throw AiErrors.error("scope_changed");
        }
        if ((carriesChoice || revisingPage) && pending == null) throw AiErrors.error("scope_changed");
        if (exchanges.isEmpty() && selected==null) return current;
        String instruction = current.instruction();
        String metadata = input.metadata();
        if (memory != VisualizationMemory.EMPTY) {
            var scoped = answerObject(metadata);
            scoped.set("verifiedScope", JSON.valueToTree(memory.hints()));
            metadata = json(scoped);
            instruction += "\nverifiedScope 是当前预览或已应用页面仍可用的同源口径。"
                    + "作者延续该口径时复用对应聚合和时间。要沿用其中的共同固定条件时，在 charts 同级写 inheritScope:[\"D1\"]。"
                    + "仅列本次有图且 filters 非空的来源，不重写旧条件。新增条件照常写到图内。"
                    + "修改或清空口径、新问题、来源不一致时省略继承，按当前要求重新绑定。";
        }
        return new Context(current.resourceId(), current.resourceName(), current.revision(), instruction,
                current.selectedTables(), current.isCross(), current.editorResource(),
                new Input(input.draft(), metadata, input.nativeEdit(), input.additions(), json(exchanges),
                        List.copyOf(scopes), selected, pending, chartOrigin, previousArt, memory));
    }

    static String batchInteractionInstruction(Open opening) {
        String instruction = BATCH_INTERACTIONS;
        if (VisualizationTaskPlanner.requested(opening, "drill")) instruction += "\n\n" + BATCH_DRILL;
        if (VisualizationTaskPlanner.requested(opening, "link")) instruction += "\n\n" + BATCH_LINK;
        return instruction;
    }

    // Follow-ups can have a different baseline. Advertise only the options verified for this draft.
    static String arrangementInstruction(Open opening, Map<String, Object> geometry) {
        if (Boolean.TRUE.equals(opening.presetOnly())) return ARRANGEMENT_PRESET;
        String instruction = ARRANGEMENT + "\n\n" + ("dashboard".equals(opening.canvasType()) ? DASHBOARD_GEOMETRY : SCREEN_GEOMETRY);
        if (Boolean.TRUE.equals(geometry.get("autoRowWidthsAllowed"))) instruction += "\n\n" + SCREEN_ROW_WIDTHS;
        if ("dataV".equals(opening.canvasType()))
            instruction += "\n带 insideFrame 的图表、插图位于原富文本面板内，同步移动，保留顶部标题和四周间距。"
                    + "reportRole 的 head 是页头，card 是指标。新增查询栏优先放在指标与分析区之间。";
        if (geometry.containsKey("batchCandidate")) instruction += "\n\n" + BATCH_GEOMETRY;
        if (geometry.containsKey("referencePlacements"))
            instruction += "\nreferencePlacements 已通过几何校验，列出相对当前位置需要变动的项。"
                    + "先以该数组为 placements，再满足作者指定的行列、尺寸和关系，未列的组件仍占据原位。"
                    + "若只要求重排且参考符合要求，完整复制该数组。返回 propose 和实际坐标，不能用 batchCandidate。";
        if (Boolean.TRUE.equals(geometry.get("fillAnalysisRowsAllowed")))
            instruction += "\n自行给出 placements 时先核对相邻分析行。主图旁的多列图要对齐底边，末行少一张时让剩下的图横跨空列。"
                    + "如果分析图宽度可自由调整、没有叠放且 constraints 为空，在 propose 顶层加 \"fillAnalysisRows\":true，"
                    + "允许将已提交的分析图横向扩展至相邻行的空格边界，同排等宽图共同分配空位。"
                    + "仅指定查询栏的位置也用 true。作者要求固定图宽、列位置或留白时用 false。";
        if (opening.route() != null && opening.route().taskPlan() != null) {
            instruction += "\n当前为复合任务的排版步骤。内容、条件和交互由其他步骤负责，"
                    + "只说明本步实际几何，不声称其他功能未实现，也不要索要其他步骤已经拿到的字段。";
        }
        return instruction;
    }

    private Context arrangementDialogue(Context current, Input input, List<CompletedTurn> history) {
        var opening = input.draft().opening();
        Plan pending = null;
        var exchanges = new ArrayDeque<Map<String, String>>();
        for (var turn : history.reversed()) {
            var source = ((Input) turn.source().sceneState()).draft().opening();
            if (!"arrange".equals(source.action()) || !current.resourceId().equals(turn.source().resourceId())
                    || !input.draft().destination().equals(((Input) turn.source().sceneState()).draft().destination())
                    || !opening.canvasType().equals(source.canvasType())
                    || !Objects.equals(opening.draftRevision(), source.draftRevision())
                    || !Objects.equals(opening.components(), source.components())
                    || !Objects.equals(opening.dashboardGrid(), source.dashboardGrid())
                    || !Objects.equals(opening.nativeEdit(), source.nativeEdit())) continue;
            if ("pending".equals(turn.reference().state()) && turn.answer().equals(opening.plan())) pending = turn.answer();
            String question = Objects.toString(turn.request(), "");
            exchanges.addFirst(Map.of("state", turn.reference().state(), "request",
                    question.substring(0, Math.min(question.length(), 768))));
        }
        if (opening.plan() != null && pending == null) throw AiErrors.error("scope_changed");
        if (exchanges.isEmpty()) return current;
        var geometry = new VisualizationArrangement(opening).context(pending);
        return new Context(current.resourceId(), current.resourceName(), current.revision(),
                arrangementInstruction(opening, geometry), null, false, null,
                new Input(input.draft(), json(geometry), null, null, json(exchanges), List.of(), null, pending, null, null, VisualizationMemory.EMPTY));
    }

    private Plan selectedChart(Context current, Input input, List<CompletedTurn> history, Proof origin) {
        var draft = input.draft();
        var open = draft.opening();
        var previous = history.getLast();
        if (!open.chartChoice().proof().equals(previous.reference().proof())) throw AiErrors.error("scope_changed");
        requireChartScope(current, draft, previous);
        Plan typeReference = null;
        boolean modifying = VisualizationChartRevision.applies(open);
        if (modifying ? VisualizationChartRevision.requiresReference(open, previous.answer())
                : VisualizationChartSelection.requiresTypeReference(open.chartChoice().type(), previous.answer())) {
            // A return-to-type request can refer only to the actual first receipt of this proposal.
            // Missing, expired or unrelated receipts cannot silently become a new type permission.
            if (open.dialogue().size() != 2 || history.size() != 2
                    || !origin.equals(history.getFirst().reference().proof())
                    || !origin.equals(open.dialogue().getFirst().proof()) || origin.equals(previous.reference().proof())) {
                throw AiErrors.error("scope_changed");
            }
            requireChartScope(current, draft, history.getFirst());
            typeReference = history.getFirst().answer();
        }
        var plan = modifying
                ? VisualizationChartRevision.adjust(open, previous.answer(), typeReference, input.additions(), draft.snapshot().datasets())
                : VisualizationChartSelection.adjust(open, previous.answer(), typeReference, input.additions(), draft.snapshot().datasets());
        if (plan.changes() != null) {
            if (input.nativeEdit() != null) input.nativeEdit().validateChanges(plan.changes());
            else validateStructure(draft, plan.changes());
        }
        return plan;
    }

    private static void requireChartScope(Context current, Draft draft, CompletedTurn previous) {
        var prior = ((Input) previous.source().sceneState()).draft();
        var open = draft.opening();
        var old = prior.opening();
        if (!"previous".equals(previous.reference().state())
                || !current.resourceId().equals(previous.source().resourceId()) || !draft.destination().equals(prior.destination())
                || !open.action().equals(old.action()) || !open.canvasType().equals(old.canvasType())
                || open.draftRevision() == null || !open.draftRevision().equals(old.draftRevision())
                || !Objects.equals(open.targetId(), old.targetId()) || !Objects.equals(open.components(), old.components())
                || !Objects.equals(open.dashboardGrid(), old.dashboardGrid()) || !Objects.equals(open.addableComponents(), old.addableComponents())
                || !Objects.equals(open.nativeEdit(), old.nativeEdit())) throw AiErrors.error("scope_changed");
    }

    private Plan selectedFilter(Context current, Input input, CompletedTurn previous) {
        var old = ((Input)previous.source().sceneState()).draft();
        var scope = input.draft();
        var open = scope.opening();
        var selection = open.filterChoice();
        if (!selection.proof().equals(previous.reference().proof())
                || !current.resourceId().equals(previous.source().resourceId()) || !scope.destination().equals(old.destination())
                || !open.action().equals(old.opening().action()) || !open.canvasType().equals(old.opening().canvasType())) {
            throw AiErrors.error("scope_changed");
        }
        if (selection.componentId() != null) {
            if (!"applied".equals(previous.reference().state())) throw AiErrors.error("scope_changed");
            var update = AppliedFilterSelection.resolve(previous.answer(), old.opening(), open, filters(scope));
            AppliedFilterSelection.validate(update, open, scope.unresolved(), scope.snapshot().datasets());
            return update;
        }
        if (!"previous".equals(previous.reference().state())
                || open.draftRevision()==null || !open.draftRevision().equals(old.opening().draftRevision())
                || !Objects.equals(open.components(),old.opening().components())
                || !Objects.equals(open.dashboardGrid(),old.opening().dashboardGrid())) throw AiErrors.error("scope_changed");
        var result = filters(scope).selected(previous.answer(),selection);
        if (input.nativeEdit()!=null) input.nativeEdit().validateChanges(result.changes());
        else {
            validateStructure(scope, result.changes());
            for (var change : result.changes()) {
                if (NativeChartBindings.ADD_QUERY.equals(change.op())) queryChange(scope, change, true);
            }
        }
        verifyComponentSources(current,result);
        return deletionLayout(input, result, previous.answer());
    }

    /** Only an implicit placement of newly added items can finish without a remote layout answer. */
    public Optional<AiConversationDtos.Result> recoverPlacement(Context context, String editorId, String draftVersion) {
        var input = (Input) context.sceneState();
        var open = input.draft().opening();
        if (!"arrange".equals(open.action()) || input.pending() != null) return Optional.empty();
        return new VisualizationArrangement(open).recoveryPlan(context.resourceName())
                .map(plan -> response(context, plan, editorId, draftVersion));
    }

    static DataReview checkChartIntent(Context context, String question, AiConversationDtos.Result original) {
        if (context == null || !(context.sceneState() instanceof Input input) || original.visualization() == null)
            return null;
        var draft = input.draft();
        if ("route".equals(draft.opening().action()))
            return VisualizationIntentReview.checkAddition(question, original, draft.opening(), draft.unresolved());
        // Native additions that inherit a verified filter have no portable
        // chart in bindings. Check their reading order separately.
        var page = original.visualization();
        if (page.changes() == null) return null;
        boolean edit = VisualizationChartRevision.applies(draft.opening()) && input.nativeEdit() != null;
        if (!edit && !standaloneAddition(draft.opening())) return null;
        var chart = edit ? input.nativeEdit().orderReview(page)
                : ChartOrderReview.forPlan(page, draft.snapshot().datasets());
        if (chart == null) return null;
        return new DataReview(ChartOrderReview.INSTRUCTION, json(Map.of("request", question, "chart", chart)), answer -> {
            var verdict = VisualizationIntentReview.verdict(answer);
            if (verdict == null || verdict.size() != 1) return original;
            var checked = edit ? input.nativeEdit().reviewedOrder(page, verdict.get("reading"), question)
                    : chart.apply(page, verdict.get("reading"), question, input.additions());
            return original.withAnalysis(checked, original.analysis());
        });
    }

    static boolean routingEmptyCanvas(Context context) {
        if (context == null || !(context.sceneState() instanceof Input input)) return false;
        var open = input.draft().opening();
        return "route".equals(open.action()) && open.routeContext() != null
                && open.routeContext().layers().size() == 1 && items(open.components(), 128).isEmpty();
    }

    public boolean hasSelectedDraft(Context context) { return ((Input)context.sceneState()).selectedDraft()!=null; }

    private static NativeFilterSuggestions filters(Draft draft) {
        return new NativeFilterSuggestions(draft.opening(),draft.snapshot().datasets(),draft.unresolved());
    }

    public AiConversationDtos.Result confirmReferenceYears(Context context, AiConversationDtos.Result result,
                                                            long deadline, Runnable active) {
        if (exploration == null || !CreationLayoutAgent.eligible(result.visualization())) return result;
        var draft = ((Input) context.sceneState()).draft();
        var open = draft.opening();
        if (!"create".equals(open.action()) || open.plan() != null) return result;
        var datasets = draft.snapshot().datasets();
        var page = exploration.confirmDays(result.visualization(), datasets, draft.rowPolicies(), deadline, active);
        if (CreationBrief.placed(open))
            page = exploration.confirmYears(page, datasets, draft.aliases(), draft.rowPolicies(), deadline, active);
        if (page == result.visualization()) return result;
        // The model supplied only a symbolic scope. The date now comes from
        // the authorised native query, as it does for a confirmed annual filter.
        // Validate the final bindings without discarding the design or report.
        var checked = new VisualizationPlanValidator(datasets, open).validate(page, true);
        return result.withAnalysis(page.withContent(checked.charts(), checked.queries()), result.analysis());
    }

    AiConversationDtos.Result compactRevision(Context context, AiConversationDtos.Result result, String answer) {
        return compactRevision(context, result, answer, false, null);
    }

    AiConversationDtos.Result compactRevision(Context context, AiConversationDtos.Result result, String answer,
                                               boolean initialProposal, Analysis analysis) {
        var input = (Input) context.sceneState();
        var open = input.draft().opening();
        // Template slots are capacities. Remove wholly subsumed filler on the
        // first pass too, so a rewrite cannot discard verified comparison views.
        var plan = result.visualization();
        boolean normalized = false;
        if (analysis != null && !analysis.singleChart && CreationBrief.initial(open)
                && input.pending() == null && !CreationBrief.placed(open) && CreationLayoutAgent.eligible(plan)) {
            var proposal = answerObject(answer);
            var revised = plan.queries().isEmpty() ? plan
                    : CreationYear.omitEmptyChoice(plan, analysis.findings, proposal);
            if (open.creative() != null && Boolean.TRUE.equals(open.creative().automatic())
                    && open.creative().reference() == null && !proposal.has("filterScopeQuote")
                    && open.filterChoice() == null && open.chartChoice() == null)
                revised = CreationContentReview.completeAutomaticTargets(revised, analysis.findings);
            if (!proposal.has("filterScopeQuote") && !proposal.has("repeatQuote") && analysis.intent.chartScope() == null)
                revised = ReferenceYearScope.retainSharedYear(revised, analysis.findings, open.purpose());
            if (proposal.hasNonNull("screen") && !proposal.has("repeatQuote")
                    && !proposal.path("screen").has("repeatQuote") && !proposal.has("filterScopeQuote")
                    && analysis.intent.chartScope() == null && (open.dialogue() == null || open.dialogue().isEmpty()))
                revised = ScreenMetricAllocation.compactSnapshotPlots(revised, analysis.findings);
            if (analysis.intent.chartScope() == null && !proposal.hasNonNull("screen")
                    && !proposal.has("repeatQuote") && !CreationBrief.nativeTemplate(open)
                    && CreationLayoutAgent.requirements(proposal.path("authorRows"), open.purpose(), plan).isEmpty()) {
                revised = ReferenceMetricCards.snapshotValues(revised, analysis.findings);
                if (!proposal.has("filterScopeQuote"))
                    revised = StageMeasure.omitRedundantTrends(revised, analysis.findings);
            }
            revised = StageMeasure.review(revised, analysis.findings);
            if (revised != plan) {
                normalized = true;
                // Recheck every changed binding without losing report decoration.
                var checked = new VisualizationPlanValidator(input.draft().snapshot().datasets(), open)
                        .validate(revised, false);
                plan = revised.withContent(checked.charts(), checked.queries());
                result = result.withAnalysis(plan, result.analysis());
            }
        }
        // Automatic changes can expose duplicated indicators or stage plots.
        if (initialProposal && !normalized && !CreationBrief.placed(open)) return result;
        if (!"create".equals(open.action()) || open.plan() != null || input.pending() != null
                || !CreationLayoutAgent.eligible(plan) || plan.design() != null || plan.charts().size() < 2) return result;
        if (CreationBrief.placed(open) && analysis != null && !analysis.singleChart
                && (open.dialogue() == null || open.dialogue().isEmpty())) {
            var scoped = ReferenceYearScope.retain(plan, analysis.findings, open.purpose());
            if (scoped != plan) {
                plan = new VisualizationPlanValidator(input.draft().snapshot().datasets(), open).validate(scoped, false);
                result = result.withAnalysis(plan, result.analysis());
            }
        }
        var content = answerObject(answer);
        if (content.has("repeatQuote") || content.hasNonNull("screen")
                || (analysis != null && analysis.intent.chartScope() != null)) return result;
        // A layout suggestion from the model is not an author's placement constraint.
        // Use the same evidence check as the layout stage before protecting a fixed row.
        if (!CreationLayoutAgent.requirements(content.path("authorRows"), open.purpose(), plan).isEmpty()) return result;
        var reference = CreationBrief.placed(open) ? open.creative().reference() : null;
        var values = reference != null && analysis != null && !analysis.singleChart
                ? ReferenceMetricCards.singleRowValues(plan, analysis.findings, CreationBrief.nativeTemplate(open)) : plan;
        boolean fresh = analysis != null && !analysis.singleChart && (open.dialogue() == null || open.dialogue().isEmpty());
        if (fresh && reference != null && reference.features().contains("charts"))
            values = CreationValueReview.alignReferenceTrends(values, analysis.findings);
        var reduced = CreationValueReview.compact(values, reference);
        if (fresh) {
            var controls = analysis.intent.controls();
            if (controls != null && CreationBrief.nativeTemplate(open) && !content.has("filterScopeQuote")
                    && controls.redundant(open, reduced))
                reduced = reduced.withContent(reduced.charts(), List.of());
            reduced = ReferenceTables.complete(open, reduced, analysis.findings);
            if (CreationBrief.nativeTemplate(open))
                reduced = NativeTemplateContent.complete(open, reduced, analysis.findings);
        }
        if (reduced == plan) return result;
        var checked = new VisualizationPlanValidator(input.draft().snapshot().datasets(), open).validate(reduced, false);
        return result.withAnalysis(checked, result.analysis());
    }

    public void checkProposal(Context context, AiConversationDtos.Result result, String answer, int proposalNumber) {
        checkProposal(context, result, answer, proposalNumber, null, true);
    }

    void checkProposal(Context context, AiConversationDtos.Result result, String answer, int proposalNumber,
                       Analysis analysis, boolean reviewPresentation) {
        var input = (Input) context.sceneState();
        var open = input.draft().opening();
        var plan = result.visualization();
        // A selection reuses a verified draft and has no new model response to parse.
        if (open.filterChoice() != null || open.chartChoice() != null) return;
        boolean queryProposal = "create".equals(open.action()) || "add".equals(open.action())
                || open.route() != null && "filters".equals(open.route().specialist());
        // A fresh page has no historical scope to inherit. Re-check corrected drafts too:
        // an unrelated binding error can otherwise mask a query aimed at just one chart.
        boolean fresh = "create".equals(open.action()) && open.plan() == null
                && (open.dialogue() == null || open.dialogue().isEmpty());
        var evidence = queryProposal && plan != null ? VisualizationRepair.scopeEvidence(answerObject(answer)) : null;
        boolean bound = evidence != null && input.pending() == null && plan.questions().isEmpty()
                && (plan.charts() == null || plan.charts().stream().noneMatch(chart -> chart.questions() != null && !chart.questions().isEmpty()));
        // Diagnose ungrounded predicates before their downstream conflicts
        // with an otherwise valid page-wide selector.
        boolean revising = CreationPlanRevision.inEditor(open) && CreationLayoutAgent.eligible(input.pending());
        if ((fresh || revising) && evidence != null && plan.charts() != null && plan.questions().isEmpty())
            CreationContentReview.checkNewFilters(plan.charts(), open.purpose(), evidence.path("fixedFilterQuote").textValue(),
                    revising ? input.pending() : null, input.draft().snapshot().datasets(),
                    fresh && analysis != null ? analysis.findings : null);
        if (bound && "create".equals(open.action()) && open.plan() == null && plan.charts() != null && plan.queries() != null)
            CreationContentReview.checkScopes(plan);
        if (bound && fresh && analysis != null && plan.charts() != null && !evidence.has("filterScopeQuote"))
            CreationContentReview.checkDetailScope(plan.charts(), analysis.findings);
        if (bound && fresh && plan.charts() != null && plan.queries() != null)
            CreationYear.reviewSelectors(plan, input.draft().snapshot().datasets(),
                    analysis == null ? null : analysis.findings, evidence);
        if (bound && fresh && reviewPresentation && analysis != null && analysis.intent.controls() != null
                && plan.charts() != null && !plan.charts().isEmpty() && plan.queries() != null)
            analysis.intent.controls().review(plan, input.draft().aliases());
        var requested = analysis == null ? null : analysis.intent.chartScope();
        if (bound && fresh && reviewPresentation && requested != null && !evidence.has("screen")
                && plan.charts() != null && !plan.charts().isEmpty())
            requested.review(plan.charts());
        if (bound && fresh && evidence.has("screen") && plan.charts() != null)
            ScreenCoverageReview.requireComplete(plan, evidence.path("screen"), open.purpose(),
                    input.draft().snapshot().datasets(), input.draft().aliases());
        if ((proposalNumber == 1 || fresh) && bound
                && filters(input.draft()).restrictedNewQuery(plan, analysis == null ? null : analysis.findings)
                && !evidence.has("filterScopeQuote"))
            throw new InvalidAnswer("新增查询默认不预选值，覆盖所有同源可筛选图表。请移除自行添加的 defaults、relativeRange，补全遗漏的目标。已固定同字段单值的图不参与该条件。"
                    + "整页 queries 和原生条件都可用 \"targets\":\"all\"。字段不在图表轴上也能筛选，无须逐图列出。"
                    + "动态年度的首次完整年份由程序计算，defaults 置空即可，不能写入描述文字。"
                    + "若作者明确要求默认值或局部范围，请保留并在顶层用 filterScopeQuote 摘录依据。已确认的历史要求仍然有效。");
        if (input.nativeEdit() != null && evidence != null && open.route() != null && "filters".equals(open.route().specialist()))
            input.nativeEdit().checkFilterScope(plan.changes(), evidence.has("filterScopeQuote"), proposalNumber == 1);
        if ("create".equals(open.action()) && input.pending() == null && plan != null && plan.charts() != null)
            CreationContentReview.checkPeriods(plan.charts());
        // A corrected query or binding can be the first valid content proposal.
        // Give redundant charts the same review before permitting automatic compaction.
        if (proposalNumber == 2 && bound && fresh && plan.charts() != null && plan.charts().size() >= 2
                && !evidence.has("repeatQuote") && !evidence.has("screen") && !CreationBrief.placed(open)
                && !CreationValueReview.redundant(plan).isEmpty())
            CreationValueReview.suggest(plan);
        // Suggestions about optional content and previous choices only need one review.
        if (proposalNumber != 1) return;
        if ("arrange".equals(open.action()) && open.route() != null && open.route().taskPlan() != null
                && input.pending() == null && plan != null) {
            new VisualizationArrangement(open).reviewSpacing(decodeAnswer(answer, true).object(), plan);
        }
        // Older answers can omit the quote. Ask the router once to recheck the choice
        // against the author's words before interrupting an otherwise automatic turn.
        if ("route".equals(open.action()) && plan != null && plan.route() != null
                && "chooseFields".equals(plan.route().delivery()) && !answerObject(answer).has("selectionQuote"))
            throw new InvalidAnswer("作者未指定字段时自动匹配并允许事后换字段。"
                    + "明确要求自己选择才用 chooseFields，并用 selectionQuote 摘录自选原话。");
        if ("route".equals(open.action()) && plan != null && plan.route() != null
                && "specified".equals(plan.route().placementIntent()) && plan.route().taskPlan() != null
                && plan.route().taskPlan().operations().contains("add") && !answerObject(answer).has("placementQuote"))
            throw new InvalidAnswer("只有明确限定尺寸、位置、结构或叠放时才用 specified，并用 placementQuote 摘录原话。"
                    + "仅增加内容、筛选或自动排版时删除 placementIntent 和 placementQuote，保留完整 tasks。");
        if (!"create".equals(open.action()) || input.pending() != null) return;
        if (plan == null || plan.charts() == null || plan.charts().isEmpty()) return;
        if (bound && open.plan() == null) {
            if (plan.charts().size() >= 2)
                // Every fresh filter, including localized absolute dates, was individually verified above.
                CreationContentReview.check(plan, open.purpose(), fresh || evidence.has("fixedFilterQuote"),
                        evidence.has("repeatQuote") || evidence.path("screen").has("repeatQuote"));
            if (reviewPresentation && fresh && requested == null && !evidence.has("screen") && !evidence.has("repeatQuote"))
                ReferenceMetricCards.suggestOverview(open, plan, analysis == null ? null : analysis.findings);
            if (fresh && evidence.has("screen") && plan.charts().size() >= 2)
                ScreenMetricAllocation.reviewSections(plan, evidence.path("screen"),
                        input.draft().snapshot().datasets(), input.draft().aliases());
        }
        if (plan.charts().size() < 2) return;
        long pending = plan.charts().stream().filter(chart -> chart.questions() != null && !chart.questions().isEmpty()).count();
        if (!plan.questions().isEmpty()) {
            if (pending == 0)
                throw new InvalidAnswer("每张图已提供绑定。请复核作者用词、字段粒度和聚合。若已有依据可确定统计对象，"
                        + "使用对应字段与聚合，在标题或 basis 说明口径，去掉仅为确认的 questions。"
                        + "已有明确的比率、变化量或增速字段且仅展示、分组或按原值排名时，保留原数字、符号和单位。"
                        + "不必解释业务好坏或另行判断增长方向，不要为此提问。"
                        + (analysis != null && analysis.hasAnnualScope()
                        ? "已核实的年度卡片会自动选择统计期，首次用最新完整年时 defaults 留空，无需询问具体年号。"
                        : "")
                        + "若不同解释确实会改变业务结果且无法确定，保留必要的问题，禁止猜测。");
            // The model often copies a chart question to the top level. Let
            // the first-pass recovery below reconsider optional charts too.
            if (!fresh) return;
        }
        if (pending > 0 && pending < plan.charts().size()) {
            throw new InvalidAnswer("部分图表尚未绑定。回看作者真实要求，保留所有已确定的图表和筛选。"
                    + "自行补充的可选图表若口径不明，直接换成可核实的指标或移除并同步更新分区和查询目标。"
                    + "不要为自选方向要求新建字段。清除相关 questions 和过时建议后返回完整页面。"
                    + "禁止用原始数值冒充比率。" + VisualizationRepair.MISSING_FORMULA
                    + "不要把同一口径拆成多张图逐一询问。确需作者确认业务定义时才保留对应问题。",
                    InvalidAnswer.Alternative.CALCULATED_FIELD);
        }
    }

    public record Exploration(String instruction, String input, int requestBudget) { }
    public static final class Analysis {
        private final CreationFindings findings;
        private final List<Map<String, Object>> hints;
        private final boolean recoverable;

        private final boolean singleChart;
        private final String format;
        private final CreationBrief.Intent intent;
        private final Set<String> pendingSources;
        private final CreationBrief.ReportHints reportHints;

        Analysis(CreationFindings findings, boolean recoverable) {
            this(findings, recoverable, false);
        }

        Analysis(CreationFindings findings, boolean recoverable, boolean singleChart) {
            this(findings, recoverable, singleChart, "");
        }

        Analysis(CreationFindings findings, boolean recoverable, boolean singleChart, String format) {
            this(findings, recoverable, singleChart, format, CreationBrief.Intent.EMPTY, Set.of(), CreationBrief.ReportHints.NONE);
        }

        private Analysis(CreationFindings findings, boolean recoverable, boolean singleChart, String format,
                         CreationBrief.Intent intent, Set<String> pendingSources, CreationBrief.ReportHints reportHints) {
            this.reportHints = reportHints;
            this.pendingSources = pendingSources;
            this.intent = intent;
            this.format = format;
            this.singleChart = singleChart;
            this.findings = findings;
            this.recoverable = recoverable;
            hints = findings.observations().stream().map(CreationObservations::hints).toList();
        }

        // A recovery payload carries only source probes. It is not a second
        // design brief and cannot erase the author's goals or switch page modes.
        Analysis withEvidence(Analysis supplement) {
            return new Analysis(supplement.findings.withAnnualRequests(findings.annualRequests()), false, singleChart,
                    format, intent, supplement.pendingSources, reportHints);
        }

        // The analyst may narrow the grammar for the next step, never supply a system prompt.
        // Replace only the server's creation fragment. Keep all shared and permission rules intact.
        private boolean hasAnnualScope() {
            return !singleChart && hints.stream().anyMatch(hint -> hint.containsKey("annualScope"));
        }

        String contentInstruction(String instruction) {
            String selected = switch (format) {
                case "report" -> instruction.replace(
                        instruction.contains(LANDSCAPE_CONTENT) ? LANDSCAPE_CONTENT : CREATE_CONTENT, REPORT_CONTENT);
                case "charts" -> instruction.replace(LANDSCAPE_CONTENT, CREATE_CONTENT);
                default -> instruction;
            };
            var goal = intent.goal();
            if (goal != null) selected += "report".equals(format) ? CreationBrief.example(goal.designCase())
                    : CreationBrief.chartExample(goal.designCase());
            // Report, chart and compact grammars all need the same verified
            // scope. Keep it outside the replaceable page templates.
            if (hasAnnualScope() && !selected.contains(ANNUAL_CONTROLS))
                selected += "\n\n" + ANNUAL_CONTROLS;
            return selected;
        }

        String compactContentInstruction(String instruction) {
            if (singleChart) return null;
            // Keep the selected grammar, shared policies, bindings and evidence. A dashboard
            // has no format discriminator. An undecided screen still needs both grammars.
            if ("report".equals(format)) {
                if (!instruction.contains(REPORT_CONTENT)) return null;
                return instruction.replace(REPORT_RULES, COMPACT_REPORT_RULES);
            }
            if (!instruction.contains(CREATE_CONTENT)) return null;
            return instruction.replace(CREATE_CONTENT, COMPACT_CREATE_CONTENT);
        }

        String recoverContent(String text, Context context) {
            var input = (Input) context.sceneState();
            var open = input.draft().opening();
            if (singleChart || recoverable || intent.chartScope() != null || "report".equals(format)
                    || !CreationBrief.initial(open) || CreationBrief.placed(open) || input.pending() != null) return text;
            var scoped = VisualizationSourceRequirements.trimCatalogEcho(text, open, findings);
            return ChartPageBindings.recoverComparison(scoped, findings);
        }

        String completeReport(String text) {
            if ("charts".equals(format)) return ChartPageBindings.complete(text, findings);
            if (!"report".equals(format)) return text;
            return ScreenReportCompiler.completeBindings(text, findings.singleRowSources(), reportHints, findings);
        }

        ScreenSectionReview sectionReview(String answer, String request) {
            if (!"report".equals(format) || singleChart || recoverable) return null;
            var fields = CreationBrief.groupFields(findings);
            if (fields.isEmpty()) return null;
            var normalized = completeReport(answer);
            return ScreenSectionReview.prepare(normalized, request, fields, reportHints.allMeasures().keySet());
        }

        Analysis withReportScope(String content, String request) {
            if (!"report".equals(format) || singleChart || recoverable) return this;
            var singles = findings.singleRowSources();
            if (reportHints.allMeasures().keySet().containsAll(singles)) return this;
            try {
                var screen = answerObject(content).path("screen");
                if (!screen.path("rows").isArray()) return this;
                return withReportHints(reportHints.confirm(screen, singles, request));
            } catch (AiErrors.Failure malformed) {
                if (!"response_invalid".equals(malformed.safeCode())) throw malformed;
                return this; // Leave invalid proposals to the normal repair path.
            }
        }

        public AnalysisReview ratioReview(Open open, String request) {
            if (recoverable || singleChart || open == null || intent.chartScope() != null) return null;
            return CreationRatioReview.prepare(open, request, findings);
        }

        // A planner can mistake a list of topics for a requirement to render
        // every field. Verify that constraint separately from pairing dozens
        // of values. Headlines, dataset contents and business values are not
        // needed to decide what the author asked for.
        public Exploration reportScopeRequest(String request) {
            if (!"report".equals(format) || singleChart || recoverable || reportHints.allMeasures().isEmpty())
                return null;
            return new Exploration(CreationBrief.section("展示范围复核"),
                    json(Map.of("request", Objects.toString(request, ""), "scopeCheck", reportHints.allMeasures())), 5);
        }

        public Analysis withReportScopeReview(String response) {
            if (response == null || response.isBlank()) return this;
            var proposal = answerObject(response);
            if (proposal.size() != 1 || !proposal.path("selectedTopics").isObject()) return this;
            return withReportHints(reportHints.checkScope(proposal, reportHints.allMeasures().keySet()));
        }

        public Exploration groupRequest(String request) {
            if (!"report".equals(format) || singleChart || recoverable) return null;
            var fields = CreationBrief.groupFields(findings);
            if (fields.isEmpty()) return null;
            var check = new LinkedHashMap<String, Object>();
            check.put("fields", fields);
            check.put("request", Objects.toString(request, ""));
            if (!reportHints.allMeasures().isEmpty()) check.put("scopeCheck", reportHints.allMeasures());
            return new Exploration(CreationBrief.section("指标关系"), json(check), 5);
        }

        public Analysis withGroups(String response, String request) {
            var offered = CreationBrief.groupFields(findings).keySet();
            var proposal = answerObject(response);
            var answer = proposal.path("metricGroups");
            if (!answer.isArray() || answer.size() > 48) return this;
            var sources = findings.singleRowSources();
            sources.removeIf(alias -> offered.stream().noneMatch(field -> field.startsWith(alias + "F")));
            var confirmed = reportHints.checkScope(proposal, sources).confirm(proposal, sources, request);
            var combined = new ArrayList<CreationBrief.MetricGroup>();
            for (var previous : reportHints.groups())
                if (!offered.contains(previous.value())) combined.add(previous);
            var groups = CreationBrief.metricGroups(answer, findings);
            for (var group : groups) {
                String secondary = group.change() != null ? group.change() : group.detail();
                if (offered.contains(group.value()) && offered.contains(secondary)) combined.add(group);
            }
            return withReportHints(new CreationBrief.ReportHints(confirmed.scene(), List.copyOf(combined), confirmed.allMeasures()));
        }

        private Analysis withReportHints(CreationBrief.ReportHints revised) {
            if (revised.equals(reportHints)) return this;
            return new Analysis(findings, recoverable, singleChart, format, intent, pendingSources, revised);
        }

        public String recoveryInstruction() {
            return recoverable && !singleChart ? CreationExploration.RECOVERY : null;
        }

        void beforeDataReview(Context context, Plan page, boolean firstProposal) {
            if (singleChart) return;
            var request = ((Input) context.sceneState()).draft().opening().purpose();
            if (intent.chartScope() == null) findings.requireBreakdowns(page);
            if (firstProposal && page != null) {
                VisualizationDataAgent.reviewPreparation(page.dataPreparation(), findings);
                if (intent.chartScope() == null) findings.reviewGroups(page, request);
            }
            findings.review(page, true, request);
        }

        public void review(Plan page, String request) {
            if (!singleChart) findings.review(page, false, request);
        }
        public AiConversationDtos.Result deliver(AiConversationDtos.Result result, String request, Locale locale) {
            var resolved = singleChart ? result.visualization() : findings.resolveMembers(result.visualization(), request);
            var page = findings.scopeTitles(resolved, request,
                    Translator.getForLocale(locale, "i18n_ai_visualization_all_periods"));
            if (!singleChart) page = CreationLegend.link(page, findings);
            var report = findings.report(page);
            var goal = intent.goal();
            if (report != null && goal != null) report = new CreationAnalysis(report.sources(), report.queries(),
                    report.elapsedMillis(), report.skipped(), report.reused(), goal, report.coverage());
            return result.withAnalysis(singleChart ? page : CreationYear.apply(page, findings, locale), report);
        }

        public String enrich(String question) {
            if (hints.isEmpty() && intent.equals(CreationBrief.Intent.EMPTY)) return question;
            try {
                var input = JSON.readValue(question, ObjectNode.class);
                if (intent.goal() != null) input.set("creationGoal", JSON.valueToTree(intent.goal()));
                // Live prompts wrap the authoring projection in "context". Older
                // conversations and local projections may pass it directly.
                var projected = input.path("context").isObject() ? input.path("context") : input;
                var reference = projected.path("creative");
                if (intent.controls() != null) {
                    if (intent.controls().quote() != null) input.set("requestedControls", JSON.valueToTree(intent.controls()));
                    else input.put("queryScope", false);
                }
                if (intent.chartScope() != null) {
                    input.set("requestedCharts", JSON.valueToTree(intent.chartScope()));
                    if (reference instanceof ObjectNode creative)
                        creative.remove(List.of("referenceChartCount", "referenceCapacity"));
                } else if (reference.has("referenceCapacity") && !singleChart) {
                    var cards = ReferenceMetricCards.cardSources(findings);
                    if (!cards.isEmpty()) input.set("referenceCardSources", JSON.valueToTree(cards));
                }
                if (!reportHints.groups().isEmpty()) input.set("metricGroups", JSON.valueToTree(reportHints.groups()));
                if (!reportHints.allMeasures().isEmpty()) input.set("allMeasures", JSON.valueToTree(reportHints.allMeasures()));
                if (reportHints.scene() != null) input.put("illustrationScene", reportHints.scene());
                if (!hints.isEmpty()) input.set("analysisProfile", JSON.valueToTree(hints));
                return json(input);
            } catch (JsonProcessingException invalid) {
                throw AiErrors.error("invalid");
            }
        }
    }

    // Only an explicit reuse of the signed, still-pending content can reuse its report.
    // Applied pages and changed bindings always require new observations.
    public AiConversationDtos.Result retainAnalysis(Context context, String answer, AiConversationDtos.Result result) {
        var input = (Input) context.sceneState();
        var snapshot = input.memory().report();
        if (snapshot == null || input.pending() == null || result.analysis() != null
                || !CreationLayoutAgent.eligible(result.visualization())
                || !"create".equals(input.draft().opening().action())
                || !answerObject(answer).path("reuseContent").asBoolean(false)
                || !VisualizationMemory.sameScope(input.pending(), result.visualization())) return result;
        return result.withAnalysis(result.visualization(),
                new CreationAnalysis(snapshot.sources(), 0, 0, snapshot.skipped(), true, snapshot.goal(), snapshot.coverage()));
    }

    public record AnalysisSupplement(String page, String proposal) { }

    /** A failed optional planner can be covered by the existing content request. Keep its plan
     * out of page validation, chart correction, layout, conversation history and the editor. */
    public static AnalysisSupplement takeSupplement(String answer) {
        ObjectNode page;
        try {
            page = answerObject(answer);
        } catch (AiErrors.Failure malformed) {
            return null; // Leave malformed content to the regular page validator.
        }
        var plan = page.remove("analysisPlan");
        if (plan == null) return null;
        String proposal = null;
        if (plan.isObject() && plan.path("sources").isArray() && hasCompleteCharts(page)) {
            var encoded = json(plan);
            if (encoded.length() <= 8192) proposal = encoded;
        }
        return new AnalysisSupplement(json(page), proposal);
    }

    private static boolean hasCompleteCharts(ObjectNode page) {
        var charts = page.path("charts");
        if (!charts.isArray() || hasQuestions(page)) return false;
        for (var chart : charts) if (!chart.isObject() || hasQuestions(chart)) return false;
        if (!charts.isEmpty()) return true;
        // A single-period report can consist entirely of bound text panels.
        // A header, illustration or empty layout alone is not a data request.
        var rows = page.path("screen").path("rows");
        if (!rows.isArray() || rows.size() > 4) return false;
        boolean data = false;
        for (var row : rows) {
            if (!row.isArray() || row.isEmpty() || row.size() > 6) return false;
            for (var panel : row) {
                if (!panel.isObject() || hasQuestions(panel) || panel.hasNonNull("plot")) return false;
                var items = panel.path("items");
                if (items.isArray() && !items.isEmpty()
                        && Set.of("card", "matrix", "ledger", "feature").contains(panel.path("kind").asText("")))
                    data = true;
            }
        }
        return data;
    }

    private static boolean hasQuestions(JsonNode node) {
        var questions = node.get("questions");
        return questions != null && (!questions.isArray() || !questions.isEmpty());
    }

    public record AnalysisReview(Exploration probe, Function<JsonNode, String> confirm) {
        public String apply(String reply) {
            try {
                return confirm.apply(answerObject(reply));
            } catch (AiErrors.Failure invalid) {
                if (!"response_invalid".equals(invalid.safeCode())) throw invalid;
                return null;
            }
        }
    }

    public AnalysisReview analysisReview(Context context, String question, String proposal) {
        if (proposal == null) return null;
        var input = (Input) context.sceneState();
        if (input.memory() != VisualizationMemory.EMPTY) return null;
        var draft = input.draft();
        try {
            var plan = answerObject(proposal);
            if (CreationBrief.placed(draft.opening()) && draft.opening().plan() == null) {
                var conflict = ReferenceYearScope.conflict(plan, draft.snapshot().datasets(), draft.aliases(), question);
                if (conflict != null) {
                    var probe = new Exploration(AiPromptResources.section("visualization-analysis.md", "固定年度复核"),
                            json(Map.of("request", question, "field", conflict.field(), "value", conflict.value())), 3);
                    return new AnalysisReview(probe, answer -> conflict.confirm(answer, question));
                }
            }
            var selector = CreationYear.selector(plan, draft.snapshot().datasets(), draft.aliases(), question);
            if (selector != null) {
                var probe = new Exploration(AiPromptResources.section("visualization-analysis.md", "年度查询复核"),
                        json(Map.of("request", question, "field", selector.field())), 3);
                return new AnalysisReview(probe, answer -> selector.confirmed(answer, question));
            }
            if (CreationBrief.initial(draft.opening()) && !CreationBrief.placed(draft.opening())) {
                var aggregation = StageAggregationReview.find(plan, draft.snapshot().datasets(), draft.aliases(), question);
                if (aggregation != null) {
                    var probe = new Exploration(AiPromptResources.section("visualization-analysis.md", "阶段计量复核"),
                            json(Map.of("request", question, "dimension", aggregation.group(),
                                    "quantity", aggregation.quantity(), "operation", aggregation.operation())), 3);
                    return new AnalysisReview(probe, answer -> aggregation.confirm(answer, question));
                }
                var candidate = StageMeasure.candidate(plan, draft.snapshot().datasets(), draft.aliases(), question);
                if (candidate != null) {
                    var probe = new Exploration(AiPromptResources.section("visualization-analysis.md", "阶段结构复核"),
                            json(Map.of("request", question, "dimension", candidate.dimension(),
                                    "measures", candidate.measures())), 3);
                    return new AnalysisReview(probe, candidate::confirm);
                }
                var series = CreationSeriesReview.find(plan, draft.snapshot().datasets(), draft.aliases(), question);
                if (series != null) {
                    var probe = new Exploration(AiPromptResources.section("visualization-analysis.md", "联合分组复核"),
                            json(Map.of("request", question, "period", series.grain(), "dimension", series.dimension(),
                                    "measures", series.options())), 3);
                    return new AnalysisReview(probe, series::confirm);
                }
            }
        } catch (AiErrors.Failure invalid) {
            if (!"response_invalid".equals(invalid.safeCode())) throw invalid;
        }
        return null;
    }

    public Exploration exploration(Context context, String request) {
        var input = (Input) context.sceneState();
        var draft = input.draft();
        var open = draft.opening();
        if (exploration == null || !CreationPlanRevision.inEditor(open) || draft.snapshot().datasets().isEmpty()
                || (open.plan() != null || input.pending() != null) && input.memory() == VisualizationMemory.EMPTY) return null;
        var metadata = CreationExploration.input(request, input.metadata());
        if (metadata.length() > 24000) return null;
        String instruction = CreationExploration.INSTRUCTION;
        if (CreationBrief.initial(open)) instruction += "\n\n" + CreationBrief.PLAN;
        if (ScreenReportCompiler.supported(open) && open.plan() == null)
            instruction += "\n\n" + CreationBrief.section("横向大屏");
        if (CreationBrief.placed(open)) instruction += "\n\n" + CreationBrief.section("参考策划");
        if (input.memory() != VisualizationMemory.EMPTY)
            instruction += "\nverifiedScope 列出本轮可用的上版指标、时间和共同条件。纯展示调整返回空 sources。"
                    + "追问沿用旧条件时，在该来源内用 inheritScope:true，filters 只写本轮新增的其他条件。"
                    + "改动、清空或另问独立问题时省略继承，按本轮要求重新规划。";
        return new Exploration(instruction, metadata, draft.snapshot().datasets().size() == 1 ? 3 : 4);
    }

    @FunctionalInterface
    public interface BindingCheck {
        Analysis run(long deadline, Runnable active, ExplorationProgress progress);
    }

    BindingCheck checkBindings(Context context, Plan plan, String content, Analysis previous) {
        if (exploration == null || !CreationLayoutAgent.eligible(plan)) return null;
        var input = (Input) context.sceneState();
        var draft = input.draft();
        if (compactChart(draft.opening()) && input.additions().canAddChart()) {
            if (plan.charts().size() != 1 || !items(plan.queries(), 32).isEmpty()
                    || !answerObject(content).path("analyze").asBoolean(true)) return null;
            var source = CreationAnalysisPlan.forChart(plan.charts().getFirst(), draft.snapshot().datasets(), draft.aliases());
            if (source == null) return null;
            return (deadline, active, progress) -> new Analysis(
                    exploration.execute(List.of(source), draft.rowPolicies(), deadline, active, progress), false, true);
        }
        if (previous == null || !"create".equals(draft.opening().action()) || previous.singleChart
                || answerObject(content).path("reuseContent").asBoolean(false)) return null;
        var missing = previous.findings.missingIndicators(plan);
        var checks = previous.findings.reportChecks(plan, draft.snapshot().datasets(), draft.aliases(),
                previous.pendingSources);
        if (checks.isEmpty() && CreationBrief.placed(draft.opening()) && previous.intent.chartScope() == null
                && draft.opening().plan() == null && input.pending() == null && plan.design() == null
                && CreationLayoutAgent.eligible(plan) && !answerObject(content).has("repeatQuote")) {
            checks = ReferenceMetricCards.checkScopes(plan, previous.findings, draft.snapshot().datasets(), draft.aliases());
        }
        if (missing.isEmpty() && checks.isEmpty()) return null;
        var scoped = checks;
        return (deadline, active, progress) -> new Analysis(
                exploration.confirm(previous.findings, missing, scoped, draft.rowPolicies(), deadline, active, progress),
                false, false, previous.format, previous.intent, Set.of(), previous.reportHints);
    }

    @FunctionalInterface
    public interface ExplorationProgress {
        void drill();
        default void profile() { }
        default void replan() { }
        default void confirm() { }
    }

    public Analysis analyze(Context context, String request, String proposal, long deadline, Runnable active,
                            ExplorationProgress progress) {
        var draft = ((Input) context.sceneState()).draft();
        int expected = Math.max(1, items(draft.opening().datasetIds(), 128).size());
        List<CreationAnalysisPlan> plans = List.of();
        String format = CreationBrief.referenceCharts(draft.opening()) ? "charts" : "";
        var intent = CreationBrief.Intent.EMPTY;
        Set<String> pendingSources = Set.of();
        Map<String, CreationYear.Request> annualRequests = Map.of();
        JsonNode reportBrief = null;
        if (proposal != null) {
            try {
                var answer = answerObject(proposal);
                var brief = CreationBrief.takeGoal(answer);
                reportBrief = brief;
                if (ScreenReportCompiler.supported(draft.opening()) && draft.opening().plan() == null) {
                    var choice = answer.remove("format");
                    var explicit = answer.remove("reportQuote");
                    if (CreationBrief.nativeTemplate(draft.opening())
                            || CreationBrief.placed(draft.opening()) && !CreationBrief.measureScope(explicit, request)) {
                        format = "charts";
                    } else if (choice != null && Set.of("report", "charts").contains(choice.asText(""))) {
                        format = "report".equals(choice.asText()) && CreationBrief.measureScope(explicit, request)
                                ? "report" : CreationBrief.presentation(choice.asText(), draft.snapshot().datasets());
                    }
                }
                intent = new CreationBrief.Intent(CreationBrief.read(brief, draft.opening()),
                        "report".equals(format) ? null : CreationBrief.ChartScope.read(brief, draft.opening(), request),
                        CreationBrief.Controls.read(brief, draft.opening(), request, draft.aliases(), draft.snapshot().datasets()));
                if (answer.path("sources").isArray() && answer.path("sources").isEmpty()) {
                    if (intent.equals(CreationBrief.Intent.EMPTY) && format.isEmpty()) return null;
                    var unprobed = new CreationFindings(List.of(), 0, 0, expected)
                            .withSelection(items(draft.opening().datasetIds(), 128), draft.snapshot().datasets());
                    var scope = "report".equals(format) ? CreationBrief.ReportHints.read(brief, unprobed, request, draft.aliases())
                            : CreationBrief.ReportHints.NONE;
                    return new Analysis(unprobed, false, false, format, intent, Set.of(), scope);
                }
                annualRequests = CreationYear.declared(answer, draft.aliases(), request);
                plans = CreationAnalysisPlan.read(answer, draft.opening(), draft.snapshot().datasets(), draft.aliases(),
                        request, ((Input) context.sceneState()).memory());
                if ("report".equals(format))
                    pendingSources = CreationAnalysisPlan.pendingSources(answer, draft.opening(), draft.aliases(), plans);
            } catch (AiErrors.Failure invalid) {
                if (!Set.of("invalid", "response_invalid").contains(invalid.safeCode())) throw invalid;
            }
        }
        var findings = plans.isEmpty() ? new CreationFindings(List.of(), 0, 0, expected)
                : exploration.execute(plans, draft.rowPolicies(), deadline, active, progress);
        findings.observations().forEach(obs -> obs.citeMembers(request));
        var audited = findings.withSelection(items(draft.opening().datasetIds(), 128), draft.snapshot().datasets())
                .withAnnualRequests(annualRequests);
        // Only recover a missing planning response. An explicit opt-out, a denied scope, an exhausted
        // query budget or a failed native query must never cause a second round of reads.
        return new Analysis(audited, plans.isEmpty(), false, format, intent, pendingSources,
                "report".equals(format) ? CreationBrief.ReportHints.read(reportBrief, audited, request, draft.aliases()) : CreationBrief.ReportHints.NONE);
    }

    public record DataReview(String instruction, String input, java.util.function.Function<String, AiConversationDtos.Result> merge) {
        public String instruction(boolean correctFormat) {
            return correctFormat ? instruction + "\n上次复核结果的格式不完整。本次仍审查同一批绑定。reviews 必须恰好逐个覆盖 bindings 中的 ref。"
                    + "不要重复，不要为未绑定的字段新建编号。要求 confirmTitle 的条目都要在对应 review 中返回 correctedTitle。"
                    + "每个 checkRateTotal 条目都要在 basis 同级返回 aggregationQuote，填写明确要求当前聚合算法的原话，没有则填 null。"
                    + "有 coverage.pairs 时同时返回完整 roles 和需要的 links。"
                    + "逐项核对每个 p 的 value、delta、detail。只引用该组存在的位置编号 0、1、2，不重复编号。"
                    + "若只有 value 和 detail，编号是 0、2。roles 只写位置编号。"
                    + "如需修正单位，将 displayUnits 写在对应的 reviews 数组元素里，与 ref、basis 同级，不能放在最外层。" : instruction;
        }
    }

    // Malformed review references can be corrected in place. A real binding mismatch
    // still goes to the content planner, not back to the same reviewer.
    public static final class InvalidReviewFormat extends RuntimeException {
        private InvalidReviewFormat(InvalidAnswer error) { super(error); }

        public InvalidAnswer rejection() { return (InvalidAnswer) getCause(); }
    }

    DataReview dataReview(Context context, String question, AiConversationDtos.Result original, Analysis analysis,
                          boolean firstProposal) {
        return dataReview(context, question, original, analysis, firstProposal, null);
    }

    DataReview dataReview(Context context, String question, AiConversationDtos.Result original, Analysis analysis,
                          boolean firstProposal, String proposal) {
        var draft = ((Input) context.sceneState()).draft();
        var plan = original.visualization();
        // The original bindings were already reviewed. Re-running the specialist on
        // a presentation-only follow-up can replace its receipt and drop the design.
        var pending = ((Input) context.sceneState()).pending();
        if (pending != null && "create".equals(draft.opening().action()) && plan != null
                && Objects.equals(plan.charts(), pending.charts()) && Objects.equals(plan.queries(), pending.queries())) return null;
        var bindings = VisualizationDataAgent.bindings(draft.opening(), plan, draft.snapshot().datasets(),
                analysis == null ? null : analysis.findings);
        if (bindings.isEmpty()) return null;
        // Structural corrections can run before the first valid set of bindings reaches
        // this stage. Check the current pairs on every new-page audit, including repairs.
        boolean creating = pending == null && draft.opening().plan() == null;
        var grouped = creating && analysis != null
                ? ScreenCoverageReview.alignChanges(plan, analysis.reportHints.groups(), draft.aliases()) : plan;
        var coverage = creating
                ? ScreenCoverageReview.prepare(grouped, draft.snapshot().datasets(), draft.aliases(), firstProposal) : null;
        var input = new LinkedHashMap<String, Object>();
        input.put("request", question);
        input.put("bindings", bindings);
        var rows = creating && CreationBrief.initial(draft.opening()) && !CreationBrief.placed(draft.opening())
                ? CreationRequestReview.plotRows(grouped, bindings) : List.<List<String>>of();
        if (!rows.isEmpty()) input.put("plotRows", rows);
        var notes = creating && analysis != null && proposal != null && !grouped.advice().isEmpty()
                ? VisualizationDataAgent.ComparisonNotes.forProposal(grouped, answerObject(proposal),
                        analysis.findings.report(grouped), bindings) : null;
        if (notes != null) input.put("comparisonNotes", notes);
        String instructions = VisualizationDataAgent.REVIEW;
        if (coverage != null) {
            input.put("coverage", coverage);
            instructions += "\n" + REPORT_REVIEW;
        }
        var order = standaloneAddition(draft.opening()) ? ChartOrderReview.forPlan(plan, draft.snapshot().datasets()) : null;
        if (order != null) {
            input.put("chart", order);
            instructions += "\n" + ChartOrderReview.INSTRUCTION + "\n仍须返回完整 reviews。将 reading 放在与 reviews 同级的属性中。";
        }
        var directory = new VisualizationDataAgent.ReviewDirectory(bindings);
        return new DataReview(instructions, json(input), answer -> {
            var verdict = answerObject(answer);
            var reading = order == null ? null : verdict.remove("reading");
            var stale = notes == null ? Set.<String>of() : notes.takeSuperseded(verdict);
            if (coverage != null) coverage.check(verdict, question);
            Plan verified;
            try {
                verified = directory.resolve(grouped, coverage, verdict);
                if (creating && analysis != null) {
                    var preparation = VisualizationDataAgent.missingRatio(verified, verdict, bindings, question,
                            context.resourceName(), draft.opening(), draft.aliases(), draft.snapshot().datasets(),
                            analysis.findings);
                    if (preparation != null)
                        return response(context, preparation, original.editorId(), original.draftVersion());
                }
                verified = CreationSnapshotReview.apply(verified, verdict, bindings);
                verified = CreationDisplayReview.apply(verified, verdict, bindings, question, draft.snapshot().datasets());
                verified = CreationDetailReview.apply(verified, verdict, bindings, question);
                var groupedAxes = CreationGroupingReview.apply(verified, verdict, bindings, question);
                if (groupedAxes != verified) {
                    var checked = new VisualizationPlanValidator(draft.snapshot().datasets(), draft.opening())
                            .validate(groupedAxes, false);
                    verified = groupedAxes.withContent(checked.charts(), checked.queries());
                    CreationContentReview.check(verified, question, true, false);
                }
                verified = CreationRequestReview.apply(verified, verdict, bindings, question);
                verified = CreationRequestReview.arrange(verified, rows, verdict.remove("plotOrder"), question);
            } catch (InvalidAnswer invalid) {
                throw new InvalidReviewFormat(invalid);
            }
            var titled = VisualizationDataAgent.checkedTitles(verified, verdict, bindings, question);
            var reviewed = VisualizationDataAgent.verifyRatesAndMerge(titled, verdict, bindings, question,
                    analysis == null ? null : analysis.findings, stale);
            if (order != null && reviewed.questions().isEmpty() && reviewed.charts().size() == 1)
                reviewed = order.apply(reviewed, reading, question, ((Input) context.sceneState()).additions());
            return response(context, reviewed, original.editorId(), original.draftVersion());
        });
    }

    public record LayoutFallback(String mode, AiConversationDtos.Result result) { }
    public record CreationLayout(String instruction, String input, Function<String, AiConversationDtos.Result> merge,
                                 Function<String, LayoutFallback> fallback, AiConversationDtos.Result compiled,
                                 IllustrationStudio studio) { }

    public CreationLayout creationLayout(Context context, String question, String contentAnswer, AiConversationDtos.Result original) {
        return creationLayout(context, question, contentAnswer, original, null);
    }

    /** Share the authorized content between the layout and visual design specialists. */
    public CreationLayout creationLayout(Context context, String question, String contentAnswer, AiConversationDtos.Result original,
                                         Analysis analysis) {
        var state = (Input) context.sceneState();
        var open = state.draft().opening();
        var plan = original.visualization();
        if (!"create".equals(open.action()) || !CreationLayoutAgent.eligible(plan)) return null;
        var content = answerObject(contentAnswer);
        if (plan.design() != null && plan.design().report() != null) {
            if (!content.path("screen").isObject()) return null;
            var studio = new IllustrationStudio(catalog.illustrator(context.resourceId(), open, List.of()), open, null, false);
            studio.prepare(plan, ScreenReportCompiler.artwork(content.path("screen"), plan.design()));
            return new CreationLayout(null, null, null, null, original, studio);
        }
        // Native placement uses the template's real slots after query validation.
        // A second unconstrained layout or a new masthead would discard that design.
        if (CreationBrief.nativeTemplate(open)) return null;
        var nativeTypes = CreationPlanRevision.nativeTypes(content);
        boolean keepLayout = plan.charts().stream().allMatch(chart -> chart.slot() != null);
        if (keepLayout && !CreationPlanRevision.needsDesign(content, plan, state.pending())) return null;
        var authorRows = CreationLayoutAgent.requirements(content.path("authorRows"), question, plan);
        var surface = CreationSurface.of(open.canvasType(), open.creationFrame());
        var directory = CreationLayoutAgent.context(surface, plan, items(open.datasetIds(), 128));
        var focus = analysis == null ? List.<String>of() : analysis.findings.focus(plan);
        if (!focus.isEmpty()) directory.put("analysisFocus", focus);
        var goal = analysis == null ? null : analysis.intent.goal();
        if (goal != null) directory.put("creationGoal", goal);
        if (open.creative() != null) directory.put("creative", CreationGuidance.creative(open, Map.of(), JSON));
        var previous = CreationFindings.retainedDesign(state.pending(), plan, content.path("fixedFilterQuote").textValue());
        var artist = catalog.illustrator(context.resourceId(), open, List.of());
        var designer = catalog.pageDesigner(context.resourceId(), open, question,
                content.path("materialName").textValue(), previous);
        var studio = new IllustrationStudio(artist, open, previous,
                designer.quoted(content.path("materialName").textValue(), 128));
        var cards = new CreationCardImages(Map.of(),
                "dark".equals(plan.theme()) || "keep".equals(plan.theme()) && "dataV".equals(open.canvasType()));
        Function<String, String> resolve = name -> catalog.pageMaterial(context.resourceId(), open, name);
        cards.request(plan, content.path("cardMaterials"), designer, resolve);
        cards.describe(directory, designer);
        designer.describe(directory, plan);
        IllustrationDirection.describe(directory, open.illustration());
        var visualRequirements = new LinkedHashMap<>(IllustrationDirection.requirements(content.path("visualBrief"), question));
        boolean replaceHeader = visualRequirements.remove("replaceReferenceHeader") != null;
        boolean templateHeader = previous == null && open.plan() == null && CreationBrief.templateArt(open)
                && !replaceHeader && !designer.quoted(content.path("materialName").textValue(), 128);
        if (CreationBrief.primaryIllustration(open)) directory.put("primaryIllustration", true);
        if (templateHeader) {
            directory.put("templateHeader", true);
            visualRequirements.remove("block");
        }
        if (!visualRequirements.isEmpty()) directory.put("visualRequirements", visualRequirements);
        if (!keepLayout && open.plan() != null) directory.put("previousSlots", CreationLayoutAgent.previousSlots(open.plan()));
        String input = json(Map.of("request", question, "context", directory,
                "rowHints", CreationLayoutAgent.rowHints(authorRows).keySet()));
        BiFunction<Plan, JsonNode, Plan> applyDesign = (layout, output) -> {
            if (!keepLayout && previous == null && open.plan() == null && open.illustration() == null
                    && !templateHeader && !CreationBrief.placed(open))
                output = PageSpecCompiler.recoverStyle(content, output);
            var design = IllustrationDirection.apply(output, visualRequirements, open, previous == null);
            // A template already owns the header and decorative layers. Do not
            // render a second, invisible illustration or offer it for replacement.
            if (templateHeader && design instanceof ObjectNode style) {
                style.remove(List.of("drawing", "material"));
                style.put("builtin", true);
            }
            if (previous == null && open.plan() == null && design instanceof ObjectNode style && !style.has("caption")) {
                String caption = CreationFindings.sharedScope(plan, content.path("fixedFilterQuote").textValue());
                if (caption != null) design = style.deepCopy().put("caption", caption);
            }
            if (design != null) cards.request(plan, design.path("cardMaterials"), designer, resolve);
            var styled = keepLayout ? designer.restyle(layout, design) : designer.compose(layout, design);
            var bound = cards.bind(designer.reconcileChartTypes(styled, nativeTypes, design), previous);
            return studio.prepare(bound, design);
        };
        Function<Plan, AiConversationDtos.Result> deliver = typed -> typed == plan ? original
                : response(context, typed, original.editorId(), original.draftVersion());
        if (keepLayout) {
            String instructions = CreationDesignAgent.INSTRUCTION
                    + "\n本轮只调整设计。只返回 {\"design\":{...}}，仅列出变化的属性或图标，删除原图用 material 为 none。"
                    + "只改插画保留配色。明确要求整页配色也随新风格改变时，在 design 中加 recolor:true。";
            return new CreationLayout(instructions, input,
                    answer -> deliver.apply(applyDesign.apply(plan, CreationLayoutAgent.designOf(answer))),
                    ignored -> new LayoutFallback("preserved", original), null, studio);
        }
        var compact = PageSpecCompiler.layout(content, open, plan, focus,
                analysis == null ? null : analysis.findings.sparseComparison(plan));
        if (compact != null && "plain".equals(compact.path("design").path("pattern").asText())
                && !directory.containsKey("preferredStyle")) {
            try {
                var compiled = CreationLayoutAgent.merge(surface, plan, compact.toString(), authorRows, question, null, applyDesign);
                return new CreationLayout(null, null, null, null, deliver.apply(compiled), studio);
            } catch (InvalidAnswer unsuitable) {
                // Preserve the content and let the specialist solve actual viewport constraints below.
            }
        }
        String instruction = CreationLayoutAgent.instruction(surface) + "\n\n" + CreationDesignAgent.INSTRUCTION;
        instruction += CreationBrief.handoff(open, goal);
        boolean referenceLayout = CreationBrief.placed(open);
        if (referenceLayout) instruction += "\n" + AiPromptResources.section("creation-layout-agent.md", "参考图分区");
        if (directory.containsKey("analysisFocus"))
            instruction += "\nanalysisFocus 是与已核实的变化或分类分布直接对应的图，按优先级排序。作者未指定时，首张优先作为主图，"
                    + "让变化与分组对比容易一同阅读。不要重复指标或遮挡图例。仪表板紧凑对齐，大屏突出主视觉。";
        return new CreationLayout(instruction, input,
                answer -> deliver.apply(CreationLayoutAgent.merge(surface, plan, answer, authorRows,
                        question, open.plan(), applyDesign, referenceLayout)),
                completeReply -> {
                    var hints = referenceLayout ? CreationLayoutAgent.fallbackHints(authorRows, completeReply) : authorRows;
                    var fallback = CreationLayoutAgent.fallback(surface, plan, hints);
                    var arranged = applyDesign.apply(fallback.plan(), CreationLayoutAgent.designOf(completeReply));
                    return new LayoutFallback(fallback.mode(), deliver.apply(arranged));
                }, null, studio);
    }

    private static AiConversationDtos.Result response(Context context, Plan plan, String editorId, String draftVersion) {
        var input = (Input) context.sceneState();
        if (input.selectedDraft() == null) plan = deletionLayout(input, plan, input.pending());
        String text=plan.questions().isEmpty() ? String.join("\n",plan.advice()) : String.join("\n",plan.questions());
        return new AiConversationDtos.Result("VISUALIZATION_PLAN",text.isEmpty()?plan.name():text,null,context.resourceId(),
                context.resourceName(),context.revision(),editorId,draftVersion,List.of(),null,plan,null);
    }

    /** Authorize the existing siblings that the dashboard editor may slide up after a deletion. */
    private static Plan deletionLayout(Input input, Plan plan, Plan previous) {
        Draft scope = input.draft();
        var open = scope.opening();
        if (!"dashboard".equals(open.canvasType()) || open.dashboardGrid() == null || plan.changes() == null
                || !plan.questions().isEmpty() || plan.contextReads() != null) return plan;
        var removed = plan.changes().stream().filter(c -> NativeStructureEdits.DELETE.equals(c.op()))
                .map(NativeChange::id).collect(Collectors.toSet());
        if (removed.isEmpty()) return plan;

        var eligible = open.components().stream()
                .filter(c -> !Boolean.TRUE.equals(c.locked()) && !scope.unresolved().contains(c.id()))
                .map(io.dataease.api.ai.conversation.AiVisualizationDtos.Component::id).collect(Collectors.toSet());
        eligible.removeAll(removed);
        // Refining a pending delete on the same draft may narrow the original grant. Historical
        // applicable receipts without this capability keep the old behaviour. A prior clarification
        // has no grant yet, so the first applicable answer uses the current authorization.
        if (previous != null && previous.changes() != null && previous.questions().isEmpty()
                && previous.changes().stream().anyMatch(c -> NativeStructureEdits.DELETE.equals(c.op()) && removed.contains(c.id()))) {
            eligible.retainAll(Objects.requireNonNullElse(previous.deletionMovableIds(), List.of()));
        }
        var movable = open.dashboardGrid().items().stream().filter(GridItem::movable).map(GridItem::id)
                .filter(eligible::contains).filter(id -> input.nativeEdit() == null || input.nativeEdit().writable(id)).toList();
        return new Plan(plan.name(), plan.layout(), plan.theme(), plan.charts(), plan.queries(), plan.questions(),
                plan.advice(), plan.fontSize(), plan.placements(), plan.changes(), plan.contextReads(), plan.filterChoices(), movable);
    }

    @Override public String question(Context context, String text) {
        // All author descriptions and catalog labels are untrusted data in a user-role message.
        var input = (Input) context.sceneState();
        return "{\"context\":" + input.metadata() + (input.dialogue() == null ? "" : ",\"dialogue\":" + input.dialogue())
                + ",\"request\":" + json(text) + "}";
    }
    @Override public boolean continues(Context previous, Context next) {
        var a = ((Input) previous.sceneState()).draft();
        var b = ((Input) next.sceneState()).draft();
        // A receipt-based answer may depend on historical fields beyond the current snapshot. It can
        // only continue through typed receipts and their dependencies, never through raw transcript copying.
        return a.opening().dialogue() == null && b.opening().dialogue() == null
                && Objects.equals(previous.resourceId(), next.resourceId())
                && a.opening().canvasType().equals(b.opening().canvasType())
                && a.opening().action().equals(b.opening().action())
                && Objects.equals(a.opening().targetId(), b.opening().targetId())
                && !Set.of("check", "layout", "route", "arrange", "guide").contains(b.opening().action());
    }
    @Override public boolean retainsDialogue(Context previous, Context next) {
        // Historical model messages use their original short aliases. A changed catalog uses the
        // explicit previous plan, re-encoded in the current catalog, instead of carrying stale aliases.
        var old = ((Input) previous.sceneState()).draft();
        var current = ((Input) next.sceneState()).draft();
        return !Set.of("route", "arrange").contains(old.opening().action()) && !Set.of("route", "arrange").contains(current.opening().action())
                && old.aliases().equals(current.aliases());
    }

    @Override public void authorize(Context context) {
        Draft scope = ((Input) context.sceneState()).draft();
        var self = scope.opening();
        var destination = catalog.destination(self, context.resourceId());
        if (!scope.destination().equals(destination)) throw AiErrors.error("scope_changed");
        // Arrangement only projects titles and geometry of the authorized editable canvas.
        if ("arrange".equals(self.action())) return;
        authorizeSnapshot(scope.snapshot());
        if (!scope.rowPolicies().isEmpty()) exploration.verify(scope.rowPolicies());
        for (var historical : ((Input) context.sceneState()).dialogueScopes()) authorizeSnapshot(historical);
    }

    private void authorizeSnapshot(VisualizationCatalog.Snapshot snapshot) {
        var ids = snapshot.datasets().stream().map(Dataset::id).toList();
        if (!snapshot.equals(catalog.read(ids))) throw AiErrors.error("scope_changed");
    }

    public String correctionHint(Context context) {
        var open = ((Input) context.sceneState()).draft().opening();
        if ("illustrate".equals(open.action())) {
            if (open.illustration() != null && open.illustration().region() != null)
                return "只画指定区域。返回完整的 drawing.shapes 或 drawing.features，省略 pick 和其他图层。";
            return "先返回用途、目标和简短 drawing 描述，保留场景和主题，不要输出轮廓、长数组、纹理或说明。";
        }
        return "上次输出未通过校验。核对原任务、字段、枚举和完整结构，回复单个符合协议的 JSON 对象。";
    }

    public IllustrationStudio artworkReview(Context context, String answer) {
        var draft = ((Input) context.sceneState()).draft();
        var open = draft.opening();
        if (!"illustrate".equals(open.action())) return null;
        var proposal = answerObject(answer);
        // Reject a mismatched target before spending calls on a drawing. Delivery resolves it again.
        new IllustrationAgent(open, null, draft.snapshot().datasets()).destination(proposal);
        return IllustrationStudio.review(open, proposal);
    }

    @Override public AiConversationDtos.Result result(Context context, String text, List<AiConversationDtos.Tool> tools,
                                                        String editorId, String draftVersion) {
        return result(context, text, tools, editorId, draftVersion, false);
    }

    public AiConversationDtos.Result result(Context context, String text, List<AiConversationDtos.Tool> tools,
                                            String editorId, String draftVersion, boolean repairBindings) {
        var input = (Input) context.sceneState();
        Draft scope = input.draft();
        if ("guide".equals(scope.opening().action())) {
            var guidance = CreationGuidance.answer(scope.opening(), answerObject(text), scope.guidance(), JSON);
            return response(context, Plan.guidance(guidance), editorId, draftVersion);
        }
        if ("illustrate".equals(scope.opening().action())) {
            var agent = catalog.illustrator(context.resourceId(), scope.opening(), scope.snapshot().datasets());
            return response(context, agent.answer(answerObject(text), context.resourceName(), input.previousArt()), editorId, draftVersion);
        }
        if ("route".equals(scope.opening().action())) {
            return response(context, VisualizationIntentRouter.answer(text, context.resourceName(), scope.opening(), scope.unresolved()), editorId, draftVersion);
        }
        if (scope.opening().filterChoice() != null || scope.opening().chartChoice() != null) {
            var selected = ((Input)context.sceneState()).selectedDraft();
            if (selected==null) throw AiErrors.error("scope_changed");
            return response(context,selected,editorId,draftVersion);
        }
        try {
            if ("check".equals(scope.opening().action())) {
                var inspector = new VisualizationPageCheck(scope.opening(), scope.snapshot().datasets());
                var layout = scope.opening().checkLayout();
                var render = layout == null ? null : layout.render();
                var answer = render != null && render.designer() != null ? VisualizationDesigner.decode(JSON, text)
                        : VisualizationRepair.scopeEvidence(answerObject(text));
                return response(context, inspector.answer(answer, context.resourceName()), editorId, draftVersion);
            }
            var decoded = decodeAnswer(text, "arrange".equals(scope.opening().action()));
            var object = VisualizationRepair.scopeEvidence(decoded.object());
            var report = "create".equals(scope.opening().action())
                    ? ScreenReportCompiler.expand(object, scope.opening(), scope.aliases()) : null;
            if ("create".equals(scope.opening().action())) PageSpecCompiler.expand(object, scope.aliases());
            if (object.has("illustration")) throw new InvalidAnswer("插画候选只由插画设计步骤提供。");
            if (object.has("readingSuggestions") || object.has("checkFocus") || object.has("layoutSuggestions") || object.has("stylePeerGroups"))
                throw new InvalidAnswer("Only the read-only page check can return editorial findings.");
            if ("arrange".equals(scope.opening().action())) {
                var pending = ((Input) context.sceneState()).pending();
                var proposal = new VisualizationArrangement(scope.opening())
                        .answer(object, context.resourceName(), pending, decoded.discardSummary());
                return response(context, proposal, editorId, draftVersion);
            }
            if (object.has("dataPreparation")) {
                var preparation = VisualizationDataAgent.preparation(object, context.resourceName(), scope.opening(),
                        scope.aliases(), scope.snapshot().datasets());
                return response(context, preparation, editorId, draftVersion);
            }
            if (object.has("route")) throw new InvalidAnswer("Only a routing turn may return a route decision.");
            if (object.has("filterChoices")) throw new InvalidAnswer("Field choices are generated by the editor.");
            if (object.has("deletionMovableIds")) throw new InvalidAnswer("Deletion layout permissions are assigned by the editor.");
            var nativeEdit = ((Input) context.sceneState()).nativeEdit();
            if ("create".equals(scope.opening().action()) || "add".equals(scope.opening().action()))
                CreationPlanRevision.removeSelectionEcho(object, scope.opening().datasetIds(), scope.aliases());
            if ("add".equals(scope.opening().action())) NativeChartSpec.wrapSingleChart(object);
            if (object.has("inheritScope")) input.memory().expand(object);
            if (compactChart(scope.opening()) && object.has("analyze") && !object.remove("analyze").isBoolean())
                throw new InvalidAnswer("analyze 只接受布尔值。");
            if (Set.of("create", "add", "modify").contains(scope.opening().action()))
                VisualizationRepair.normalizeQuestions(object);
            if (compactChart(scope.opening()) && input.additions().canAddChart())
                NativeChartSpec.portableAddition(object, input.additions());
            if (compactChart(scope.opening()) && input.additions().canAddChart()
                    && (object.has("changes") && !NativeChartSpec.singleNativeAddition(object, input.additions())
                    || object.has("op") || object.path("charts").size() > 1
                    || !object.path("queries").isEmpty()))
                throw new InvalidAnswer("仅提交一张图。标准图用 charts。需要原生轴时只在 changes 提交一个 "
                        + "addComponent，使用 nativeCharts 中的原生图型和完整数据绑定，不附加位置或其他操作。");
            var filtering=filters(scope);
            normalizeInsertionPlacement(scope.opening(), object);
            boolean fixedScope = ("create".equals(scope.opening().action()) || VisualizationComposition.separateQueryStep(scope.opening()))
                    && object.has("fixedFilterQuote");
            String scopeQuote = fixedScope ? object.path("fixedFilterQuote").textValue() : null;
            if (fixedScope && !VisualizationIntentRouter.quoted(object.remove("fixedFilterQuote"), scope.opening().purpose()))
                throw new InvalidAnswer("fixedFilterQuote 只摘录作者本轮原话中限定数据范围的短语。仅要求交互查询时省略。");
            if ("create".equals(scope.opening().action()) && object.has("annualExtremaQuote")
                    && !VisualizationIntentRouter.quoted(object.remove("annualExtremaQuote"), scope.opening().purpose()))
                throw new InvalidAnswer("annualExtremaQuote 只摘录本轮明确要求各项跨年极值的原话。");
            if ("create".equals(scope.opening().action()) && object.has("repeatQuote")
                    && !VisualizationIntentRouter.quoted(object.remove("repeatQuote"), scope.opening().purpose()))
                throw new InvalidAnswer("repeatQuote 只摘录作者本轮明确要求的图型、轴位、数量、展示清单或重复展示的原话。");
            boolean hasSelectionScope = object.has("filterScopeQuote");
            if (hasSelectionScope && !VisualizationIntentRouter.quoted(
                    object.remove("filterScopeQuote"), scope.opening().purpose()))
                throw new InvalidAnswer("filterScopeQuote 只摘录本轮明确指定的默认值、局部筛选范围、单期年份查询或替换要求。未指定请省略，历史要求按原对话核对。");
            var requirements = VisualizationSourceRequirements.extract(object, scope.snapshot().datasets(), scope.opening());
            if (requirements.question() != null) {
                return response(context, new Plan(context.resourceName(), "keep", "keep", List.of(), List.of(),
                        List.of(requirements.question()), List.of(), null), editorId, draftVersion);
            }
            var blanks = filtering.normalize(object,
                    nativeEdit == null ? scope.aliases()::get : nativeEdit::datasetForModelAlias,
                    nativeEdit == null ? java.util.function.Function.identity() : nativeEdit::nativeId);
            prepareChartBindings(context, object);
            if (nativeEdit != null) {
                var proposal = nativeEdit.answer(object, context.resourceName());
                VisualizationComposition.checkNewRestrictions(scope.opening(), proposal.changes(), fixedScope);
                var pending = ((Input) context.sceneState()).pending();
                if (VisualizationChartRevision.applies(scope.opening()) && VisualizationChartRevision.lastRevision(pending) != null
                        && proposal.changes() != null && !proposal.changes().isEmpty() && proposal.questions().isEmpty()) {
                    var combined = new ArrayList<>(pending.changes());
                    combined.addAll(proposal.changes());
                    proposal = VisualizationChartRevision.plan(proposal, nativeEdit.validateChanges(combined));
                }
                var plan = filtering.bind(proposal, blanks, ((Input)context.sceneState()).pending());
                VisualizationTaskPlanner.checkResult(scope.opening(), plan);
                if (plan!=proposal && plan.changes()!=null) nativeEdit.validateChanges(plan.changes());
                verifyRemovalReferences(context,plan.changes());
                if (plan.changes() != null && plan.changes().stream().anyMatch(c -> c.values() != null && c.values().containsKey(NativePivotFormulas.PATH)))
                    pivotFormulas.verify(plan,scope.opening(),context.resourceId(),scope.snapshot().datasets());
                for (String embedded : NativeCanvasTargets.embedded(plan.changes()))
                    catalog.verifyCanvasTarget(embedded, scope.opening().canvasType());
                return response(context, requirements.verify(plan), editorId, draftVersion);
            }
            if ("add".equals(scope.opening().action()) && (structural(object.path("op").asText())
                    || object.hasNonNull("changes"))) {
                var description = object.has("changes") ? additionEnvelope(object, context.resourceName()) : context.resourceName();
                var operations = object.has("changes") ? object.get("changes") : JSON.createArrayNode().add(object);
                if (!operations.isArray() || operations.isEmpty() || operations.size() > 384)
                    throw new InvalidAnswer("Provide a nonempty, bounded list of structural changes.");
                var changes = new ArrayList<NativeChange>();
                for (var operation : operations) {
                    String op = operation.path("op").asText();
                    boolean move = "set".equals(op);
                    if (!operation.isObject() || !structural(op) || operation.size() != (move ? 4 : 3))
                        throw new InvalidAnswer("Include each addition, deletion or dashboard grid set as a complete native operation.");
                    var proposed = JSON.treeToValue(operation, NativeChange.class);
                    if (NativeStructureEdits.DELETE.equals(op) || move) {
                        if (!operation.path("id").isTextual()) throw new InvalidAnswer("Choose an existing component id for each grid edit or deletion.");
                        changes.add(proposed);
                        continue;
                    }
                    changes.add(NativeComponentAdditions.OP.equals(proposed.op())
                            ? ((Input)context.sceneState()).additions().fromModel(proposed,scope.aliases()::get,scope.aliases()::get)
                            : queryChange(scope, proposed, false));
                }
                var arranged = DashboardChartSlots.resolveAuto(scope.opening(), changes, scope.unresolved());
                arranged = DashboardAdditionGrid.resolveTop(scope.opening(), arranged);
                validateStructure(scope, arranged);
                verifyRemovalReferences(context, arranged);
                var plan = new Plan(description, "keep", "keep", List.of(), List.of(), List.of(), List.of(),
                        null, null, List.copyOf(arranged), null);
                var bound = filtering.bind(plan, blanks, ((Input)context.sceneState()).pending());
                if (bound.changes()!=null) {
                    validateStructure(scope, bound.changes());
                    for (var change : bound.changes()) if (NativeChartBindings.ADD_QUERY.equals(change.op())) queryChange(scope,change,true);
                }
                return response(context, requirements.verify(bound), editorId, draftVersion);
            }
            // Legacy layout proposals supply an intent and the server computes their grid.
            if (object.hasNonNull("placements") || object.hasNonNull("changes") || object.hasNonNull("contextReads"))
                throw AiErrors.error("response_invalid");
            boolean dashboardLayout = DashboardLayoutSuggestion.applies(scope.opening());
            JsonNode row = dashboardLayout ? object.remove("indicatorRow") : null;
            // Some models return just one note as a string. Keep the same length and
            // content checks as for an array and never coerce operations or bindings.
            if (object.path("advice").isTextual()) {
                var note = object.remove("advice").textValue();
                var notes = object.putArray("advice");
                if (!note.isBlank()) notes.add(note);
            }
            Set<String> allTargets = Set.of();
            if ("create".equals(scope.opening().action()) || "add".equals(scope.opening().action()))
                allTargets = CreationPlanRevision.normalizeBindings(object, scope.aliases());
            var pictures = "add".equals(scope.opening().action()) ? NativeChartSpec.chartPictures(object) : null;
            if ("add".equals(scope.opening().action())) NativeChartSpec.checkSingleChartAliases(object, scope.aliases());
            decode(object, scope.aliases());
            if ("create".equals(scope.opening().action()) && scope.opening().plan() == null)
                CreationContentReview.checkSelectedSources(object, scope.opening().datasetIds(), scope.snapshot().datasets(), scope.aliases());
            var validator = new VisualizationPlanValidator(scope.snapshot().datasets(), scope.opening());
            if ("create".equals(scope.opening().action())) {
                CreationPlanRevision.globalFont(object, scope.opening());
                CreationPlanRevision.generatedAxes(object, scope.opening());
            }
            var nativeTypes = "create".equals(scope.opening().action()) ? CreationPlanRevision.nativeTypes(object) : null;
            boolean keepReport = object.path("reuseContent").asBoolean() && input.pending() != null
                    && input.pending().design() != null && input.pending().design().report() != null
                    && "create".equals(scope.opening().action());
            var proposed = "create".equals(scope.opening().action())
                    ? CreationPlanRevision.read(JSON, object,
                            CreationSurface.of(scope.opening().canvasType(), scope.opening().creationFrame()), scope.opening().plan())
                    : JSON.treeToValue(object, Plan.class);
            if ("add".equals(scope.opening().action()) && items(proposed.charts(), 64).isEmpty()
                    && items(proposed.queries(), 32).isEmpty() && strings(proposed.questions(), 32, 1000).isEmpty())
                throw new InvalidAnswer("No executable additions were returned. Return the complete requested batch in changes with authorized chart bindings and native query conditions; descriptions alone cannot be applied.");
            if ("create".equals(scope.opening().action()) && !VisualizationPlanValidator.validCreationLayout(proposed)) {
                throw new InvalidAnswer("请返回完整图表和查询方案。每张图的 slot 要有行号 row（1 至 64）和相对宽度 weight（1 至 12）；查询条件共用一个独立行，queries 中的 row（0 至 65）须一致，且不能与图表同行。");
            }
            var additions = ((Input)context.sceneState()).additions();
            if ("add".equals(scope.opening().action()) && additions.hasFilterSources() && items(proposed.questions(), 32).isEmpty())
                items(proposed.charts(), 64).forEach(additions::checkPortableScope);
            // A multi-source response may use the creation schema. Preserve every independent
            // chart as an authorized native addition instead of reducing it to a single-chart turn.
            if ("add".equals(scope.opening().action()) && items(proposed.charts(), 64).size() > 1
                    && items(proposed.queries(), 32).isEmpty() && items(proposed.questions(), 32).isEmpty()
                    && proposed.charts().stream().map(Chart::datasetId).distinct().count() > 1
                    && proposed.charts().stream().allMatch(c -> items(c.questions(), 12).isEmpty() && additions.hasChart(c.type())
                        && items(scope.opening().components(), 128).stream().noneMatch(existing -> existing.id().equals(c.key())))) {
                if (items(scope.opening().components(), 128).size() + proposed.charts().size() > 128)
                    throw new InvalidAnswer("Current editor layer is full.");
                var batch = proposed.charts().stream().map(chart -> additions.normalize(chart, pictures)).toList();
                var arranged = DashboardChartSlots.resolveAuto(scope.opening(), batch, scope.unresolved());
                arranged = DashboardAdditionGrid.resolveTop(scope.opening(), arranged);
                validateStructure(scope, arranged);
                String title = proposed.name() == null || proposed.name().isBlank() ? context.resourceName() : text(proposed.name(), 100);
                var nativePlan = new Plan(title, "keep", "keep", List.of(), List.of(), List.of(), List.of(),
                        null, null, List.copyOf(arranged), null);
                return response(context, requirements.verify(nativePlan), editorId, draftVersion);
            }
            if ("create".equals(scope.opening().action()) && scope.opening().plan() == null)
                proposed = CreationContentReview.calendarScope(proposed, scope.snapshot().datasets(), scopeQuote, scope.opening().purpose());
            var requested = validator.forRequestedAction(proposed, context.resourceName());
            if ("add".equals(scope.opening().action()) && requested.charts().size() == 1) {
                var chart = requested.charts().getFirst();
                if (!VisualizationPlanValidator.standardChart(chart.type()) && additions.hasChart(chart.type())) {
                    if (items(proposed.charts(),64).size() != 1 || !items(proposed.queries(),32).isEmpty())
                        throw new InvalidAnswer("Return all requested additions in one changes array, with their native bindings and query conditions.");
                    var questions = new ArrayList<>(strings(requested.questions(),32,1000));
                    questions.addAll(strings(chart.questions(),12,1000));
                    List<NativeChange> changes = null;
                    if (questions.isEmpty()) {
                        if (items(scope.opening().components(),128).size() >= 128) throw new InvalidAnswer("Current editor layer is full.");
                        changes = List.of(additions.normalize(chart, pictures));
                    }
                    var fixed = new Plan(text(requested.name(),100),"keep","keep",List.of(),List.of(),List.copyOf(questions),
                            strings(requested.advice(),64,1000),null,null,changes,null);
                    return new AiConversationDtos.Result("VISUALIZATION_PLAN",questions.isEmpty() ? fixed.name() : String.join("\n",questions),
                            null,context.resourceId(),context.resourceName(),context.revision(),editorId,draftVersion,List.of(),null,requirements.verify(fixed),null);
                }
            }
            var plan = validator.review(requested, repairBindings, input.pending() == null);
            if (!hasSelectionScope && input.pending() == null && CreationBrief.initial(scope.opening()))
                plan = CreationContentReview.clearDuplicateDateDefaults(plan, scopeQuote);
            if (!allTargets.isEmpty() && "create".equals(scope.opening().action()) && scope.opening().plan() == null)
                plan = CreationContentReview.eligibleTargets(plan, allTargets);
            if (input.pending() == null && CreationBrief.initial(scope.opening()) && !CreationBrief.placed(scope.opening()))
                plan = CreationContentReview.distinguishControls(plan, scope.snapshot().datasets());
            if (report == null && input.pending() == null && CreationBrief.initial(scope.opening()))
                plan = CreationValueReview.alignPieCategories(plan);
            if (report != null) plan = report.finish(plan, scope.snapshot().datasets());
            else if (keepReport && CreationLayoutAgent.eligible(plan)) {
                // A verified presentation-only follow-up has no creation slots. Its field indexes
                // still refer to the original ordered axes and the already authorized picture.
                check(plan.charts().equals(input.pending().charts()) && plan.queries().equals(input.pending().queries()));
                plan = plan.withDesign(input.pending().design()).withIllustration(input.pending().illustration());
            }
            if ("add".equals(scope.opening().action()))
                plan = additions.withChartPicture(plan, pictures, input.pending());
            if (CreationPlanRevision.inEditor(scope.opening()) && input.pending() != null && CreationLayoutAgent.eligible(plan)
                    && plan.charts().stream().allMatch(chart -> chart.slot() != null)) {
                plan = CreationDesignAgent.inherit(plan, CreationFindings.retainedDesign(input.pending(), plan, scopeQuote));
                plan = CreationDesignAgent.respectChartTypes(plan, nativeTypes);
            }
            if (dashboardLayout) {
                plan = DashboardLayoutSuggestion.resolve(scope.opening(), plan, row == null || row.isNull() ? null : row.asText(), context.resourceName());
            }
            if (!scope.unresolved().isEmpty() && Set.of("layout", "check").contains(scope.opening().action())) {
                var advice = new ArrayList<>(plan.advice().subList(0, Math.min(plan.advice().size(), 63)));
                String ids = String.join(", ", scope.unresolved().stream().limit(10).toList());
                if (scope.unresolved().size() > 10) ids += " …";
                advice.add(io.dataease.i18n.Translator.get("i18n_ai_visualization_unresolved_components", ids));
                plan = new Plan(plan.name(), plan.layout(), plan.theme(), plan.charts(), plan.queries(),
                        plan.questions(), List.copyOf(advice), plan.fontSize(), plan.placements());
            }
            String summary = plan.questions().isEmpty() ? plan.name() : String.join("\n", plan.questions());
            return new AiConversationDtos.Result("VISUALIZATION_PLAN", summary, null, context.resourceId(),
                    context.resourceName(), context.revision(), editorId, draftVersion, List.of(), null, requirements.verify(plan, "create".equals(scope.opening().action())), null);
        } catch (JsonMappingException malformed) {
            throw VisualizationRepair.shapeError(malformed);
        } catch (JsonProcessingException | AiErrors.Failure malformed) {
            throw AiErrors.error("response_invalid");
        }
    }

    static ObjectNode answerObject(String text) {
        return decodeAnswer(text, false).object();
    }

    static VisualizationRepair.Decoded decodeAnswer(String text, boolean arrangement) {
        String content = text.strip();
        if (content.startsWith("```json\n") && content.endsWith("\n```")) {
            content = content.substring(8, content.length() - 4);
        }
        try {
            return VisualizationRepair.decode(JSON, content, arrangement);
        } catch (JsonProcessingException invalid) {
            throw AiErrors.error("response_invalid");
        }
    }

    /** A top insertion displaces existing dashboard rows. Keep unpositioned additions in native free space. */
    private static void normalizeInsertionPlacement(Open opening, ObjectNode response) {
        var route = opening.route();
        if (route == null || !"add".equals(route.action()) || route.placementIntent() != null
                || opening.components() == null || opening.components().isEmpty()) return;
        var operations = response.path("changes").isArray() ? response.path("changes") : List.of(response);
        for (var operation : operations) {
            if (addition(operation.path("op").asText()) && operation.get("values") instanceof ObjectNode values
                    && "top".equals(values.path(NativeStructureEdits.PLACEMENT).textValue())) {
                values.put(NativeStructureEdits.PLACEMENT, "auto");
            }
        }
    }

    private static void prepareChartBindings(Context context, ObjectNode response) {
        var input = (Input) context.sceneState();
        var open = input.draft().opening();
        if (!"add".equals(open.action()) && input.nativeEdit() == null) return;
        var composition = open.route() != null && "compose".equals(open.route().specialist())
                ? new VisualizationComposition(input.additions().directory().getOrDefault("UserView", Map.of())) : null;
        var operations = response.path("changes").isArray() ? response.path("changes") : List.of(response);
        for (var operation : operations) {
            if (!(operation.path("values") instanceof ObjectNode values)) continue;
            var op = operation.path("op").asText();
            if (composition != null && "set".equals(op) && "canvasViewInfo".equals(operation.path("scope").asText()))
                composition.resolve(values, "/type");
            if (!NativeComponentAdditions.OP.equals(op) || !"UserView".equals(values.path("/component").asText())) continue;
            if (composition != null) composition.resolve(values, "/innerType");
            var kind = values.path("/innerType").asText();
            if (Set.of("rich-text", "picture-group").contains(kind) || !input.additions().dataChart(kind)) continue;
            if (composition != null || "add".equals(open.action())) VisualizationComposition.normalizeNewChart(values);
            var binding = values.path(NativeComponentAdditions.BINDINGS);
            if (composition != null && input.nativeEdit() != null) input.nativeEdit().inheritMetricUnit(binding);
            var empty = values.remove("/empty");
            if (empty != null && (!empty.isBoolean() || !empty.booleanValue())) {
                throw new InvalidAnswer("The explicit empty-chart marker must be true.");
            }
            var axes = binding.path("axes");
            if (axes.isObject() && java.util.stream.StreamSupport.stream(axes.spliterator(), false)
                    .anyMatch(refs -> refs.isArray() && !refs.isEmpty())) {
                if (Set.of("bar", "line", "pie").contains(kind)
                        && (axes.path("/xAxis").isEmpty() || axes.path("/yAxis").isEmpty()))
                    throw new InvalidAnswer("Bind both a verified dimension on /xAxis and a metric on /yAxis for this data chart.");
                if ("indicator".equals(kind) && axes.path("/yAxis").isEmpty())
                    throw new InvalidAnswer("Bind a verified metric on /yAxis for this indicator.");
                continue;
            }
            if (empty != null) continue;
            throw new InvalidAnswer("This data chart has no bound axes. Use the authorized dataset and verified dimensions/measures in /bindings.axes. Follow the requested metric and targets. When there is no suitable data or a named field is unavailable, ask one specific clarifying question.");
        }
        if (composition != null) composition.foldMirroredTypes(response.path("changes"));
    }

    /** Accept neutral Plan metadata around an ADD batch; all actual edits must be represented in changes. */
    private static String additionEnvelope(ObjectNode object, String fallbackName) {
        var allowed = Set.of("changes", "name", "layout", "theme", "charts", "queries", "questions", "advice",
                "placements", "contextReads", "fontSize");
        var keys = new HashSet<String>();
        object.fieldNames().forEachRemaining(keys::add);
        boolean neutral = allowed.containsAll(keys) && !object.hasNonNull("fontSize");
        for (String key : List.of("charts", "queries", "questions", "placements", "contextReads"))
            neutral &= !object.hasNonNull(key) || object.get(key).isArray() && object.get(key).isEmpty();
        for (String key : List.of("layout", "theme"))
            neutral &= !object.hasNonNull(key) || "keep".equals(object.get(key).textValue());
        if (!neutral) throw new InvalidAnswer("Represent every requested edit in changes. Keep theme/layout unchanged and omit separate charts, queries, questions or placements in a structural batch.");
        if (object.hasNonNull("advice")) {
            var advice = object.get("advice");
            if (!advice.isArray() || advice.size() > 64) throw new InvalidAnswer("Advice must be a list of short strings.");
            for (var line : advice) {
                var note = line.isObject() && line.size() == 1 ? line.path("text") : line;
                if (!note.isTextual() || note.textValue().length() > 1000)
                    throw new InvalidAnswer("Advice must contain only short text notes.");
            }
        }
        if (!object.hasNonNull("name")) return fallbackName;
        return text(object.get("name").textValue(), 100);
    }

    private static NativeChange queryChange(Draft scope, NativeChange proposed, boolean encode) {
        var components = items(scope.opening().components(), 128);
        NativeChartBindings.requireQueryAddition(proposed);
        var chartSources = new HashMap<String, String>();
        for (var component : components) {
            if (component.datasetId() != null && !scope.unresolved().contains(component.id()))
                chartSources.put(component.id(), component.datasetId());
        }
        Map<String, String> lookup = scope.aliases();
        if (encode) {
            var reverse = new HashMap<String, String>();
            scope.aliases().forEach((alias, id) -> reverse.put(id, alias));
            lookup = reverse;
        }
        var rows = NativeChartBindings.queryConditions(proposed.values().get(NativeChartBindings.CONDITIONS),
                lookup::get, lookup::get, id -> chartSources.containsKey(id) ? (String) id : null);
        var values = new LinkedHashMap<>(proposed.values());
        values.put(NativeChartBindings.CONDITIONS, rows);
        if (encode) values.remove(NativeChartBindings.INCLUDE_NEW);
        var change = new NativeChange(proposed.op(), proposed.scope(), null, values, null, null);
        return change;
    }

    public Plan validateApplication(Context context, String action, String canvasType, String resourceId, Plan plan) {
        return validateApplication(context, action, canvasType, resourceId, plan, null);
    }

    public Plan validateApplication(Context context, String action, String canvasType, String resourceId, Plan plan, Plan delivered) {
        Draft scope = ((Input) context.sceneState()).draft();
        if (Set.of("route", "guide").contains(scope.opening().action())
                || plan != null && (plan.route() != null || plan.dataPreparation() != null || plan.guidance() != null))
            throw AiErrors.error("scope_changed");
        if (plan != null && (plan.visualRepairs() != null || plan.imageFindings() != null || plan.visualDecision() != null) && !"check".equals(action))
            throw AiErrors.error("scope_changed");
        if (!Objects.equals(plan == null ? null : plan.deletionMovableIds(), delivered == null ? null : delivered.deletionMovableIds()))
            throw AiErrors.error("scope_changed");
        if (!Objects.equals(scope.opening().canvasType(), canvasType) || !Objects.equals(context.resourceId(), resourceId)
                || !Objects.equals(scope.opening().action(), action)) {
            throw AiErrors.error(context.resourceId().startsWith("new:") ? "forbidden" : "scope_changed");
        }
        if (!Objects.equals(plan == null ? null : plan.illustration(), delivered == null ? null : delivered.illustration())
                || !Objects.equals(plan == null ? null : plan.illustrationFor(true),
                delivered == null ? null : delivered.illustrationFor(true))) throw AiErrors.error("scope_changed");
        // The author may switch thumbnails without another inference. Recheck the receipt
        // and current editor access to all the supplied choices, including on whole pages.
        if (plan != null && (plan.illustration() != null || plan.illustrationFor(true) != null)) {
            try {
                for (var offer : new Illustration[]{plan.illustration(), plan.illustrationFor(true)}) {
                    if (offer == null) continue;
                    for (var asset : offer.choices()) {
                        if (!catalog.pageImageAvailable(resourceId, scope.opening(), asset))
                            throw AiErrors.error("scope_changed");
                    }
                }
            } catch (InvalidAnswer missing) {
                throw AiErrors.error("scope_changed");
            }
        }
        if ("illustrate".equals(action)) {
            if (delivered == null || !delivered.equals(plan) || plan.illustration() == null)
                throw AiErrors.error("scope_changed");
            return delivered;
        }
        if ("check".equals(action)) {
            // The editor verifies the report before applying its own user-selected deterministic fixes.
            if (delivered == null || !delivered.equals(plan) || delivered.changes() != null
                    || delivered.placements() != null || delivered.route() != null || !delivered.charts().isEmpty()
                    || !delivered.queries().isEmpty()) throw AiErrors.error("scope_changed");
            return delivered;
        }
        if ("arrange".equals(action)) {
            if (delivered == null || !delivered.equals(plan) || delivered.changes() == null || delivered.changes().isEmpty())
                throw AiErrors.error("scope_changed");
            return delivered;
        }
        if (scope.opening().chartChoice() != null) {
            var signed = ((Input) context.sceneState()).selectedDraft();
            if (signed == null || !signed.equals(plan) || !signed.equals(delivered)) throw AiErrors.error("scope_changed");
            if (signed.changes() == null) return signed;
        }
        if (scope.opening().filterChoice() != null && scope.opening().filterChoice().componentId() != null) {
            var expected = ((Input) context.sceneState()).selectedDraft();
            if (expected == null || !expected.equals(delivered) || !expected.equals(plan)) throw AiErrors.error("scope_changed");
            AppliedFilterSelection.validate(expected, scope.opening(), scope.unresolved(), scope.snapshot().datasets());
            return expected;
        }
        if (scope.opening().nativeEdit() != null) {
            if (delivered == null || delivered.changes() == null || delivered.changes().isEmpty() || !delivered.equals(plan))
                throw AiErrors.error("scope_changed");
            if (delivered.changes() != null && delivered.changes().stream().anyMatch(c -> c.values() != null && c.values().containsKey(NativePivotFormulas.PATH)))
                pivotFormulas.verify(delivered,scope.opening(),context.resourceId(),scope.snapshot().datasets());
            for (String embedded : NativeCanvasTargets.embedded(delivered.changes())) catalog.verifyCanvasTarget(embedded, canvasType);
            NativeMaterialSelection.verify(delivered.changes(), ((Input) context.sceneState()).nativeEdit().materialSelector);
            String subjectId = NativeSubjectTemplates.selected(delivered.changes());
            if (subjectId != null) {
                var latest = catalog.subjects().stream().filter(row -> row.id().equals(subjectId)).findFirst().orElse(null);
                if (!((Input) context.sceneState()).nativeEdit().subjects.matches(subjectId, latest)) throw AiErrors.error("scope_changed");
            }
            verifyComponentSources(context, delivered);
            return delivered;
        }
        if ("add".equals(action) && delivered != null && delivered.changes() != null) {
            if (!delivered.equals(plan) || delivered.changes().isEmpty()
                    || !delivered.changes().stream().allMatch(change -> structural(change.op()))) throw AiErrors.error("scope_changed");
            try { validateStructure(scope,delivered.changes()); }
            catch (InvalidAnswer changed) { throw AiErrors.error("scope_changed"); }
            verifyComponentSources(context, delivered);
            return delivered;
        }
        if (DashboardLayoutSuggestion.applies(scope.opening())) {
            if (delivered == null || delivered.placements() == null || !delivered.equals(plan)) throw AiErrors.error("scope_changed");
            return delivered;
        }
        check(plan != null && plan.placements() == null && plan.changes() == null && plan.contextReads() == null);
        if (CreationPlanRevision.inEditor(scope.opening()) && !plan.equals(delivered)) throw AiErrors.error("scope_changed");
        var verified = new VisualizationPlanValidator(scope.snapshot().datasets(), scope.opening()).validate(plan, true);
        if ("create".equals(action) || "add".equals(action)) {
            if (!Objects.equals(plan.design(), delivered == null ? null : delivered.design())) throw AiErrors.error("scope_changed");
            if (plan.design() != null) {
                var asset = plan.design().asset();
                try {
                    var effects = plan.design().effects();
                    var backdrop = effects == null ? null : effects.backdrop();
                    if (backdrop != null && !catalog.pageImageAvailable(context.resourceId(), scope.opening(), backdrop))
                        throw AiErrors.error("scope_changed");
                    if (asset != null && (plan.illustration() == null || !plan.illustration().choices().contains(asset))) {
                        if (!catalog.pageImageAvailable(context.resourceId(), scope.opening(), asset))
                            throw AiErrors.error("scope_changed");
                    }
                    if (!plan.design().cardImages().isEmpty()) {
                        CreationCardImages.verify(plan.design(), catalog.cardPictures(context.resourceId(), scope.opening()),
                                name -> catalog.pageMaterial(context.resourceId(), scope.opening(), name));
                    }
                } catch (InvalidAnswer unavailable) {
                    throw AiErrors.error("scope_changed");
                }
                verified = CreationDesignAgent.inherit(verified, plan.design()).withIllustration(plan.illustration());
            }
        }
        if ("create".equals(action)) {
            for (var chart : verified.charts()) {
                var layer = chart.slot() == null ? null : chart.slot().overlay();
                if (layer != null && !CreationLayoutAgent.hasOverlay(delivered, chart.key(), layer))
                    throw AiErrors.error("scope_changed");
            }
        }
        return verified;
    }

    private static void validateStructure(Draft scope, List<NativeChange> changes) {
        var components = items(scope.opening().components(),128);
        var deletable = components.stream().filter(NativeStructureEdits::canDelete)
                .map(io.dataease.api.ai.conversation.AiVisualizationDtos.Component::id)
                .filter(id -> !scope.unresolved().contains(id)).collect(Collectors.toSet());
        var removed = NativeStructureEdits.check(changes, components.size(), deletable::contains);
        DashboardAdditionGrid.validate(scope.opening(), scope.unresolved(), changes, removed);
        if (changes.stream().anyMatch(c -> NativeChartBindings.ADD_QUERY.equals(c.op()))) {
            var sources = new HashMap<String, String>();
            for (var c : components) {
                if (c.datasetId() != null && !scope.unresolved().contains(c.id()) && !removed.contains(c.id())) sources.put(c.id(), c.datasetId());
            }
            new NativeChartBindings(scope.snapshot().datasets()).validate(changes, sources, Map.of(), Map.of(), Map.of());
        }
    }

    private static boolean structural(String op) {
        return addition(op) || NativeStructureEdits.DELETE.equals(op) || "set".equals(op);
    }

    private static boolean addition(String op) {
        return NativeChartBindings.ADD_QUERY.equals(op) || NativeComponentAdditions.OP.equals(op);
    }

    private void verifyRemovalReferences(Context context, List<NativeChange> changes) {
        if (changes == null) return;
        var removed = changes.stream().filter(change -> NativeStructureEdits.DELETE.equals(change.op()))
                .map(NativeChange::id).collect(Collectors.toSet());
        if (removed.isEmpty()) return;
        var opening = ((Input)context.sceneState()).draft().opening();
        var candidates = NativeStructureEdits.localMembers(removed,items(opening.components(),128));
        if (catalog.hasDeletionReferences(context.resourceId(),removed,candidates))
            throw new InvalidAnswer("A component requested for deletion is still bound to an editor rule. Ask the author to remove the binding before deleting the component.");
    }

    private void verifyComponentSources(Context context, Plan delivered) {
        var additions = ((Input)context.sceneState()).additions();
        try {
            verifyRemovalReferences(context,delivered.changes());
            for (var change : delivered.changes())
                if (NativeComponentAdditions.OP.equals(change.op())) additions.validateReceipt(change);
        } catch (InvalidAnswer changed) {
            throw AiErrors.error("scope_changed");
        }
    }

    static String json(Object value) {
        try { return JSON.writeValueAsString(value); }
        catch (JsonProcessingException invalid) { throw AiErrors.error("invalid"); }
    }

    private static void encode(JsonNode data, Map<String, String> aliases) {
        var ids = new HashMap<String, String>();
        var fields = new HashMap<String, Map<String, String>>();
        for (var entry : aliases.entrySet()) {
            String token = entry.getKey();
            int at = token.indexOf('F');
            if (at < 0) ids.put(entry.getValue(), token);
            else fields.computeIfAbsent(token.substring(0, at), ignored -> new HashMap<>()).put(entry.getValue(), token);
        }
        encodeNode(data, null, ids, fields);
    }

    private static void encodeNode(JsonNode data, String inherited, Map<String, String> ids, Map<String, Map<String, String>> fields) {
        if (data instanceof ObjectNode o) {
            String ds = o.hasNonNull("datasetId") ? ids.get(o.path("datasetId").asText()) : inherited;
            if (ds != null) {
                if (o.has("datasetId")) o.put("datasetId", ds);
                var index = fields.getOrDefault(ds, Map.of());
                if (o.hasNonNull("fieldId")) o.put("fieldId", index.get(o.path("fieldId").asText()));
                if (o.has("fieldIds")) {
                    var arr = JSON.createArrayNode();
                    o.path("fieldIds").forEach(v -> arr.add(index.get(v.asText())));
                    o.set("fieldIds", arr);
                }
            }
            o.forEach(child -> encodeNode(child, ds, ids, fields));
        } else if (data.isArray()) data.forEach(child -> encodeNode(child, inherited, ids, fields));
    }
    private static void decode(JsonNode node, Map<String, String> aliases) {
        if (node instanceof ObjectNode obj) {
            for (String name : List.of("datasetId", "fieldId"))
                if (obj.hasNonNull(name) && aliases.containsKey(obj.get(name).asText()))
                    obj.put(name, aliases.get(obj.get(name).asText()));
        }
        if (node.isContainerNode()) node.forEach(child -> decode(child, aliases));
    }
}

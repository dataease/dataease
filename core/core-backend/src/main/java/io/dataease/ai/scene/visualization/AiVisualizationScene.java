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
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.stream.Collectors;

import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.*;

@Component
public class AiVisualizationScene implements AiConversationScene {
    private static final String INSTRUCTIONS = AiPromptResources.read("visualization-design.md");
    private static final String DASHBOARD_LAYOUT = AiPromptResources.read("dashboard-layout.md");
    private static final String NATIVE_EDIT = AiPromptResources.read("native-visual-edit.md");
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

    private record Draft(Open opening, VisualizationCatalog.Destination destination,
                         VisualizationCatalog.Snapshot snapshot, Map<String, String> aliases, List<String> unresolved, String missingDataset) implements SceneState { }

    public AiVisualizationScene(VisualizationCatalog catalog) { this.catalog = catalog; }
    @Override public String code() { return "visualization-design"; }
    @Override public boolean structuredAnswer() { return true; }
    @Override public boolean editorConversation() { return true; }
    @Override public List<Resource> resources() { return List.of(); }
    @Override public Context resolve(String resourceId, String input) { throw AiErrors.error("invalid"); }
    @Override public boolean applicable(AiConversationDtos.Result result) {
        var plan = result.visualization();
        return plan != null && plan.questions().isEmpty() && plan.contextReads() == null
                && (plan.changes() == null || !plan.changes().isEmpty());
    }

    @Override public Context resolve(AiConversationDtos.Open request) {
        Open initial = request.visualization();
        check(initial != null && request.preview() == null && request.calcField() == null
                && request.isCross() == null && request.systemVariableNames() == null
                && Objects.toString(request.sql(), "").isBlank());
        String action = initial.action();
        var destination = catalog.destination(action, initial.canvasType(), request.resourceId());
        var selected = items(initial.datasetIds(), 128);
        optional(initial.purpose(), 30000);
        boolean inspecting = "layout".equals(action) || "check".equals(action);
        boolean dashboardLayout = DashboardLayoutSuggestion.applies(initial);
        check(initial.nativeEdit() != null || initial.nativeReads() == null);
        var snapshot = catalog.candidates(initial);
        var additions = new NativeComponentAdditions(initial, snapshot.datasets(), catalog::chartPlugins,
                NativeMaterialSelection.inEditorLocale(name -> catalog.namedMaterial(request.resourceId(),initial.canvasType(),name)),
                (resource, component) -> componentReuse.resolve(request.resourceId(), initial.canvasType(), resource, component));
        String missingDataset = VisualizationCandidates.missingName(initial, snapshot.datasets());
        var validator = new VisualizationPlanValidator(snapshot.datasets(), initial);
        var components = items(initial.components(), 128);
        unique(components, io.dataease.api.ai.conversation.AiVisualizationDtos.Component::id);
        var data = new LinkedHashMap<String, Object>();
        data.put("action", action);
        if (selected.isEmpty() && !dashboardLayout)
            data.put("candidateScope", "Locally shortlisted. Ask the author to specify a dataset if these do not fit.");
        data.put("canvasType", initial.canvasType());
        data.put("layout", choice(initial.layout(), LAYOUTS, "keep"));
        data.put("theme", choice(initial.theme(), THEMES, "keep"));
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
            var edit = new NativeVisualEdit(initial, unresolved, seriesNames, snapshot.datasets(), templates,
                    NativeCanvasTargets.requested(initial) ? catalog.canvasTargets() : new NativeCanvasTargets(List.of()), request.resourceId(), external, additions);
            edit.materialSelector = NativeMaterialSelection.inEditorLocale(name -> catalog.namedMaterial(request.resourceId(), initial.canvasType(), name));
            if (initial.nativeReads() != null) for (var read : initial.nativeReads()) {
                if (NativeCanvasTargets.GROUP.equals(read.section()) && "canvasViewInfo".equals(read.scope())
                        && read.id() != null && seriesNames.containsKey(read.id()) && !edit.jumpSources.containsKey(read.id())) {
                    edit.jumpSources.put(read.id(),jumps.describe(VisualizationCatalog.id(request.resourceId()),read.id()));
                }
            }
            String input = json(edit.context());
            if (input.length() > 160_000) throw AiErrors.error("input_limit");
            var state = new Draft(initial, destination, snapshot, Map.of(), List.copyOf(unresolved), null);
            String revision = AiPromptFingerprint.of(new Prompt(json(List.of(destination, snapshot))));
            return new Context(request.resourceId(), destination.name(), revision, NATIVE_EDIT, null, false, null,
                    new Input(state, input, edit, additions));
        }
        if ("modify".equals(action)) {
            var target = validator.target();
            check(!unresolved.contains(target.id()) && !Boolean.TRUE.equals(target.locked()) && snapshot.datasets().stream().anyMatch(ds -> ds.id().equals(target.datasetId())));
        }
        data.put("components", safeComponents);
        if ("add".equals(action)) {
            var menu = additions.directory();
            if (!menu.isEmpty()) {
                data.put("addableComponents",menu);
                data.put("chartAxisGroups",additions.chartAxisGroups());
            }
        }
        if (dashboardLayout) {
            DashboardLayoutSuggestion.addContext(initial, data, unresolved);
            data.put("name", destination.name());
        } else {
            check(initial.dashboardGrid() == null);
        }
        var pendingChanges = initial.plan() == null ? null : initial.plan().changes();
        boolean pendingAdditions = "add".equals(action) && pendingChanges != null && !pendingChanges.isEmpty()
                && pendingChanges.size() <= 384
                && pendingChanges.stream().allMatch(change -> change != null && structural(change.op()));
        if (initial.plan() != null && !inspecting && missingDataset == null && !pendingAdditions) {
            // A previous whole-page proposal can supply context even when the active task is modifying one chart.
            var page = new Open("create", initial.canvasType(), selected, null, initial.draftRevision(), null, null, List.of(), null);
            data.put("previousPlan", new VisualizationPlanValidator(snapshot.datasets(), page).validate(initial.plan(), false));
        }
        var aliases = new LinkedHashMap<String, String>();
        var compact = new ArrayList<Map<String, Object>>();
        int datasetNumber = 0;
        for (var ds : snapshot.datasets()) {
            if (inspecting && !referencedFields.containsKey(ds.id())) continue;
            String token = "D" + (++datasetNumber);
            aliases.put(token, ds.id());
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
        var state = new Draft(initial, destination, snapshot, Map.copyOf(aliases), List.copyOf(unresolved), missingDataset);
        ObjectNode authorData = JSON.valueToTree(data);
        encode(authorData, aliases);
        if (!dashboardLayout) authorData.set("datasets", JSON.valueToTree(compact));
        if (pendingAdditions && missingDataset == null) {
            validateStructure(state,pendingChanges);
            var reverse = new HashMap<String,String>();
            aliases.forEach((alias,id) -> reverse.put(id,alias));
            var previous = pendingChanges.stream().map(change -> NativeChartBindings.ADD_QUERY.equals(change.op())
                    ? queryChange(state,change,true) : NativeStructureEdits.DELETE.equals(change.op()) ? change
                    : additions.forModel(change,reverse::get,reverse::get)).toList();
            if (previous.size() == 1 && addition(previous.getFirst().op())) {
                String key = NativeChartBindings.ADD_QUERY.equals(previous.getFirst().op()) ? "previousAddQuery" : "previousAddComponent";
                authorData.set(key, JSON.valueToTree(previous.getFirst()));
            } else {
                authorData.set("previousAdditions", JSON.valueToTree(previous));
            }
        }
        // An explicitly named, unavailable dataset must be resolved by the author. Its alternatives'
        // metadata stays local until a dataset is selected or named correctly.
        String input = missingDataset == null ? json(authorData)
                : json(Map.of("action", action, "datasetUnavailable", true, "instruction", "Ask the author to choose an available dataset."));
        if (input.length() > 160_000) throw AiErrors.error("input_limit");
        String revision = AiPromptFingerprint.of(new Prompt(json(List.of(destination, snapshot))));
        String operation = switch (action) {
            case "add" -> "Current task: ADD REQUESTED COMPONENTS. For a supported basic chart use the single-chart Plan, or choose the listed native chart and its bindings. "
                    + "For an interactive filter/query control use the addQuery object described above. "
                    + "For an empty control use /conditions=[]. For any other native component choose an exact "
                    + "addableComponents entry. For multiple actions use a changes array. Keep pending additions when also removing a deletable existing component. Specify /placement for each addition in such a batch.";
            case "modify" -> "Current task: MODIFY ONLY THE SELECTED CHART. Return one chart with the selected component ID as key. "
                    + "Return no queries, no page changes and no fontSize. Use the selected chart's present dataset.";
            case "layout" -> "Current task: LAYOUT ONLY. Return no charts or queries.";
            case "check" -> "Current task: CHECK ONLY. Return no charts or queries and give localized advice.";
            default -> "Current task: CREATE A NEW PAGE.";
        };
        String instructions = dashboardLayout ? DASHBOARD_LAYOUT : INSTRUCTIONS + "\n" + operation;
        return new Context(request.resourceId(), destination.name(), revision, instructions, null, false, null,
                new Input(state, input, null, additions));
    }

    private record Input(Draft draft, String metadata, NativeVisualEdit nativeEdit, NativeComponentAdditions additions, String dialogue,
                         List<VisualizationCatalog.Snapshot> dialogueScopes) implements SceneState {
        Input(Draft draft, String metadata, NativeVisualEdit nativeEdit, NativeComponentAdditions additions) {
            this(draft, metadata, nativeEdit, additions, null, List.of());
        }
    }

    public record CompletedTurn(Context source, String request, Plan answer, DialogueTurn reference) { }

    /** Only the bounded author-visible exchange and the authorization dependencies survive projection. */
    public Context withDialogue(Context current, List<CompletedTurn> history) {
        if (history.isEmpty()) return current;
        var input = (Input) current.sceneState();
        var exchanges = new ArrayDeque<Map<String, Object>>();
        var scopes = new LinkedHashSet<VisualizationCatalog.Snapshot>();
        int size = 2; // surrounding JSON array
        for (var item : history.reversed()) {
            Input source = (Input) item.source().sceneState();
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
            if ("pending".equals(item.reference().state()) && item.answer().equals(input.draft.opening().plan()))
                input.additions().retainMedia(item.answer().changes());
            exchanges.addFirst(summary);
            size += required;
            scopes.addAll(requiredScopes);
        }
        if (exchanges.isEmpty()) return current;
        return new Context(current.resourceId(), current.resourceName(), current.revision(), current.instruction(),
                current.selectedTables(), current.isCross(), current.editorResource(),
                new Input(input.draft(), input.metadata(), input.nativeEdit(), input.additions(), json(exchanges), List.copyOf(scopes)));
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
                && !Set.of("check", "layout").contains(b.opening().action());
    }
    @Override public boolean retainsDialogue(Context previous, Context next) {
        // Historical model messages use their original short aliases. A changed catalog uses the
        // explicit previous plan, re-encoded in the current catalog, instead of carrying stale aliases.
        var old = ((Input) previous.sceneState()).draft();
        var current = ((Input) next.sceneState()).draft();
        return old.missingDataset() == null && current.missingDataset() == null && old.aliases().equals(current.aliases());
    }

    @Override public void authorize(Context context) {
        Draft scope = ((Input) context.sceneState()).draft();
        var self = scope.opening();
        var destination = catalog.destination(self.action(), self.canvasType(), context.resourceId());
        if (!scope.destination().equals(destination)) throw AiErrors.error("scope_changed");
        authorizeSnapshot(scope.snapshot());
        for (var historical : ((Input) context.sceneState()).dialogueScopes()) authorizeSnapshot(historical);
    }

    private void authorizeSnapshot(VisualizationCatalog.Snapshot snapshot) {
        var ids = snapshot.datasets().stream().map(Dataset::id).toList();
        if (!snapshot.equals(catalog.read(ids))) throw AiErrors.error("scope_changed");
    }

    @Override public AiConversationDtos.Result result(Context context, String text, List<AiConversationDtos.Tool> tools,
                                                        String editorId, String draftVersion) {
        Draft scope = ((Input) context.sceneState()).draft();
        if (scope.missingDataset() != null) {
            String candidates = VisualizationCandidates.similarNames(scope.missingDataset(), scope.snapshot().datasets());
            String question = io.dataease.i18n.Translator.get("i18n_ai_visualization_missing_dataset", scope.missingDataset());
            if (!candidates.isBlank()) question += " " + io.dataease.i18n.Translator.get("i18n_ai_visualization_dataset_choices", candidates);
            var clarify = new Plan(context.resourceName(), "keep", "keep", List.of(), List.of(), List.of(question), List.of(), null);
            return new AiConversationDtos.Result("VISUALIZATION_PLAN", question, null, context.resourceId(), context.resourceName(),
                    context.revision(), editorId, draftVersion, List.of(), null, clarify, null);
        }
        try {
            String content = text.strip();
            if (content.startsWith("```json\n") && content.endsWith("\n```"))
                content = content.substring(8, content.length() - 4);
            var tree = JSON.readTree(content);
            if (!(tree instanceof ObjectNode object)) throw AiErrors.error("response_invalid");
            var nativeEdit = ((Input) context.sceneState()).nativeEdit();
            if (nativeEdit != null) {
                var plan = nativeEdit.answer(object, context.resourceName());
                verifyRemovalReferences(context,plan.changes());
                if (plan.changes() != null && plan.changes().stream().anyMatch(c -> c.values() != null && c.values().containsKey(NativePivotFormulas.PATH)))
                    pivotFormulas.verify(plan,scope.opening(),context.resourceId(),scope.snapshot().datasets());
                for (String embedded : NativeCanvasTargets.embedded(plan.changes()))
                    catalog.verifyCanvasTarget(embedded, scope.opening().canvasType());
                String summary = plan.questions().isEmpty() ? String.join("\n", plan.advice()) : String.join("\n", plan.questions());
                return new AiConversationDtos.Result("VISUALIZATION_PLAN", summary.isEmpty() ? plan.name() : summary, null,
                        context.resourceId(), context.resourceName(), context.revision(), editorId, draftVersion, List.of(), null, plan, null);
            }
            if ("add".equals(scope.opening().action()) && (structural(object.path("op").asText())
                    || object.size() == 1 && object.has("changes"))) {
                if (object.has("changes") && object.size() != 1)
                    throw new InvalidAnswer("Return a single changes key for a batch of component additions.");
                var operations = object.has("changes") ? object.get("changes") : JSON.createArrayNode().add(object);
                if (!operations.isArray() || operations.isEmpty() || operations.size() > 384)
                    throw new InvalidAnswer("Provide a nonempty, bounded list of structural changes.");
                var changes = new ArrayList<NativeChange>();
                for (var operation : operations) {
                    if (!operation.isObject() || operation.size() != 3 || !structural(operation.path("op").asText()))
                        throw new InvalidAnswer("Use op, scope and values to add a component, or op, scope and id to delete a deletable one.");
                    var proposed = JSON.treeToValue(operation, NativeChange.class);
                    if (NativeStructureEdits.DELETE.equals(proposed.op())) {
                        if (!operation.path("id").isTextual()) throw new InvalidAnswer("Delete requires an existing component id.");
                        changes.add(proposed);
                        continue;
                    }
                    changes.add(NativeComponentAdditions.OP.equals(proposed.op())
                            ? ((Input)context.sceneState()).additions().fromModel(proposed,scope.aliases()::get,scope.aliases()::get)
                            : queryChange(scope, proposed, false));
                }
                validateStructure(scope,changes);
                verifyRemovalReferences(context,changes);
                var plan = new Plan(context.resourceName(), "keep", "keep", List.of(), List.of(), List.of(), List.of(),
                        null, null, List.copyOf(changes), null);
                return new AiConversationDtos.Result("VISUALIZATION_PLAN", plan.name(), null, context.resourceId(),
                        context.resourceName(), context.revision(), editorId, draftVersion, List.of(), null, plan, null);
            }
            // Legacy layout proposals supply an intent and the server computes their grid.
            if (object.hasNonNull("placements") || object.hasNonNull("changes") || object.hasNonNull("contextReads"))
                throw AiErrors.error("response_invalid");
            boolean dashboardLayout = DashboardLayoutSuggestion.applies(scope.opening());
            JsonNode row = dashboardLayout ? object.remove("indicatorRow") : null;
            decode(tree, scope.aliases());
            var validator = new VisualizationPlanValidator(scope.snapshot().datasets(), scope.opening());
            var proposed = JSON.treeToValue(tree, Plan.class);
            var requested = validator.forRequestedAction(proposed, context.resourceName());
            var additions = ((Input)context.sceneState()).additions();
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
                        changes = List.of(additions.normalize(chart));
                    }
                    var fixed = new Plan(text(requested.name(),100),"keep","keep",List.of(),List.of(),List.copyOf(questions),
                            strings(requested.advice(),64,1000),null,null,changes,null);
                    return new AiConversationDtos.Result("VISUALIZATION_PLAN",questions.isEmpty() ? fixed.name() : String.join("\n",questions),
                            null,context.resourceId(),context.resourceName(),context.revision(),editorId,draftVersion,List.of(),null,fixed,null);
                }
            }
            var plan = validator.review(requested);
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
                    context.resourceName(), context.revision(), editorId, draftVersion, List.of(), null, plan, null);
        } catch (JsonProcessingException | AiErrors.Failure malformed) {
            throw AiErrors.error("response_invalid");
        }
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
        var change = new NativeChange(proposed.op(), proposed.scope(), null, values, null, null);
        new NativeChartBindings(scope.snapshot().datasets()).validate(List.of(encode ? proposed : change), chartSources,
                Map.of(), Map.of(), Map.of());
        return change;
    }

    public Plan validateApplication(Context context, String action, String canvasType, String resourceId, Plan plan) {
        return validateApplication(context, action, canvasType, resourceId, plan, null);
    }

    public Plan validateApplication(Context context, String action, String canvasType, String resourceId, Plan plan, Plan delivered) {
        Draft scope = ((Input) context.sceneState()).draft();
        if (!Objects.equals(scope.opening().canvasType(), canvasType) || !Objects.equals(context.resourceId(), resourceId)
                || !Objects.equals(scope.opening().action(), action)) {
            throw AiErrors.error(context.resourceId().startsWith("new:") ? "forbidden" : "scope_changed");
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
        return new VisualizationPlanValidator(scope.snapshot().datasets(), scope.opening()).validate(plan, true);
    }

    private static void validateStructure(Draft scope, List<NativeChange> changes) {
        var components = items(scope.opening().components(),128);
        var deletable = components.stream().filter(NativeStructureEdits::canDelete)
                .map(io.dataease.api.ai.conversation.AiVisualizationDtos.Component::id)
                .filter(id -> !scope.unresolved().contains(id)).collect(Collectors.toSet());
        NativeStructureEdits.check(changes,components.size(),deletable::contains);
    }

    private static boolean structural(String op) {
        return addition(op) || NativeStructureEdits.DELETE.equals(op);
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

    private static String json(Object value) {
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

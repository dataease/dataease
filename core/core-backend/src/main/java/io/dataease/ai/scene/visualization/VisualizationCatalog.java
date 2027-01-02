package io.dataease.ai.scene.visualization;

import io.dataease.ai.security.identity.AiAccess;
import io.dataease.ai.support.AiErrors;
import io.dataease.api.ai.conversation.AiVisualizationDtos;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Dataset;
import io.dataease.api.ai.conversation.AiVisualizationDtos.DatasetEntry;
import io.dataease.api.ai.conversation.AiVisualizationDtos.DatasetFieldsRequest;
import io.dataease.api.ai.conversation.AiVisualizationDtos.DatasetPage;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Field;
import io.dataease.api.ai.conversation.AiVisualizationDtos.FilterField;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Open;
import io.dataease.api.ai.conversation.AiVisualizationDtos.TemplateRequest;
import io.dataease.api.ai.conversation.AiVisualizationDtos.TemplateScene;
import io.dataease.api.permissions.auth.api.InteractiveAuthApi;
import io.dataease.api.permissions.auth.dto.BusiPerCheckDTO;
import io.dataease.api.permissions.dataset.api.ColumnPermissionsApi;
import io.dataease.api.permissions.dataset.api.RowPermissionsApi;
import io.dataease.chart.manage.ChartViewQueryManage;
import io.dataease.chart.util.PercentScale;
import io.dataease.constant.AuthEnum;
import io.dataease.constant.BusiResourceEnum;
import io.dataease.dataset.manage.DatasetGroupManage;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.result.ResultCode;
import com.querydsl.jpa.impl.JPAQueryFactory;
import io.dataease.dao.auto.entity.QCoreDatasetGroup;
import io.dataease.dao.auto.entity.QCoreDatasetTableField;
import io.dataease.extensions.view.dto.ChartViewFieldDTO;
import io.dataease.model.BusiNodeRequest;
import io.dataease.model.BusiNodeVO;
import io.dataease.resource.CoreResourceMoveStore;
import io.dataease.system.manage.CorePermissionManage;
import io.dataease.visualization.server.DataVisualizationServer;
import io.dataease.visualization.server.VisualizationSubjectService;
import io.dataease.visualization.server.VisualizationOuterParamsService;
import io.dataease.visualization.dao.auto.mapper.SnapshotDataVisualizationInfoRepository;
import io.dataease.visualization.dao.auto.entity.QSnapshotVisualizationLinkage;
import io.dataease.visualization.dao.auto.entity.QSnapshotVisualizationLinkJump;
import io.dataease.visualization.dao.auto.entity.QSnapshotVisualizationLinkJumpInfo;
import io.dataease.visualization.dao.auto.entity.QSnapshotVisualizationLinkJumpTargetViewInfo;
import io.dataease.visualization.dao.auto.entity.QSnapshotVisualizationOuterParams;
import io.dataease.visualization.dao.auto.entity.QSnapshotVisualizationOuterParamsInfo;
import io.dataease.visualization.dao.auto.entity.QSnapshotVisualizationOuterParamsTargetViewInfo;
import io.dataease.visualization.dao.auto.entity.QVisualizationLinkJumpInfo;
import io.dataease.visualization.dao.auto.entity.QVisualizationLinkJumpTargetViewInfo;
import com.fasterxml.jackson.databind.JsonNode;
import io.dataease.utils.JsonUtil;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.regex.Pattern;

@Component
public class VisualizationCatalog {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(VisualizationCatalog.class);
    private static final int DIRECTORY_PAGE_SIZE = 256;
    private static final Pattern UNSAVED_CANVAS = Pattern.compile(AiVisualizationDtos.UNSAVED_CANVAS);
    @Resource
    private ObjectProvider<io.dataease.api.material.MaterialApi> materialSelector;
    @Resource
    private IllustrationArchive artwork;
    @Resource
    private ReferenceTemplates references;

    @Resource
    private ReferenceArtwork ornaments;

    public List<String> ornaments(AiVisualizationDtos.OrnamentRequest request) {
        return inEditor(request.canvasType(), request.resourceId(), () -> ornaments.render(request.ornaments()));
    }

    @Resource
    private NativeTemplateReader templateReader;

    public io.dataease.api.ai.conversation.AiVisualizationTemplate template(TemplateRequest request) {
        return inEditor(request.canvasType(), request.resourceId(), () -> templateReader.read(request));
    }

    public TemplateScene reference(TemplateRequest request) {
        return inEditor(request.canvasType(), request.resourceId(), () -> references.load(request));
    }

    private <T> T inEditor(String canvasType, String resourceId, java.util.function.Supplier<T> work) {
        var actor = access.capture();
        access.verify(actor, false);
        if (io.dataease.permission.util.V3UserUtil.getLink() != null) throw AiErrors.error("forbidden");
        var target = destination(canvasType, resourceId, false);
        var scene = work.get();
        access.verify(actor, false);
        if (!target.equals(destination(canvasType, resourceId, false))) throw AiErrors.error("scope_changed");
        return scene;
    }

    String namedMaterial(String resourceId, String type, String name) {
        return NativeMaterialSelection.find(materialSelector.getIfAvailable(), resourceId, type, name);
    }

    String pageMaterial(String resourceId, Open open, String name) {
        return NativeMaterialSelection.find(materialSelector == null ? null : materialSelector.getIfAvailable(), resourceId, open.canvasType(), name,
                "create".equals(open.action()) && !CreationPlanRevision.inEditor(open));
    }

    boolean pageImageAvailable(String resourceId, Open open, AiVisualizationDtos.DesignAsset image) {
        if (CanvasArtwork.generated(image)) return artwork != null && artwork.exists(image);
        return image.reference().equals(pageMaterial(resourceId, open, image.materialName()));
    }

    Map<Long, AiVisualizationDtos.DesignAsset> cardPictures(String resourceId, Open open) {
        return CreationCardImages.select(materialSelector == null ? null : materialSelector.getIfAvailable(),
                resourceId, open.canvasType(), "create".equals(open.action()) && !CreationPlanRevision.inEditor(open));
    }

    Map<String, Object> editorPictures(String resourceId, Open open, boolean dark) {
        var choices = new LinkedHashMap<String, Object>();
        var cards = new CreationCardImages(cardPictures(resourceId, open), dark).names();
        if (!cards.isEmpty()) choices.put("cardPictures", cards);
        var backgrounds = CreationDesignAgent.editorBackgrounds(
                materialSelector == null ? null : materialSelector.getIfAvailable(), resourceId, open.canvasType());
        if (!backgrounds.isEmpty()) choices.put("backgroundPictures", backgrounds);
        return choices;
    }

    IllustrationAgent illustrator(String resource, Open open, List<Dataset> sources) {
        IllustrationLibrary library = null;
        try {
            library = IllustrationLibrary.open(materialSelector == null ? null : materialSelector.getIfAvailable(), resource,
                    open.canvasType(), "create".equals(open.action()) && !CreationPlanRevision.inEditor(open));
        } catch (RuntimeException unavailable) {
            org.slf4j.LoggerFactory.getLogger(VisualizationCatalog.class)
                    .debug("Illustration library unavailable ({})", unavailable.getClass().getSimpleName());
        }
        return new IllustrationAgent(open, library == null ? null : library.withArchive(artwork), sources);
    }

    CreationDesignAgent pageDesigner(String resourceId, Open open, String request, String named,
                                     AiVisualizationDtos.PageDesign previous) {
        return CreationDesignAgent.forPage(materialSelector == null ? null : materialSelector.getIfAvailable(),
                resourceId, open.canvasType(), !CreationPlanRevision.inEditor(open), request, named, previous);
    }

    @Resource
    private ObjectProvider<io.dataease.api.xpack.component.XpackComponentApi> componentApi;

    Set<String> chartPlugins() {
        var picker = componentApi == null ? null : componentApi.getIfAvailable();
        if (picker == null || !io.dataease.license.utils.LicenseUtil.licenseValid()) return Set.of();
        return picker.viewPlugins().stream().map(plugin -> plugin.getChartValue()).filter(Objects::nonNull)
                .collect(java.util.stream.Collectors.toSet());
    }

    private final AiAccess access;
    private final DatasetGroupManage groups;
    private final ChartViewQueryManage charts;
    private final JPAQueryFactory metadata;
    @Resource
    private VisualizationSubjectService subjects;
    @Resource
    private ObjectProvider<VisualizationOuterParamsService> outerParams;
    @Resource
    private SnapshotDataVisualizationInfoRepository savedCanvases;
    private final CoreResourceMoveStore destinations;
    private final ObjectProvider<DataVisualizationServer> canvases;
    private final CorePermissionManage permissions;
    private final ObjectProvider<InteractiveAuthApi> authorization;
    private final ObjectProvider<ColumnPermissionsApi> columns;
    private final ObjectProvider<RowPermissionsApi> rows;

    public VisualizationCatalog(AiAccess access, DatasetGroupManage groups, ChartViewQueryManage charts, JPAQueryFactory metadata,
                                CoreResourceMoveStore destinations, ObjectProvider<DataVisualizationServer> canvases,
                                CorePermissionManage permissions, ObjectProvider<InteractiveAuthApi> authorization,
                                ObjectProvider<ColumnPermissionsApi> columns, ObjectProvider<RowPermissionsApi> rows) {
        this.access = access;
        this.groups = groups;
        this.charts = charts;
        this.metadata = metadata;
        this.destinations = destinations;
        this.canvases = canvases;
        this.permissions = permissions;
        this.authorization = authorization;
        this.columns = columns;
        this.rows = rows;
    }

    /** The editor can only delete components without rules stored separately from its undo snapshot. */
    boolean hasDeletionReferences(String resource, Set<String> roots, Set<String> localMembers) {
        if (roots.isEmpty() || UNSAVED_CANVAS.matcher(resource).matches()) return false;
        long canvas = id(resource);
        String raw = savedComponentData(canvas);
        var components = raw == null || raw.isBlank() ? localMembers :
                NativeStructureEdits.savedMembers(JsonUtil.parseObject(raw,JsonNode.class),roots,localMembers);
        return hasReferenceToMember(canvas,components);
    }

    String savedComponentData(long canvas) {
        return savedCanvases.findById(canvas).orElseThrow(() -> AiErrors.error("scope_changed")).getComponentData();
    }

    boolean hasReferenceToMember(long canvas, Set<String> components) {
        var ids = new HashSet<Long>();
        for (var component : components) {
            try { ids.add(Long.valueOf(component)); }
            catch (NumberFormatException ignored) { /* Unsaved/native UUID components still match string-based targets. */ }
        }
        var linkage = QSnapshotVisualizationLinkage.snapshotVisualizationLinkage;
        var jump = QSnapshotVisualizationLinkJump.snapshotVisualizationLinkJump;
        var info = QSnapshotVisualizationLinkJumpInfo.snapshotVisualizationLinkJumpInfo;
        var target = QSnapshotVisualizationLinkJumpTargetViewInfo.snapshotVisualizationLinkJumpTargetViewInfo;
        if (!ids.isEmpty() && (metadata.selectOne().from(linkage).where(linkage.dvId.eq(canvas),
                linkage.sourceViewId.in(ids).or(linkage.targetViewId.in(ids))).fetchFirst() != null
                || metadata.selectOne().from(jump).join(info).on(info.linkJumpId.eq(jump.id))
                .where(jump.sourceDvId.eq(canvas), jump.sourceViewId.in(ids)).fetchFirst() != null
                || metadata.selectOne().from(jump).join(info).on(info.linkJumpId.eq(jump.id))
                .join(target).on(target.linkJumpInfoId.eq(info.id)).where(jump.sourceDvId.eq(canvas),
                        target.targetType.eq("outerParams"),target.sourceFieldActiveId.in(ids)).fetchFirst() != null)) return true;
        if (metadata.selectOne().from(info).join(target).on(target.linkJumpInfoId.eq(info.id))
                .where(info.targetDvId.eq(canvas), target.targetViewId.in(components)).fetchFirst() != null) return true;
        // A published external page can still point here while its owner edits a different draft.
        var publishedInfo = QVisualizationLinkJumpInfo.visualizationLinkJumpInfo;
        var publishedTarget = QVisualizationLinkJumpTargetViewInfo.visualizationLinkJumpTargetViewInfo;
        if (metadata.selectOne().from(publishedInfo).join(publishedTarget).on(publishedTarget.linkJumpInfoId.eq(publishedInfo.id))
                .where(publishedInfo.targetDvId.eq(canvas), publishedTarget.targetViewId.in(components)).fetchFirst() != null) return true;
        var outer = QSnapshotVisualizationOuterParams.snapshotVisualizationOuterParams;
        var param = QSnapshotVisualizationOuterParamsInfo.snapshotVisualizationOuterParamsInfo;
        var binding = QSnapshotVisualizationOuterParamsTargetViewInfo.snapshotVisualizationOuterParamsTargetViewInfo;
        return metadata.selectOne().from(outer).join(param).on(param.paramsId.eq(outer.paramsId))
                .join(binding).on(binding.paramsInfoId.eq(param.paramsInfoId)).where(outer.visualizationId.eq(Long.toString(canvas)),
                        binding.targetViewId.in(components).or(binding.targetDsId.in(components))).fetchFirst() != null;
    }

    Map<String,Object> outerParams(long canvas, List<Dataset> visible) {
        var service = outerParams.getObject();
        var state = new LinkedHashMap<>(NativeOuterParameters.summary(service.queryWithVisualizationId(canvas)));
        var variables = new ArrayList<Map<String,String>>();
        for (var source : visible) for (var variable : service.selectableVariables(id(source.id()))) {
            variables.add(Map.of("dataset",source.id(), "id",variable.getAttachId(), "name",variable.getName()));
        }
        state.put("variables",variables);
        var choices = new LinkedHashMap<String,List<Map<String,Object>>>();
        var components = new HashMap<String,JsonNode>();
        var saved = savedCanvases.findById(canvas).orElseThrow(() -> AiErrors.error("scope_changed"));
        VisualizationOuterParamEdits.collect(JsonUtil.parseObject(saved.getComponentData(),JsonNode.class),components);
        components.forEach((id, item) -> {
            if (!"VQuery".equals(item.path("component").asText())) return;
            var conditions = new ArrayList<Map<String,Object>>();
            for (var row : item.path("propValue")) {
                conditions.add(Map.of("id",row.path("id").asText(),"name",row.path("name").asText(),
                        "index",conditions.size(),"filterMode",Set.of("0","9","2").contains(row.path("displayType").asText())));
            }
            choices.put(id,conditions);
        });
        state.put("queryChoices",choices);
        return state;
    }

    List<NativeSubjectTemplates.Subject> subjects() {
        return subjects.selectableFromEditor().stream().filter(row -> row.getId() != null)
                .map(NativeSubjectTemplates::describe).toList();
    }

    NativeCanvasTargets canvasTargets() {
        var result = new ArrayList<NativeCanvasTargets.Entry>();
        for (String type : List.of("dashboard", "dataV")) {
            var request = new BusiNodeRequest();
            request.setBusiFlag(type);
            request.setResourceTable("core");
            NativeCanvasTargets.collect(canvases.getObject().tree(request), type, "", result);
        }
        return new NativeCanvasTargets(result);
    }

    void verifyCanvasTarget(String id, String type) {
        try {
            var resource = canvases.getObject().requirePublishedVisualizationRead(id(id));
            if (!type.equals(resource.getType())) throw AiErrors.error("scope_changed");
        } catch (RuntimeException unavailable) {
            throw AiErrors.error("scope_changed");
        }
    }

    record Snapshot(List<Dataset> datasets, List<String> revisions) { }
    record Destination(String name, String revision) { }

    private TreeMap<Long, String> editorSources(String action, String canvasType, String resourceId) {
        access.verify(access.capture(), false);
        destination(action, canvasType, resourceId);
        return sources();
    }

    /** The cursor follows the authorized tree, even if every entry on this page has disappeared. */
    public DatasetPage directory(String action, String canvasType, String resourceId, String afterId) {
        var visible = editorSources(action, canvasType, resourceId);
        var remaining = visible.tailMap(afterId == null ? 0 : id(afterId), false);
        var page = remaining.keySet().stream().limit(DIRECTORY_PAGE_SIZE).toList();
        var existing = versions(page);
        var readable = readableEntries(existing.keySet());
        var entries = new ArrayList<DatasetEntry>();
        for (Long id : page) {
            if (!existing.containsKey(id)) {
                LOG.warn("Skipping missing visualization dataset id={}", id);
            } else if (readable.contains(id)) {
                entries.add(new DatasetEntry(id.toString(), visible.get(id)));
            }
        }
        String next = !page.isEmpty() && remaining.higherKey(page.getLast()) != null ? page.getLast().toString() : null;
        return new DatasetPage(List.copyOf(entries), next);
    }

    /** Resolves only currently authorized IDs. No distinction between unknown and inaccessible IDs. */
    public List<Dataset> datasetFields(DatasetFieldsRequest request) {
        var visible = editorSources(request.action(), request.canvasType(), request.resourceId());
        var ids = selected(visible, VisualizationPlanValidator.items(request.datasetIds(), 128), true);
        return available(visible, ids).datasets();
    }

    // Older clients infer end-of-directory from a short page. Refill after skipped records.
    public List<Dataset> catalog(String action, String canvasType, String resourceId, String afterId) {
        var visible = editorSources(action, canvasType, resourceId);
        long after = afterId == null ? 0 : id(afterId);
        var page = new ArrayList<Dataset>();
        while (page.size() < 32) {
            var ids = visible.tailMap(after, false).keySet().stream().limit(32 - page.size()).toList();
            if (ids.isEmpty()) break;
            page.addAll(available(visible, ids).datasets());
            after = ids.getLast();
        }
        return List.copyOf(page);
    }

    Destination destination(Open request, String resource) {
        // A whole-page editor proposal targets an editable canvas, never a wizard destination folder.
        if (CreationPlanRevision.inEditor(request)) return destination(request.canvasType(), resource, false);
        return destination(request.action(), request.canvasType(), resource);
    }

    Destination destination(String action, String type, String resource) {
        if (!Set.of("create", "add", "modify", "layout", "check", "route", "arrange", "illustrate", "guide").contains(Objects.toString(action, "")))
            throw AiErrors.error("invalid");
        return destination(type, resource, "create".equals(action));
    }

    private Destination destination(String type, String resource, boolean folder) {
        if (!Set.of("dashboard", "dataV").contains(Objects.toString(type, ""))) throw AiErrors.error("invalid");
        var editor = UNSAVED_CANVAS.matcher(Objects.toString(resource, ""));
        boolean unsaved = editor.matches();
        if (unsaved && folder) throw AiErrors.error("forbidden");
        long id = id(unsaved ? editor.group(1) : resource);
        try {
            if (unsaved || folder) {
                BusiResourceEnum kind = "dashboard".equals(type) ? BusiResourceEnum.PANEL : BusiResourceEnum.SCREEN;
                Long org = destinations.checkCreationDestination(kind, id);
                return new Destination(type, type + "/" + resource + "/" + org);
            }
            var target = canvases.getObject().requireVisualizationDraftAccess(id);
            if (!type.equals(target.getType()) || !"leaf".equals(target.getNodeType())) throw AiErrors.error("forbidden");
            return new Destination(target.getName(), target.getId() + "/" + target.getContentId() + "/" + target.getUpdateTime());
        } catch (AiErrors.Failure known) {
            throw known;
        } catch (RuntimeException unavailable) {
            throw AiErrors.error("forbidden");
        }
    }

    Snapshot routeCandidates(Open request) {
        var visible = sources();
        var ids = VisualizationPlanValidator.items(request.components(), 128).stream()
                .map(io.dataease.api.ai.conversation.AiVisualizationDtos.Component::datasetId)
                .filter(value -> value != null && !value.isBlank()).distinct().toList();
        return available(visible, selected(visible, ids, true));
    }

    Snapshot candidates(Open request) {
        var visible = sources();
        var explicit = VisualizationPlanValidator.items(request.datasetIds(), 128);
        boolean addingToDraft = request.nativeEdit() != null && VisualizationTaskPlanner.requested(request, "add")
                && "compose".equals(request.route().specialist());
        boolean inspecting = Set.of("check", "layout").contains(request.action());
        if (request.chartChoice() != null) {
            var required = new HashSet<>(selected(visible, explicit, false));
            required.addAll(selected(visible, List.of(request.chartChoice().datasetId()), false));
            var selected = new TreeSet<>(required);
            selected.addAll(selected(visible, List.copyOf(VisualizationCandidates.references(request)), true));
            if (selected.size() > 128) throw AiErrors.error("input_limit");
            return fields(visible, List.copyOf(selected), required);
        }
        if (!explicit.isEmpty() && !addingToDraft) {
            var ids = selected(visible, explicit, inspecting);
            return inspecting ? available(visible, ids) : fields(visible, ids);
        }
        var required = VisualizationCandidates.references(request);
        if (request.filterChoice() != null) {
            var bound = NativeFilterSuggestions.selectionFields(request.filterChoice()).stream()
                    .map(FilterField::datasetId).toList();
            // On an empty layer a pending chart has no persistent component ID. Candidate clicks are still receipt-checked.
            if (request.components() == null || request.components().isEmpty()) required.addAll(bound);
            return fields(visible, selected(visible, List.copyOf(required), true),
                    Set.copyOf(selected(visible, bound, false)));
        }
        if (request.nativeEdit() != null) {
            for (var item : VisualizationPlanValidator.items(request.nativeEdit().items(), 128)) {
                if (!"VQuery".equals(item.kind()) || item.values() == null) continue;
                item.values().forEach((path, value) -> {
                    if (path.matches("/propValue/[0-9]+/(dataset/id|treeDatasetId)") && value instanceof String source && source.matches("[1-9][0-9]{0,18}"))
                        required.add(source);
                });
            }
            if (required.size() > 128) throw AiErrors.error("input_limit");
            var ids = new TreeSet<>(selected(visible, List.copyOf(required), true));
            // A selected source constrains new charts. Keep the original bindings available
            // for validating edits and deletions on the same turn.
            if (addingToDraft && !explicit.isEmpty()) ids.addAll(selected(visible, explicit, false));
            else ids.addAll(VisualizationCandidates.named(visible, request.purpose()));
            if (request.plan() != null && request.plan().changes() != null) {
                for (var change : request.plan().changes()) {
                    if (change.values() == null) continue;
                    change.values().forEach((path, value) -> {
                        if (("/tableId".equals(path) || path.matches("/propValue/[0-9]+/(dataset/id|treeDatasetId)")) && value instanceof String s && !s.isEmpty()) {
                            long referenced = id(s);
                            if (visible.containsKey(referenced)) ids.add(referenced);
                        }
                    });
                }
            }
            if (ids.size() > 128) throw AiErrors.error("input_limit");
            // Similar field names in an unrelated dataset are not evidence that it belongs
            // on this page. Expand the directory only if the current scope cannot answer.
            boolean expand = addingToDraft
                    ? explicit.isEmpty() && (ids.isEmpty() || VisualizationCandidates.readsCreationBindings(request))
                    : VisualizationCandidates.readsCreationBindings(request)
                        || request.route() != null && "rebind".equals(request.route().specialist());
            if (expand) return discover(visible, request, List.copyOf(ids));
            return fields(visible, List.copyOf(ids), Set.copyOf(selected(visible, explicit, false)));
        }
        var current = selected(visible, List.copyOf(required), true);
        if (!Set.of("create", "add").contains(request.action())) return available(visible, current);
        return discover(visible, request, current);
    }

    private record Candidate(Dataset dataset, String revision) { }

    private Snapshot discover(Map<Long, String> visible, Open request, List<Long> current) {
        var selected = new TreeSet<>(VisualizationCandidates.shortlist(visible, current, request.purpose()));
        var ranked = new ArrayDeque<Long>();
        if (selected.size() < visible.size() && selected.size() < 128 && request.purpose() != null && !request.purpose().isBlank()) {
            // Only preselect IDs from the caller's tree. Never use raw labels for the prompt or
            // final ranking. fields() checks dataset and column permissions and masks before both.
            var rest = visible.keySet().stream().filter(id -> !selected.contains(id)).toList();
            var scores = new TreeMap<Long,Integer>();
            var f = QCoreDatasetTableField.coreDatasetTableField;
            for (int i = 0; i < rest.size(); i += 500) {
                var ids = rest.subList(i, Math.min(rest.size(), i + 500));
                for (var row : metadata.select(f.datasetGroupId, f.name, f.semanticConfirmed,
                        f.semanticBusinessName, f.semanticAliases).from(f)
                        .where(f.datasetGroupId.in(ids), f.checked.isTrue(), f.chartId.isNull(), f.deType.ne(6)).fetch()) {
                    String meaning = Boolean.TRUE.equals(row.get(f.semanticConfirmed))
                            ? safe(row.get(f.semanticBusinessName)) + " " + safe(row.get(f.semanticAliases)) : "";
                    int score = VisualizationCandidates.relevance(request.purpose(), row.get(f.name), meaning);
                    if (score > 0) scores.merge(row.get(f.datasetGroupId), score, Integer::sum);
                }
            }
            scores.entrySet().stream().sorted(Map.Entry.<Long, Integer>comparingByValue().reversed())
                    .map(Map.Entry::getKey).forEach(ranked::add);
        }
        // Keep an ordered, revision-paired pool. Failed field hits must not displace
        // the next ranked hit, even when the initial directory already contains eight entries.
        var pool = new TreeMap<Long, Candidate>();
        var batch = new ArrayList<>(selected);
        int hitsNeeded = Math.min(16, 128 - selected.size());
        do {
            int count = Math.min(hitsNeeded, ranked.size());
            for (int i = 0; i < count; i++) batch.add(ranked.removeFirst());
            collectCandidates(visible, batch, pool);
            for (Long key : batch) {
                if (!selected.contains(key) && pool.containsKey(key)) hitsNeeded--;
            }
            selected.addAll(batch);
            batch.clear();
        } while (hitsNeeded > 0 && !ranked.isEmpty());

        if (pool.size() < VisualizationCandidates.LIMIT) {
            var remaining = visible.keySet().stream().filter(id -> !selected.contains(id)).iterator();
            while (pool.size() < VisualizationCandidates.LIMIT && remaining.hasNext()) {
                while (remaining.hasNext() && batch.size() < 32) batch.add(remaining.next());
                collectCandidates(visible, batch, pool);
                batch.clear();
            }
        }
        var candidates = new Snapshot(pool.values().stream().map(Candidate::dataset).toList(),
                pool.values().stream().map(Candidate::revision).toList());
        return VisualizationCandidates.choose(candidates, request, current);
    }

    private void collectCandidates(Map<Long, String> visible, List<Long> ids, Map<Long, Candidate> pool) {
        var found = available(visible, ids);
        for (int i = 0; i < found.datasets().size(); i++) {
            var dataset = found.datasets().get(i);
            pool.put(id(dataset.id()), new Candidate(dataset, found.revisions().get(i)));
        }
    }

    Snapshot readableJumpSources(List<String> ids) {
        var visible = sources();
        return available(visible, selected(visible, ids, true));
    }

    Snapshot read(List<String> ids) {
        var visible = sources();
        return fields(visible, selected(visible, ids, false));
    }

    private TreeMap<Long, String> sources() {
        var actor = access.capture();
        access.verify(actor, false);
        if (actor.deployment().organizations() && (authorization.getIfAvailable() == null || columns.getIfAvailable() == null || rows.getIfAvailable() == null))
            throw AiErrors.error("forbidden");
        var request = new BusiNodeRequest();
        request.setBusiFlag("dataset");
        request.setWeight(AuthEnum.READ.getWeight());
        var visible = new TreeMap<Long, String>();
        collect(groups.tree(request), visible);
        return visible;
    }

    private static List<Long> selected(Map<Long, String> visible, List<String> ids, boolean skipUnavailable) {
        var selected = ids.stream().map(VisualizationCatalog::id)
                .filter(id -> !skipUnavailable || visible.containsKey(id)).distinct().sorted().toList();
        if (!visible.keySet().containsAll(selected)) throw AiErrors.error("scope_changed");
        return selected;
    }

    private Set<Long> readableEntries(Set<Long> ids) {
        if (ids.isEmpty()) return Set.of();
        boolean enterprise = access.capture().deployment().organizations();
        if (enterprise) {
            try {
                var allowed = authorization.getObject().readableAiAuditResources(BusiResourceEnum.DATASET, ids);
                if (allowed == null) throw AiErrors.error("permission_unconfirmed");
                return allowed;
            } catch (UnsupportedOperationException legacy) {
                // Older permissions providers implement only single-resource READ.
            }
        }
        var allowed = new HashSet<Long>();
        for (Long id : ids) if (readable(id, enterprise)) allowed.add(id);
        return allowed;
    }

    private boolean readable(Long id, boolean enterprise) {
        var permission = new BusiPerCheckDTO(id, BusiResourceEnum.DATASET, AuthEnum.READ);
        try {
            if (!enterprise) return permissions.checkAuth(permission);
            authorization.getObject().checkAuth(permission);
            return true;
        } catch (DEException denied) {
            if (denied.getCode() == ResultCode.RESOURCE_NOT_EXIST.code()) return false;
            // Legacy providers can wrap a typed denial in their generic resource error.
            for (Throwable cause = denied; cause != null; cause = cause.getCause()) {
                if (cause instanceof DEException error
                        && (error.getCategory() == ErrorCategory.FORBIDDEN || error.getCategory() == ErrorCategory.NOT_FOUND))
                    return false;
            }
            throw denied;
        }
    }

    private Map<Long, String> versions(List<Long> selected) {
        var versionById = new HashMap<Long, String>();
        if (!selected.isEmpty()) {
            var group = QCoreDatasetGroup.coreDatasetGroup;
            for (var tuple : metadata.select(group.id, group.lastUpdateTime).from(group)
                    .where(group.id.in(selected), group.nodeType.eq("dataset")).fetch()) {
                versionById.put(tuple.get(group.id), Objects.toString(tuple.get(group.lastUpdateTime), ""));
            }
        }
        return versionById;
    }

    private Snapshot available(Map<Long, String> visible, List<Long> selected) {
        return fields(visible, selected, Set.of());
    }

    private Snapshot fields(Map<Long, String> visible, List<Long> selected) {
        return fields(visible, selected, Set.copyOf(selected));
    }

    /** Only discovery and unrelated draft bindings may omit a source. Author selections
     * and revalidation of previously issued snapshots must not silently change scope. */
    private Snapshot fields(Map<Long, String> visible, List<Long> selected, Set<Long> required) {
        boolean enterprise = access.capture().deployment().organizations();
        var versionById = versions(selected);
        var datasets = new ArrayList<Dataset>();
        var revisions = new ArrayList<String>();
        int fieldCount = 0;
        for (Long id : selected) {
            if (!versionById.containsKey(id)) {
                LOG.warn("Skipping missing visualization dataset id={}", id);
                if (required.contains(id)) throw AiErrors.error("scope_changed");
                continue;
            }
            if (!readable(id, enterprise)) {
                if (required.contains(id)) throw AiErrors.error("forbidden");
                continue;
            }
            Map<String, List<ChartViewFieldDTO>> fieldMap;
            try {
                fieldMap = charts.listByDQ(id, null, null);
            } catch (ChartViewQueryManage.InvalidDatasetCalculation invalid) {
                LOG.warn("Invalid calculation in visualization dataset id={}", id);
                if (required.contains(id)) throw AiErrors.error("scope_changed");
                continue;
            }
            var fields = fieldMap.values().stream().flatMap(List::stream)
                    .filter(f -> !Boolean.TRUE.equals(f.getDesensitized()) && f.getDeType() != null && f.getDeType() != 6)
                    .sorted(Comparator.comparing(ChartViewFieldDTO::getId)).map(this::project).toList();
            if (fields.isEmpty()) {
                if (required.contains(id)) throw AiErrors.error("scope_changed");
                continue;
            }
            fieldCount += fields.size();
            if (fieldCount > 8192) throw AiErrors.error("input_limit");
            datasets.add(new Dataset(id.toString(), visible.get(id), fields));
            revisions.add(id + "/" + versionById.get(id));
        }
        return new Snapshot(List.copyOf(datasets), List.copyOf(revisions));
    }

    private Field project(ChartViewFieldDTO f) {
        String semantic = Boolean.TRUE.equals(f.getSemanticConfirmed())
                ? clip(String.join(" ", safe(f.getSemanticBusinessName()), safe(f.getSemanticAliases()), safe(f.getSemanticDescription()))) : "";
        return new Field(f.getId().toString(), f.getName(), f.getDeType(), f.getGroupType(), f.getDataeaseName(),
                f.getType(), f.getExtField(), f.getDeExtractType(), f.getPrecision(), f.getScale(), f.getDateFormat(),
                clip(f.getDescription()), semantic, f.isAgg(), PercentScale.isPercentagePoints(f),
                f.getParams() != null && !f.getParams().isEmpty());
    }

    private static void collect(List<BusiNodeVO> nodes, Map<Long, String> visible) {
        if (nodes == null) return;
        for (var node : nodes) {
            if (Boolean.TRUE.equals(node.getLeaf()) && !node.isOrgRoot() && node.getId() != null && node.getId() > 0
                    && node.getName() != null && !node.getName().isBlank()
                    && (node.getWeight() == null || node.getWeight() >= AuthEnum.READ.getWeight()))
                visible.put(node.getId(), node.getName());
            collect(node.getChildren(), visible);
        }
    }

    static long id(String value) {
        try {
            if (value == null || !value.matches("0|[1-9][0-9]{0,18}")) throw AiErrors.error("invalid");
            return Long.parseLong(value);
        } catch (NumberFormatException invalid) {
            throw AiErrors.error("invalid");
        }
    }
    private static String safe(String value) { return Objects.toString(value, ""); }
    private static String clip(String value) {
        String text = safe(value).strip();
        return text.substring(0, Math.min(text.length(), 320));
    }
}

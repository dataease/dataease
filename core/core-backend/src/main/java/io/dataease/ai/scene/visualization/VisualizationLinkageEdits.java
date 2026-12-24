package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.ai.support.AiErrors;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;
import io.dataease.api.visualization.dto.LinkageInfoDTO;
import io.dataease.api.visualization.request.VisualizationDraftRevision;
import io.dataease.utils.IDUtils;
import io.dataease.visualization.dao.auto.entity.SnapshotCoreChartView;
import io.dataease.visualization.dao.auto.entity.SnapshotVisualizationLinkage;
import io.dataease.visualization.dao.auto.entity.SnapshotVisualizationLinkageField;
import io.dataease.visualization.dao.auto.mapper.SnapshotCoreChartViewRepository;
import io.dataease.visualization.dao.auto.mapper.SnapshotVisualizationLinkageFieldRepository;
import io.dataease.visualization.dao.auto.mapper.SnapshotVisualizationLinkageRepository;
import io.dataease.visualization.manage.VisualizationDraftManage;
import io.dataease.visualization.manage.VisualizationLinkageManage;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
public class VisualizationLinkageEdits {
    private final VisualizationCatalog catalog;
    private final VisualizationDraftManage drafts;
    private final VisualizationLinkageManage linkage;
    private final SnapshotCoreChartViewRepository charts;
    private final SnapshotVisualizationLinkageRepository links;
    private final SnapshotVisualizationLinkageFieldRepository fields;
    private final ObjectMapper json;

    public VisualizationLinkageEdits(VisualizationCatalog catalog, VisualizationDraftManage drafts, VisualizationLinkageManage linkage,
                                     SnapshotCoreChartViewRepository charts, SnapshotVisualizationLinkageRepository links,
                                     SnapshotVisualizationLinkageFieldRepository fields, ObjectMapper json) {
        this.catalog = catalog;
        this.drafts = drafts;
        this.linkage = linkage;
        this.charts = charts;
        this.links = links;
        this.fields = fields;
        this.json = json;
    }

    private record Pair(long sourceField, long targetField) { }
    private record Target(long targetId, boolean active, List<Pair> fields) { }
    private record Edge(long sourceId, Target target) { }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public AppliedLinkages apply(Application application, Plan verified, String expectedContentId) {
        return execute(application, verified.changes(), expectedContentId, true);
    }

    // Invoked within the jump transaction for a combined, server-verified interaction plan.
    AppliedLinkages execute(Application application, List<NativeChange> changes, String expectedContentId, boolean commit) {
        long canvas = VisualizationCatalog.id(application.resourceId());
        catalog.destination(application.action(), application.canvasType(), application.resourceId());
        List<Edge> edges = new ArrayList<>();
        Map<Long, Boolean> sourceSwitches = new HashMap<>();
        Set<List<Long>> touched = new HashSet<>();
        Set<Long> ids = new HashSet<>();
        for (var change : changes == null ? List.<NativeChange>of() : changes) {
            if (!"set".equals(change.op()) || !"canvasViewInfo".equals(change.scope()) ||
                    !Set.of("/linkages", "/linkageActive").containsAll(change.values().keySet()) || change.values().isEmpty())
                throw AiErrors.error("invalid");
            long source = VisualizationCatalog.id(change.id());
            ids.add(source);
            if (change.values().containsKey("/linkageActive")) {
                if (!(change.values().get("/linkageActive") instanceof Boolean active) || sourceSwitches.putIfAbsent(source, active) != null)
                    throw AiErrors.error("invalid");
            }
            if (!change.values().containsKey("/linkages")) continue;
            if (!(change.values().get("/linkages") instanceof List<?> targets) || targets.isEmpty()) throw AiErrors.error("invalid");
            for (var raw : targets) {
                Target target = json.convertValue(raw, Target.class);
                if (source == target.targetId() || !touched.add(List.of(source,target.targetId())) ||
                        target.fields() == null || target.active() && target.fields().isEmpty()) throw AiErrors.error("invalid");
                ids.add(target.targetId());
                edges.add(new Edge(source,target));
            }
        }
        if (ids.isEmpty()) throw AiErrors.error("invalid");
        String revision = UUID.randomUUID().toString();
        if (commit) drafts.lockForAssociation(canvas, new VisualizationDraftRevision(true, expectedContentId, revision));
        var views = charts.findAllById(ids).stream().collect(Collectors.toMap(SnapshotCoreChartView::getId, Function.identity()));
        if (!views.keySet().equals(ids) || views.values().stream().anyMatch(v -> !Objects.equals(v.getSceneId(),canvas)
                || "VQuery".equals(v.getType()) || v.getTableId() == null)) throw AiErrors.error("scope_changed");
        var datasets = catalog.read(views.values().stream().map(v -> v.getTableId().toString()).distinct().toList()).datasets();
        var available = datasets.stream().collect(Collectors.toMap(Dataset::id, d ->
                d.fields().stream().collect(Collectors.toMap(Field::id, Field::deType))));
        if (views.values().stream().anyMatch(v -> !available.containsKey(v.getTableId().toString()))) throw AiErrors.error("scope_changed");
        for (var edge : edges) {
            var source = views.get(edge.sourceId());
            var target = views.get(edge.target().targetId());
            var bound = boundSourceFields(source);
            for (var pair : edge.target().fields()) {
                if (!bound.contains(String.valueOf(pair.sourceField())) ||
                        !NativeChartBindings.compatible(available.get(source.getTableId().toString()).get(String.valueOf(pair.sourceField())),
                                available.get(target.getTableId().toString()).get(String.valueOf(pair.targetField()))))
                    throw AiErrors.error("scope_changed");
            }
        }
        if (!commit) return null;
        for (var edge : edges) saveEdge(canvas, views.get(edge.sourceId()), edge.target());
        sourceSwitches.forEach((source, active) -> views.get(source).setLinkageActive(active));
        var trackInfo = linkage.getPanelAllLinkageInfoSnapshot(canvas).stream().collect(
                Collectors.toMap(LinkageInfoDTO::getSourceInfo, LinkageInfoDTO::getTargetInfoList));
        return new AppliedLinkages(revision, trackInfo);
    }

    // The source selector in LinkageSet only offers fields dragged into one of these native axes.
    private Set<String> boundSourceFields(SnapshotCoreChartView chart) {
        List<String> axes = new ArrayList<>();
        Collections.addAll(axes, chart.getXAxis(),chart.getXAxisExt(),chart.getExtStack(),chart.getDrillFields());
        String type = chart.getType();
        if ("multi-scatter".equals(type)) {
            axes.clear();
            Collections.addAll(axes,chart.getExtColor(),chart.getXAxis(),chart.getYAxis(),chart.getExtBubble(),
                    chart.getYAxisExt(),chart.getExtLabel(),chart.getExtTooltip());
        } else {
            if (type.contains("chart-mix")) axes.add(chart.getExtBubble());
            if (Set.of("table-normal","indicator","flow-map","heat-map").contains(type)) axes.add(chart.getYAxis());
            if ("flow-map".equals(type)) Collections.addAll(axes,chart.getFlowMapStartName(),chart.getFlowMapEndName());
        }
        Set<String> ids = new HashSet<>();
        try {
            for (var axis : axes) if (axis != null && !axis.isBlank())
                for (var field : json.readTree(axis)) ids.add(field.path("id").asText());
        } catch (JsonProcessingException e) { throw AiErrors.error("scope_changed"); }
        return ids;
    }

    private void saveEdge(long canvas, SnapshotCoreChartView source, Target desired) {
        var existing = links.findByDvIdAndSourceViewId(canvas, source.getId()).stream()
                .filter(l -> l.getTargetViewId().equals(desired.targetId())).toList();
        if (!existing.isEmpty()) {
            fields.deleteAllInBatch(fields.findByLinkageIdIn(existing.stream().map(SnapshotVisualizationLinkage::getId).toList()));
            links.deleteAllInBatch(existing);
        }
        if (desired.active()) source.setLinkageActive(true);
        long now = System.currentTimeMillis();
        var link = new SnapshotVisualizationLinkage();
        link.setId(IDUtils.snowID());
        link.setDvId(canvas);
        link.setSourceViewId(source.getId());
        link.setTargetViewId(desired.targetId());
        link.setLinkageActive(desired.active());
        link.setUpdatePeople("");
        link.setUpdateTime(now);
        links.save(link);
        if (!desired.active()) return;
        for (var pair : desired.fields()) {
            var field = new SnapshotVisualizationLinkageField();
            field.setId(IDUtils.snowID());
            field.setLinkageId(link.getId());
            field.setSourceField(pair.sourceField());
            field.setTargetField(pair.targetField());
            field.setUpdateTime(now);
            fields.save(field);
        }
    }
}

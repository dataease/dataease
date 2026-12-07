package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.ai.support.AiErrors;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;
import io.dataease.api.visualization.request.VisualizationDraftRevision;
import io.dataease.api.visualization.vo.VisualizationOuterParamsTargetViewInfoVO;
import io.dataease.visualization.dao.auto.mapper.SnapshotCoreChartViewRepository;
import io.dataease.visualization.dao.auto.mapper.SnapshotDataVisualizationInfoRepository;
import io.dataease.visualization.manage.VisualizationDraftManage;
import io.dataease.visualization.server.VisualizationOuterParamsService;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Component
public class VisualizationOuterParamEdits {
    private final VisualizationCatalog catalog;
    private final VisualizationOuterParamsService outer;
    private final VisualizationDraftManage drafts;
    private final SnapshotDataVisualizationInfoRepository canvases;
    private final SnapshotCoreChartViewRepository charts;
    private final ObjectMapper json;

    public VisualizationOuterParamEdits(VisualizationCatalog catalog, VisualizationOuterParamsService outer, VisualizationDraftManage drafts,
            SnapshotDataVisualizationInfoRepository canvases, SnapshotCoreChartViewRepository charts, ObjectMapper json) {
        this.catalog = catalog;
        this.outer = outer;
        this.drafts = drafts;
        this.canvases = canvases;
        this.charts = charts;
        this.json = json;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public OuterParamResult execute(Application application, Plan verified, String expected, boolean commit) {
        long id = VisualizationCatalog.id(application.resourceId());
        catalog.destination(application.action(),application.canvasType(),application.resourceId());
        if (commit && !Objects.equals(drafts.lock(id).getContentId(), expected)) throw AiErrors.error("scope_changed");
        var canvas = canvases.findById(id).orElseThrow(() -> AiErrors.error("scope_changed"));
        if (!Objects.equals(expected,canvas.getContentId())) throw AiErrors.error("scope_changed");
        Object raw = NativeOuterParameters.selected(verified.changes());
        var patch = NativeOuterParameters.convert(raw,v -> v instanceof String s ? s : null,v -> v instanceof String s ? s : null);
        var doc = outer.queryWithVisualizationId(id);
        var before = NativeOuterParameters.summarize(doc,true);
        var fieldsBySource = new HashMap<String,Set<String>>();
        var components = new HashMap<String,JsonNode>();
        try { collect(json.readTree(canvas.getComponentData()),components); }
        catch (com.fasterxml.jackson.core.JsonProcessingException invalid) { throw AiErrors.error("scope_changed"); }
        NativeOuterParameters.apply(doc,patch,entry -> {
            var target = new VisualizationOuterParamsTargetViewInfoVO();
            if (entry.get("chart") instanceof String chart) {
                if (!components.containsKey(chart)) throw AiErrors.error("scope_changed");
                var view = charts.findById(VisualizationCatalog.id(chart)).orElseThrow(() -> AiErrors.error("scope_changed"));
                if (!Objects.equals(view.getSceneId(),id) || view.getTableId() == null || "VQuery".equals(view.getType()))
                    throw AiErrors.error("scope_changed");
                String source = view.getTableId().toString();
                requireField(source, (String)entry.get("field"),fieldsBySource);
                target.setTargetViewId(chart);
                target.setTargetDsId(source);
                target.setTargetFieldId((String)entry.get("field"));
            } else {
                String filter = (String)entry.get("filter");
                var component = components.get(filter);
                if (component == null || !"VQuery".equals(component.path("component").asText())) throw AiErrors.error("scope_changed");
                target.setTargetDsId(filter);
                if (entry.get("condition") instanceof Integer index) {
                    var condition = component.path("propValue").path(index);
                    String conditionId = condition.path("id").asText("");
                    if (conditionId.isBlank() || "filter".equals(entry.get("mode")) &&
                            !Set.of("0","9","2").contains(condition.path("displayType").asText())) throw AiErrors.error("scope_changed");
                    String source = condition.at("/dataset/id").asText("");
                    if (!source.isBlank()) requireField(source,condition.at("/field/id").asText(null),fieldsBySource);
                    target.setTargetViewId(conditionId);
                    target.setTargetFieldId("empty");
                    target.setMatchMode((String)entry.get("mode"));
                }
            }
            return target;
        });
        var after = NativeOuterParameters.summarize(doc,true);
        if (before.equals(after)) throw AiErrors.error("scope_changed");
        String next = expected;
        if (commit) {
            next = UUID.randomUUID().toString();
            doc.setRevision(new VisualizationDraftRevision(true,expected,next));
            outer.updateOuterParamsSet(doc);
        }
        return new OuterParamResult(next,before,after);
    }

    private void requireField(String source,String field,Map<String,Set<String>> cache) {
        var allowed = cache.computeIfAbsent(source,key -> {
            var dataset = catalog.read(List.of(key)).datasets().stream().filter(d -> d.id().equals(key))
                    .findFirst().orElseThrow(() -> AiErrors.error("scope_changed"));
            var options = dataset.fields().stream().map(Field::id).collect(Collectors.toSet());
            outer.selectableVariables(VisualizationCatalog.id(key)).forEach(variable -> options.add(variable.getAttachId()));
            return options;
        });
        if (field != null && !allowed.contains(field)) throw AiErrors.error("scope_changed");
    }

    static void collect(JsonNode children,Map<String,JsonNode> components) {
        if (children == null || !children.isArray()) return;
        for (var item : children) {
            components.put(item.path("id").asText(),item);
            if ("Group".equals(item.path("component").asText())) collect(item.get("propValue"),components);
            if ("DeTabs".equals(item.path("component").asText())) for (var tab : item.path("propValue")) collect(tab.get("componentData"),components);
        }
    }
}

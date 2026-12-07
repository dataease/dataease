package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.visualization.request.DataVisualizationBaseRequest;
import io.dataease.api.visualization.vo.DataVisualizationVO;
import io.dataease.constant.CommonConstants;
import io.dataease.exception.DEException;
import io.dataease.model.BusiNodeRequest;
import io.dataease.visualization.server.DataVisualizationServer;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Resolve the same published sources that can be selected in the native reuse drawer. */
@Component
final class NativeComponentReuse {
    private final ObjectProvider<DataVisualizationServer> canvases;
    private final ObjectMapper json;

    NativeComponentReuse(ObjectProvider<DataVisualizationServer> canvases, ObjectMapper json) {
        this.canvases = canvases;
        this.json = json;
    }

    Map<String, Object> resolve(String targetId, String canvasType, String resourceName, String sourceName) {
        if (!("dashboard".equals(canvasType) || "dataV".equals(canvasType)) || resourceName == null
                || resourceName.isBlank() || sourceName == null || sourceName.isBlank()) throw invalid();
        var service = canvases.getObject();
        var request = new BusiNodeRequest();
        request.setBusiFlag(canvasType);
        // As in MultiplexingCanvas, "snapshot" filters the resource tree to published leaves;
        // the component contents themselves are read from "core" (the published canvas).
        request.setResourceTable(CommonConstants.RESOURCE_TABLE.SNAPSHOT);
        var candidates = new ArrayList<NativeCanvasTargets.Entry>();
        NativeCanvasTargets.collect(service.tree(request), canvasType, "", candidates);
        var ids = candidates.stream().filter(entry -> !entry.id().equals(targetId) && resourceName.equals(entry.name()))
                .map(NativeCanvasTargets.Entry::id).distinct().limit(2).toList();
        if (ids.size() != 1) throw invalid();
        long id = Long.parseLong(ids.getFirst());
        DataVisualizationVO source;
        try {
            var authorized = service.requirePublishedVisualizationRead(id);
            if (!canvasType.equals(authorized.getType()) || !resourceName.equals(authorized.getName())) throw invalid();
            source = service.findById(new DataVisualizationBaseRequest(id, canvasType, CommonConstants.RESOURCE_TABLE.CORE, "main"));
        } catch (DEException | EntityNotFoundException unavailable) {
            throw invalid();
        }
        if (source == null || !Objects.equals(source.getId(), id) || !canvasType.equals(source.getType())
                || !resourceName.equals(source.getName()) || (source.getContentId() == null && source.getUpdateTime() == null)) throw invalid();

        Set<String> invalidViews = new HashSet<>();
        if (source.getCanvasViewInfo() != null) source.getCanvasViewInfo().forEach((key, view) -> {
            if (view != null && view.getConfigError() != null && !view.getConfigError().isEmpty()) invalidViews.add(key.toString());
        });
        var matches = new ArrayList<String>(2);
        try {
            var components = json.readTree(source.getComponentData());
            if (components == null || !components.isArray()) throw invalid();
            collect(components, "dashboard".equals(canvasType), sourceName, invalidViews, matches);
        } catch (JsonProcessingException | IllegalArgumentException rejected) {
            throw invalid();
        }
        if (matches.size() != 1) throw invalid();
        String version = Objects.toString(source.getContentId(), "") + "/" + Objects.toString(source.getUpdateTime(), "")
                + "/" + Objects.toString(source.getVersion(), "");
        return Map.of("/component", "reuse", "/resourceName", resourceName, "/sourceName", sourceName,
                "/resourceId", ids.getFirst(), "/sourceId", matches.getFirst(), "/sourceVersion", version);
    }

    private static void collect(JsonNode components, boolean dashboard, String name, Set<String> invalidViews,
                                ArrayList<String> matches) {
        for (var item : components) {
            if (matches.size() > 1) return;
            String kind = item.path("component").asText("");
            String id = item.path("id").asText("");
            if (kind.isEmpty() || id.isEmpty()) continue;
            // A screen offers its top-level layers in a list. A dashboard offers the check box
            // on rendered components, including the components of each visible Tab.
            if (dashboard && (!item.path("isShow").asBoolean() || item.path("dashboardHidden").asBoolean()
                    || "hidden".equals(item.path("category").asText()) || "GroupArea".equals(kind))) continue;
            if (name.equals(item.path("name").asText()) && (!dashboard || !invalidViews.contains(id))) matches.add(id);
            if (dashboard && "DeTabs".equals(kind) && item.path("propValue").isArray()) {
                for (var tab : item.get("propValue")) {
                    if (!tab.path("hidden").asBoolean() && tab.path("componentData").isArray()) {
                        collect(tab.get("componentData"), true, name, invalidViews, matches);
                    }
                }
            }
        }
    }

    private static InvalidAnswer invalid() {
        return new InvalidAnswer("Specify the exact name of one readable published resource of the same canvas type and one selectable component in it.");
    }
}

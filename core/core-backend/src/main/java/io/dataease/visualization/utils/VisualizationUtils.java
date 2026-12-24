package io.dataease.visualization.utils;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.extensions.view.dto.ChartViewDTO;
import io.dataease.chart.manage.ChartConfigConverter;
import io.dataease.utils.JsonUtil;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

public class VisualizationUtils {

    public static Set<Long> activeChartIds(String componentData) {
        return viewIds(componentData, false);
    }

    /** 需要随画布保存、回读的视图 ID：查询组件的自定义样式存放在视图上，不能按图表过滤掉。 */
    public static Set<Long> canvasViewIds(String componentData) {
        return viewIds(componentData, true);
    }

    private static Set<Long> viewIds(String componentData, boolean includeQuery) {
        Set<Long> ids = new LinkedHashSet<>();
        if (componentData == null || componentData.isBlank()) {
            return ids;
        }
        visitComponents(parseComponents(componentData), component -> {
            if (isCanvasView(component) && (includeQuery || !isQuery(component))) {
                addViewId(component, ids);
            }
        });
        return ids;
    }

    private static JsonNode parseComponents(String componentData) {
        JsonNode components = JsonUtil.parseObject(componentData, JsonNode.class);
        if (components == null || !components.isArray()) {
            throw DEException.of(ErrorCategory.VALIDATION, "i18n_error_invalid_parameter");
        }
        return components;
    }

    private static boolean isCanvasView(JsonNode component) {
        return "UserView".equals(component.path("component").asText())
                || "VQuery".equals(component.path("component").asText());
    }

    private static boolean isQuery(JsonNode component) {
        return "VQuery".equals(component.path("component").asText()) || "VQuery".equals(component.path("innerType").asText());
    }

    private static void visitComponents(JsonNode components, Consumer<ObjectNode> visitor) {
        if (!components.isArray()) {
            return;
        }
        for (JsonNode entry : components) {
            if (!(entry instanceof ObjectNode component)) {
                continue;
            }
            visitor.accept(component);
            switch (component.path("component").asText()) {
                case "Group" -> visitComponents(component.path("propValue"), visitor);
                case "DeTabs" -> {
                    JsonNode tabs = component.path("propValue");
                    if (tabs.isArray()) {
                        tabs.forEach(tab -> visitComponents(tab.path("componentData"), visitor));
                    }
                }
                default -> {
                }
            }
        }
    }

    public static String remapCanvasViewIds(String componentData, Map<Long, Long> viewIds) {
        if (viewIds.isEmpty() || componentData == null || componentData.isBlank()) {
            return componentData;
        }
        JsonNode components = parseComponents(componentData);
        visitComponents(components, component -> {
            if (isCanvasView(component)) {
                remapId(component, "id", viewIds);
            }
            JsonNode properties = component.path("propValue");
            remapId(properties, "viewId", viewIds);
            component.path("linkage").path("data").forEach(link -> remapId(link, "id", viewIds));
            if (isQuery(component)) {
                remapQueryBindings(properties, viewIds);
            }
        });
        return components.toString();
    }

    private static void remapId(JsonNode node, String field, Map<Long, Long> viewIds) {
        if (node instanceof ObjectNode object && object.has(field)) {
            Long oldId = chartId(object.get(field));
            if (oldId != null && viewIds.containsKey(oldId)) {
                object.put(field, viewIds.get(oldId).toString());
            }
        }
    }

    // 查询组件将图表 ID 同时存作列表元素和映射的键。映射值是数据集字段或参数。
    private static void remapQueryBindings(JsonNode node, Map<Long, Long> viewIds) {
        if (node instanceof ArrayNode array) {
            array.forEach(item -> remapQueryBindings(item, viewIds));
        } else if (node instanceof ObjectNode object) {
            remapId(object, "chartId", viewIds);
            for (var entry : object.properties()) {
                String key = entry.getKey();
                JsonNode value = entry.getValue();
                if ("checkedFields".equals(key) && value instanceof ArrayNode fields) {
                    for (int i = 0; i < fields.size(); i++) {
                        Long oldId = chartId(fields.get(i));
                        if (oldId != null && viewIds.containsKey(oldId)) {
                            fields.set(i, TextNode.valueOf(viewIds.get(oldId).toString()));
                        }
                    }
                } else if ((key.startsWith("checkedFieldsMap") || "parametersArr".equals(key))
                        && value instanceof ObjectNode map) {
                    ObjectNode remapped = map.objectNode();
                    map.properties().forEach(item -> {
                        Long oldId = chartId(TextNode.valueOf(item.getKey()));
                        String newKey = oldId != null && viewIds.containsKey(oldId)
                                ? viewIds.get(oldId).toString() : item.getKey();
                        remapped.set(newKey, item.getValue());
                    });
                    object.set(key, remapped);
                } else {
                    remapQueryBindings(value, viewIds);
                }
            }
        }
    }

    private static void addViewId(JsonNode component, Set<Long> ids) {
        Long id = chartId(component.path("id"));
        if (id != null) {
            ids.add(id);
        }
    }

    private static Long chartId(JsonNode id) {
        if (id.isIntegralNumber() && id.canConvertToLong()) {
            return id.longValue();
        }
        if (id.isTextual()) {
            try {
                return Long.valueOf(id.textValue());
            } catch (NumberFormatException ignored) {
                // Unsaved components can have temporary IDs.
            }
        }
        return null;
    }

    public static Map<Long, String> viewTransToStr(Map<Long, ChartViewDTO> source) {
        Map<Long, String> result = new HashMap<>();
        source.forEach((key, value) -> {
            result.put(key, ChartConfigConverter.toJson(value));
        });
        return result;
    }

    public static Map<Long, ChartViewDTO> viewTransToObj(Map<Long, String> source) {
        Map<Long, ChartViewDTO> result = new HashMap<>();
        source.forEach((key, value) -> {
            result.put(key, ChartConfigConverter.fromJson(value));
        });
        return result;
    }
}

package io.dataease.visualization.manage;

import com.fasterxml.jackson.databind.JsonNode;
import io.dataease.api.permissions.auth.api.InteractiveAuthApi;
import io.dataease.api.permissions.auth.dto.BusiPerCheckDTO;
import io.dataease.chart.manage.ChartViewQueryManage;
import io.dataease.constant.AuthEnum;
import io.dataease.constant.BusiResourceEnum;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.extensions.view.dto.ChartViewFieldDTO;
import io.dataease.license.utils.LicenseUtil;
import io.dataease.system.manage.CorePermissionManage;
import io.dataease.utils.JsonUtil;
import io.dataease.visualization.dao.auto.entity.SnapshotCoreChartView;
import io.dataease.visualization.dao.auto.entity.SnapshotDataVisualizationInfo;
import io.dataease.visualization.dao.auto.mapper.SnapshotCoreChartViewRepository;
import io.dataease.visualization.utils.VisualizationUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Validate the locked, saved revision without querying any analytical rows. */
@Component
public class VisualizationPublishValidator {
    private final SnapshotCoreChartViewRepository snapshots;
    private final ChartViewQueryManage fields;
    private final CorePermissionManage permissions;
    private final ObjectProvider<InteractiveAuthApi> authorization;

    public VisualizationPublishValidator(SnapshotCoreChartViewRepository snapshots, ChartViewQueryManage fields,
                                        CorePermissionManage permissions, ObjectProvider<InteractiveAuthApi> authorization) {
        this.snapshots = snapshots;
        this.fields = fields;
        this.permissions = permissions;
        this.authorization = authorization;
    }

    public void validate(SnapshotDataVisualizationInfo canvas) {
        var used = VisualizationUtils.activeChartIds(canvas.getComponentData());
        Map<Long, SnapshotCoreChartView> charts = used.isEmpty() ? Map.of() : snapshots.findBySceneId(canvas.getId())
                .stream().filter(v -> used.contains(v.getId()))
                .collect(Collectors.toMap(SnapshotCoreChartView::getId, Function.identity()));
        if (!charts.keySet().containsAll(used)) invalid(canvas.getName());
        var datasets = new HashMap<Long, Set<Long>>();
        var chartFields = new HashMap<Long, Set<Long>>();
        for (var chart : charts.values()) {
            if (Boolean.TRUE.equals(chart.getIsPlugin()) || "template".equalsIgnoreCase(chart.getDataFrom())) continue;
            if (chart.getTableId() == null || chart.getTableId() <= 0) {
                // The native editor stores static text and image carousels as views without a dataset.
                if (("rich-text".equals(chart.getType()) || "picture-group".equals(chart.getType())) && hasNoBindings(chart)) continue;
                invalid(chart.getTitle());
            }
            var authorized = datasets.computeIfAbsent(chart.getTableId(), this::authorizedFieldIds);
            if (authorized.isEmpty()) invalid(chart.getTitle());
            var referenced = new HashSet<Long>();
            var x = readFields(chart.getXAxis(), referenced);
            var y = readFields(chart.getYAxis(), referenced);
            var yExt = readFields(chart.getYAxisExt(), referenced);
            readFields(chart.getXAxisExt(), referenced);
            readFields(chart.getExtStack(), referenced);
            readFields(chart.getExtBubble(), referenced);
            readFields(chart.getExtLabel(), referenced);
            readFields(chart.getExtTooltip(), referenced);
            readFields(chart.getExtColor(), referenced);
            readFields(chart.getFlowMapStartName(), referenced);
            readFields(chart.getFlowMapEndName(), referenced);
            readFields(chart.getSortPriority(), referenced);
            readFields(chart.getDrillFields(), referenced);
            // A per-chart calculated field may legitimately be absent from the shared dataset catalog.
            if (!authorized.containsAll(referenced) && !chartFields.computeIfAbsent(chart.getId(),
                    id -> fieldIds(chart.getTableId(), id)).containsAll(referenced)) {
                invalid(chart.getTitle());
            }
            boolean missing = switch (Objects.toString(chart.getType(), "")) {
                case "indicator" -> y == 0;
                case "bar", "bar-group", "line", "pie" -> x == 0 || y == 0;
                case "chart-mix-group", "chart-mix-dual-line" -> x == 0 || y == 0 || yExt == 0;
                case "table-normal" -> x == 0 && y == 0;
                default -> false;
            };
            if (missing) invalid(chart.getTitle());
        }
        if (canvas.getComponentData() == null || canvas.getComponentData().isBlank()) return;
        var components = JsonUtil.parseObject(canvas.getComponentData(), JsonNode.class);
        if (components == null || !components.isArray()) return;
        var queries = new ArrayList<JsonNode>();
        var present = new HashSet<Long>();
        collectQueries(components, true, present, queries);
        for (var query : queries) {
            for (var condition : query.path("propValue")) {
                validateCondition(condition, query.path("name").asText(), present, charts, datasets, chartFields);
            }
        }
        checkBounds(canvas, components, charts.keySet());
    }

    private Set<Long> authorizedFieldIds(Long dataset) {
        var read = new BusiPerCheckDTO(dataset, BusiResourceEnum.DATASET, AuthEnum.READ);
        if (LicenseUtil.licenseValid()) {
            var auth = authorization.getIfAvailable();
            if (auth == null) throw DEException.of(ErrorCategory.FORBIDDEN, "i18n_error_forbidden");
            auth.checkAuth(read);
        } else if (!permissions.checkAuth(read)) {
            throw DEException.of(ErrorCategory.FORBIDDEN, "i18n_error_forbidden");
        }
        return fieldIds(dataset, null);
    }

    private static void collectQueries(JsonNode children, boolean visible, Set<Long> present, List<JsonNode> queries) {
        if (!children.isArray()) return;
        for (var child : children) {
            var id = positiveId(child.path("id"));
            if (id != null) present.add(id);
            boolean shown = visible && child.path("isShow").asBoolean(true)
                    && !"hidden".equals(child.path("category").asText()) && !child.path("dashboardHidden").asBoolean();
            switch (child.path("component").asText()) {
                case "VQuery" -> {
                    if (shown && child.path("propValue").isArray()) queries.add(child);
                }
                case "Group" -> collectQueries(child.path("propValue"), shown, present, queries);
                case "DeTabs", "DeScreen" -> {
                    for (var tab : child.path("propValue")) {
                        collectQueries(tab.path("componentData"), shown && !tab.path("hidden").asBoolean(), present, queries);
                    }
                }
                default -> { }
            }
        }
    }

    private void validateCondition(JsonNode condition, String name, Set<Long> present,
                                   Map<Long, SnapshotCoreChartView> charts, Map<Long, Set<Long>> datasets,
                                   Map<Long, Set<Long>> chartFields) {
        if (condition.path("auto").asBoolean() || "9".equals(condition.path("displayType").asText())) return;
        // An explicit enumeration source is used only by the native select controls. Manual values
        // and automatic enumeration can leave stale source metadata from an earlier selection.
        if (condition.path("optionValueSource").asInt() == 1
                && Set.of("0", "2", "5").contains(condition.path("displayType").asText())) {
            var dataset = positiveId(condition.at("/dataset/id"));
            var field = positiveId(condition.at("/field/id"));
            var owner = positiveId(condition.at("/field/chartId"));
            if (dataset != null && field != null && (owner == null || ordinaryChart(charts.get(owner))
                    && dataset.equals(charts.get(owner).getTableId()))) {
                requireQueryField(dataset, owner, field, name, datasets, chartFields);
            }
        }
        var checked = condition.path("checkedFields");
        if (!checked.isArray()) return;
        for (var target : checked) {
            var chartId = positiveId(target);
            if (chartId == null) continue;
            var key = target.asText();
            var field = positiveId(condition.path("checkedFieldsMap").path(key));
            // Parameter IDs, empty mappings and unchecked leftovers are not native column bindings.
            if (field == null || parameter(condition.path("parameters"), field)
                    || !condition.path("parametersArr").path(key).isEmpty()) continue;
            if (!present.contains(chartId)) invalid(name);
            var chart = charts.get(chartId);
            if (!ordinaryChart(chart)) continue;
            requireQueryField(chart.getTableId(), chartId, field, name, datasets, chartFields);
            for (String range : List.of("checkedFieldsMapArr", "checkedFieldsMapArrNum")) {
                for (var endpoint : condition.path(range).path(key)) {
                    var endpointId = positiveId(endpoint);
                    if (endpointId != null && !parameter(condition.path("parameters"), endpointId))
                        requireQueryField(chart.getTableId(), chartId, endpointId, name, datasets, chartFields);
                }
            }
        }
    }

    private static boolean ordinaryChart(SnapshotCoreChartView chart) {
        return chart != null && chart.getTableId() != null && chart.getTableId() > 0
                && !Boolean.TRUE.equals(chart.getIsPlugin()) && !"template".equalsIgnoreCase(chart.getDataFrom());
    }

    private static boolean parameter(JsonNode parameters, long id) {
        for (var parameter : parameters)
            if (Objects.equals(positiveId(parameter.path("id")), id)) return true;
        return false;
    }

    private static Long positiveId(JsonNode value) {
        if (!(value.isTextual() || value.isIntegralNumber())) return null;
        try {
            long id = Long.parseLong(value.asText());
            return id > 0 ? id : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private void requireQueryField(Long dataset, Long chart, Long field, String name,
                                   Map<Long, Set<Long>> datasets, Map<Long, Set<Long>> chartFields) {
        if (datasets.computeIfAbsent(dataset, this::authorizedFieldIds).contains(field)) return;
        if (chart != null && chartFields.computeIfAbsent(chart, id -> fieldIds(dataset, id)).contains(field)) return;
        invalid(name);
    }

    private static boolean hasNoBindings(SnapshotCoreChartView chart) {
        for (String axis : Arrays.asList(chart.getXAxis(), chart.getYAxis(), chart.getXAxisExt(), chart.getYAxisExt(),
                chart.getExtStack(), chart.getExtBubble(), chart.getExtLabel(), chart.getExtTooltip(), chart.getDrillFields(),
                chart.getExtColor(), chart.getFlowMapStartName(), chart.getFlowMapEndName(), chart.getSortPriority())) {
            if (axis == null || axis.isBlank()) continue;
            var fields = JsonUtil.parseObject(axis, JsonNode.class);
            if (fields == null || !fields.isArray() || !fields.isEmpty()) return false;
        }
        return true;
    }

    private Set<Long> fieldIds(Long dataset, Long chart) {
        return fields.listByDQ(dataset, chart, null).values().stream().flatMap(Collection::stream)
                .map(ChartViewFieldDTO::getId).collect(Collectors.toSet());
    }

    private static int readFields(String json, Set<Long> ids) {
        if (json == null || json.isBlank()) return 0;
        var list = JsonUtil.parseObject(json, JsonNode.class);
        if (list == null || !list.isArray()) return 0;
        for (var item : list) {
            if (item.hasNonNull("id")) ids.add(item.path("id").asLong());
        }
        return list.size();
    }

    private static void checkBounds(SnapshotDataVisualizationInfo canvas, JsonNode components, Set<Long> ids) {
        if (canvas.getCanvasStyleData() == null || canvas.getCanvasStyleData().isBlank()) return;
        var style = JsonUtil.parseObject(canvas.getCanvasStyleData(), JsonNode.class);
        if (style == null) return;
        // Nested group and tab components use local coordinates. Only root tiles use the canvas bounds.
        for (var c : components) {
            if (!ids.contains(c.path("id").asLong()) || !c.path("isShow").asBoolean(true)) continue;
            if ("dashboard".equals(canvas.getType())) {
                if (!c.hasNonNull("x") || !c.hasNonNull("sizeX")) continue;
                int cols = 18 * style.at("/dashboard/matrixBase").asInt(4);
                if (c.path("x").asInt() < 1 || c.path("y").asInt() < 1 || c.path("sizeY").asInt() <= 0
                        || c.path("sizeX").asInt() <= 0 || c.path("x").asDouble() + c.path("sizeX").asDouble() - 1 > cols)
                    invalid(c.path("name").asText());
            } else {
                var rect = c.path("style");
                if (!rect.path("left").isNumber() || !rect.path("width").isNumber()
                        || !style.path("width").isNumber() || !style.path("height").isNumber()) continue;
                double x = rect.path("left").asDouble(), y = rect.path("top").asDouble();
                double w = rect.path("width").asDouble(), h = rect.path("height").asDouble();
                if (x < 0 || y < 0 || w <= 0 || h <= 0 || x + w > style.path("width").asDouble() + 0.01
                        || y + h > style.path("height").asDouble() + 0.01) invalid(c.path("name").asText());
            }
        }
    }

    private static void invalid(String name) {
        throw DEException.of(ErrorCategory.VALIDATION, "i18n_visualization_publish_binding", Objects.toString(name, ""));
    }
}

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
        if (used.isEmpty()) return;
        var charts = snapshots.findBySceneId(canvas.getId()).stream().filter(v -> used.contains(v.getId()))
                .collect(Collectors.toMap(SnapshotCoreChartView::getId, Function.identity()));
        if (!charts.keySet().containsAll(used)) invalid(canvas.getName());
        var datasets = new HashMap<Long, Set<Long>>();
        for (var chart : charts.values()) {
            if (Boolean.TRUE.equals(chart.getIsPlugin()) || "template".equalsIgnoreCase(chart.getDataFrom())) continue;
            if (chart.getTableId() == null || chart.getTableId() <= 0) {
                // The native editor stores static text and image carousels as views without a dataset.
                if (("rich-text".equals(chart.getType()) || "picture-group".equals(chart.getType())) && hasNoBindings(chart)) continue;
                invalid(chart.getTitle());
            }
            var authorized = datasets.computeIfAbsent(chart.getTableId(), id -> {
                var read = new BusiPerCheckDTO(id, BusiResourceEnum.DATASET, AuthEnum.READ);
                if (LicenseUtil.licenseValid()) {
                    var auth = authorization.getIfAvailable();
                    if (auth == null) throw DEException.of(ErrorCategory.FORBIDDEN, "i18n_error_forbidden");
                    auth.checkAuth(read);
                } else if (!permissions.checkAuth(read)) {
                    throw DEException.of(ErrorCategory.FORBIDDEN, "i18n_error_forbidden");
                }
                return fieldIds(id, null);
            });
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
            if (!authorized.containsAll(referenced) && !fieldIds(chart.getTableId(), chart.getId()).containsAll(referenced)) {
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
        checkBounds(canvas, charts.keySet());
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

    private static void checkBounds(SnapshotDataVisualizationInfo canvas, Set<Long> ids) {
        if (canvas.getCanvasStyleData() == null || canvas.getCanvasStyleData().isBlank()) return;
        var style = JsonUtil.parseObject(canvas.getCanvasStyleData(), JsonNode.class);
        var components = JsonUtil.parseObject(canvas.getComponentData(), JsonNode.class);
        if (style == null || components == null) return;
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

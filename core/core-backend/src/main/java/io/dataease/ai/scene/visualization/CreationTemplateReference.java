package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.querydsl.jpa.impl.JPAQueryFactory;
import io.dataease.permission.util.V3UserUtil;
import io.dataease.template.dao.auto.entity.QVisualizationTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/** Reduce an explicitly named local template to visual proportions. Never load its dataset or view bindings. */
final class CreationTemplateReference {
    private static final Logger LOG = LoggerFactory.getLogger(CreationTemplateReference.class);
    private static final ObjectMapper JSON = new ObjectMapper()
            .enable(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    private static final int MAX_STYLE = 256_000;
    private static final int MAX_DATA = 2_000_000;

    private CreationTemplateReference() { }

    static Map<String, Object> lookup(JPAQueryFactory metadata, String type, String name) {
        // Same global catalogue as the native local template picker. Link viewers cannot browse it.
        if (metadata == null) return Map.of();
        try {
            if (V3UserUtil.getUid() == null || V3UserUtil.getLink() != null) return Map.of();
            var t = QVisualizationTemplate.visualizationTemplate;
            var matches = metadata.select(t.name, t.templateStyle, t.templateData).from(t)
                    .where(t.name.eq(name), t.dvType.eq(type), t.templateStyle.length().loe(MAX_STYLE),
                            t.templateData.length().loe(MAX_DATA))
                    .limit(2).fetch();
            if (matches.size() != 1 || !name.equals(matches.getFirst().get(t.name))) return Map.of();
            var template = matches.getFirst();
            return extract("dashboard".equals(type), template.get(t.templateStyle), template.get(t.templateData));
        } catch (RuntimeException unavailable) {
            LOG.debug("Optional local template unavailable ({})", unavailable.getClass().getSimpleName());
            return Map.of();
        }
    }

    static Map<String, Object> extract(boolean grid, String style, String data) {
        if (style == null || data == null || style.length() > MAX_STYLE || data.length() > MAX_DATA) return Map.of();
        try {
            var canvas = JSON.readTree(style);
            var items = JSON.readTree(data);
            if (canvas == null || !canvas.isObject() || items == null || !items.isArray() || items.size() > 256)
                return Map.of();
            var result = new LinkedHashMap<String, Object>();
            var theme = canvas.at("/dashboard/themeColor").asText("");
            if ("dark".equals(theme) || "light".equals(theme)) result.put("theme", theme);
            String accent = canvas.at("/component/chartColor/basicStyle/colors/0").asText("");
            if (accent.matches("#[0-9a-fA-F]{6}")) result.put("accent", accent);
            var rows = new TreeMap<Integer, Integer>();
            double largest = 0;
            double total = 0;
            double center = 0;
            double width = grid ? 18 * canvas.at("/dashboard/matrixBase").asDouble(4) : canvas.path("width").asDouble(1920);
            if (!(width >= 1 && width <= 100000)) return Map.of();
            int indicators = 0;
            for (var item : items) {
                if (!item.path("isShow").asBoolean(true)) continue;
                if ("DePageHeader".equals(item.path("innerType").textValue())) result.put("header", true);
                if (!"UserView".equals(item.path("component").textValue())) continue;
                if ("indicator".equals(item.path("innerType").textValue())) {
                    indicators++;
                    continue;
                }
                JsonNode box = grid ? item : item.path("style");
                double w = box.path(grid ? "sizeX" : "width").asDouble(0);
                double h = box.path(grid ? "sizeY" : "height").asDouble(0);
                double x = box.path(grid ? "x" : "left").asDouble(-1) - (grid ? 1 : 0);
                int y = box.path(grid ? "y" : "top").asInt(-1);
                if (!(x >= 0 && y >= 0 && w > 0 && h > 0 && h <= 100000 && x + w <= width + 1)) continue;
                rows.merge(grid ? y : y / 10, 1, Integer::sum);
                total += w * h;
                if (w * h > largest) {
                    largest = w * h;
                    center = (x + w / 2) / width;
                }
            }
            if (indicators > 0) result.put("indicatorCount", indicators);
            if (largest > 0) {
                result.put("rowCounts", rows.values().stream().limit(6).toList());
                result.put("largestSharePct", Math.round(largest / total * 100));
                result.put("largestPosition", center < 0.4 ? "left" : center > 0.6 ? "right" : "center");
            }
            return result;
        } catch (JsonProcessingException invalid) {
            return Map.of();
        }
    }
}

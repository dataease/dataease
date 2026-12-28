package io.dataease.ai.scene.visualization;

import io.dataease.api.ai.conversation.AiVisualizationDtos.CreationFrame;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Query;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.check;

/** The editor supplies a viewport for a responsive grid, or the unscaled screen design resolution. */
record CreationSurface(boolean dashboard, int width, int height, int columns) {
    static CreationSurface of(String type, CreationFrame frame) {
        boolean grid = "dashboard".equals(type);
        check(grid || "dataV".equals(type));
        if (frame == null) return new CreationSurface(grid, 1920, 1080, grid ? 72 : 0);
        check(frame.widthPx() > 0 && frame.widthPx() <= 65535 && frame.heightPx() > 0 && frame.heightPx() <= 65535);
        Integer count = frame.gridColumns();
        check(grid ? count != null && count > 0 && count <= 1024 : count == null);
        return new CreationSurface(grid, frame.widthPx(), frame.heightPx(), grid ? count : 0);
    }

    // Keep the admission bounds in sync with the native layout strategies. A screen cannot scroll.
    private int screenSize(int design, int minimum) {
        double scale = Math.min(2, Math.min(width / 1920d, height / 1080d));
        return Math.max(minimum, (int) Math.round(design * scale));
    }

    int gap() { return dashboard ? 0 : screenSize(16, 8); }
    int margin() { return dashboard ? 0 : screenSize(24, 12); }
    int indicatorWidth() { return dashboard ? 168 : screenSize(240, 168); }
    int chartWidth() { return dashboard ? 260 : screenSize(400, height <= 640 && width <= 840 ? 220 : 260); }
    int indicatorHeight() { return dashboard ? 96 : screenSize(128, 96); }
    int chartHeight() { return dashboard ? 224 : screenSize(260, 180); }

    // Match queryBand in the editor. The date control takes two native input
    // widths and the action group participates in wrapping after the last field.
    int queryHeight(List<Query> fields) {
        if (fields == null || fields.isEmpty()) return 0;
        int available = dashboard ? 1500 : width - 2 * margin() - 40;
        int used = 0, lines = 1;
        for (var field : fields) {
            String title = field.title() == null ? "" : field.title();
            int label = Math.min(200, title.codePointCount(0, title.length()) * 15);
            int span = label + 8 + 16 + ("date-range".equals(field.control()) ? 400 : 200);
            if (used > 0 && used + span > available) {
                lines++;
                used = 0;
            }
            used += span;
        }
        if (used + 192 > available) lines++;
        return Math.max(queryHeight(fields.size()), heightForLines(lines));
    }

    int queryHeight(int count) {
        if (count == 0) return 0;
        if (dashboard) return heightForLines(Math.ceilDiv(count, 4));
        int perLine = (width - 2 * margin() - 224) / 308;
        return heightForLines(perLine < 1 ? count + 1 : Math.ceilDiv(count, perLine));
    }

    private int heightForLines(int lines) {
        int first = dashboard ? Math.max(56, (int) Math.round(width * 78d / 1920) + 10) : 80;
        return first + (lines - 1) * (dashboard ? 56 : 42);
    }

    Map<String, Object> describe(int queries) {
        return describeWithHeight(queryHeight(queries));
    }

    Map<String, Object> describe(List<Query> fields) {
        return describeWithHeight(queryHeight(fields));
    }

    private Map<String, Object> describeWithHeight(int queryHeightPx) {
        var canvas = new LinkedHashMap<String, Object>();
        canvas.put("type", dashboard ? "dashboard" : "dataV");
        canvas.put("widthPx", width);
        canvas.put("heightPx", height);
        if (dashboard) canvas.put("gridColumns", columns);
        else {
            canvas.put("marginPx", margin());
            canvas.put("gapPx", gap());
        }
        canvas.put("minWidthPx", Map.of("indicator", indicatorWidth(), "chart", chartWidth()));
        canvas.put("minHeightPx", Map.of("indicatorRow", indicatorHeight(), "chartRow", chartHeight()));
        if (queryHeightPx > 0) canvas.put("queryHeightPx", queryHeightPx);
        return canvas;
    }
}

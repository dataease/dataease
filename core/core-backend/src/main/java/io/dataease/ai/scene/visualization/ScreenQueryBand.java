package io.dataease.ai.scene.visualization;

import java.util.ArrayList;
import java.util.List;

/** Minimum native query height for a proposed width. No field names or values are needed. */
record ScreenQueryBand(int width, int height) {
    // Rows are sent widest first, so a narrower proposal can only require more space.
    static List<ScreenQueryBand> read(Object value) {
        if (!(value instanceof List<?> list) || list.size() > 129) return List.of();
        var bands = new ArrayList<ScreenQueryBand>();
        int previousWidth = Integer.MAX_VALUE, previousHeight = 0;
        for (var entry : list) {
            if (!(entry instanceof List<?> pair) || pair.size() != 2
                    || !(pair.getFirst() instanceof Number width) || !(pair.getLast() instanceof Number height)
                    || width.doubleValue() != width.intValue() || height.doubleValue() != height.intValue()
                    || width.intValue() <= 0 || width.intValue() >= previousWidth
                    || height.intValue() <= previousHeight || height.intValue() > 65535) return List.of();
            previousWidth = width.intValue();
            previousHeight = height.intValue();
            bands.add(new ScreenQueryBand(previousWidth, previousHeight));
        }
        return List.copyOf(bands);
    }

    static double minimum(double width, double singleLine, double minimum, List<ScreenQueryBand> bands) {
        if (width <= 0) return Double.POSITIVE_INFINITY;
        if (bands != null && !bands.isEmpty()) {
            for (var band : bands) if (width >= band.width()) return Math.max(minimum, band.height());
            return Double.POSITIVE_INFINITY;
        }
        // Older editor snapshots have no breakpoints. Match the native first row and
        // the additional row spacing, retaining any larger configured minimum.
        double lines = Math.ceil(singleLine / width);
        return Math.max(minimum, lines <= 1 ? 72 : 80 + (lines - 1) * 42);
    }
}

package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** A small, closed path language on a 200×100 design surface. Only parsed numbers reach the SVG. */
record IllustrationShape(String color, String path, int opacity, double stroke, String layer) {
    static final int MAX_SHAPES = 128;

    IllustrationShape {
        // Recipes saved before layer selection treated paths as the subject.
        if (!"sky".equals(layer) && !"foreground".equals(layer) && !"ground".equals(layer)) layer = "subject";
    }

    IllustrationShape on(String region) {
        return new IllustrationShape(color, path, opacity, stroke, region);
    }

    static final List<String> REGIONS = List.of("ground", "sky", "subject", "foreground");

    // Named layers avoid repeating the region on dozens of individual paths.
    // Flatten before parsing so every layer is fitted to the same artboard.
    static JsonNode rows(JsonNode drawing) {
        var flat = drawing.path("shapes");
        if (!drawing.hasNonNull("layers")) return flat;
        var layers = drawing.path("layers");
        if (!layers.isObject() || drawing.hasNonNull("shapes") && (!flat.isArray() || !flat.isEmpty())) return null;
        var rows = JsonNodeFactory.instance.arrayNode();
        // Empty placeholders contain no geometry. Never discard an unknown populated layer.
        for (var entry : layers.properties()) {
            if (!REGIONS.contains(entry.getKey()) && !(entry.getValue().isArray() && entry.getValue().isEmpty())) return null;
        }
        for (var region : REGIONS) {
            if (!layers.has(region)) continue;
            var group = layers.path(region);
            if (!group.isArray() || rows.size() + group.size() > MAX_SHAPES) return null;
            for (var item : group) {
                if (!item.isArray() || item.size() < 2 || item.size() > 5) return null;
                // Some drafts label the ellipse before its four coordinates.
                int index = item.path(2).isArray() && ("ellipse".equals(item.path(1).textValue())
                        || "椭圆".equals(item.path(1).textValue())) ? 2 : 1;
                var row = rows.addArray().add(item.get(0)).add(item.get(index));
                row.add(item.path(index + 1).asInt(100)).add(item.path(index + 2).asDouble(0)).add(region);
            }
        }
        return rows;
    }

    // The second pass can only assign existing outlines. Treat the model's
    // indices as untrusted. No new path, color, URL or placement is accepted.
    static ObjectNode regroup(JsonNode rows, JsonNode roles) {
        if (rows == null || !rows.isArray() || rows.isEmpty() || rows.size() > MAX_SHAPES || !roles.isObject()) return null;
        var names = new String[rows.size()];
        for (var entry : roles.properties()) {
            var name = entry.getKey();
            if (!REGIONS.contains(name) || !entry.getValue().isArray() || entry.getValue().size() > rows.size()) return null;
            for (var id : entry.getValue()) {
                if (!id.isIntegralNumber() || !id.canConvertToInt()) return null;
                int index = id.intValue() - 1;
                if (index < 0 || index >= names.length || names[index] != null) return null;
                names[index] = name;
            }
        }
        var layers = JsonNodeFactory.instance.objectNode();
        for (var region : REGIONS) layers.putArray(region);
        for (int i = 0; i < names.length; i++) {
            var row = rows.get(i);
            if (!row.isArray() || row.size() < 2 || row.size() > 5) return null;
            var item = layers.withArray(names[i] == null ? "subject" : names[i]).addArray();
            for (int j = 0; j < Math.min(4, row.size()); j++) item.add(row.get(j));
        }
        return layers.path("subject").isEmpty() ? null : layers;
    }

    private static final String NUMBER = "-?[0-9]{1,3}(?:\\.[0-9]{1,2})?";
    private static final Pattern TOKEN = Pattern.compile("[MLlHhVvQCSTAZz]|" + NUMBER);
    private static final Pattern POINT = Pattern.compile("M\\s*(" + NUMBER + ")[,\\s]+(" + NUMBER + ")");

    static List<IllustrationShape> read(JsonNode items) {
        return read(items, null);
    }

    // A custom drawing is one subject. Never accept just its valid fragments. A
    // small overrun is common with curve control points. Fit all layers together
    // so their joins, shadows and aspect ratio survive. Reject implausible scales.
    static List<IllustrationShape> subject(JsonNode items, String ink) {
        if (!items.isArray() || items.isEmpty() || items.size() > MAX_SHAPES) return List.of();
        var rows = JsonNodeFactory.instance.arrayNode();
        for (var row : items) {
            // A single group can arrive as [outline, tuple, ...]. Expand only
            // one level and validate every recovered tuple, including the outline.
            if (row.isArray() && row.size() > 1 && row.path(1).isArray() && row.path(1).path(0).isTextual()
                    && (row.path(0).isArray() || row.path(0).asText("").startsWith("M"))) {
                if (rows.size() + row.size() > MAX_SHAPES) return List.of();
                if (row.path(0).isTextual()) rows.addArray().add(ink).add(row.get(0)).add(100).add(1);
                else rows.add(row.get(0));
                for (int i = 1; i < row.size(); i++) rows.add(row.get(i));
            } else {
                rows.add(row);
            }
            if (rows.size() > MAX_SHAPES) return List.of();
        }
        var board = new Board();
        var shapes = read(rows, board);
        if (shapes.size() != rows.size()) return List.of();
        return board.fit() ? read(rows, board) : shapes;
    }

    // Sky-only edits use the upper two thirds of the 200 x 100 board.
    // Check every vertex, control point and ellipse edge before fitting. A
    // full-height fill in a sky patch would otherwise repaint land and water.
    static boolean inSky(JsonNode items) {
        if (!items.isArray() || items.size() > MAX_SHAPES) return false;
        var bounds = new Board();
        bounds.bottom = 0;
        return read(items, bounds).size() == items.size() && bounds.bottom <= 66;
    }

    private static final class Board {
        double left, top, right = 200, bottom = 100;
        double scale = 1, dx, dy;

        boolean fit() {
            double width = right - left, height = bottom - top;
            if (width == 200 && height == 100) return false;
            scale = Math.min(200 / width, 100 / height);
            dx = (200 - width * scale) / 2 - left * scale;
            dy = (100 - height * scale) / 2 - top * scale;
            return true;
        }

        double coordinate(double value, boolean y) {
            if (y) {
                top = Math.min(top, value);
                bottom = Math.max(bottom, value);
            } else {
                left = Math.min(left, value);
                right = Math.max(right, value);
            }
            return rounded((y ? dy : dx) + value * scale);
        }
    }

    private static List<IllustrationShape> read(JsonNode items, Board board) {
        if (!items.isArray() || items.size() > MAX_SHAPES) return List.of();
        var layers = new ArrayList<IllustrationShape>();
        for (var row : items) {
            if (!row.isArray() || row.size() < 2 || row.size() > 5) continue;
            String color = IllustrationSpec.color(row.path(0), null);
            var shape = row.path(1);
            if (color == null) {
                color = IllustrationSpec.color(shape, null);
                if (color == null) continue;
                shape = row.path(0);
            }
            String value = shape.asText("").strip();
            double stroke = row.path(3).asDouble(0);
            if (!Double.isFinite(stroke)) continue;
            stroke = rounded(Math.clamp(stroke, 0, 6));
            int opacity = row.path(2).asInt(100);
            // Models sometimes mark the fill as transparent on a stroke-only contour.
            if (stroke > 0 && opacity == 0) opacity = 100;
            // A lone move with a positive pen width is a round point, e.g. a star.
            var point = POINT.matcher(value);
            if (stroke > 0 && point.matches()) {
                shape = JsonNodeFactory.instance.arrayNode().add(Double.parseDouble(point.group(1)))
                        .add(Double.parseDouble(point.group(2))).add(stroke / 2).add(stroke / 2);
                stroke = 0;
            }
            var path = shape.isArray() || value.startsWith("[") ? ellipse(shape, board) : path(value, board);
            if (path == null) continue;
            layers.add(new IllustrationShape(color, path, Math.clamp(opacity, 5, 100), stroke, row.path(4).textValue()));
        }
        return List.copyOf(layers);
    }

    private static double rounded(double value) {
        return Math.round(value * 100) / 100.0;
    }

    private static String ellipse(JsonNode box, Board board) {
        if (box.isTextual()) {
            String text = box.textValue().strip();
            if (text.length() > 64 || !text.startsWith("[") || !text.endsWith("]")) return null;
            var values = JsonNodeFactory.instance.arrayNode();
            for (String value : text.substring(1, text.length() - 1).split(",", -1)) {
                if (!value.strip().matches("-?[0-9]{1,3}(?:\\.[0-9]{1,2})?")) return null;
                values.add(Double.parseDouble(value.strip()));
            }
            box = values;
        }
        if (!box.isArray() || box.size() != 4) return null;
        for (var n : box) if (!n.isNumber() || !Double.isFinite(n.doubleValue())) return null;
        double x = box.get(0).asDouble(), y = box.get(1).asDouble();
        double rx = box.get(2).asDouble(), ry = box.get(3).asDouble();
        if (rx < .1 || rx > (board == null ? 100 : 200) || ry < .1 || ry > (board == null ? 50 : 100)) return null;
        if (board != null) {
            if (x - rx < -100 || x + rx > 400 || y - ry < -50 || y + ry > 200) return null;
            board.coordinate(x - rx, false);
            board.coordinate(y - ry, true);
            board.coordinate(x + rx, false);
            board.coordinate(y + ry, true);
            x = board.coordinate(x, false);
            y = board.coordinate(y, true);
            rx *= board.scale;
            ry *= board.scale;
        } else if (x < 0 || y < 0 || x > 200 || y > 100) return null;
        String arc = "a" + rounded(rx) + " " + rounded(ry) + " 0 1 0 ";
        double diameter = rounded(rx * 2);
        return "M" + rounded(x - rx) + " " + rounded(y) + arc + diameter + " 0" + arc + (-diameter) + " 0Z";
    }

    private static String path(String input, Board board) {
        if (input.length() > 1024 || !input.startsWith("M")) return null;
        var matcher = TOKEN.matcher(input);
        var out = new StringBuilder();
        int index = 0, count = 0, arity = 0, tokens = 0;
        char command = 0;
        boolean relative = false;
        boolean draws = false;
        double x = 0, y = 0, originX = 0, originY = 0;
        double[] arc = null;
        while (matcher.find()) {
            if (++tokens > 240 || !separators(input, index, matcher.start())) return null;
            boolean adjacent = index == matcher.start();
            index = matcher.end();
            var token = matcher.group();
            if (Character.isLetter(token.charAt(0))) {
                if (arity != 0 && (count == 0 || count % arity != 0)) return null;
                command = Character.toUpperCase(token.charAt(0));
                relative = Character.isLowerCase(token.charAt(0));
                if (command == 'Z') {
                    x = originX;
                    y = originY;
                }
                arity = switch (command) {
                    case 'A' -> 7;
                    case 'C' -> 6;
                    case 'Q', 'S' -> 4;
                    case 'H', 'V' -> 1;
                    case 'Z' -> 0;
                    default -> 2;
                };
                count = 0;
                out.append(command);
            } else {
                if (arity == 0 || count > 0 && adjacent && token.charAt(0) != '-') return null;
                double value = Double.parseDouble(token);
                if (command == 'A') {
                    if (arc == null) arc = new double[7];
                    int field = count++ % 7;
                    arc[field] = value;
                    if (field == 6) {
                        if (!appendArc(out, x, y, arc, board)) return null;
                        x = arc[5];
                        y = arc[6];
                        draws = true;
                    }
                    continue;
                }
                boolean vertical = command == 'V' || (command != 'H' && count % 2 == 1);
                // Compact sketches often use h/v/l for windows and stars.
                // Resolve each segment in source coordinates before applying
                // the same bounds, sky check and scaling as absolute paths.
                if (relative) value = rounded(value + (vertical ? y : x));
                int limit = vertical ? 100 : 200;
                if (value < (board == null ? 0 : -limit / 2) || value > (board == null ? limit : limit * 2))
                    return null;
                if (vertical) y = value;
                else x = value;
                if (command == 'M' && count == 1) {
                    originX = x;
                    originY = y;
                }
                if (board != null) value = board.coordinate(value, vertical);
                out.append(value).append(' ');
                count++;
                if (command != 'M' || count > 2) draws = true;
            }
        }
        if (arity != 0 && (count == 0 || count % arity != 0)) return null;
        return draws && separators(input, index, input.length()) ? out.toString().trim() : null;
    }

    // Absolute axis-aligned SVG arcs. Include the entire supporting ellipse in
    // the fit and sky limits. Checking only its endpoints can let a wheel or
    // a dome paint far outside a layer. Never pass a raw model path to SVG.
    private static boolean appendArc(StringBuilder out, double x, double y, double[] args, Board board) {
        double rx = args[0], ry = args[1], large = args[3], sweep = args[4], endX = args[5], endY = args[6];
        if (rx < .1 || rx > 200 || ry < .1 || ry > 100 || args[2] != 0
                || large != 0 && large != 1 || sweep != 0 && sweep != 1) return false;
        double dx = (x - endX) / 2, dy = (y - endY) / 2;
        double chord = dx * dx / (rx * rx) + dy * dy / (ry * ry);
        // Reject coincident endpoints or impossible radii instead of letting
        // the browser silently rescale the ellipse beyond the validated area.
        if (chord == 0 || chord > 1 + 1e-9) return false;
        double factor = (large == sweep ? -1 : 1) * Math.sqrt(Math.max(0, 1 / chord - 1));
        double cx = (x + endX) / 2 + factor * rx * dy / ry;
        double cy = (y + endY) / 2 - factor * ry * dx / rx;
        if (board == null) {
            if (cx - rx < 0 || cx + rx > 200 || cy - ry < 0 || cy + ry > 100) return false;
        } else {
            if (cx - rx < -100 || cx + rx > 400 || cy - ry < -50 || cy + ry > 200) return false;
            board.coordinate(cx - rx, false);
            board.coordinate(cx + rx, false);
            board.coordinate(cy - ry, true);
            board.coordinate(cy + ry, true);
            rx *= board.scale;
            ry *= board.scale;
            endX = board.coordinate(endX, false);
            endY = board.coordinate(endY, true);
        }
        out.append(rounded(rx)).append(' ').append(rounded(ry)).append(" 0 ")
                .append((int) large).append(' ').append((int) sweep).append(' ')
                .append(endX).append(' ').append(endY).append(' ');
        return true;
    }

    private static boolean separators(String text, int start, int end) {
        for (int i = start; i < end; i++) {
            if (text.charAt(i) != ',' && !Character.isWhitespace(text.charAt(i))) return false;
        }
        return true;
    }
}

package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** A small, closed path language on a 200×100 design surface. Only parsed numbers reach the SVG. */
record IllustrationShape(String color, String path, int opacity, double stroke) {
    private static final Pattern TOKEN = Pattern.compile("[MLHVQCZz]|-?[0-9]{1,3}(?:\\.[0-9]{1,2})?");

    static List<IllustrationShape> read(JsonNode items) {
        return read(items, null);
    }

    // A custom drawing is one subject. Never accept just its valid fragments. A
    // small overrun is common with curve control points. Fit all layers together
    // so their joins, shadows and aspect ratio survive. Reject implausible scales.
    static List<IllustrationShape> subject(JsonNode items) {
        var board = new Board();
        var shapes = read(items, board);
        if (shapes.size() != items.size()) return List.of();
        if (!board.fit()) return shapes;
        return read(items, board);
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
        if (!items.isArray() || items.size() > 24) return List.of();
        var layers = new ArrayList<IllustrationShape>();
        for (var row : items) {
            if (!row.isArray() || row.size() < 2 || row.size() > 4) continue;
            String color = IllustrationSpec.color(row.path(0), null);
            if (color == null) continue;
            var shape = row.path(1);
            var path = shape.isArray() ? ellipse(shape, board) : path(shape.asText(""), board);
            if (path == null) continue;
            double stroke = row.path(3).asDouble(0);
            if (!Double.isFinite(stroke)) continue;
            stroke = rounded(Math.clamp(stroke, 0, 6));
            int opacity = row.path(2).asInt(100);
            // Models sometimes mark the fill as transparent on a stroke-only contour.
            if (stroke > 0 && opacity == 0) opacity = 100;
            layers.add(new IllustrationShape(color, path, Math.clamp(opacity, 5, 100), stroke));
        }
        return List.copyOf(layers);
    }

    private static double rounded(double value) {
        return Math.round(value * 100) / 100.0;
    }

    private static String ellipse(JsonNode box, Board board) {
        if (box.size() != 4) return null;
        for (var n : box) if (!n.isNumber() || !Double.isFinite(n.doubleValue())) return null;
        double x = box.get(0).asDouble(), y = box.get(1).asDouble();
        double rx = box.get(2).asDouble(), ry = box.get(3).asDouble();
        if (rx < 1 || rx > 100 || ry < 1 || ry > 50) return null;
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
        boolean draws = false;
        while (matcher.find()) {
            if (++tokens > 240 || !separators(input, index, matcher.start())) return null;
            boolean adjacent = index == matcher.start();
            index = matcher.end();
            var token = matcher.group();
            if (Character.isLetter(token.charAt(0))) {
                if (arity != 0 && (count == 0 || count % arity != 0)) return null;
                command = Character.toUpperCase(token.charAt(0));
                arity = switch (command) {
                    case 'C' -> 6;
                    case 'Q' -> 4;
                    case 'H', 'V' -> 1;
                    case 'Z' -> 0;
                    default -> 2;
                };
                count = 0;
                out.append(command);
            } else {
                if (arity == 0 || count > 0 && adjacent && token.charAt(0) != '-') return null;
                double value = Double.parseDouble(token);
                boolean y = command == 'V' || (command != 'H' && count % 2 == 1);
                int limit = y ? 100 : 200;
                if (value < (board == null ? 0 : -limit / 2) || value > (board == null ? limit : limit * 2))
                    return null;
                if (board != null) value = board.coordinate(value, y);
                out.append(value).append(' ');
                count++;
                if (command != 'M' || count > 2) draws = true;
            }
        }
        if (arity != 0 && (count == 0 || count % arity != 0)) return null;
        return draws && separators(input, index, input.length()) ? out.toString().trim() : null;
    }

    private static boolean separators(String text, int start, int end) {
        for (int i = start; i < end; i++) {
            if (text.charAt(i) != ',' && !Character.isWhitespace(text.charAt(i))) return false;
        }
        return true;
    }
}

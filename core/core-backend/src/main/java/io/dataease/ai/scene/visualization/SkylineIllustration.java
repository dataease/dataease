package io.dataease.ai.scene.visualization;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.SplittableRandom;

import static io.dataease.ai.scene.visualization.IllustrationSpec.Landmark;
import static io.dataease.ai.scene.visualization.IllustrationSvg.Format;

/**
 * Procedural detail for the model's waterfront drawing. The illustrator chooses
 * the silhouettes, relative heights, spacing, palette and light. Windows, ripples
 * and reflections have independent seeds so edits to the sky cannot move a tower.
 * Only parsed numbers, bounded paths and validated colours enter the document.
 */
final class SkylineIllustration {
    private static final int WATER = 406;
    private static final int HEIGHT = 492;
    private final IllustrationSpec art;
    private final StringBuilder svg = new StringBuilder(90000);
    private final int width, start;
    private final boolean dark, panel, fitted;
    private final long seed;
    private final String base, rim, warm;
    private final List<Tower> towers;
    private record Tower(int x, int w, int h, String profile, String color) { }

    private SkylineIllustration(IllustrationSpec art, Format format, boolean dark, long seed, Double aspect) {
        this.art = art;
        this.dark = dark;
        panel = format == Format.PANEL;
        fitted = format == Format.PICTURE && aspect != null;
        this.seed = seed;
        width = switch (format) {
            case PANORAMA -> 1968;
            case BANNER -> 5904;
            case BACKGROUND -> 1420;
            case SCENE -> 875;
            case PICTURE -> fitted ? Math.clamp(Math.round(HEIGHT * aspect), 370, 1968) : 1080;
            case PANEL -> 1180;
        };
        start = switch (format) {
            case PANORAMA -> 666;
            case BANNER -> 3380;
            case BACKGROUND -> 684;
            default -> 0;
        };
        base = fitted && art.paper() != null && art.paper().matches("#[0-9a-fA-F]{6}")
                ? art.paper() : dark ? "#071931" : "#edf6ff";
        rim = dark ? "#c8faff" : "#ffffff";
        warm = panel || fitted ? art.light() : dark ? "#ffbe82" : "#ffc279";
        towers = arrange();
    }

    static byte[] render(IllustrationSpec art, Format format, boolean dark, long seed, Double aspect) {
        var scene = new SkylineIllustration(art, format, dark, seed, aspect);
        scene.sky();
        scene.district(0);
        scene.silhouettes("ground");
        scene.silhouettes("sky");
        if (!scene.towers.isEmpty()) scene.silhouettes("subject");
        scene.district(1);
        if (scene.towers.isEmpty()) scene.silhouettes("subject");
        for (var tower : scene.towers) scene.tower(tower);
        scene.water();
        scene.silhouettes("foreground");
        scene.details();
        if (format == Format.SCENE) scene.rect(0, 0, scene.width, HEIGHT, scene.base, dark ? .65 : .72);
        if (scene.fitted) {
            scene.rect(0, 0, scene.width, HEIGHT, "url(#sides)", 1);
            scene.rect(0, 0, scene.width, HEIGHT, "url(#ends)", 1);
        }
        return scene.svg.append("</svg>").toString().getBytes(StandardCharsets.UTF_8);
    }

    private int x(int percent) {
        return start + (width - start) * percent / 100;
    }

    // Fit a group of silhouettes together, preserving the order chosen by the model.
    private List<Tower> arrange() {
        var shapes = new ArrayList<>(art.landmarks());
        for (var f : art.features()) {
            if (!"tower".equals(f.kind()) && !"spire".equals(f.kind())) continue;
            String profile = "tower".equals(f.kind()) ? "mast" : "needle";
            if (shapes.stream().noneMatch(t -> profile.equals(t.profile()) && Math.abs(f.x() - t.x()) < 12))
                shapes.add(new Landmark(profile, f.x(), Math.min(96, f.size()), 16, art.light()));
        }
        shapes.sort(Comparator.comparingInt(Landmark::x));
        double scale = Math.min(1, (width - start - 30d) / Math.max(1,
                shapes.stream().mapToInt(s -> s.width() * 4 + 12).sum()));
        int right = start;
        var group = new ArrayList<Tower>();
        for (var shape : shapes) {
            int w = (int) (shape.width() * 4 * scale);
            int px = Math.max(right + w / 2 + 8, x(shape.x()));
            int rise = panel ? 363 : 304;
            group.add(new Tower(px, w, rise * shape.height() / 100, shape.profile(), shape.light()));
            right = px + w / 2;
        }
        right = width - 8;
        for (int i = group.size() - 1; i >= 0; i--) {
            var t = group.get(i);
            int center = Math.min(t.x, right - t.w / 2);
            group.set(i, new Tower(center, t.w, t.h, t.profile, t.color));
            right = center - t.w / 2 - 7;
        }
        return group;
    }

    // Only ordinary paint gradients are supported in saved canvas artwork.
    private void vignette(String name, boolean vertical, String start, String end) {
        svg.append("<linearGradient id='").append(name).append(vertical ? "' x2='0' y2='1'>" : "'>")
                .append("<stop stop-color='").append(base).append("'/>")
                .append("<stop offset='").append(start).append("' stop-color='").append(base).append("' stop-opacity='0'/>")
                .append("<stop offset='").append(end).append("' stop-color='").append(base).append("' stop-opacity='0'/>")
                .append("<stop offset='1' stop-color='").append(base).append("'/></linearGradient>");
    }

    private void sky() {
        int height = panel ? WATER + 20 : HEIGHT;
        svg.append("<svg xmlns='http://www.w3.org/2000/svg' width='").append(width)
                .append("' height='").append(height).append("' viewBox='0 0 ").append(width).append(' ').append(height)
                .append(panel ? "' preserveAspectRatio='none'><defs>"
                        : fitted ? "' preserveAspectRatio='xMidYMid slice'><defs>" : "'><defs>");
        if (fitted) {
            // A focal illustration sits between native data columns. Blend its
            // four edges into the actual canvas, without painting a second page.
            vignette("sides", false, ".14", ".86");
            vignette("ends", true, ".28", ".91");
            gradient("sky", true, base, dark ? "#0c2242" : "#e1efff", art.ink(), art.light());
        } else {
            gradient("sky", true, dark ? "#041331" : "#acdafa", dark ? "#0c2c72" : "#c5ebff",
                    dark ? "#304d8b" : "#e5f7ff", dark ? "#ff906d" : "#fff1cc");
        }
        gradient("river", true, dark ? "#203960" : "#8bc4e7", dark ? "#0f2747" : "#c1e4f4", base);
        if (panel || fitted) gradient("pearl", false, art.ink(), art.light(), rim, art.light(), art.ink());
        else gradient("pearl", false, dark ? "#3d1a50" : "#c95783", dark ? "#d74775" : "#ec6c82",
                dark ? "#ffba95" : "#fff0c0", dark ? "#b43763" : "#cd456e", dark ? "#3d204c" : "#a63168");
        gradient("facade", false, dark ? "#071c3c" : "#4e7fa1", art.ink(), dark ? "#11234a" : "#6893bd");
        if (panel) gradient("glass", true, art.light(), dark ? "#14678b" : "#5aa2cf", art.ink());
        else gradient("glass", false, dark ? "#143662" : "#4b91c6", dark ? "#4067a1" : "#95d4fa",
                dark ? "#142751" : "#517ea3", dark ? "#071435" : "#2a73a7", dark ? "#144c7e" : "#81c2ea");
        for (var name : List.of("glow", "dusk", "mist", "bloom")) {
            String shade = "glow".equals(name) ? art.light() : "dusk".equals(name) ? warm : rim;
            svg.append("<radialGradient id='").append(name).append("'><stop stop-color='").append(shade)
                    .append("'/><stop offset='1' stop-color='").append(shade).append("' stop-opacity='0'/></radialGradient>");
        }
        svg.append("<linearGradient id='fade'><stop stop-color='").append(base)
                .append("'/><stop offset='.68' stop-color='").append(base)
                .append("'/><stop offset='1' stop-color='").append(base).append("' stop-opacity='0'/></linearGradient></defs>");
        if (panel) {
            ellipse(x(art.focus()), WATER - 100, width / 2, 290, "url(#glow)", .12);
            return;
        }
        rect(0, 0, width, WATER, "url(#sky)", 1);
        ellipse(x(art.focus()), WATER - 144, (width - start) / 2, 276, "url(#glow)", dark ? .14 : .32);
        ellipse(x(42), WATER - 12, width / 3, 146, "url(#dusk)", .65);
        var random = new SplittableRandom(seed);
        if (dark) {
            var specks = new StringBuilder();
            for (int i = 0; i < art.density() * 2; i++)
                segment(specks, random.nextInt(start, width), random.nextInt(35, 261), 1);
            stroke(specks, rim, .9, .56);
        }
        for (int i = 0; i < 16; i++) {
            int cx = random.nextInt(start, width), y = random.nextInt(144, 332);
            fill("M" + cx + " " + y + "q110 -18 170 -15q-70 0 -255 34Z", rim, .035);
        }
        for (var feature : art.features()) {
            if (!"moon".equals(feature.kind()) && !"sun".equals(feature.kind())) continue;
            int px = x(feature.x()), r = feature.size() / 5;
            ellipse(px, 106, r * 4, r * 4, "url(#mist)", .5);
            ellipse(px, 106, r, r, "moon".equals(feature.kind()) ? rim : warm, .95);
        }
    }

    // Batch small repeated geometry into a handful of paths to stay below native SVG complexity limits.
    private void district(int depth) {
        var random = new SplittableRandom(seed + 50 + depth);
        var lights = new StringBuilder[] {new StringBuilder(), new StringBuilder(), new StringBuilder()};
        for (int left = start; left < width; ) {
            int w = random.nextInt(18 + depth * 6, 48 + depth * 8);
            double amplitude = .4 + .6 * Math.sin(Math.PI * (left - start) / (width - start));
            int h = (int) (amplitude * (random.nextInt(45, 159 + 20 * depth)));
            // Keep a pocket of sky around landmark outlines instead of
            // letting random buildings swallow their distinctive silhouettes.
            for (var tower : towers) {
                int distance = Math.abs(left + w / 2 - tower.x) - (tower.w + w) / 2;
                if (distance < 60) h = Math.min(h, Math.max(40, tower.h / 3 + Math.max(0, distance)));
            }
            int y = WATER - h;
            String fill = depth == 0 ? dark ? "#213a66" : "#88b3d0" : "url(#facade)";
            if (panel && depth > 0) fill = "url(#glass)";
            rect(left, y, w, h, fill, panel ? depth == 0 ? .34 : .51 : depth == 0 ? .79 : 1);
            rect(left + w * 2 / 3, y, w / 3 + 1, h, base, .57);
            if (random.nextBoolean()) rect(left + w / 4, y - 7, w / 2, 7, fill, 1);
            segment(lights[random.nextInt(3)], left, y, w);
            for (int row = y + 4; row < WATER - 4; row += depth == 0 ? 7 : 5) {
                for (int col = left + 4; col < left + w - 4; col += 6) {
                    if (random.nextInt(100) < (depth == 0 ? 22 : 28 + art.density() / 3))
                        segment(lights[random.nextInt(3)], col, row, 3);
                }
            }
            left += w + random.nextInt(0, 4);
        }
        double alpha = panel ? depth == 0 ? .11 : .39 : depth == 0 ? .38 : dark ? .9 : .72;
        stroke(lights[0], rim, 1.4, alpha);
        stroke(lights[1], warm, 1.6, alpha);
        stroke(lights[2], art.light(), 1.3, alpha);
    }

    private void tower(Tower t) {
        int h = t.h, w = t.w, side = w / 2;
        svg.append("<g transform='translate(").append(t.x).append(' ').append(WATER).append(")'>");
        if ("mast".equals(t.profile)) {
            mast(t);
        } else if ("steps".equals(t.profile)) {
            for (int i = 0; i < 10; i++) {
                int s = Math.max(4, side * (14 - i) / 14);
                int y = -(i + 1) * h * 8 / 100;
                rect(-s, y, 2 * s, h * 8 / 100 + 1, "url(#glass)", 1);
                rect(-s - 1, y, 2 * s + 2, 2, t.color, .94);
                for (int j = 1; j < 4; j++) rect(-s, y + j * h / 50, 2 * s, 1, t.color, .52);
            }
            fill("M-" + (side / 3) + " -" + h * 8 / 10 + "L0 -" + h + "L" + side / 3 + " -" + h * 8 / 10 + "Z", t.color, 1);
        } else if ("dome".equals(t.profile) || "arch".equals(t.profile)) {
            String d = "M-" + side + " 0Q-" + side + " -" + h + " 0 -" + h + "Q" + side + " -" + h + " " + side + " 0Z";
            fill(d, "arch".equals(t.profile) ? "none" : "url(#glass)", 1);
            stroke(d, t.color, 3, 1);
            for (int i = -4; i <= 4; i++)
                stroke("M0 -" + h + "Q" + (i * side / 4) + " -" + (h * 4 / 5) + " " + (i * side / 4) + " 0", t.color, 1, .55);
        } else {
            facade(t);
        }
        ellipse(0, -h, 10, 10, "url(#mist)", .72);
        svg.append("</g>");
    }

    private void mast(Tower t) {
        int h = t.h, r = Math.min(t.w / 3, h / 11);
        int high = -h * 64 / 100, low = -h * 23 / 100;
        for (int sign : new int[]{-1, 1}) {
            stroke("M" + sign * t.w / 2 + " 0L0 " + low, warm, 6, .98);
            stroke("M" + sign * t.w / 2 + " 0L0 " + low, rim, 2, .98);
            stroke("M" + sign * r / 3 + " 0V" + high, t.color, 4, 1);
        }
        rect(-1, -h, 2, h, rim, 1);
        rect(-3, -h * 84 / 100, 6, h / 5, t.color, .97);
        for (int i = 1; i < 5; i++) rect(-r / 3, low - i * h / 23, 2 * r / 3, 4, rim, .87);
        for (int y : new int[]{low, high, -h * 82 / 100}) {
            int radius = y == low ? r : y == high ? r * 4 / 5 : Math.max(3, r * 2 / 5);
            ellipse(0, y, radius * 2, radius * 2, "url(#dusk)", .52);
            ellipse(0, y, radius, radius, t.color, 1);
            ellipse(0, y, radius - 1, radius - 1, "url(#pearl)", .79);
            ellipse(-radius / 4, y - radius / 3, radius, radius / 2, "url(#mist)", .78);
            for (int j = -2; j <= 2; j++) {
                int span = (int) Math.sqrt(radius * radius - Math.pow(j * radius / 3d, 2));
                rect(-span, y + j * radius / 3, span * 2, 1, j == 0 ? rim : warm, .98);
            }
        }
    }

    private void facade(Tower t) {
        int h = t.h, side = t.w / 2;
        boolean frame = "frame".equals(t.profile);
        boolean twist = "twist".equals(t.profile);
        boolean taper = twist || "needle".equals(t.profile);
        int top = taper ? Math.max(3, side * (twist ? 62 : 20) / 100) : side;
        int offset = twist ? -side / 4 : 0;
        String d = "M-" + side + " 0L" + (offset - top) + " -" + h + "h" + (top * 2) + "L" + side + " 0Z";
        fill(d, "url(#glass)", 1);
        stroke(d, t.color, 1.7, .97);
        var lines = new StringBuilder();
        var windows = new StringBuilder();
        var random = new SplittableRandom(seed + t.x);
        for (int i = frame ? h / 6 : 4; i < h; i += 5) {
            int s = top + (side - top) * i / h;
            int left = offset * (h - i) / h - s;
            segment(lines, left, i - h, 2 * s);
            for (int dx = 2; dx < 2 * s - 3; dx += 4) {
                if (random.nextInt(100) < art.density() / 3) segment(windows, left + dx, i - h - 2, 2);
            }
        }
        stroke(lines, t.color, 1.35, panel ? .2 : .69);
        if (!windows.isEmpty()) stroke(windows, warm, 1.2, panel ? .45 : dark ? .93 : .54);
        if (twist) {
            for (int i = 0; i < 4; i++) stroke("M" + (i * 4 - top) + " -" + h + "Q" + side * 2 +
                    " -" + h / 2 + " " + (i * 7 - side) + " 0", rim, 1, .7);
        } else {
            stroke("M-" + top + " -" + h + "L" + side / 3 + " 0", rim, 1.5, .72);
            if (frame) {
                int s = side * 3 / 4;
                String opening = "M-" + s + " " + (6 - h) + "h" + 2 * s + "l-" + s / 3 + " " + h / 9 + "h-" + 4 * s / 3 + "Z";
                fill(opening, dark ? "#12346a" : "#c7e3f5", 1);
                stroke(opening, t.color, 2, .94);
            }
        }
        rect(offset - top, -h, top * 2, 3, rim, .95);
    }

    private void water() {
        if (panel) {
            rect(start, WATER, width - start, 2, art.light(), .58);
            for (var t : towers) rect(t.x - t.w / 2, WATER + 3, t.w, 10, t.color, .09);
            return;
        }
        rect(0, WATER, width, HEIGHT - WATER, "url(#river)", 1);
        var random = new SplittableRandom(seed + 96);
        ellipse(x(art.focus()), WATER, (width - start) / 2, 94, "url(#glow)", .2);
        for (int left = start; left < width; left += random.nextInt(16, 39))
            reflect(random, left, 12, random.nextBoolean() ? art.light() : warm);
        for (var tower : towers) {
            reflect(random, tower.x, tower.w / 3, tower.color);
            if ("mast".equals(tower.profile)) reflect(random, tower.x, tower.w / 4, "#ff859a");
        }
        for (int i = 0; i < 3; i++) {
            var glow = new StringBuilder();
            for (int left = start; left < width; left += random.nextInt(4, 18))
                segment(glow, left, WATER - random.nextInt(2, 11), random.nextInt(2, 17));
            stroke(glow, i == 0 ? rim : warm, 2, .95);
        }
        rect(start, WATER - 2, width - start, 2, warm, .88);
    }

    private void reflect(SplittableRandom random, int center, int span, String color) {
        var path = new StringBuilder();
        for (int y = WATER + 3; y < HEIGHT; y += random.nextInt(2, 5)) {
            int reach = random.nextInt(2, Math.max(4, span));
            segment(path, center - reach + random.nextInt(-6, 7), y, reach * 2);
        }
        stroke(path, color, 1.2, .44);
        stroke("M" + center + " " + WATER + "v45", color, Math.max(2, span / 2), .08);
        ellipse(center, WATER + 12, span + 4, 63, color.equals(warm) ? "url(#dusk)" : "url(#mist)", .24);
    }

    // Optional free-form shapes are part of the mid-distance scenery, not
    // opaque stickers covering the requested buildings and their reflections.
    private void silhouettes(String region) {
        if (art.shapes().stream().anyMatch(s -> region.equals(s.layer()))) {
            int half = Math.min(340, (width - start) / 2);
            int middle = Math.clamp(x(art.focus()), start + half, width - half);
            svg.append("<g transform='translate(").append(middle - half).append(" 66) scale(")
                    .append(half / 100.0).append(")'>");
            for (var s : art.shapes()) {
                if (!region.equals(s.layer())) continue;
                if (s.stroke() > 0) stroke(s.path(), s.color(), s.stroke(), s.opacity() / 100d);
                else fill(s.path(), s.color(), s.opacity() / 100d);
            }
            svg.append("</g>");
        }
    }

    private void details() {
        for (var f : art.features()) {
            int x = x(f.x());
            if ("liner".equals(f.kind()) || "sail".equals(f.kind())) {
                int y = WATER + (panel ? 1 : 24), n = f.size() / 3;
                fill("M" + (x - n) + " " + y + "h" + (2 * n) + "l-9 7h-" + (2 * n - 18) + "Z", base, 1);
                rect(x - n + 7, y - 6, n, 6, rim, .9);
                if ("sail".equals(f.kind())) fill("M" + x + " " + (y - 8) + "v-" + n + "l" + (n / 2) + " " + n + "Z", rim, .85);
                else {
                    rect(x - n + 10, y - 10, n / 2, 4, rim, .94);
                    rect(x - n + 10, y - 13, 3, 5, warm, 1);
                    for (int dx = 5; dx < n * 2 - 5; dx += 4) rect(x - n + dx, y + 1, 2, 1, warm, 1);
                }
            } else if (!List.of("tower", "spire", "sun", "moon").contains(f.kind())) {
                svg.append("<g transform='translate(").append(x).append(" 118) scale(2)' opacity='")
                        .append("cloud".equals(f.kind()) ? ".2" : ".95").append("'>")
                        .append(IllustrationSvg.detail(art, f, dark, seed)).append("</g>");
            }
        }
        if (start > 0) rect(0, 0, start * 4 / 3, HEIGHT, "url(#fade)", 1);
    }

    private void gradient(String id, boolean vertical, String... colors) {
        svg.append("<linearGradient id='").append(id).append(vertical ? "' x2='0' y2='1'>" : "'>");
        for (int i = 0; i < colors.length; i++)
            svg.append("<stop offset='").append(i * 100 / (colors.length - 1))
                    .append("%' stop-color='").append(colors[i]).append("'/>");
        svg.append("</linearGradient>");
    }

    private static void segment(StringBuilder d, int x, int y, int length) {
        d.append('M').append(x).append(' ').append(y).append('h').append(length);
    }

    private void fill(String d, String color, double opacity) {
        svg.append("<path d='").append(d).append("' fill='").append(color).append("' opacity='").append(opacity).append("'/>");
    }

    private void stroke(CharSequence d, String color, double weight, double opacity) {
        svg.append("<path d='").append(d).append("' fill='none' stroke='").append(color)
                .append("' stroke-width='").append(weight).append("' opacity='").append(opacity).append("'/>");
    }

    private void rect(int x, int y, int w, int h, String color, double opacity) {
        fill("M" + x + " " + y + "h" + w + "v" + h + "h-" + w + "Z", color, opacity);
    }

    private void ellipse(int x, int y, int rx, int ry, String color, double opacity) {
        svg.append("<ellipse cx='").append(x).append("' cy='").append(y).append("' rx='").append(rx)
                .append("' ry='").append(ry).append("' fill='").append(color).append("' opacity='").append(opacity).append("'/>");
    }
}

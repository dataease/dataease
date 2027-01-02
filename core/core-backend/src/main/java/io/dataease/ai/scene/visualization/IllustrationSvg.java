package io.dataease.ai.scene.visualization;

import java.nio.charset.StandardCharsets;
import java.util.SplittableRandom;

/** Compile once from validated values. The same canvas resource is used in preview and after apply. */
final class IllustrationSvg {
    enum Format {
        PANORAMA, BANNER, BACKGROUND, PICTURE, SCENE, PANEL;

        // Keep the existing picture resource and provider contracts. Only the
        // vector recipe needs to remember whether the panel supplies the sky.
        String placement() {
            return (this == PANEL ? PICTURE : this).name().toLowerCase(java.util.Locale.ROOT);
        }
    }
    private final StringBuilder svg = new StringBuilder(24000);
    private final IllustrationSpec art;
    private final long seed;
    private SplittableRandom random;
    private final boolean night;
    private final Format format;
    private final int width, start, focus;
    private final String base, ink, light, paper;
    private static final int SHORE = 144;

    private IllustrationSvg(IllustrationSpec art, Format format, boolean night, long seed) {
        this.art = art.defaults(night);
        this.seed = seed;
        this.format = format;
        this.night = night;
        this.random = new SplittableRandom(seed);
        width = switch (format) {
            case BANNER -> 2160;
            case PANORAMA -> 720;
            case PICTURE, PANEL -> art.painted() ? 360 : 480;
            default -> 480;
        };
        start = switch (format) {
            case PANORAMA -> 244;
            case BANNER -> 900;
            case BACKGROUND -> art.painted() ? 120 : 224;
            case PICTURE, SCENE, PANEL -> 0;
        };
        focus = position(art.focus());
        base = (format == Format.BANNER || format == Format.PANORAMA) && art.painted()
                ? bannerGround(art.ink(), night) : night ? "#0b213c" : "#f0faf8";
        ink = contrast(art.ink(), night ? "#338be1" : "#168780");
        light = contrast(art.light(), night ? "#73ecff" : "#ffac55");
        paper = night ? "#cdfaff" : "#ffffff";
    }

    static byte[] draw(IllustrationSpec art, Format format, boolean night, long seed) {
        return draw(art, format, night, seed, null);
    }

    static byte[] draw(IllustrationSpec art, Format format, boolean night, long seed, Double aspect) {
        if (!art.painted() && ("city".equals(art.scene()) || "harbor".equals(art.scene())))
            return SkylineIllustration.render(art.defaults(night), format, night, seed, aspect);
        return new IllustrationSvg(art, format, night, seed).paint().getBytes(StandardCharsets.UTF_8);
    }

    // A custom banner blends into the page heading. Tint its base with
    // the selected ink instead of imposing the landscape's blue sky.
    private static String bannerGround(String ink, boolean night) {
        int rgb = Integer.parseInt(ink.substring(1), 16);
        int neutral = night ? 12 : 255;
        int steps = night ? 5 : 12;
        int base = neutral * (steps - 1);
        return "#%02x%02x%02x".formatted((base + (rgb >> 16)) / steps,
                (base + (rgb >> 8 & 255)) / steps, (base + (rgb & 255)) / steps);
    }

    // Keep pale highlights visible against a light sky, and dark silhouettes visible at night.
    private String contrast(String color, String accent) {
        int value = Integer.parseInt(color.substring(1), 16);
        int tone = ((value >> 16) * 3 + (value >> 8 & 255) * 6 + (value & 255)) / 10;
        if (night ? tone >= 85 : tone <= 210) return color;
        int other = Integer.parseInt(accent.substring(1), 16);
        return "#%02x%02x%02x".formatted(
                ((value >> 16) + 2 * (other >> 16)) / 3,
                ((value >> 8 & 255) + 2 * (other >> 8 & 255)) / 3,
                ((value & 255) + 2 * (other & 255)) / 3);
    }

    private int position(int percent) {
        return start + (width - start) * percent / 100;
    }

    private String paint() {
        int height = format == Format.SCENE ? 270 : 180;
        svg.append("<svg xmlns='http://www.w3.org/2000/svg' width='").append(width)
                .append("' height='").append(height).append("' viewBox='0 0 ").append(width).append(' ')
                .append(height).append("' preserveAspectRatio='none'>")
                .append("<defs>");
        gradient("sky", base, ink, night ? .55 : .22);
        gradient("water", ink, base, .92);
        gradient("glass", ink, base, 1);
        gradient("glint", light, ink, .1);
        if (art.painted() && format == Format.SCENE) gradient("topFade", base, base, 0);
        svg.append("<radialGradient id='bloom'><stop stop-color='").append(light)
                .append("' stop-opacity='.92'/><stop offset='1' stop-color='").append(light)
                .append("' stop-opacity='0'/></radialGradient>")
                .append("<linearGradient id='soft'><stop stop-color='").append(base)
                .append("'/><stop offset='1' stop-color='").append(base).append("' stop-opacity='0'/></linearGradient></defs>");
        if (format == Format.SCENE) {
            rect(0, 0, width, height, base, 1);
            svg.append("<g transform='translate(0 90)'>");
        }
        boolean panel = format == Format.PANEL;
        boolean plain = art.paper() != null && (format == Format.PICTURE || panel);
        if (!panel || plain) rect(0, 0, width, 180, plain ? art.paper() : base, 1);
        if (!plain) {
            if (!panel) rect(0, 0, width, 180, "url(#sky)", 1);
            svg.append("<ellipse cx='").append(focus).append("' cy='112' rx='").append(width / 3)
                    .append("' ry='133' fill='url(#bloom)' opacity='").append(night ? ".48" : ".24").append("'/>");
            if (night) stars(start, width, art.density() * 2);
        }
        if (art.painted()) motif("ground");
        String scene = art.scene();
        boolean city = "city".equals(scene) || "harbor".equals(scene);
        boolean coast = city || "landscape".equals(scene) || "energy".equals(scene);
        for (var feature : art.features()) {
            if ("moon".equals(feature.kind()) || "sun".equals(feature.kind()))
                sun(Math.clamp(position(feature.x()), 32, width - 32), 34 + Math.floorMod(seed + feature.x(), 11),
                        11 + feature.size() / 8, "moon".equals(feature.kind()));
        }
        if (coast && !art.painted()) {
            ridges(city);
            if (city) skyline();
            water();
        } else if (!art.painted()) {
            ribbons();
            if ("geometry".equals(scene) || "orbit".equals(scene)) geometry();
        }
        for (var layer : java.util.List.of("sky", "subject", "foreground")) {
            // Independent streams prevent edits to one layer from re-rolling the others.
            random = new SplittableRandom(seed + layer.hashCode());
            for (var feature : art.features()) {
                if (!IllustrationSpec.layer(feature).equals(layer) || "moon".equals(feature.kind()) || "sun".equals(feature.kind())) continue;
                landmark(position(feature.x()), feature.size(), feature.kind());
            }
            if (!art.shapes().isEmpty()) motif(layer);
        }
        if (art.painted() && format != Format.PICTURE && !panel) blendEdges();
        if (format == Format.SCENE) {
            svg.append("</g>");
            rect(0, 0, width, height, base, night ? .58 : .68);
        }
        if (format == Format.BANNER || format == Format.PANORAMA)
            rect(0, 0, start + (format == Format.BANNER ? 330 : 115), 180, "url(#soft)", 1);
        return svg.append("</svg>").toString();
    }

    private void gradient(String id, String top, String bottom, double strength) {
        svg.append("<linearGradient id='").append(id).append("' x2='0' y2='1'><stop stop-color='").append(top)
                .append("'/><stop offset='1' stop-color='").append(bottom).append("' stop-opacity='")
                .append(strength).append("'/></linearGradient>");
    }

    private void stars(int from, int to, int count) {
        var dots = new StringBuilder();
        for (int i = 0; i < count; i++) dots.append('M').append(random.nextInt(from, to)).append(' ')
                .append(random.nextInt(3, 123)).append('h').append(i % 6 == 0 ? 2 : 1);
        line(dots.toString(), paper, .9, .54);
    }

    private void sun(int x, int y, int r, boolean moon) {
        circle(x, y, r * 3, "url(#bloom)", .8);
        if (moon) {
            // The unlit side stays transparent on both bright and dark scenes.
            circle(x, y, r, paper, .14);
            fill("M" + x + " " + (y - r) + "a" + r + " " + r + " 0 0 0 0 " + (2 * r)
                    + "q" + (-r) + " -" + r + " 0 -" + (2 * r) + "Z", paper, .98);
            return;
        }
        String face = light;
        circle(x, y, r, face, .96);
        ring(x, y, r + 5, face, .56);
        ring(x, y, r + 10, face, .26);
    }

    private void ridges(boolean city) {
        int from = format == Format.BACKGROUND ? start : start / 2;
        for (int layer = 0; layer < (city ? 2 : 4); layer++) {
            int height = (city ? 52 : 101) - 17 * layer;
            var ridge = new StringBuilder();
            int phase = random.nextInt(500);
            int px = from, py = SHORE;
            for (int x = from; x < width + 80; x += random.nextInt(19, 44)) {
                double rise = from == 0 ? 1 : Math.min(1, (x - from) / (format == Format.BANNER ? 340.0 : 95.0));
                double crest = .56 + .24 * Math.cos((x + phase) / 66.0) + .14 * Math.cos((x + phase) / 22.0);
                int y = SHORE - (int) (rise * height * (crest + random.nextDouble(-.07, .13)));
                if (x == from) ridge.append('M').append(x).append(' ').append(y);
                else ridge.append('Q').append(px).append(' ').append(py).append(' ')
                        .append((px + x) / 2).append(' ').append((py + y) / 2);
                px = x;
                py = y;
            }
            String edge = ridge.toString();
            fill(edge + "V144H" + from + "Z", layer == 3 && night ? base : "url(#glass)", .32 + layer * .19);
            line(edge, night ? light : paper, 1.1, .42);
        }
        if (city) return;
        for (int i = 0; i < 16; i++) {
            int x = random.nextInt(start, width);
            int y = random.nextInt(65, 145);
            fill("M" + x + " " + y + "q57 -5 121 0q-63 2 -121 0", paper, .43);
        }
    }

    private void skyline() {
        for (int layer = 0; layer < 3; layer++) {
            var windows = new StringBuilder();
            int from = format == Format.BANNER ? start + 32 + layer * 65 : start;
            for (int x = from; x < width; ) {
                int w = random.nextInt(11, 38);
                double mass = Math.max(0, 1 - Math.abs(x - focus) / (double) (width - start) * 2.6);
                int h = random.nextInt(10, 39) + (int) (mass * random.nextInt(20, 90) * (3 - layer) / 3);
                int y = SHORE - h;
                rect(x, y, w, h, "url(#glass)", .48 + .25 * layer);
                rect(x, y, w / 4, h, base, .36);
                line("M" + x + " " + SHORE + "V" + y + "h" + w, paper, .75, .32);
                for (int a = x + 3; a < x + w - 2; a += 5)
                    for (int b = y + 4; b < SHORE - 2; b += 5)
                        if (random.nextInt(150) < art.density()) windows.append('M').append(a).append(' ').append(b).append("h2");
                x += w + random.nextInt(1, 5);
            }
            if (!windows.isEmpty()) line(windows.toString(), layer == 1 ? paper : light, 1.4, .67);
        }
    }

    private void water() {
        int x0 = format == Format.BACKGROUND ? start : 0;
        rect(x0, SHORE, width - x0, 36, "url(#water)", .65);
        var ripples = new StringBuilder();
        for (int i = 0; i < art.density() * 5; i++) {
            int x = random.nextInt(start, width);
            ripples.append('M').append(x).append(' ').append(random.nextInt(146, 180)).append('h').append(random.nextInt(4, 42));
        }
        line(ripples.toString(), paper, .7, .36);
        for (int i = 0; i < 4; i++) {
            int y = random.nextInt(153, 185);
            int dip = random.nextInt(8, 49);
            line("M" + x0 + " 182Q" + focus + " " + (y - dip) + " " + width + " " + y, i == 0 ? light : paper, 1, .57);
        }
    }

    // The waterfront renderer uses the same vocabulary for optional cranes,
    // bridges and other foreground objects. Coordinates are local to the shore.
    static CharSequence detail(IllustrationSpec spec, IllustrationSpec.Feature feature, boolean dark, long seed) {
        var part = new IllustrationSvg(spec, Format.PICTURE, dark, seed);
        part.landmark(0, feature.size(), feature.kind());
        return part.svg;
    }

    private void landmark(int x, int size, String kind) {
        int y = switch (kind) {
            case "birds", "stars", "cloud" -> 43;
            case "sail", "liner" -> 157;
            case "orb", "rings" -> 93;
            default -> SHORE;
        };
        String edge = night ? paper : ink;
        svg.append("<g transform='translate(").append(x).append(' ').append(y)
                .append(") scale(").append(size / 100.0).append(")'>");
        switch (kind) {
            case "tower", "spire" -> {
                String outline = "spire".equals(kind) ? "M-20 0L-9 -72L9 -103L21 0Z" : "M-21 0Q-4 -55 -12 -90L12 -104Q3 -50 21 0Z";
                fill(outline, "url(#glass)", 1);
                line(outline, edge, 1.3, .85);
                line("M-3 0L4 -91M9 -96V-114", light, 2, .9);
                for (int i = 5; i < 89; i += 5) line("M-8 -" + i + "l16 -3", paper, .8, .6);
                circle(9, -114, 21, "url(#bloom)", 1);
                circle(9, -114, 2, paper, 1);
            }
            case "pavilion" -> {
                fill("M-41 0Q-27 -19 0 -14Q31 -12 42 0Z", edge, .92);
                line("M-18 -10V-42H18V-10M-5 -10V-42M5 -10V-42M-23 -19H23", edge, 2.6, 1);
                fill("M-37 -47Q-14 -45 0 -71Q14 -45 37 -47L23 -39H-23Z", edge, 1);
                line("M-37 -48Q0 -41 37 -48M0 -64V-78", light, 1.7, 1);
                circle(-22, -36, 4, light, 1);
                circle(22, -36, 4, light, 1);
            }
            case "bridge" -> {
                fill("M-110 -3L-82 -7H110V0H-110Z", ink, 1);
                line("M-110 -6H110M-24 -3L-4 -82L16 -3", edge, 2.5, .97);
                for (int i = -98; i < 102; i += 7)
                    line("M-4 -77L" + i + " -6", paper, .9, .78);
                line("M-120 -6Q-29 -9 -4 -79Q31 -8 116 -6", light, 1.8, 1);
            }
            case "crane" -> {
                line("M-30 0L-12 -75H18L33 0M-53 -61H79M-54 -56H79M-49 -62L-12 -98L69 -61M53 -58V-28", edge, 3, .92);
                rect(39, -30, 28, 14, light, 1);
            }
            case "turbine" -> {
                fill("M-3 0L-1 -80H1L3 0Z", paper, 1);
                line("M-3 0L-1 -80", ink, .7, .8);
                int rotation = random.nextInt(45);
                for (int i = 0; i < 3; i++) {
                    svg.append("<g transform='translate(0 -80) rotate(").append(rotation + i * 120).append(")'>");
                    fill("M0 0Q-7 -23 3 -44L1 -7Z", paper, 1);
                    line("M0 0Q-7 -23 3 -44", ink, .75, .8);
                    svg.append("</g>");
                }
                circle(0, -80, 4, ink, 1);
            }
            case "balloon" -> {
                fill("M0 -31C-11 -52 -45 -66 -33 -99C-25 -129 25 -129 33 -99C45 -66 11 -52 0 -31Z", light, .94);
                fill("M0 -31C-9 -61 -23 -95 0 -121C23 -95 9 -61 0 -31Z", paper, .82);
                line("M-10 -44L-6 -25H6L10 -44", edge, 1.5, .9);
                rect(-6, -25, 12, 9, ink, 1);
            }
            case "cloud" -> {
                fill("M-51 2Q-53 -11 -36 -12Q-21 -36 4 -15Q22 -23 31 -6Q49 -7 51 2Z", paper, .76);
                line("M-60 8H7M16 8H32", paper, 1.7, .68);
            }
            case "beacon" -> {
                fill("M-15 0L-8 -76H8L15 0Z", paper, .95);
                fill("M-12 -27H12L11 -45H-11ZM-17 -78L0 -95L17 -78Z", ink, .9);
                rect(-8, -78, 16, 12, light, 1);
                circle(0, -72, 23, "url(#bloom)", .9);
                fill("M8 -73L85 -95V-58Z", light, .36);
            }
            case "solar" -> {
                fill("M-51 -12L-36 -49H49L30 -12Z", ink, .94);
                line("M-51 -12L-36 -49H49L30 -12ZM-43 -30H39M-15 -49L-31 -12M6 -49L-11 -12M27 -49L10 -12", paper, 1.6, .8);
                line("M-35 -12V0M18 -12V0", edge, 3, .9);
            }
            case "birds" -> line("M-39 12q10 -4 20 1q8 -9 19 -9M-7 -4q12 -2 20 3q9 -9 24 -10M20 14q7 -3 17 0q6 -7 15 -6",
                    edge, 1.6, .83);
            case "pine" -> {
                for (int i = -3; i <= 3; i++) {
                    int h = random.nextInt(20, 72);
                    fill("M" + (i * 12 - 10) + " 0l10 -" + h + "l10 " + h + "Z", night ? base : ink, .93);
                }
            }
            case "sail" -> {
                fill("M-28 -7H31L19 0H-17ZM-3 -71V-11H-23Z", edge, 1);
                fill("M1 -66V-11H23Z", light, 1);
            }
            case "liner" -> {
                fill("M-78 -19H81L61 0H-57Z", edge, .96);
                rect(-58, -46, 22, 26, paper, 1);
                for (int i = 0; i < 5; i++) {
                    rect(i * 19 - 34, -30, 17, 10, i % 2 == 0 ? light : ink, 1);
                    rect(i * 19 - 34, -41, 17, 9, i % 2 == 1 ? light : ink, .9);
                }
            }
            case "rings" -> {
                for (int i = 1; i < 6; i++) ring(0, 0, i * 13, edge, .56);
            }
            case "orb" -> {
                circle(0, 0, 60, "url(#glass)", 1);
                circle(-14, -20, 39, "url(#bloom)", .9);
                ring(0, 0, 61, edge, .62);
            }
            case "stars" -> stars(-80, 80, 44);
            default -> { /* Sky objects sit behind the horizon. */ }
        }
        svg.append("</g>");
    }

    private void ribbons() {
        int x = start / 2;
        int pitch = random.nextInt(50, 120);
        for (int i = 0; i < art.density() / 2; i++) {
            String d = "M" + x + " 172C" + (x + 110) + " " + (pitch - i * 4)
                    + " " + focus + " " + (296 - i * 7) + " " + width + " " + (18 + i * 3);
            line(d, i % 8 == 0 ? light : ink, i % 8 == 0 ? 2.8 : 1.2, .72);
        }
    }

    private void geometry() {
        boolean orbit = "orbit".equals(art.scene());
        for (int i = 0; i < art.density() / 4; i++) {
            int x = random.nextInt(start, width), y = random.nextInt(18, 180), r = random.nextInt(7, 36);
            if (orbit) ring(x, y, r, paper, .4);
            else fill("M" + x + " " + y + "l" + r + " -" + r + "l" + r + " " + r + "l-" + r + " " + r + "Z",
                    i % 2 == 0 ? ink : light, .45);
        }
        if (orbit) landmark(focus, 108, "orb");
    }

    // The 200 x 100 artboard fills the available height. Additional width is a
    // quiet area for native text, not a second copy of the picture's ground.
    private int artLeft() {
        return Math.clamp(focus - 180, start, width - 360);
    }

    private void blendEdges() {
        int left = artLeft();
        int right = left + 360;
        if (left > 0) {
            rect(0, 0, left, 180, base, 1);
            rect(left, 0, format == Format.BACKGROUND ? 130 : 58, 180, "url(#soft)", 1);
        }
        if (right < width) {
            rect(right, 0, width - right, 180, base, 1);
            svg.append("<g transform='translate(").append(right).append(" 0) scale(-1 1)'>");
            rect(0, 0, 58, 180, "url(#soft)", 1);
            svg.append("</g>");
        }
        if (format == Format.SCENE) rect(0, 0, width, 54, "url(#topFade)", 1);
    }

    private void motif(String region) {
        if (art.shapes().stream().noneMatch(s -> region.equals(s.layer()))) return;
        svg.append("<g transform='translate(").append(artLeft() + (art.mirror() ? 360 : 0))
                .append(" 0) scale(").append(art.mirror() ? -1.8 : 1.8).append(" 1.8)'>");
        for (var shape : art.shapes()) {
            if (!region.equals(shape.layer())) continue;
            if (shape.stroke() > 0) line(shape.path(), shape.color(), shape.stroke(), shape.opacity() / 100.0);
            else fill(shape.path(), shape.color(), shape.opacity() / 100.0);
        }
        svg.append("</g>");
    }

    private void rect(int x, int y, int w, int h, String color, double opacity) {
        fill("M" + x + " " + y + "h" + w + "v" + h + "h-" + w + "Z", color, opacity);
    }

    private void fill(String d, String color, double opacity) {
        svg.append("<path d='").append(d).append("' fill='").append(color).append("' opacity='").append(opacity).append("'/>");
    }

    private void line(String d, String color, double weight, double opacity) {
        svg.append("<path d='").append(d).append("' fill='none' stroke='").append(color).append("' stroke-width='")
                .append(weight).append("' opacity='").append(opacity).append("'/>");
    }

    private void circle(int x, int y, int r, String color, double opacity) {
        svg.append("<circle cx='").append(x).append("' cy='").append(y).append("' r='").append(r)
                .append("' fill='").append(color).append("' opacity='").append(opacity).append("'/>");
    }

    private void ring(int x, int y, int r, String color, double opacity) {
        svg.append("<circle cx='").append(x).append("' cy='").append(y).append("' r='").append(r)
                .append("' fill='none' stroke='").append(color).append("' opacity='").append(opacity).append("'/>");
    }
}

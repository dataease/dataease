package io.dataease.ai.scene.visualization;

import io.dataease.ai.support.AiErrors;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Ornament;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

/** Compile a bounded, text-free vector vocabulary. Bindings and user data stay in native components. */
@Component
final class ReferenceArtwork {
    private static final Set<String> LAYERS = Set.of("paper", "mast", "frame", "feature", "ribbon", "card", "badge", "rule", "orbit",
            "orbit-0", "orbit-1", "orbit-2", "orbit-3", "ratio", "stack", "volume", "medallion", "sphere",
            "stage", "wing", "wing-right", "readout", "console", "waves", "tab", "skyline",
            "kpi-amount", "kpi-orders", "kpi-rate", "kpi-people", "kpi-target", "kpi-pulse", "kpi-stock", "kpi-time");
    private static final Set<String> MOTIFS = Set.of("filigree", "circuit", "soft", "minimal");
    private final CanvasArtwork files;

    ReferenceArtwork(CanvasArtwork files) {
        this.files = files;
    }

    List<String> render(List<Ornament> items) {
        if (items.isEmpty() || items.size() > 28 || items.stream().anyMatch(r -> !valid(r))) throw AiErrors.error("invalid");
        return items.stream().map(item -> files.reference("svg", draw(item))).toList();
    }

    private static boolean valid(Ornament item) {
        return item != null && item.layer() != null && item.motif() != null
                && LAYERS.contains(item.layer()) && MOTIFS.contains(item.motif())
                && item.aspect() >= 20 && item.aspect() <= 4000
                && item.colors() != null && item.colors().size() == 3
                && item.colors().stream().allMatch(c -> c != null && c.matches("#[a-fA-F0-9]{6}"));
    }

    static byte[] draw(Ornament item) {
        if (!valid(item)) throw AiErrors.error("invalid");
        String base = item.colors().getFirst(), light = item.colors().get(1), accent = item.colors().get(2);
        if ("skyline".equals(item.layer())) {
            boolean dark = "circuit".equals(item.motif());
            var design = new IllustrationSpec("city", accent, light, 58, 76, List.of(), List.of(),
                    false, base, List.of(), null).defaults(dark);
            return SkylineIllustration.render(design, IllustrationSvg.Format.PICTURE, dark, item.hashCode(),
                    item.aspect() / 100.0);
        }
        boolean curls = "filigree".equals(item.motif());
        boolean tech = "circuit".equals(item.motif());
        int w = Math.min(1920, 10 * item.aspect());
        int h = Math.max(32, w * 100 / item.aspect());
        var s = new StringBuilder(4096);
        s.append("<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 ").append(w).append(' ').append(h)
                .append("' width='").append(w).append("' height='").append(h).append("' preserveAspectRatio='none'>");
        s.append("""
                <defs>
                <linearGradient id="panel" x2=".8" y2="1"><stop stop-color="@a"/><stop offset="1" stop-color="@b"/></linearGradient>
                <linearGradient id="line"><stop stop-color="@l"/><stop offset=".15" stop-color="@l" stop-opacity=".52"/>
                <stop offset=".5" stop-color="@l"/><stop offset=".88" stop-color="@l" stop-opacity=".55"/><stop offset="1" stop-color="@l"/></linearGradient>
                <linearGradient id="silk" x2="0" y2="1"><stop stop-color="@l" stop-opacity=".51"/><stop offset=".38" stop-color="@a"/>
                <stop offset="1" stop-color="@b"/></linearGradient>
                <linearGradient id="fade"><stop stop-color="@l"/><stop offset="1" stop-color="@l" stop-opacity="0"/></linearGradient>
                <radialGradient id="glint"><stop stop-color="@l"/><stop offset="1" stop-color="@l" stop-opacity="0"/></radialGradient>
                </defs>
                """);
        switch (item.layer()) {
            case "kpi-amount", "kpi-orders", "kpi-rate", "kpi-people", "kpi-target", "kpi-pulse", "kpi-stock", "kpi-time" ->
                    metric(s, w, h, item.layer(), tech);
            case "stage" -> stage(s, w, h);
            case "wing", "wing-right" -> {
                start(s, w, h, 480, 900);
                if ("wing-right".equals(item.layer())) s.append("<g transform='translate(480 0) scale(-1 1)'>");
                s.append("""
                        <path d="M2 27L21 8H472V884H22L2 862Z" fill="url(#fade)" fill-opacity=".044"/>
                        <path d="M469 18H44L18 44V840L51 873H468" stroke="@l" stroke-opacity=".26" fill="none"/>
                        <path d="M2 300V40L40 2H231M2 658V861L39 898H301" stroke="url(#fade)" stroke-width="2" fill="none"/>
                        <path d="M21 40L48 11H301L49 16Z M21 851L51 883H310L49 878Z" fill="url(#fade)" opacity=".76"/>
                        <path d="M13 222L4 243V651L13 672Z" fill="@l" opacity=".12"/>
                        <circle cx="24" cy="18" r="17" fill="url(#glint)"/>
                        <circle cx="24" cy="881" r="17" fill="url(#glint)"/>
                        </g>
                        """);
                if ("wing-right".equals(item.layer())) s.append("</g>");
            }
            case "readout" -> {
                start(s, w, h, 320, 160);
                s.append("""
                        <path d="M1 17L16 2H319V142L303 158H1Z" fill="url(#panel)" opacity=".75"/>
                        <path d="M1 17L16 2H319V144L303 158H1Z" fill="url(#fade)" opacity=".09"/>
                        <path d="M1 26V17L16 2H287M29 158H303L319 142V127" fill="none" stroke="url(#line)" opacity=".75"/>
                        <path d="M3 14L14 3H43L10 6ZM317 109L268 156H293L317 134Z" fill="@l" opacity=".35"/>
                        <path d="M254 156L316 96M245 156L316 87" fill="none" stroke="@l" opacity=".26"/>
                        <path d="M297 0H309L300 8H288ZM313 0H319V7L304 8Z" fill="@l" opacity=".66"/>
                        <ellipse cx="160" cy="2" rx="135" ry="5" fill="url(#glint)" opacity=".42"/>
                        </g>
                        """);
            }
            case "waves" -> waves(s, w, h);
            case "console" -> {
                start(s, w, h, 1920, 80);
                for (String t : List.of("translate(0 0)", "translate(1920 0) scale(-1 1)")) {
                    s.append("<g transform='").append(t).append("'>");
                    s.append("""
                            <path d="M13 55L55 4L490 32L564 77H960V0H0Z" fill="url(#fade)" opacity=".11"/>
                            <path d="M40 0L476 30L534 72H912L926 67H960M24 52L62 8L427 36L465 58L511 65"
                              fill="none" stroke="@l" stroke-width="1.7" opacity=".84"/>
                            <path d="M82 9L400 37L425 44L85 15Z" fill="url(#line)"/>
                            <path d="M542 77L915 74L927 69H960V76H921Z" fill="url(#fade)"/>
                            <path d="M84 19L396 46L421 52L80 25Z" fill="@l" opacity=".2"/>
                            <ellipse cx="72" cy="11" rx="58" ry="11" fill="url(#glint)" opacity=".72"/>
                            <circle cx="56" cy="6" r="4" fill="#ffffff"/></g>
                            """);
                }
                s.append("</g>");
            }
            case "paper" -> {
                s.append("<rect width='100%' height='100%' fill='url(#panel)'/>");
                if (curls || tech) {
                    // Strict material validation permits plain paths but not references to
                    // patterns. Keep a fixed upper bound on the number of visible strokes.
                    s.append("<g fill='none' stroke='@l' opacity='.085'>");
                    int step = Math.max(56, Math.max(w, h) / 24);
                    for (int y = 0; y < h; y += step) {
                        for (int x = 0; x < w; x += step) {
                            int offset = x - (y / step % 2) * step / 2;
                            if (curls) {
                                s.append("<path transform='translate(").append(offset).append(' ').append(y)
                                        .append(") scale(").append((double) step / 74).append(")' d='");
                                for (int r = 6; r < 38; r += 7) {
                                    s.append('M').append(37 - r).append(" 37a").append(r).append(' ').append(r)
                                            .append(" 0 1 1 0 .1Z");
                                }
                                s.append("M0 55Q18 55 18 74M55 0Q55 18 74 18M0 62Q12 62 12 74M62 0Q62 12 74 12'/>");
                            } else s.append("<path d='M").append(x).append(' ').append(y).append('h').append(step)
                                    .append('v').append(step).append("'/>");
                        }
                    }
                    s.append("</g>");
                    start(s, w, h, 1000, 560);
                    if (curls) {
                        s.append("""
                                <path d="M0 488Q430 625 1000 486V560H0Z" fill="url(#silk)" opacity=".9"/>
                                <path d="M0 500Q530 612 1000 489V560H0Z" fill="url(#panel)"/>
                                <path d="M0 501Q490 617 1000 492" stroke="url(#line)" fill="none" stroke-width="2"/>
                                """);
                        for (int i = 0; i < 54; i++) {
                            s.append("<circle cx='").append((i * 179) % 997).append("' cy='").append((i * i * 41) % 557)
                                    .append("' r='").append(2 + i % 4).append("' fill='url(#glint)' opacity='.5'/>");
                        }
                    } else s.append("<path d='M4 556H320L326 551H674L680 556H996' stroke='@l' fill='none' opacity='.56'/>");
                    s.append("</g>");
                }
            }
            case "frame" -> {
                int c = Math.min(14, Math.min(w, h) / 10);
                String outer = frame(w, h, c, curls, tech);
                s.append("<path d='").append(outer).append("' fill='url(#panel)' fill-opacity='.94' stroke='url(#line)' stroke-width='1.5'/>");
                if (curls) s.append("<path transform='translate(5 5)' d='").append(frame(w - 10, h - 10, c, true, false))
                        .append("' fill='none' stroke='@l' opacity='.52'/>");
                if (tech) {
                    for (int i = 0; i < 4; i++) {
                        s.append("<path transform='translate(").append(i % 2 * w).append(' ').append(i / 2 * h).append(") scale(")
                                .append(i % 2 == 0 ? 1 : -1).append(' ').append(i / 2 == 0 ? 1 : -1)
                                .append(")' d='M1 36V14L14 1H56' stroke='@l' stroke-width='3' fill='none'/>");
                    }
                }
            }
            case "medallion" -> {
                start(s, w, h, 200, 200);
                s.append("""
                        <defs>
                          <radialGradient id="lens">
                            <stop stop-color="@b"/><stop offset=".66" stop-color="@b"/>
                            <stop offset=".88" stop-color="@a"/><stop offset="1" stop-color="@l" stop-opacity=".75"/>
                          </radialGradient>
                        </defs>
                        <circle cx="100" cy="100" r="99" fill="url(#panel)" stroke="@l" stroke-opacity=".82"/>
                        <circle cx="100" cy="100" r="95" fill="url(#lens)" stroke="@l" stroke-opacity=".52"/>
                        <path d="M8 116Q100 144 192 116A94 94 0 0 1 8 116Z" fill="url(#silk)" opacity=".46"/>
                        <path d="M22 51Q100 -34 178 51Q100 10 22 51" fill="@l" opacity=".24"/>
                        <path d="M30 39A93 93 0 0 1 170 39M31 164A94 94 0 0 0 169 164" stroke="@l" stroke-width="2" fill="none"/>
                        <circle cx="100" cy="100" r="87" fill="none" stroke="@l" stroke-dasharray="1 4" opacity=".65"/>
                        </g>
                        """);
            }
            case "sphere" -> {
                start(s, w, h, 900, 540);
                s.append("""
                        <ellipse cx="450" cy="445" rx="332" ry="76" fill="url(#glint)" opacity=".52"/>
                        <ellipse cx="450" cy="445" rx="287" ry="56" stroke="@l" stroke-opacity=".22" fill="none"/>
                        <ellipse cx="450" cy="450" rx="165" ry="31" fill="url(#silk)" stroke="@l" stroke-opacity=".52"/>
                        <ellipse cx="450" cy="441" rx="130" ry="19" fill="url(#line)" opacity=".64"/>
                        <path d="M330 292L392 438Q450 457 508 438L570 292Z" fill="url(#panel)" opacity=".5"/>
                        <g transform="translate(450 318)" stroke="@l">
                        <circle r="106" fill="url(#glint)" stroke-width="1" opacity=".28"/>
                        <circle r="66" fill="url(#silk)" stroke-opacity=".6" stroke-width="3"/>
                        <g fill="@l" stroke="none">
                          <path d="M-52 -24L-29 -52L-7 -40L8 -53L38 -37L33 -21L11 -10L0 12L-14 -7L-27 -3Z" opacity=".76"/>
                          <path d="M-27 -3L-9 11L-4 24L-21 46L-34 24L-41 4ZM27 15L41 5L53 21L35 36L19 31Z" opacity=".95"/>
                          <path d="M-52 -24L-29 -52L-17 -28L8 -53L30 -29L11 -10L-7 -18L-27 -3Z" opacity=".42"/>
                        </g>
                        <ellipse rx="61" ry="27" fill="none" opacity=".58"/>
                        <ellipse rx="29" ry="64" fill="none" opacity=".68"/>
                        <ellipse rx="175" ry="42" transform="rotate(19)" fill="none" opacity=".56"/>
                        <ellipse rx="166" ry="49" transform="rotate(-23)" fill="none" opacity=".5"/>
                        <circle cx="158" cy="40" r="6" fill="@l"/><circle cx="-146" cy="51" r="5" fill="@l"/>
                        </g></g>
                        """);
            }
            case "orbit", "orbit-0", "orbit-1", "orbit-2", "orbit-3" -> {
                // Keep the dial circular. Only the side platforms follow the independently
                // spaced indicator positions when the reference pane changes aspect ratio.
                double scale = Math.min(w / 900.0, h / 480.0);
                s.append("<g transform='translate(").append((w - 900 * scale) / 2).append(' ')
                        .append((h - 480 * scale) / 2).append(") scale(").append(scale).append(")'>");
                s.append("""
                        <circle cx="450" cy="240" r="230" fill="url(#glint)" opacity=".23"/>
                        <circle cx="450" cy="240" r="114" fill="url(#panel)" stroke="@l" stroke-opacity=".44" stroke-width="3"/>
                        <g fill="none" stroke="@l">
                        <circle cx="450" cy="240" r="145" stroke-width="27" opacity=".08"/>
                        <circle cx="450" cy="240" r="167" stroke-width="1.2" opacity=".46" stroke-dasharray="120 65 75 66"/>
                        <circle cx="450" cy="240" r="193" stroke-dasharray="1 6" stroke-width="7" opacity=".38"/>
                        <circle cx="450" cy="240" r="210" stroke-width="17" opacity=".08"/>
                        <circle cx="450" cy="240" r="219" stroke-dasharray="248 440" opacity=".65"/></g></g>
                        """);
                start(s, w, h, 900, 480);
                int peers = "orbit".equals(item.layer()) ? 4 : item.layer().charAt(6) - '0';
                for (int i = 0; i < peers; i++) {
                    int x = i % 2 == 0 ? 126 : 774;
                    int y = peers <= 2 ? 314 : (i < 2 ? 199 : 429);
                    s.append("<g transform='translate(").append(x).append(" ").append(y).append(")'>");
                    s.append("""
                            <ellipse rx="130" ry="24" fill="url(#glint)" opacity=".35"/>
                            <ellipse rx="108" ry="9" fill="url(#panel)" stroke="@l" stroke-opacity=".36"/>
                            <ellipse rx="94" ry="5" fill="url(#glint)"/></g>
                            """);
                }
                s.append("</g>");
            }
            case "feature" -> {
                start(s, w, h, 900, 400);
                String outline = "M18 4H882Q898 4 898 20V318Q898 334 880 336L450 398L20 336Q2 334 2 318V20Q2 4 18 4Z";
                s.append("<path d='").append(outline).append("' fill='url(#silk)'/>");
                s.append("<ellipse cx='460' cy='164' rx='392' ry='160' fill='url(#glint)' opacity='.09'/>");
                if (curls) {
                    s.append("<path d='M3 183Q160 115 320 179T897 70V20Q897 5 882 5H18Q3 5 3 20Z' fill='@l' opacity='.09'/>");
                    for (int n = 0; n < 28; n++)
                        s.append("<path transform='translate(0 ").append(n * 2).append(")' d='M450 222Q558 80 672 150T880 62Q862 -22 760 22T708 118' fill='none' stroke='@l' opacity='.24'/>");
                    for (String t : List.of("55 45", "190 82", "824 86")) {
                        s.append("<g transform='translate(").append(t).append(")' stroke='@l' opacity='.55'>");
                        for (int n = 0; n < 40; n++) s.append("<path transform='rotate(").append(n * 9)
                                .append(")' d='M0 12V17M0 20V").append(27 + n % 5 * 9).append("'/>");
                        s.append("</g>");
                    }
                    for (String t : List.of("translate(0 0)", "translate(900 0) scale(-1 1)")) {
                        s.append("<g transform='").append(t).append("'>");
                        s.append("""
                                <path fill="@l" d="M3 259Q29 328 66 300C119 260 128 345 78 320Q96 347 152 332C219 304 237 391 400 352Q458 331 495 364L450 397L20 335Q3 333 3 317Z"/>
                                <path fill="white" fill-opacity=".74" d="M0 286Q34 343 72 309C99 278 117 322 93 314Q68 307 92 301Q66 289 64 319Q83 354 156 340Q220 341 255 369L20 335Q3 333 3 317L3 286ZM230 365Q315 383 414 355Q470 341 494 371Q454 345 379 375Q303 393 230 366Z"/>
                                <path fill="@a" opacity=".5" d="M3 291Q47 334 52 314Q114 358 198 359L20 335Q3 333 3 317Z"/>
                                </g>
                                """);
                    }
                } else {
                    for (int n = 0; n < 12; n++) s.append("<path transform='translate(0 ").append(n * 5)
                            .append(")' d='M3 258Q190 217 450 290T896 180' stroke='@l' fill='none' opacity='.19'/>");
                }
                s.append("<path d='").append(outline).append("' stroke='@l' stroke-width='2' fill='none'/></g>");
            }
            case "mast", "ribbon" -> {
                boolean mast = "mast".equals(item.layer());
                start(s, w, h, 1000, 80);
                if (mast) {
                    for (String t : List.of("translate(0 0)", "translate(1000 0) scale(-1 1)")) {
                        s.append("<g transform='").append(t).append("'>");
                        s.append("""
                                <path d="M0 0H500V69H312C252 68 287 8 0 8Z" fill="url(#silk)" stroke="@l" stroke-opacity=".7"/>
                                <path d="M258 0H500V75H328L293 46Z" fill="url(#panel)" stroke="url(#line)"/>
                                <path d="M302 0H500V77H355Q338 77 328 53Z" fill="url(#silk)" stroke="@l"/>
                                <path d="M337 0L376 76H393L354 0Z" fill="@l" opacity=".15"/></g>
                                """);
                    }
                    s.append("<path d='M343 77H415L423 68H577L585 77H657' fill='none' stroke='@l' stroke-width='1.7'/>");
                } else {
                    s.append("<path d='M43 3H957L996 40L957 77H43L4 40Z' fill='url(#silk)' stroke='url(#line)' stroke-width='2'/>");
                    for (String t : List.of("translate(0 0)", "translate(1000 0) scale(-1 1)")) {
                        s.append("<g transform='").append(t).append("' fill='@l'><path d='M78 40L85 34L92 40L85 46ZM105 40L112 34L119 40L112 46Z'/>");
                        s.append(curls ? "<path d='M0 40Q4 14 30 12Q16 0 48 2V78Q18 82 30 68Q4 68 0 40M14 40Q40 8 32 40Q34 56 24 40Z'/>"
                                : "<path d='M1 40L39 4H60L24 40L60 76H39Z'/>");
                        s.append("</g>");
                    }
                }
                s.append("<ellipse cx='500' cy='70' rx='252' ry='10' fill='url(#glint)' opacity='.8'/></g>");
            }
            case "badge", "ratio", "stack", "volume" -> {
                start(s, w, h, 100, 100);
                s.append("""
                        <circle cx="50" cy="50" r="50" fill="url(#glint)" opacity=".8"/>
                        <path d="M6 78L49 60L94 78V85L49 99L6 85Z" fill="url(#panel)" stroke="@l"/>
                        <path d="M6 75L49 58L94 75L49 90Z" fill="url(#silk)" stroke="@l"/>
                        <path d="M31 74L12 20H88L69 74Z" fill="url(#glint)" opacity=".7"/>
                        <g stroke="@l" stroke-width="5" stroke-linecap="round" stroke-linejoin="round" fill="none">
                        """);
                s.append(switch (item.layer()) {
                    case "ratio" -> "<path d='M57 22A24 24 0 1 1 43 22M50 16V38L69 27A22 22 0 0 0 50 16Z'/>";
                    case "stack" -> "<path d='M23 30L50 17L77 30L50 43ZM23 43L50 56L77 43M23 55L50 68L77 55'/>";
                    case "volume" -> "<ellipse cx='49' cy='26' rx='21' ry='8'/><path d='M28 26V53C28 65 70 65 70 53V26M28 40C28 52 70 52 70 40'/>";
                    default -> "<path d='M32 45V54M49 35V54M66 23V54M24 63H76'/>";
                }).append("</g></g>");
            }
            case "card" -> {
                s.append("<rect width='100%' height='100%' rx='7' fill='url(#panel)'/><rect width='100%' height='38%' fill='@l' opacity='.08'/>");
                s.append("<rect y='36%' width='100%' height='1' fill='url(#line)' opacity='.64'/>");
            }
            case "tab" -> {
                // Title strokes continue at the lower edge of the panel. Text stays editable.
                start(s, w, h, 600, 50);
                s.append("""
                        <path d="M0 0H600V50H0Z" fill="@b" opacity=".88"/>
                        <path d="M0 0H337L383 50H0Z" fill="url(#fade)" opacity=".33"/>
                        <path d="M0 2H338L383 48H600" fill="none" stroke="url(#line)" stroke-width="3"/>
                        <path d="M326 5L367 48H600M0 46H319" fill="none" stroke="@l" opacity=".56"/>
                        <path d="M0 4H5V42H0ZM338 17L363 43H357L332 17Z" fill="@l"/>
                        <path d="M0 47H308" stroke="url(#fade)" stroke-width="4"/></g>
                        """);
            }
            case "rule" -> {
                start(s, w, h, 500, 32);
                s.append("<path d='M2 16L16 2L30 16L16 30Z' fill='none' stroke='@l'/><path d='M10 16L16 10L22 16L16 22Z' fill='@l'/><rect x='44' y='15' width='455' height='2' fill='url(#fade)'/></g>");
            }
            default -> throw AiErrors.error("invalid");
        }
        return s.append("</svg>").toString().replace("@a", accent).replace("@b", base).replace("@l", light)
                .getBytes(StandardCharsets.UTF_8);
    }

    // Recreate a soft, two-sided mast without copying source pixels or text.
    private static void waves(StringBuilder s, int w, int h) {
        start(s, w, h, 1600, 100);
        s.append("<rect width='1600' height='100' fill='@b'/>");
        for (String transform : List.of("translate(0 0)", "translate(1600 0) scale(-1 1)")) {
            s.append("<g transform='").append(transform).append("'>");
            s.append("""
                    <path d="M0 0H670C536 57 410 -45 239 40S128 9 0 88Z" fill="url(#fade)" opacity=".28"/>
                    <path d="M0 0H538C375 -13 349 55 246 47S96 108 0 49Z" fill="url(#panel)" opacity=".65"/>
                    <ellipse cx="182" cy="2" rx="296" ry="73" fill="url(#glint)" opacity=".39"/>
                    """);
            for (int i = 0; i < 18; i++) {
                int offset = i * 3;
                s.append("<path fill='none' stroke='url(#fade)' stroke-opacity='.26' d='M0 ").append(58 - i)
                        .append("C").append(112 - offset).append(" ").append(129 - 2 * offset)
                        .append(" 95 ").append(-73 + 2 * offset).append(" 234 ").append(36 - i)
                        .append("S407 ").append(-54 + 2 * offset).append(" 655 12'/>");
            }
            s.append("</g>");
        }
        s.append("</g>");
    }

    // A textless stage. Values, labels and units belong to native views.
    private static void stage(StringBuilder s, int w, int h) {
        start(s, w, h, 900, 600);
        s.append("""
                <defs>
                  <radialGradient id="bubble">
                    <stop stop-color="@b" stop-opacity=".96"/>
                    <stop offset=".62" stop-color="@b" stop-opacity=".86"/>
                    <stop offset=".92" stop-color="@l" stop-opacity=".64"/>
                    <stop offset="1" stop-color="#ffffff" stop-opacity=".95"/>
                  </radialGradient>
                  <linearGradient id="beam" x2="0" y2="1">
                    <stop stop-color="@l" stop-opacity=".9"/><stop offset="1" stop-color="@l" stop-opacity="0"/>
                  </linearGradient>
                </defs>
                <ellipse cx="450" cy="348" rx="442" ry="250" fill="url(#glint)" opacity=".19"/>
                <path d="M70 298L309 212H590L830 298L890 547H10Z" fill="url(#beam)" opacity=".044"/>
                <g stroke="@l" fill="none" opacity=".14">
                """);
        for (int i = -9; i <= 9; i++) {
            s.append("<path d='M").append(450 + i * 12).append(" 352L")
                    .append(450 + i * 78).append(" 600'/>");
        }
        for (int i = 0; i < 9; i++) {
            s.append("<path d='M0 ").append(360 + i * i * 3).append("h900'/>");
        }
        s.append("""
                </g>
                <ellipse cx="450" cy="44" rx="312" ry="41" stroke="@l" stroke-opacity=".36" fill="none"/>
                <ellipse cx="450" cy="43" rx="300" ry="39" fill="url(#glint)" opacity=".55"/>
                <path d="M211 37Q450 -22 689 37L649 78Q450 37 251 78Z" fill="url(#beam)" stroke="@l"/>
                <ellipse cx="450" cy="62" rx="208" ry="24" fill="url(#silk)" stroke="url(#line)" opacity=".9"/>
                <ellipse cx="450" cy="65" rx="175" ry="19" fill="@b" stroke="#ffffff" opacity=".74"/>
                <path d="M240 61H660L760 192L140 192Z" fill="url(#beam)" opacity=".11"/>
                <ellipse cx="450" cy="171" rx="300" ry="30" stroke="@l" stroke-opacity=".55" fill="url(#glint)" opacity=".43"/>
                <path d="M129 170Q450 240 771 170" stroke="@l" stroke-width="2" stroke-dasharray="3 8" fill="none" opacity=".61"/>
                """);
        String[] marks = {
                "M-15 11V-3M-5 11V-13M5 11V2M15 11V-7M-19 17H19",
                "M0 -14L12 -7V7L0 14L-12 7V-7Z M-12 -7L0 0L12 -7 M0 0V14",
                "M-16 8L-7 -3L0 3L15 -12M5 -12H15V-2M-15 14H16",
                "M-12 -11H12V11H-12ZM-7 -5H7M-7 0H7M-7 5H2"
        };
        for (int i = 0; i < marks.length; i++) {
            int x = 221 + 153 * i;
            int y = i == 0 || i == 3 ? 123 : 137;
            s.append("<g transform='translate(").append(x).append(' ').append(y).append(")'>");
            s.append("""
                    <circle r="32" fill="url(#bubble)" stroke="@l" stroke-opacity=".78"/>
                    <circle r="36" fill="none" stroke="@l" opacity=".63" stroke-dasharray="12 4 30 8"/>
                    <path d="%s" fill="none" stroke="@l" stroke-width="2.3" stroke-linejoin="round"/>
                    </g>
                    """.formatted(marks[i]));
        }
        s.append("""
                <ellipse cx="450" cy="499" rx="439" ry="102" fill="url(#glint)" opacity=".83"/>
                <ellipse cx="450" cy="503" rx="414" ry="68" fill="none" stroke="@l" stroke-opacity=".37"/>
                <ellipse cx="450" cy="503" rx="397" ry="63" fill="none" stroke="@l" opacity=".76" stroke-dasharray="2 7"/>
                <ellipse cx="450" cy="485" rx="352" ry="57" fill="url(#silk)" stroke="@l" stroke-width="3"/>
                <ellipse cx="450" cy="478" rx="331" ry="51" fill="url(#panel)" stroke="#ffffff" opacity=".68"/>
                <ellipse cx="450" cy="471" rx="279" ry="42" fill="url(#bubble)"/>
                <ellipse cx="450" cy="461" rx="221" ry="32" stroke="@l" stroke-width="2" fill="url(#silk)"/>
                <path d="M421 369L173 474Q450 538 727 474L479 369Z" fill="url(#beam)" opacity=".41"/>
                <path d="M450 389L336 460Q450 476 564 460Z" fill="url(#silk)" opacity=".78"/>
                <ellipse cx="450" cy="456" rx="114" ry="10" fill="url(#glint)"/>
                <ellipse cx="450" cy="455" rx="54" ry="4" fill="white" opacity=".7"/>
                <g transform="translate(450 315)">
                  <circle r="149" fill="url(#glint)" opacity=".58"/>
                  <circle r="112" fill="none" stroke="@l" stroke-dasharray="2 6" opacity=".79"/>
                  <circle r="97" fill="url(#bubble)" stroke="@l" stroke-width="2"/>
                """);
        for (int angle : List.of(-57, -24, 28, 66)) {
            s.append("<g transform='rotate(").append(angle).append(")'>");
            s.append("""
                    <ellipse rx="129" ry="62" fill="none" stroke="@l" opacity=".39"/>
                    <circle cx="129" r="13" fill="url(#glint)"/>
                    <circle cx="129" r="2.4" fill="white"/></g>
                    """);
        }
        s.append("""
                <ellipse rx="132" ry="74" fill="url(#panel)" opacity=".52"/>
                <path d="M-85 -47Q0 -139 85 -47" stroke="white" stroke-opacity=".76" fill="none"/>
                </g>
                """);
        for (int x : List.of(135, 310, 590, 765)) {
            int y = x < 200 || x > 700 ? 478 : 514;
            s.append("<path d='M450 450L").append(x).append(' ').append(y).append("' fill='none' stroke='@l' opacity='.64'/>");
            s.append("<g transform='translate(").append(x).append(' ').append(y).append(")'>");
            s.append("""
                    <ellipse rx="62" ry="17" fill="url(#silk)" stroke="@l" stroke-opacity=".55"/>
                    <ellipse rx="45" ry="10" cy="-5" fill="url(#bubble)" stroke="@l"/>
                    <path d="M-20 -64L-29 -6H29L20 -64Z" fill="url(#beam)" opacity=".45" transform="translate(0 -70) scale(1 -1)"/>
                    <ellipse rx="51" ry="12" cy="-9" fill="url(#glint)"/>
                    <ellipse rx="18" ry="4" cy="-10" fill="#ffffff" opacity=".88"/>
                    </g>
                    """);
        }
        for (int i = 0; i < 38; i++) {
            int x = 30 + i * 179 % 843;
            if (Math.abs(450 - x) < 128) continue;
            s.append("<circle cx='").append(x).append("' cy='").append(201 + i * 31 % 227)
                    .append("' r='").append(i % 4 + 2).append("' fill='url(#glint)' opacity='.73'/>");
        }
        s.append("</g>");
    }

    private static String frame(int w, int h, int c, boolean curls, boolean tech) {
        String bend = curls ? "0" : "1";
        String corner = tech ? "l" : "a" + c + " " + c + " 0 0 " + bend + " ";
        return "M" + c + " 1H" + (w - c) + corner + (c - 1) + " " + (c - 1) + "V" + (h - c)
                + corner + (1 - c) + " " + (c - 1) + "H" + c + corner + (1 - c) + " " + (1 - c)
                + "V" + c + corner + (c - 1) + " " + (1 - c) + "Z";
    }

    // A compact silhouette stays in the outer margin. There are no numbers, chart
    // marks or fabricated sparklines in this layer. All readings remain editable.
    private static void metric(StringBuilder s, int w, int h, String layer, boolean night) {
        int diameter = Math.max(12, Math.min(w / 5, h * 43 / 100));
        int x = w - diameter - Math.min(w / 14, h / 4);
        int y = (h - diameter) / 2;
        s.append("""
                <defs>
                  <linearGradient id="tint" x1="0" x2="1" y1=".2" y2=".85">
                    <stop stop-color="@a" stop-opacity="0"/><stop offset=".48" stop-color="@a" stop-opacity="0"/>
                    <stop offset="1" stop-color="@a" stop-opacity=".145"/>
                  </linearGradient>
                </defs>
                <rect width="100%" height="100%" fill="@b"/>
                <rect width="100%" height="100%" fill="url(#tint)"/>
                """);
        s.append("<svg x='").append(x).append("' y='").append(y).append("' width='").append(diameter)
                .append("' height='").append(diameter).append("' viewBox='0 0 40 40'>");
        s.append("<rect width='40' height='40' rx='13' fill='@a' fill-opacity='.12'/>")
                .append("<g fill='none' stroke='@a' stroke-width='1.75' stroke-linecap='round' stroke-linejoin='round'>")
                .append(switch (layer) {
                    case "kpi-amount" -> "<path d='M10 15L25 10L27 15M28 21V16H10V29H28V26M30 21H24A2.5 2.5 0 0 0 24 26H30Z'/>";
                    case "kpi-orders" -> "<path d='M12 10L16 12L20 10L24 12L28 10V30L24 28L20 30L16 28L12 30ZM16 17H24M16 22H21'/>";
                    case "kpi-rate" -> "<circle cx='15' cy='15' r='3'/><circle cx='25' cy='25' r='3'/><path d='M12 28L28 12'/>";
                    case "kpi-people" -> "<circle cx='17' cy='15' r='4'/><path d='M9 28C9 19 25 19 25 28M24 11Q31 15 24 19M26 22Q31 23 31 28'/>";
                    case "kpi-time" -> "<circle cx='20' cy='20' r='10'/><path d='M20 14V20L24 23'/>";
                    case "kpi-stock" -> "<path d='M10 15L20 10L30 15V25L20 30L10 25ZM10 15L20 20L30 15M20 20V30M15 12.5L25 17.5'/>";
                    case "kpi-target" -> "<circle cx='20' cy='20' r='10'/><circle cx='20' cy='20' r='5'/><path d='M20 20L29 11'/>";
                    default -> "<path d='M9 21H15L18 11L23 29L26 21H31'/>";
                })
                .append("</g></svg>");
        s.append("<rect x='0' y='").append(h - Math.max(3, h / 50)).append("' width='58%' height='")
                .append(Math.max(3, h / 50)).append("' fill='url(#fade)' opacity='").append(night ? ".78" : ".5").append("'/>");
    }

    private static void start(StringBuilder s, int w, int h, int x, int y) {
        s.append("<g transform='scale(").append((double) w / x).append(' ').append((double) h / y).append(")'>");
    }
}

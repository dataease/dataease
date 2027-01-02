package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.ai.support.AiPromptResources;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Chart;
import io.dataease.api.ai.conversation.AiVisualizationDtos.DesignAsset;
import io.dataease.api.ai.conversation.AiVisualizationDtos.PageDesign;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Plan;
import io.dataease.api.material.MaterialApi;
import io.dataease.api.material.vo.MaterialCategoryVO;
import io.dataease.api.material.vo.MaterialVO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * The art director and the layout agent share one inference. The former can bind
 * only bundled renderers, chart-compatible marks and the current asset directory.
 */
final class CreationDesignAgent {
    private static final Logger LOG = LoggerFactory.getLogger(CreationDesignAgent.class);
    static final String INSTRUCTION = AiPromptResources.read("creation-design-agent.md");
    private static final Set<String> PATTERNS = Set.of("landscape", "city", "flow", "geometry", "plain");
    private static final Set<String> PALETTES = Set.of("city", "landscape", "flow", "geometry",
            "festival", "amber", "graphite");
    private static final Set<String> COMPOSITIONS = Set.of("feature", "compare", "balanced");
    private static final Set<String> ICONS = Set.of("amount", "orders", "rate", "people", "target", "pulse", "stock", "time", "hero");
    private static final Set<String> FORMATS = Set.of("png", "webp", "jpg", "jpeg", "svg");
    // Preset categories are localized labels. A frame or logo cropped to a banner
    // loses its edges, so unknown categories are opt-in only (by explicit name).
    private static final Set<String> BACKGROUNDS = Set.of("背景", "背景图", "背景圖", "background", "backgrounds");

    static boolean headerPattern(String pattern) {
        return pattern != null && PATTERNS.contains(pattern) && !"plain".equals(pattern);
    }

    static boolean validArtwork(Object value) {
        if (!(value instanceof Map<?, ?> art) || !Set.of("pattern", "intensity", "caption", "accent", "block", "icon", "motion").containsAll(art.keySet()))
            return false;
        for (var option : IllustrationDirection.OPTIONS.entrySet()) {
            if (art.containsKey(option.getKey()) && (!(art.get(option.getKey()) instanceof String selected)
                    || !option.getValue().contains(selected))) return false;
        }
        if (art.containsKey("pattern") && (!(art.get("pattern") instanceof String key) || !headerPattern(key))) return false;
        if (art.containsKey("intensity") && (!(art.get("intensity") instanceof Integer level) || level < 0 || level > 100))
            return false;
        if (art.containsKey("accent") && (!(art.get("accent") instanceof String color) || !color.matches("#[0-9a-fA-F]{6}")))
            return false;
        return !art.containsKey("caption") || art.get("caption") instanceof String text && text.length() <= 64
                && text.chars().noneMatch(Character::isISOControl);
    }

    private final Map<String, DesignAsset> directory = new LinkedHashMap<>();
    private final String request;
    private final PageDesign previous;
    private DesignAsset requested;

    private CreationDesignAgent(String request, PageDesign previous) {
        this.request = request == null ? "" : request;
        this.previous = previous;
    }

    static CreationDesignAgent forPage(MaterialApi materials, String resource, String type, boolean folder, String request,
                                       String named, PageDesign previous) {
        return directory(materials, resource, type, folder, request, named, previous, false);
    }

    private static CreationDesignAgent directory(MaterialApi materials, String resource, String type, boolean folder,
                                                   String request, String named, PageDesign previous, boolean presets) {
        var agent = new CreationDesignAgent(request, previous);
        if (!presets && !agent.quoted(named, 128)) return agent;
        if (materials == null) return agent;
        try {
            if (!materials.capabilities().isAvailable()) return agent;
            // Only system presets are candidates for automatic matching. Custom names must
            // come verbatim from the author. Never put tenant image bytes or URLs in a prompt.
            if (agent.quoted(named, 128)) {
                var asset = new DesignAsset(named, NativeMaterialSelection.find(materials, resource, type, named, folder));
                agent.directory.put("m1", asset);
                agent.requested = asset;
                return agent;
            }
            var query = NativeMaterialSelection.context(resource, type, folder);
            query.setPreset(true);
            var backgrounds = materials.categories(query).stream()
                    .filter(c -> c.getId() != null && c.getId() > 0 && c.getName() != null
                            && BACKGROUNDS.contains(c.getName().strip().toLowerCase(Locale.ROOT)))
                    .map(MaterialCategoryVO::getId).toList();
            if (backgrounds.isEmpty()) return agent;
            if (backgrounds.size() == 1) query.setCategoryId(backgrounds.getFirst());
            List<MaterialVO> items = materials.select(1, 32, query).getRecords();
            var names = new LinkedHashMap<String, Integer>();
            for (var item : items) names.merge(item.getName(), 1, Integer::sum);
            for (var item : items) {
                if (agent.directory.size() == 8) break;
                String name = item.getName();
                if (!item.isPreset() || !backgrounds.contains(item.getCategoryId()) || name == null
                        || name.isBlank() || name.length() > 48 || names.get(name) != 1
                        || item.getId() == null || item.getId() <= 0 || !("material://" + item.getId()).equals(item.getReference())
                        || item.getFormat() == null || !FORMATS.contains(item.getFormat().toLowerCase(Locale.ROOT))
                        || item.getSize() > 2L * 1024 * 1024) continue;
                agent.directory.put("m" + (agent.directory.size() + 1), new DesignAsset(name, item.getReference()));
            }
        } catch (InvalidAnswer unavailable) {
            // Ambiguous, moved or inaccessible named image. Do not silently substitute another one.
            agent.directory.clear();
        } catch (RuntimeException unavailable) {
            agent.directory.clear();
            LOG.debug("Optional creation assets unavailable ({})", unavailable.getClass().getSimpleName());
        }
        return agent;
    }

    /** Use the same small preset directory in an existing editor, without exposing user uploads or storage ids. */
    static List<String> editorBackgrounds(MaterialApi materials, String resource, String type) {
        var presets = directory(materials, resource, type, false, "", null, null, true);
        return presets.directory.values().stream().map(DesignAsset::materialName).toList();
    }

    void describe(Map<String, Object> context, Plan plan) {
        context.put("theme", plan.theme());
        var indicators = plan.charts().stream().filter(c -> "indicator".equals(c.type())).map(Chart::key).toList();
        if (!indicators.isEmpty()) context.put("indicatorKeys", indicators);
        if (!directory.isEmpty()) {
            var choices = new LinkedHashMap<String, String>();
            directory.forEach((alias, asset) -> choices.put(alias, asset.materialName()));
            context.put("materials", choices);
        }
        if (previous != null) {
            var prior = new LinkedHashMap<String, Object>();
            prior.put("pattern", previous.pattern());
            prior.put("composition", previous.composition());
            prior.put("intensity", previous.intensity());
            prior.put("marks", previous.marks());
            var effects = previous.effects();
            if (effects != null) {
                prior.put("block", effects.block());
                prior.put("icon", effects.icon());
                prior.put("motion", effects.motion());
                prior.put("metrics", effects.metrics());
                if (effects.backdrop() != null) prior.put("backdrop", "keep");
            }
            if (previous.accent() != null) prior.put("accent", previous.accent());
            if (previous.caption() != null) prior.put("caption", previous.caption());
            if (previous.asset() != null) prior.put("material", "keep");
            context.put("previousDesign", prior);
        }
    }

    boolean quoted(String value, int max) {
        return value != null && !value.isBlank() && value.length() <= max && request.contains(value)
                && value.chars().noneMatch(Character::isISOControl);
    }

    private static boolean compatible(Chart chart, String mark) {
        if (mark == null) return false;
        return switch (chart.type()) {
            case "indicator" -> ICONS.contains(mark);
            case "bar" -> "horizontal".equals(mark) && chart.dimensions().size() == 1 && chart.metrics().size() == 1;
            case "pie" -> "donut".equals(mark);
            default -> false;
        };
    }

    // The binding pass works with base chart families. A second, quoted choice from
    // the visual pass may refine a base type, but cannot replace a binding or family.
    Plan reconcileChartTypes(Plan plan, ObjectNode types, JsonNode design) {
        if (design == null || !design.path("variants").isObject()) return respectChartTypes(plan, types);
        var choices = types.deepCopy();
        for (var chart : plan.charts()) {
            String key = chart.key();
            var variant = design.path("variants").path(key);
            if (!chart.type().equals(types.path(key).asText()) || !quoted(variant.path("quote").textValue(), 128)) continue;
            String type = variant.path("type").asText("");
            if ("bar-horizontal".equals(type) && compatible(chart, "horizontal")
                    || "pie-donut".equals(type) && compatible(chart, "donut")) choices.put(key, type);
        }
        return respectChartTypes(plan, choices);
    }

    // Content and layout both see the original request. A concrete chart type selected
    // during content planning takes precedence over a stylistic variant from layout.
    static Plan respectChartTypes(Plan plan, JsonNode types) {
        if (types == null || !types.isObject() || types.isEmpty()) return plan;
        var current = plan.design();
        Map<String, String> original = current == null ? Map.of() : current.marks();
        var marks = new LinkedHashMap<>(original);
        for (var chart : plan.charts()) {
            String type = types.path(chart.key()).textValue();
            if (type == null) continue;
            if (type.equals(chart.type()) && ("bar".equals(type) || "pie".equals(type))) {
                marks.remove(chart.key());
                continue;
            }
            String variant = switch (type) {
                case "bar-horizontal" -> "horizontal";
                case "pie-donut" -> "donut";
                default -> null;
            };
            if (compatible(chart, variant)) marks.put(chart.key(), variant);
        }
        if (marks.equals(original)) return plan;
        return plan.withDesign(current == null
                ? new PageDesign(1, "plain", "balanced", 0, null, null, Map.copyOf(marks), null, null)
                : new PageDesign(1, current.pattern(), current.composition(), current.intensity(), current.accent(),
                        current.caption(), Map.copyOf(marks), current.asset(), current.palettePattern(), current.cardImages(), current.effects(), current.report()));
    }

    /** Keep the same bindings, geometry and existing artwork for a partial design edit. */
    Plan restyle(Plan plan, JsonNode patch) {
        if (!(patch instanceof ObjectNode object)) throw new InvalidAnswer("请返回 design 对象。");
        if (previous == null) return compose(plan, object);
        var design = object.deepCopy();
        design.put("composition", previous.composition());
        if (!design.has("pattern")) design.put("pattern", previous.pattern());
        if (!design.has("intensity")) design.put("intensity", previous.intensity());
        if (!design.has("accent")) design.put("accent", previous.accent());
        if (!design.has("caption")) design.put("caption", previous.caption());
        if (!design.has("material")) design.put("material", "keep");
        if (!design.path("marks").isObject()) design.putObject("marks");
        var marks = (ObjectNode) design.path("marks");
        previous.marks().forEach((key, value) -> {
            if (!marks.has(key)) marks.put(key, value);
        });
        return compose(plan, design, !design.path("recolor").asBoolean(false));
    }

    // Artwork is independent of the requested chart and surface colours.
    // Retain the existing geometry/theme when no palette was specified.
    static String palette(JsonNode input) {
        JsonNode option = input.path("palette");
        String requested = option.asText("");
        if (PALETTES.contains(requested)) return requested;
        // Some providers supply a swatch list, ordered background first.
        // A red surface with a gold accent is different from a gold page.
        if (option.isArray() && option.size() >= 2 && option.size() <= 16) {
            for (int i = 0; i < 2; i++) {
                String swatch = option.path(i).asText("");
                if (!swatch.matches("#[0-9a-fA-F]{6}")) continue;
                int color = Integer.parseInt(swatch.substring(1), 16);
                int r = color >> 16, g = color >> 8 & 255, b = color & 255;
                if (r >= 48 && r > Math.max(g, b) * 1.6 && g < r * .54) return "festival";
            }
        }
        // Some models return only an accent. Preserve a clear colour direction
        // on the surfaces as well. A dim or neutral colour is inconclusive.
        String accent = input.path("accent").asText("");
        if (!accent.matches("#[0-9a-fA-F]{6}")) return null;
        int rgb = Integer.parseInt(accent.substring(1), 16);
        int red = rgb >> 16, green = rgb >> 8 & 255, blue = rgb & 255;
        if (green >= 130 && green - red > 45 && green - blue > 15) return "landscape";
        if (red < 150 || blue + 55 > red || green + 15 > red) return null;
        return green - blue > (red - blue) / 3 ? "amber" : "festival";
    }

    // A missing optional visual property must not cause a second generation or discard a valid layout.
    Plan compose(Plan plan, JsonNode design) {
        return compose(plan, design, previous != null && design != null
                && previous.pattern().equals(design.path("pattern").textValue()));
    }

    private Plan compose(Plan plan, JsonNode design, boolean keepPalette) {
        if (design == null || !design.isObject()) return inherit(plan, previous);
        String requestedPattern = design.path("pattern").asText("");
        // Preserve an otherwise valid proposal if the model repeated the
        // palette key in the pattern slot. A new page with a valid palette
        // and header block can use the built-in geometry if its motif is
        // unsupported. Never replace an existing motif or an explicit opt-out.
        boolean colourOnly = !PATTERNS.contains(requestedPattern) && PALETTES.contains(requestedPattern);
        boolean recoverHeader = previous == null && !PATTERNS.contains(requestedPattern)
                && PALETTES.contains(design.path("palette").asText(""))
                && Set.of("standard", "centered", "ribbon", "panorama").contains(design.path("block").asText(""));
        String pattern = colourOnly || recoverHeader ? "geometry" : requestedPattern;
        if (!PATTERNS.contains(pattern)) return inherit(plan, previous);
        String composition = design.path("composition").asText("");
        if (!COMPOSITIONS.contains(composition)) composition = "balanced";
        String accent = design.path("accent").textValue();
        if (accent != null && accent.matches("[0-9a-fA-F]{6}")) accent = "#" + accent;
        if (accent == null || !accent.matches("#[0-9a-fA-F]{6}")) accent = null;
        String caption = design.path("caption").textValue();
        if (!quoted(caption, 32) && (previous == null || !Objects.equals(previous.caption(), caption))) caption = null;
        if (caption != null && caption.strip().equalsIgnoreCase(plan.name())) caption = null;
        int intensity = design.path("intensity").isIntegralNumber() && design.path("intensity").canConvertToInt()
                ? Math.clamp(design.get("intensity").intValue(), 0, 100) : 82;
        var marks = new LinkedHashMap<String, String>();
        for (var chart : plan.charts()) {
            String mark = design.path("marks").path(chart.key()).textValue();
            if (compatible(chart, mark)) marks.put(chart.key(), mark);
        }
        String hero = design.path("hero").textValue();
        if (hero != null && plan.charts().stream().anyMatch(c -> hero.equals(c.key()) && "indicator".equals(c.type())))
            marks.put(hero, "hero");
        String alias = design.path("material").textValue();
        var asset = requested != null ? requested : "keep".equals(alias) && previous != null
                ? previous.asset() : directory.get(alias);
        if ("plain".equals(pattern)) asset = null;
        String source = keepPalette && previous != null ? previous.paletteKey() : pattern;
        String palette = colourOnly && !design.hasNonNull("palette") ? requestedPattern : palette(design);
        if (!keepPalette && palette != null) source = palette;
        else if (!keepPalette && "panorama".equals(design.path("block").asText()) && design.path("drawing").isObject()) {
            String subject = design.path("drawing").path("scene").asText("");
            if ("city".equals(subject) || "harbor".equals(subject)) source = "city";
            else if ("landscape".equals(subject)) source = "landscape";
        }
        var effects = IllustrationDirection.effects(design, previous);
        var content = previous == null && effects != null && "panorama".equals(effects.block())
                ? simplifyTitles(plan) : plan;
        return content.withDesign(new PageDesign(1, pattern, composition, intensity, accent, caption, Map.copyOf(marks),
                asset, pattern.equals(source) ? null : source, Map.of(), effects));
    }

    // The native indicator already prints the metric unit. Keep titles from the
    // author verbatim and never collapse distinct cards to the same name.
    private Plan simplifyTitles(Plan plan) {
        var titles = new java.util.HashSet<String>();
        for (var chart : plan.charts()) titles.add(chart.title());
        var charts = plan.charts().stream().map(chart -> {
            if (!"indicator".equals(chart.type()) || chart.metrics().size() != 1 || quoted(chart.title(), 100)) return chart;
            String unit = chart.metrics().getFirst().unit();
            if (unit == null || unit.isBlank()) return chart;
            String title = chart.title();
            if (!title.endsWith("（" + unit + "）") && !title.endsWith("(" + unit + ")")) return chart;
            title = title.substring(0, title.length() - unit.length() - 2).stripTrailing();
            if (title.isEmpty() || !titles.add(title)) return chart;
            return new Chart(chart.key(), title, chart.type(), chart.datasetId(), chart.dimensions(), chart.metrics(),
                    chart.filters(), chart.basis(), chart.questions(), chart.slot(), chart.limit());
        }).toList();
        return charts.equals(plan.charts()) ? plan : plan.withCharts(charts);
    }

    static Plan inherit(Plan plan, PageDesign previous) {
        if (previous == null) return plan;
        var marks = new LinkedHashMap<String, String>();
        var pictures = new LinkedHashMap<String, DesignAsset>();
        for (var chart : plan.charts()) {
            String mark = previous.marks().get(chart.key());
            if (compatible(chart, mark)) marks.put(chart.key(), mark);
            var image = previous.cardImages().get(chart.key());
            if (image != null && (mark == null || compatible(chart, mark))) pictures.put(chart.key(), image);
        }
        return plan.withDesign(new PageDesign(1, previous.pattern(), previous.composition(), previous.intensity(),
                previous.accent(), previous.caption(), Map.copyOf(marks), previous.asset(), previous.palettePattern(), pictures, previous.effects(), previous.report()));
    }
}

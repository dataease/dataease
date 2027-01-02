package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.ai.support.AiPromptResources;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;
import io.dataease.i18n.Translator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static io.dataease.ai.scene.visualization.IllustrationSvg.Format;
import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.*;

/** Shared specialist for whole-page design and direct illustration turns. */
final class IllustrationAgent {
    private static final Logger LOG = LoggerFactory.getLogger(IllustrationAgent.class);
    static final String DRAWING = AiPromptResources.section("illustration-agent.md", "构图");
    private static final String INSTRUCTION = AiPromptResources.section("illustration-agent.md", "单独作图");
    private static final String PATCH = AiPromptResources.section("illustration-agent.md", "局部重绘");
    private static final String SUBJECT = DRAWING + "\n" + AiPromptResources.section("illustration-agent.md", "自绘主体")
            + "\n" + PATCH;
    private static final Set<String> PLACEMENTS = Set.of("picture", "background", "replace", "canvas");
    private final Map<String, Component> targets = new LinkedHashMap<>();
    private final Open open;
    private final IllustrationLibrary library;

    IllustrationAgent(Open open, IllustrationLibrary library, List<Dataset> sources) {
        this.open = open;
        this.library = library;
        if (!"illustrate".equals(open.action())) return;
        var visible = sources.stream().collect(Collectors.toMap(Dataset::id,
                d -> d.fields().stream().map(Field::id).collect(Collectors.toSet())));
        var items = items(open.components(), 128);
        unique(items, Component::id);
        for (var item : items) {
            key(item.id());
            if (Boolean.TRUE.equals(item.locked())) continue;
            var ids = items(item.fieldIds(), 64);
            if (item.datasetId() == null || item.datasetId().isBlank()) {
                if (!ids.isEmpty()) continue;
            } else if (!visible.containsKey(item.datasetId()) || !visible.get(item.datasetId()).containsAll(ids)) continue;
            targets.put("c" + (targets.size() + 1), item);
        }
    }

    // The browser reports only a 1-based index. Assets always come from a verified earlier execution.
    record Previous(Illustration illustration, int choice) {
        int resolve(JsonNode requested) {
            int count = illustration.choices().size();
            int selection = switch (requested.asText("")) {
                case "current" -> choice;
                case "next" -> count > 1 ? choice % count + 1 : 0;
                default -> requested.asInt(0);
            };
            return selection > 0 && selection <= count ? selection : 0;
        }
    }

    List<String> excluded() {
        return items(open.components(), 128).stream().filter(item -> !targets.containsValue(item)).map(Component::id).toList();
    }

    String instruction() {
        var region = open.illustration() == null ? null : open.illustration().region();
        if (region == null) return INSTRUCTION;
        return "subject".equals(region) ? SUBJECT : PATCH;
    }

    Map<String, Object> context() {
        var command = open.illustration();
        IllustrationDirection.validate(open);
        check(open.plan() == null && open.nativeEdit() == null && open.route() == null && open.routeContext() == null);
        check(command == null || command.placement() == null || PLACEMENTS.contains(command.placement()));
        check(command == null || command.scene() == null || IllustrationSpec.SCENES.contains(command.scene()));
        var context = new LinkedHashMap<String, Object>();
        context.put("canvasType", open.canvasType());
        context.put("dark", "dark".equals(open.theme()));
        var directory = new LinkedHashMap<String, Object>();
        targets.forEach((alias, item) -> {
            directory.put(alias, List.of(Objects.toString(optional(item.title(), 100), ""), text(item.type(), 64)));
            if (item.id().equals(open.targetId())) context.put("selected", alias);
        });
        if (command != null && needsTarget(command.placement()))
            check(context.containsKey("selected"));
        if (command != null && command.placement() != null) {
            var button = new LinkedHashMap<String, Object>();
            button.put("placement", command.placement());
            button.put("scene", command.scene());
            if (command.region() != null) button.put("region", command.region());
            context.put("button", button);
        }
        IllustrationDirection.describe(context, command);
        context.put("components", directory);
        var mentioned = targets.entrySet().stream().filter(e -> mentioned(e.getValue().title()))
                .map(Map.Entry::getKey).toList();
        if (!mentioned.isEmpty()) context.put("mentioned", mentioned);
        return context;
    }

    private static boolean needsTarget(String placement) {
        return "background".equals(placement) || "replace".equals(placement);
    }

    private boolean mentioned(String title) {
        return title != null && !title.isBlank() && open.purpose() != null && open.purpose().contains(title);
    }

    record Destination(String placement, Component target) { }

    // Resolve only within the unlocked, authorized directory. A button is already bound to
    // a component. For conversational edits a copied title survives model alias transpositions.
    Destination destination(JsonNode reply) {
        var command = open.illustration();
        boolean button = command != null && command.placement() != null;
        String placement = button ? command.placement() : reply.path("placement").asText("");
        if (!PLACEMENTS.contains(placement)) throw new InvalidAnswer("placement 只能为 picture、background、replace 或 canvas。");
        if (!needsTarget(placement)) return new Destination(placement, null);
        var selected = targets.values().stream().filter(c -> c.id().equals(open.targetId())).findFirst().orElse(null);
        var target = button ? selected : namedTarget(reply, selected);
        if (target == null || "replace".equals(placement) && !"Picture".equals(target.type()))
            throw new InvalidAnswer("必须从当前组件目录选定目标。独立新增使用 picture，不需要目标。");
        return new Destination(placement, target);
    }

    private Component namedTarget(JsonNode reply, Component selected) {
        String key = reply.path("target").asText("");
        var alias = "selected".equals(key) ? selected : targets.get(key);
        String title = reply.path("targetTitle").asText(alias == null ? key : "").strip();
        if (!title.isBlank()) {
            var matches = targets.values().stream().filter(c -> title.equals(optional(c.title(), 100))).toList();
            if (matches.size() == 1 && (alias == null || alias == matches.getFirst() || mentioned(title))) return matches.getFirst();
            if (alias != null && matches.contains(alias)) return alias;
            if (alias == null && selected != null && matches.contains(selected)) return selected;
            throw new InvalidAnswer("targetTitle 与组件目录不一致或有重名。逐字复制目标完整标题，重名时用 target 区分别名。");
        }
        if (alias != null && !"selected".equals(key) && !mentioned(alias.title())
                && targets.values().stream().anyMatch(c -> mentioned(c.title())))
            throw new InvalidAnswer("请核对本轮提及的组件。用 targetTitle 逐字返回要修改的完整组件标题，勿借用示例编号。");
        return alias;
    }

    Plan answer(JsonNode reply, String name, Previous previous) {
        var command = open.illustration();
        boolean button = command != null && command.placement() != null;
        var destination = destination(reply);
        var placement = destination.placement();
        var target = destination.target();
        String id = target == null ? null : target.id();
        if (library == null) return message(name, "unavailable");
        var region = command != null && command.region() != null ? command.region() : reply.path("region").textValue();
        if (region != null && !region.isBlank()) return redraw(reply.path("drawing"), name, previous, placement, id, region);
        if (!button && reply.hasNonNull("pick") && !regenerate(reply)) {
            int selected = previous == null ? 0 : previous.resolve(reply.get("pick"));
            if (selected == 0) return message(name, "missing");
            var prior = previous.illustration();
            try {
                var asset = prior.choices().get(selected - 1);
                if (!library.available(asset)) return message(name, "missing");
                return offer(name, new Illustration(placement, id, prior.scene(), prior.dark(), false,
                        prior.choices(), selected));
            } catch (InvalidAnswer missing) {
                return message(name, "missing");
            }
        }
        var format = "canvas".equals(placement) ? Format.SCENE : "background".equals(placement) ? "DePageHeader".equals(target.type()) ? Format.BANNER : Format.BACKGROUND
                : Format.PICTURE;
        if (format == Format.BANNER && previous != null && previous.choice() > 0
                && previous.choice() <= previous.illustration().choices().size()
                && previous.illustration().choices().get(previous.choice() - 1).reference()
                .startsWith("/static-resource/ai-art-panorama-")) format = Format.PANORAMA;
        boolean dark = !button && reply.path("dark").isBoolean() ? reply.path("dark").asBoolean() : "dark".equals(open.theme());
        boolean fresh = command != null && command.regenerate() || regenerate(reply);
        var drawing = reply.path("drawing");
        // A specific library image needs neither a replacement drawing nor a second
        // best guess. Do not silently generate something else if it is unavailable.
        String named = reply.path("materialName").textValue();
        if (!fresh && named != null && !named.isBlank()) {
            if (named.length() > 128 || open.purpose() == null || !open.purpose().contains(named))
                throw new InvalidAnswer("materialName 必须逐字引用作者本轮点名的素材全名。没有指定名称时请省略。");
            try {
                String hint = drawing.path("scene").asText("");
                return offer(name, library.reuse(named, placement, id, hint, dark));
            } catch (InvalidAnswer unavailable) {
                return message(name, "missing");
            }
        }
        String scene = drawing.path("scene").asText("");
        if (!IllustrationSpec.SCENES.contains(scene) || button && command.scene() != null && !command.scene().equals(scene))
            throw new InvalidAnswer("请提供 drawing.scene 和具体构图。重新生成须沿用 button.scene。");
        IllustrationSpec.validateLayers(drawing, IllustrationSpec.read(drawing, scene, dark));
        if (wantsOnline(drawing)) {
            var photo = reviewed(placement, id, scene, dark, drawing, format);
            if (photo != null) return offer(name, photo);
            return message(name, !library.online() ? "offline" : "no_photo");
        }
        try {
            Double aspect = null;
            if (button && "replace".equals(placement) && previous != null && previous.choice() > 0
                    && previous.choice() <= previous.illustration().choices().size()) {
                var asset = previous.illustration().choices().get(previous.choice() - 1);
                var recipe = CanvasArtwork.generated(asset) ? library.original(asset) : null;
                if (recipe != null) aspect = recipe.aspect();
            }
            var proposal = propose(placement, id, format, dark, drawing, scene, aspect);
            if (proposal != null) return offer(name, proposal);
            return message(name, "failed");
        } catch (RuntimeException failure) {
            LOG.warn("Illustration generation failed ({})", failure.getClass().getSimpleName());
            return message(name, "failed");
        }
    }

    private Plan redraw(JsonNode request, String name, Previous previous, String placement, String id, String region) {
        if (previous == null || previous.choice() < 1 || previous.choice() > previous.illustration().choices().size())
            return message(name, "no_recipe");
        var asset = previous.illustration().choices().get(previous.choice() - 1);
        try {
            var base = library.original(asset);
            if (base == null || !base.spec().regions().contains(region)) return message(name, "no_recipe");
            var patch = IllustrationSpec.readPatch(request, region, base.dark());
            if (patch == null && "sky".equals(region))
                throw new InvalidAnswer("天空重绘不能涂改地面和水面。只给日月、云鸟等 features，或 y 坐标不超过 66 的天空轮廓。");
            var next = base.redraw(region, patch);
            if (next == null) throw new InvalidAnswer("请为指定的局部图层返回不同的图元。天空可用云、星、鸟或日月，前景可用帆船、松树或货轮，主体可用自绘轮廓或建筑。");
            var result = library.redraw(next, request.path("keyword").textValue());
            return offer(name, new Illustration(placement, id, base.spec().scene(), base.dark(), true,
                    List.of(result, asset)));
        } catch (InvalidAnswer retry) {
            throw retry;
        } catch (RuntimeException failure) {
            LOG.warn("Local redraw unavailable ({})", failure.getClass().getSimpleName());
            return message(name, "failed");
        }
    }

    private boolean wantsOnline(JsonNode drawing) {
        if (!"commons".equals(drawing.path("source").textValue())) return false;
        var request = drawing.path("onlineQuote").asText("").strip();
        if (request.length() < 2 || request.length() > 160 || open.purpose() == null || !open.purpose().contains(request))
            throw new InvalidAnswer("联网选图必须在 drawing.onlineQuote 逐字引用本轮联网要求。否则请省略 source 和 onlineQuote。");
        return true;
    }

    private Illustration reviewed(String placement, String id, String scene, boolean dark, JsonNode drawing, Format format) {
        var source = ReviewedImageSource.select(scene, drawing.path("photo").asText(""), dark);
        try {
            var asset = library.reviewed(source, format);
            if (asset != null) return new Illustration(placement, id, scene, dark, false, List.of(asset));
        } catch (InterruptedException cancelled) {
            Thread.currentThread().interrupt();
        } catch (Exception unavailable) {
            LOG.warn("Reviewed material unavailable ({})", unavailable.getClass().getSimpleName());
        }
        return null;
    }

    static boolean regenerate(JsonNode reply) {
        return reply.path("regenerate").asBoolean(false) || reply.path("drawing").path("regenerate").asBoolean(false);
    }

    private static Plan message(String name, String code) {
        return new Plan(name, "keep", "keep", List.of(), List.of(), List.of(Translator.get("i18n_ai_art_" + code)), List.of(), null);
    }

    private Plan offer(String name, Illustration illustration) {
        return new Plan(name, "keep", "keep", List.of(), List.of(), List.of(), List.of(), null).withIllustration(library.describe(illustration));
    }

    /** Run only after layout validation. Never write while opening, previewing or validating an execution. */
    Plan header(Plan plan, JsonNode design, boolean previous, boolean named) {
        if (plan.design() == null || library == null || design == null) return plan;
        boolean dark = "dark".equals(plan.theme()) || "keep".equals(plan.theme()) && "dataV".equals(open.canvasType());
        plan = banner(plan, design, previous, named, dark);
        var backdrop = design.path("backdrop");
        if (backdrop.isObject() && (!previous || backdrop.path("regenerate").asBoolean(false)
                || design.path("replaceBackdrop").asBoolean(false))) {
            try {
                var proposal = propose("canvas", null, Format.SCENE, dark, backdrop, "flow");
                if (proposal != null) {
                    var offer = library.describe(proposal);
                    boolean canvasOnly = plan.illustration() == null;
                    var effects = IllustrationDirection.backdrop(plan.design().effects(), proposal.choices().getFirst(),
                            canvasOnly ? null : offer);
                    plan = plan.withDesign(plan.design().withEffects(effects));
                    if (canvasOnly) plan = plan.withIllustration(offer);
                }
            } catch (RuntimeException failure) {
                LOG.warn("Keeping the native canvas background ({})", failure.getClass().getSimpleName());
            }
        }
        return plan;
    }

    private Plan banner(Plan plan, JsonNode design, boolean previous, boolean named, boolean dark) {
        var style = plan.design();
        if ("plain".equals(style.pattern()) || style.intensity() == 0 || design.path("builtin").asBoolean(false))
            return plan;
        if (named) return style.asset() == null ? plan : plan.withIllustration(
                library.describe(new Illustration("background", null, style.pattern(), dark, false, List.of(style.asset()))));
        var drawing = design.path("drawing");
        if (!drawing.isObject() && !design.path("regenerate").asBoolean()) return plan;
        boolean fresh = regenerate(design);
        boolean restyle = previous && (fresh || drawing.isObject() && design.path("replaceArt").asBoolean(false));
        if (previous && !restyle) return plan;
        if ("none".equals(design.path("material").asText()) && !fresh && !drawing.isObject()) return plan;
        try {
            var format = style.report() != null ? Format.PANEL
                    : CreationBrief.primaryIllustration(open) ? Format.PICTURE
                    : style.effects() != null && "panorama".equals(style.effects().block()) ? Format.PANORAMA : Format.BANNER;
            var proposal = propose("background", null, format, dark, drawing, style.pattern(),
                    format == Format.PICTURE ? CreationBrief.subjectAspect(open, plan) : null);
            if (proposal == null) return plan;
            var updated = new PageDesign(style.version(), style.pattern(), style.composition(), style.intensity(),
                    style.accent(), style.caption(), style.marks(), proposal.choices().getFirst(), style.palettePattern(), style.cardImages(), style.effects(), style.report());
            return plan.withDesign(updated).withIllustration(library.describe(proposal));
        } catch (RuntimeException failure) {
            // Optional art cannot invalidate a checked dashboard or change the binding of a chart.
            LOG.warn("Keeping the native page illustration ({})", failure.getClass().getSimpleName());
            return plan;
        }
    }

    private IllustrationSpec onCanvas(IllustrationSpec art, Double aspect) {
        if (aspect == null || art.painted() || open == null || open.creative() == null
                || !Set.of("city", "harbor").contains(art.scene())) return art;
        var style = open.creative().style();
        if (style == null || style.palette() == null || style.palette().isEmpty()) return art;
        String paper = style.palette().getFirst();
        if (paper == null || !paper.matches("#[0-9a-fA-F]{6}")) return art;
        return new IllustrationSpec(art.scene(), art.ink(), art.light(), art.focus(), art.density(), art.features(),
                art.shapes(), art.mirror(), paper, art.landmarks(), art.description());
    }

    private Illustration propose(String placement, String target, Format format, boolean dark, JsonNode drawing,
                                 String fallback) {
        return propose(placement, target, format, dark, drawing, fallback, null);
    }

    private Illustration propose(String placement, String target, Format format, boolean dark, JsonNode drawing,
                                 String fallback, Double aspect) {
        var spec = IllustrationSpec.read(drawing, fallback, dark);
        if (spec == null) return null;
        IllustrationSpec.validateLayers(drawing, spec);
        if (wantsOnline(drawing)) return reviewed(placement, target, spec.scene(), dark, drawing, format);
        var keyword = drawing.path("keyword").asText(Translator.get("i18n_ai_art_" + spec.scene()));
        var choices = new ArrayList<DesignAsset>();
        choices.add(library.store(onCanvas(spec, aspect), format, dark, keyword, aspect));
        // Offer an extra choice only for an actual second drawing. Never mirror
        // an identifiable landmark or substitute an unrelated library image.
        var variant = drawing.path("alternate");
        if (variant.isObject()) {
            var alternative = IllustrationSpec.read(variant, spec.scene(), dark);
            if (alternative != null && alternative.scene().equals(spec.scene()) && !alternative.equals(spec)) {
                try {
                    IllustrationSpec.validateLayers(variant, alternative);
                    choices.add(library.store(onCanvas(alternative, aspect), format, dark, keyword, aspect));
                } catch (RuntimeException failure) {
                    LOG.warn("Keeping only the primary drawing ({})", failure.getClass().getSimpleName());
                }
            }
        }
        return new Illustration(placement, target, spec.scene(), dark, true, choices);
    }
}

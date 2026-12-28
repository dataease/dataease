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
    static final String INSTRUCTION = AiPromptResources.section("illustration-agent.md", "单独作图") + "\n" + DRAWING
            + "\n" + AiPromptResources.section("illustration-agent.md", "自绘主体");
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
        return context;
    }

    private static boolean needsTarget(String placement) {
        return "background".equals(placement) || "replace".equals(placement);
    }

    Plan answer(JsonNode reply, String name, Previous previous) {
        var command = open.illustration();
        boolean button = command != null && command.placement() != null;
        String placement = button ? command.placement() : reply.path("placement").asText("");
        if (!PLACEMENTS.contains(placement)) throw new InvalidAnswer("placement 只能为 picture、background、replace 或 canvas。");
        Component target = null;
        if (needsTarget(placement)) {
            target = button ? targets.values().stream().filter(c -> c.id().equals(open.targetId())).findFirst().orElse(null)
                    : targets.get(reply.path("target").asText(""));
            if (target == null || "replace".equals(placement) && !"Picture".equals(target.type()))
                throw new InvalidAnswer("必须从当前组件目录选定目标。独立新增使用 picture，不需要目标。");
        }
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
                if (!asset.equals(library.named(asset.materialName()))) return message(name, "missing");
                return offer(name, new Illustration(placement, id, prior.scene(), prior.dark(), false,
                        prior.choices(), selected));
            } catch (InvalidAnswer missing) {
                return message(name, "missing");
            }
        }
        var format = "canvas".equals(placement) ? Format.SCENE : "background".equals(placement) ? "DePageHeader".equals(target.type()) ? Format.BANNER : Format.BACKGROUND
                : Format.PICTURE;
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
        if ("custom".equals(scene) && IllustrationSpec.read(drawing, scene, dark) == null)
            throw new InvalidAnswer("请重画完整的 drawing.shapes。每层只用六位色、绝对路径 M L H V C Q Z 或四数椭圆，不超过 24 层，坐标在 200×100 内。");
        if (wantsOnline(drawing)) {
            var photo = reviewed(placement, id, scene, dark, drawing);
            if (photo != null) return offer(name, photo);
            return message(name, !library.online() ? "offline" : library.writable() ? "no_photo" : "readonly");
        }
        try {
            var proposal = propose(placement, id, format, dark, drawing, scene, fresh);
            if (proposal != null) return offer(name, proposal);
            return message(name, library.writable() ? "failed" : "readonly");
        } catch (RuntimeException failure) {
            LOG.warn("Illustration selection or upload failed ({})", failure.getClass().getSimpleName());
            return message(name, "failed");
        }
    }

    private Plan redraw(JsonNode request, String name, Previous previous, String placement, String id, String region) {
        if (previous == null || previous.choice() < 1 || previous.choice() > previous.illustration().choices().size())
            return message(name, "no_recipe");
        if (!library.writable()) return message(name, "readonly");
        var asset = previous.illustration().choices().get(previous.choice() - 1);
        try {
            var base = library.original(asset);
            if (base == null) return message(name, "no_recipe");
            var next = base.redraw(region, IllustrationSpec.readPatch(request, region, base.dark()));
            if (next == null) throw new InvalidAnswer("请为指定的局部图层返回不同的图元。天空可用云、星、鸟或日月，前景可用帆船、松树或货轮，主体可用自绘轮廓或建筑。");
            var result = library.store(next, request.path("keyword").textValue());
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

    private Illustration reviewed(String placement, String id, String scene, boolean dark, JsonNode drawing) {
        var source = ReviewedImageSource.select(scene, drawing.path("photo").asText(""), dark);
        try {
            var asset = library.reviewed(source);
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
                var proposal = propose("canvas", null, Format.SCENE, dark, backdrop, "flow",
                        backdrop.path("regenerate").asBoolean(false));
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
        boolean fresh = regenerate(design);
        boolean restyle = previous && (fresh || drawing.isObject() && design.path("replaceArt").asBoolean(false));
        if (previous && !restyle) return plan;
        if ("none".equals(design.path("material").asText()) && !fresh && !drawing.isObject()) return plan;
        try {
            var proposal = propose("background", null, Format.BANNER, dark, drawing, style.pattern(), fresh);
            if (proposal == null) return plan;
            var updated = new PageDesign(style.version(), style.pattern(), style.composition(), style.intensity(),
                    style.accent(), style.caption(), style.marks(), proposal.choices().getFirst(), style.palettePattern(), style.cardImages(), style.effects());
            return plan.withDesign(updated).withIllustration(library.describe(proposal));
        } catch (RuntimeException failure) {
            // Optional art cannot invalidate a checked dashboard or change the binding of a chart.
            LOG.warn("Keeping the native page illustration ({})", failure.getClass().getSimpleName());
            return plan;
        }
    }

    private Illustration propose(String placement, String target, Format format, boolean dark, JsonNode drawing,
                                 String fallback, boolean fresh) {
        var spec = IllustrationSpec.read(drawing, fallback, dark);
        if (spec == null) return null;
        if (wantsOnline(drawing)) return reviewed(placement, target, spec.scene(), dark, drawing);
        var keyword = drawing.path("keyword").asText(Translator.get("i18n_ai_art_" + spec.scene()));
        var available = library.candidates(spec.scene(), format, dark, keyword, open.illustration());
        if (!fresh && !available.isEmpty())
            return new Illustration(placement, target, spec.scene(), dark, false, available);
        if (!library.writable()) return null;
        var choices = new ArrayList<DesignAsset>();
        choices.add(library.store(spec, format, dark, keyword));
        if (available.isEmpty()) {
            // A second composition in the same inference gives the author an immediate, model-free swap.
            var alternative = spec.alternate(drawing.path("alternate"), dark);
            try {
                choices.add(library.store(alternative, format, dark, keyword));
            } catch (RuntimeException failure) {
                LOG.warn("Only the first illustration was saved ({})", failure.getClass().getSimpleName());
            }
        } else choices.addAll(available.subList(0, Math.min(2, available.size())));
        return new Illustration(placement, target, spec.scene(), dark, true, choices);
    }
}

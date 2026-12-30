package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.ai.support.AiErrors;
import io.dataease.ai.support.AiPromptResources;
import io.dataease.api.ai.conversation.AiConversationDtos.Result;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Open;
import io.dataease.api.ai.conversation.AiVisualizationDtos.PageDesign;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Plan;

import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.Set;

/**
 * One studio per verified layout. The illustrator gets an art brief, never rows, field
 * bindings or a copy of the canvas. Its reply can only replace the requested drawing.
 */
public final class IllustrationStudio {
    private static final String INSTRUCTION = AiPromptResources.section("illustration-agent.md", "整页绘制")
            + "\n" + IllustrationAgent.DRAWING + "\n" + AiPromptResources.section("illustration-agent.md", "自绘主体");
    private static final String ORGANIZE = AiPromptResources.section("illustration-agent.md", "轮廓分层");
    private static final String CRITIQUE = AiPromptResources.section("illustration-agent.md", "画稿复核")
            + "\n" + IllustrationAgent.DRAWING + "\n" + AiPromptResources.section("illustration-agent.md", "自绘主体");
    private final IllustrationAgent artist;
    private final Open open;
    private final boolean previous;
    private final boolean named;
    private ObjectNode design;
    private Plan page;
    private final ArrayDeque<String> slots = new ArrayDeque<>();
    private ObjectNode draft;
    private boolean organizing;
    private boolean drawn;
    private int revisions;
    private String drawingError;

    IllustrationStudio(IllustrationAgent artist, Open open, PageDesign previous, boolean named) {
        this.artist = artist;
        this.open = open;
        this.previous = previous != null;
        this.named = named;
    }

    // Standalone placement and composition are independent. Accept a compact
    // brief or an already complete drawing. A layer edit and an explicit
    // choice of source have separate, narrower contracts.
    static IllustrationStudio review(Open open, ObjectNode proposal) {
        var command = open.illustration();
        if (proposal.hasNonNull("pick") || proposal.hasNonNull("region") || proposal.hasNonNull("materialName")
                || command != null && command.region() != null
                || !(proposal.get("drawing") instanceof ObjectNode sketch)
                || sketch.hasNonNull("source") || !IllustrationSpec.SCENES.contains(sketch.path("scene").asText("")))
            return null;
        var studio = new IllustrationStudio(null, open, null, false);
        studio.design = proposal.deepCopy();
        studio.slots.add("drawing");
        if (sketch.path("layers").isEmpty()
                && sketch.path("shapes").isEmpty() && sketch.path("landmarks").isEmpty()
                && sketch.path("features").isEmpty()) return studio;
        var first = sketch.deepCopy();
        try {
            studio.organizing = validateDrawing(first, proposal.path("dark").asBoolean("dark".equals(open.theme())))
                    .flattened();
            studio.draft = first;
        } catch (InvalidAnswer invalid) {
            // Retain placement, target, subject and palette. A failed contour
            // needs a new sketch, not another intent / component selection.
            studio.drawingError = invalid.getMessage();
        }
        return studio;
    }

    private static IllustrationSpec validateDrawing(ObjectNode drawing, boolean dark) {
        var spec = IllustrationSpec.read(drawing, null, dark);
        try {
            IllustrationSpec.validateLayers(drawing, spec);
        } catch (InvalidAnswer invalid) {
            // Only procedural skylines have an independent, complete subject.
            // A malformed optional silhouette must not erase valid landmarks.
            // Never salvage fragments of a freehand drawing or a partial edit.
            if (!"city".equals(drawing.path("scene").asText()) || drawing.path("landmarks").isEmpty()
                    || !drawing.hasNonNull("layers") && !drawing.hasNonNull("shapes")) throw invalid;
            var skyline = drawing.deepCopy();
            skyline.remove(Set.of("layers", "shapes"));
            spec = IllustrationSpec.read(skyline, null, dark);
            IllustrationSpec.validateLayers(skyline, spec);
            if (spec.landmarks().isEmpty()) throw invalid;
            drawing.remove(Set.of("layers", "shapes"));
        }
        return spec;
    }

    public String reviewedProposal() {
        if (page != null) throw new IllegalStateException("Use the verified page plan");
        if (draft != null) next();
        if (!drawn) {
            // A brief alone is not an image. Never report a stock motif as a
            // successful replacement for an author's specific subject.
            throw new InvalidAnswer("画稿缺少可用的主体轮廓，请根据原要求重新绘制，保留原用途和目标。");
        }
        return AiVisualizationScene.json(design);
    }

    Plan prepare(Plan page, JsonNode style) {
        this.page = page;
        slots.clear();
        draft = null;
        revisions = 0;
        organizing = false;
        design = null;
        if (artist == null || !(style instanceof ObjectNode options) || page.design() == null) return page;
        var look = page.design();
        var drawing = options.path("drawing");
        boolean create = !named && !"plain".equals(look.pattern()) && look.intensity() > 0
                && !options.path("builtin").asBoolean() && !"none".equals(options.path("material").asText())
                && (!previous || IllustrationAgent.regenerate(options) || options.path("replaceArt").asBoolean())
                && !"commons".equals(drawing.path("source").asText())
                && (drawing.isObject() || panorama(look));
        if (create) slots.add("drawing");
        var backdrop = options.path("backdrop");
        if (backdrop.isObject() && (!previous || options.path("replaceBackdrop").asBoolean()
                || backdrop.path("regenerate").asBoolean()) && !"commons".equals(backdrop.path("source").asText()))
            slots.add("backdrop");
        if (slots.isEmpty()) return artist.header(page, options, previous, named);
        design = options.deepCopy();
        return page;
    }

    private static boolean panorama(PageDesign look) {
        return look.effects() != null && "panorama".equals(look.effects().block());
    }

    public boolean needed() {
        return !slots.isEmpty();
    }

    public boolean reviewing() {
        return draft != null;
    }

    public enum Recovery { REDRAW, DELIVER, FAIL }

    /** A failed critique cannot discard the validated draft. Never consume partial output. */
    public Recovery recovery(String code, boolean corrected) {
        boolean oversized = "response_limit".equals(code);
        if (!corrected && !reviewing() && (oversized || "response_invalid".equals(code))) {
            return Recovery.REDRAW;
        }
        if (oversized) return reviewing() || page != null ? Recovery.DELIVER : Recovery.FAIL;
        return VisualizationOrchestrator.canUseNativeLayout(code) ? Recovery.DELIVER : Recovery.FAIL;
    }

    public String instruction() {
        if (organizing) return ORGANIZE;
        return reviewing() ? CRITIQUE : INSTRUCTION;
    }

    public String input(String correction) {
        var slot = slots.getFirst();
        var params = new LinkedHashMap<String, Object>();
        params.put("canvas", open.canvasType());
        if (page != null) {
            var look = page.design();
            params.put("title", page.name());
            params.put("placement", "backdrop".equals(slot) ? "canvas"
                    : look.report() != null ? "picture" : panorama(look) ? "panorama" : "banner");
            if (look.report() != null)
                params.put("composition", "在指标下方的独立宽幅插画，宽高比约 2.6。画面左右贯通，主体轮廓高低错落。"
                        + "不画数据、文字或卡片。根据具体主体而非标题判断场景。天际线、楼群或滨水都市须用 city 和 landmarks，"
                        + "由渲染器生成楼体、窗灯和倒影，即使描述要求矢量画、特定地标、颜色与位置，也不能改为 custom 或手绘层。");
            params.put("theme", page.theme());
            params.put("pattern", look.pattern());
            if (look.accent() != null) params.put("accent", look.accent());
            params.put("brief", design.path(slot));
        } else {
            params.put("placement", open.illustration() != null && open.illustration().placement() != null
                    ? open.illustration().placement() : design.path("placement").asText(""));
            params.put("theme", design.path("dark").asBoolean("dark".equals(open.theme())) ? "dark" : "light");
            params.put("brief", open.purpose());
            var request = ((ObjectNode) design.get("drawing")).deepCopy();
            request.retain("scene", "description", "keyword", "ink", "light", "paper", "focus", "density");
            params.put("subject", request);
            if (correction == null) correction = drawingError;
        }
        if (organizing) {
            var rows = IllustrationShape.rows(draft);
            var contours = draft.objectNode();
            for (int i = 0; i < rows.size(); i++) contours.set(Integer.toString(i + 1), rows.get(i));
            params.put("contours", contours);
        } else if (draft != null) params.put("draft", draft);
        if (correction != null) params.put("correction", correction);
        IllustrationDirection.describe(params, open.illustration());
        return AiVisualizationScene.json(params);
    }

    // Keep each candidate in memory until its shape check and design review have
    // finished. Neither rejected sketches nor intermediate versions get a URL.
    public void accept(String answer) {
        ObjectNode reply;
        try {
            reply = AiVisualizationScene.answerObject(answer);
        } catch (AiErrors.Failure invalid) {
            if (!"response_invalid".equals(invalid.safeCode())) throw invalid;
            // Keep syntax failures local to this drawing. A malformed critique
            // must not discard a verified page or the last validated sketch.
            throw new InvalidAnswer("画稿的 JSON 不完整或有重复键。分层返回数组，每个图元是数组，颜色不能作为键名。");
        }
        if (organizing) {
            organizing = false;
            var layers = IllustrationShape.regroup(IllustrationShape.rows(draft), reply.path("roles"));
            if (layers != null) {
                var organized = draft.deepCopy();
                organized.remove("shapes");
                organized.set("layers", layers);
                boolean dark = "dark".equals(page == null ? open.theme() : page.theme());
                var separated = IllustrationSpec.read(organized, null, dark);
                var earlier = IllustrationSpec.read(draft, null, dark);
                if (separated != null && earlier != null && separated.painted() == earlier.painted()
                        && separated.shapes().size() == earlier.shapes().size()) draft = organized;
            }
            return;
        }
        if (reviewing() && reply.path("approve").asBoolean(false)) {
            next();
            return;
        }
        var drawing = reply.has("drawing") ? reply.path("drawing") : reply;
        if (!(drawing instanceof ObjectNode output) || !output.hasNonNull("scene"))
            throw new InvalidAnswer("请返回完整的 drawing 对象，含 scene 和主体轮廓。");
        var brief = reviewing() ? draft : design.path(slots.getFirst());
        var result = brief instanceof ObjectNode object ? object.deepCopy() : output.objectNode();
        if (page == null && !result.path("scene").equals(output.path("scene")))
            throw new InvalidAnswer("绘制时保留 subject.scene，按要求画出主体。");
        if (drawingError != null) {
            result.remove(Set.of("layers", "shapes", "landmarks", "features", "alternate"));
        }
        if (output.hasNonNull("layers")) result.remove("shapes");
        if (output.hasNonNull("shapes")) result.remove("layers");
        // Accept only design data. In particular, the critic cannot select a URL, a
        // library item, a network source, a chart, an action or a different placement.
        for (var key : Set.of("scene", "keyword", "description", "ink", "light", "paper", "focus", "density",
                "features", "landmarks", "shapes", "layers")) {
            if (output.hasNonNull(key)) result.set(key, output.get(key));
        }
        String theme = page == null ? open.theme() : page.theme();
        boolean night = "dark".equals(theme) || "keep".equals(theme) && "dataV".equals(open.canvasType());
        // The abstract renderer cannot draw a skyline. Preserve an explicit
        // landmark composition if a report artist echoed the default background.
        if (!reviewing() && page != null && page.design().report() != null
                && "geometry".equals(result.path("scene").asText()) && result.path("landmarks").isArray()
                && !result.path("landmarks").isEmpty() && !result.hasNonNull("layers") && !result.hasNonNull("shapes"))
            result.put("scene", "city");
        if (!reviewing() && page != null && page.design().report() != null
                && "city".equals(brief.path("scene").textValue())
                && (!"city".equals(result.path("scene").textValue()) || result.path("landmarks").isEmpty()))
            throw new InvalidAnswer("天际线请用 city 和 landmarks，核对具体建筑的轮廓、位置与灯光色。不要用图层代替地标。");
        var recipe = validateDrawing(result, night);
        if (page == null && !reviewing() && recipe.landmarks().isEmpty() && recipe.shapes().isEmpty()
                && recipe.features().isEmpty())
            throw new InvalidAnswer("不能只提供描述和颜色，请给出完整主体的图元轮廓。");
        if ("city".equals(recipe.scene()) && recipe.landmarks().isEmpty() && recipe.shapes().isEmpty())
            throw new InvalidAnswer("缺少能辨识主体的建筑轮廓。请用 landmarks 设计天际线，按主体的实际形态和相对高度绘制。");
        if (reviewing()) {
            if (!draft.path("scene").equals(result.path("scene")))
                throw new InvalidAnswer("请保留原画稿场景，只校正画面。");
            var earlier = IllustrationSpec.read(draft, null, night);
            if (earlier != null) {
                var profiles = recipe.landmarks().stream().map(IllustrationSpec.Landmark::profile).distinct().count();
                if (earlier.landmarks().stream().map(IllustrationSpec.Landmark::profile).distinct().count() > profiles)
                    throw new InvalidAnswer("复核时不要丢失已有的地标轮廓。");
                if (earlier.painted() && !recipe.painted()
                        || !earlier.shapes().isEmpty() && recipe.shapes().isEmpty())
                    throw new InvalidAnswer("请保留完整的自绘主体。");
                if (!earlier.flattened() && recipe.flattened()
                        || draft.hasNonNull("layers") && !result.hasNonNull("layers") && recipe.shapes().stream()
                        .noneMatch(s -> !"subject".equals(s.layer())))
                    throw new InvalidAnswer("请保留已验证的图层。");
            }
            if (draft.equals(result)) {
                next();
                return;
            }
            revisions++;
        }
        organizing = !reviewing() && recipe.flattened();
        drawingError = null;
        draft = result;
        if (revisions >= 2) next();
    }

    public void next() {
        var slot = slots.removeFirst();
        if (draft != null) {
            design.set(slot, draft);
            drawn = true;
        }
        draft = null;
        organizing = false;
        revisions = 0;
    }

    public Result finish(Result checked) {
        // A deadline or an unavailable critic must retain the last valid proposal.
        if (draft != null) next();
        var plan = artist.header(checked.visualization(), design, previous, named);
        return checked.withAnalysis(plan, checked.analysis());
    }
}

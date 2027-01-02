package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.ai.support.AiPromptResources;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Chart;
import io.dataease.api.ai.conversation.AiVisualizationDtos.CreationOverlay;
import io.dataease.api.ai.conversation.AiVisualizationDtos.CreationSlot;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Plan;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Query;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.BiFunction;

/** Geometry-only delegation for a reviewed editor or wizard creation plan. */
final class CreationLayoutAgent {
    private static final String PROMPT = "creation-layout-agent.md";
    private static final String INSTRUCTION = AiPromptResources.section(PROMPT, "布局协议");
    private static final String RECOVER_ROWS = AiPromptResources.read("creation-layout-agent-recover-rows.md");
    private static final ObjectMapper JSON = new ObjectMapper()
            .enable(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    // Preferred sizes used by the existing non-creation editor presets.
    static final int INDICATOR_WIDTH = 240;
    static final int CHART_WIDTH = 400;
    static final int INDICATOR_HEIGHT = 145;
    static final int CHART_HEIGHT = 260;

    private CreationLayoutAgent() { }

    static boolean eligible(Plan plan) {
        return plan != null && plan.charts() != null && !plan.charts().isEmpty()
                && (plan.questions() == null || plan.questions().isEmpty())
                && plan.charts().stream().allMatch(c -> c.questions() == null || c.questions().isEmpty())
                && (plan.queries() == null || plan.queries().stream().allMatch(q -> q.targets() != null && !q.targets().isEmpty()));
    }

    static Map<String, Object> previousSlots(Plan prior) {
        var slots = new LinkedHashMap<String, Object>();
        for (var chart : prior.charts()) {
            var slot = chart.slot();
            if (slot != null) slots.put(chart.key(), new CreationSlot(slot.row(), slot.weight(), slot.focus(),
                    slot.overlay(), slot.anchor(), null));
        }
        if (prior.queries() != null && !prior.queries().isEmpty()) slots.put("$query", prior.queries().getFirst().row());
        return slots;
    }

    // A rename, filter value or palette change must not reshuffle the entire page.
    static Plan reusePositions(CreationSurface surface, Plan plan, Plan prior) {
        if (!eligible(plan) || !eligible(prior) || plan.charts().size() != prior.charts().size()) return plan;
        var current = new LinkedHashMap<String, Chart>();
        for (var chart : plan.charts()) if (current.put(chart.key(), chart) != null) return plan;
        var ordered = new ArrayList<Chart>();
        for (var old : prior.charts()) {
            var chart = current.get(old.key());
            if (chart == null || old.slot() == null || !old.type().equals(chart.type())) return plan;
            ordered.add(position(chart, old.slot()));
        }
        var before = prior.queries() == null ? List.<Query>of() : prior.queries();
        var after = plan.queries() == null ? List.<Query>of() : plan.queries();
        int queryHeight = surface.queryHeight(after);
        if (surface.queryHeight(before) != queryHeight) return plan;
        Integer queryRow = before.isEmpty() ? null : before.getFirst().row();
        if (placementProblem(surface, ordered, queryRow, queryHeight) != null) return plan;
        return withPositions(plan, ordered, queryRow);
    }

    static Map<String, Object> context(CreationSurface surface, Plan plan) {
        return context(surface, plan, List.of());
    }

    static Map<String, Object> context(CreationSurface surface, Plan plan, List<String> selection) {
        var directory = new LinkedHashMap<String, Object>();
        directory.put("canvas", surface.describe(plan.queries()));
        directory.put("pageTitle", plan.name());
        directory.put("layoutPreference", plan.layout());
        var groups = new LinkedHashMap<String, Integer>();
        for (var id : selection) groups.putIfAbsent(id, groups.size() + 1);
        for (var chart : plan.charts()) groups.putIfAbsent(chart.datasetId(), groups.size() + 1);
        directory.put("charts", plan.charts().stream().map(chart -> {
            var tile = new LinkedHashMap<String, Object>();
            tile.put("key", chart.key());
            tile.put("title", chart.title());
            if (groups.size() > 1) tile.put("sourceGroup", groups.get(chart.datasetId()));
            tile.put("type", chart.type());
            tile.put("dimensions", chart.dimensions() == null ? 0 : chart.dimensions().size());
            tile.put("metrics", chart.metrics() == null ? 0 : chart.metrics().size());
            if (chart.limit() != null) tile.put("limit", chart.limit());
            return tile;
        }).toList());
        directory.put("queryTitles", plan.queries() == null ? List.of() : plan.queries().stream().map(Query::title).toList());
        return directory;
    }

    // Only retain placements tied to the author's exact text and this authorized chart directory.
    static JsonNode requirements(JsonNode hints, String userText, Plan plan) {
        var accepted = JSON.createArrayNode();
        if (hints == null || !hints.isArray() || hints.size() > 65 || userText == null || !eligible(plan)) return accepted;
        var keys = new HashSet<String>();
        plan.charts().forEach(chart -> keys.add(chart.key()));
        if (plan.queries() != null && !plan.queries().isEmpty()) keys.add("$query");
        var byKey = new LinkedHashMap<String, JsonNode>();
        var conflicts = new HashSet<String>();
        for (var hint : hints) {
            if (hint.has("stack")) {
                if (CreationColumns.valid(hint, userText, plan)) accepted.add(hint.deepCopy());
                continue;
            }
            String key = hint.path("key").textValue();
            String type = hint.path("type").textValue();
            String quote = hint.path("quote").textValue();
            var value = hint.path("position");
            if ((key == null) == (type == null)) continue;
            boolean fullWidth = hint.path("fullWidth").isBoolean() && hint.get("fullWidth").booleanValue();
            boolean positioned = "last".equals(value.textValue()) || value.isIntegralNumber() && value.canConvertToInt()
                    && value.intValue() >= 1 && value.intValue() <= keys.size();
            int expected = 2 + (positioned ? 1 : 0) + (hint.has("equalWidth") ? 1 : 0) + (hint.has("fullWidth") ? 1 : 0);
            if (quote == null || quote.isBlank() || quote.length() > 1000 || !userText.contains(quote)
                    || hint.size() != expected || !(positioned || fullWidth)
                    || hint.has("equalWidth") && !hint.get("equalWidth").isBoolean()
                    || hint.has("fullWidth") && !hint.get("fullWidth").isBoolean()) continue;
            // A semantic group selected by the model expands only over this validated plan.
            // The layout agent and fallback both receive the same concrete component keys.
            var targets = type == null ? List.of(key) : plan.charts().stream()
                    .filter(chart -> type.equals(chart.type())).map(Chart::key).toList();
            // A type group pinned to one row can span that row only as a group. Expanding
            // fullWidth onto every member would demand several exclusive rows at one position.
            if (positioned && targets.size() > 1) fullWidth = false;
            for (String target : targets) {
                if (!keys.contains(target)) continue;
                var anchor = JSON.createObjectNode().put("key", target).put("quote", quote);
                if (type != null && targets.size() > 1) anchor.put("expandedType", type);
                if (positioned) anchor.set("position", value);
                if (fullWidth) anchor.put("fullWidth", true);
                if (hint.has("equalWidth")) anchor.set("equalWidth", hint.get("equalWidth"));
                var prior = byKey.putIfAbsent(target, anchor);
                if (prior != null && !prior.path("position").equals(value)) conflicts.add(target);
            }
        }
        // A filter occupies a whole row. Contradictory claims have no actionable shared placement.
        var filter = byKey.get("$query");
        if (filter != null && filter.has("position") && !conflicts.contains("$query")) {
            for (var entry : byKey.entrySet()) {
                if (!"$query".equals(entry.getKey()) && !conflicts.contains(entry.getKey())
                        && filter.get("position").equals(entry.getValue().get("position"))) {
                    conflicts.add(entry.getKey());
                    conflicts.add("$query");
                }
            }
        }
        byKey.forEach((key, hint) -> { if (!conflicts.contains(key)) accepted.add(hint.deepCopy()); });
        return accepted;
    }

    static String instruction(CreationSurface surface) {
        var strategy = AiPromptResources.section(PROMPT, surface.dashboard() ? "仪表板" : "大屏");
        return String.join("\n\n", INSTRUCTION, strategy, RECOVER_ROWS);
    }

    // Bind the quoted instructions independently to the completed chart directory. A key guessed
    // while planning content must not bias the layout pass or override a corroborated correction.
    static Map<JsonNode, Integer> rowHints(JsonNode anchors) {
        var hints = new LinkedHashMap<JsonNode, Integer>();
        if (anchors != null) for (var anchor : anchors) {
            ObjectNode hint = anchor.deepCopy();
            if (!hint.has("stack")) hint.remove(List.of("key", "expandedType"));
            hints.merge(hint, 1, Integer::sum);
        }
        return hints;
    }

    private static JsonNode reviewedRows(JsonNode content, JsonNode layout, String text, Plan plan,
                                         TreeMap<Integer, List<Chart>> rows, Integer queryRow) {
        var review = requirements(layout.get("authorRows"), text, plan);
        if (content == null || content.isEmpty()) return review;
        // Match the exact evidence, position, width and group size. A partial review cannot
        // drop a group member or turn a quoted instruction into a different requirement.
        if (layout.has("authorRows")) {
            var verified = rowHints(review);
            if (verified.entrySet().containsAll(rowHints(content).entrySet())) return review;
            return separatesFocus(content, review, rows, queryRow) ? review : content;
        }
        // Older replies can express an exclusive placement directly on a slot. Only trust
        // an explicit fullWidth annotation at the requested physical row, never a lone chart
        // by itself. Do not infer a target from chart names, ranked values or request words.
        if (queryRow != null && rows.containsKey(queryRow)) return content;
        var declared = new HashSet<String>();
        for (var slot : layout.path("slots")) {
            if (slot.path("fullWidth").asBoolean(false)) declared.add(slot.get("key").textValue());
        }
        if (declared.isEmpty()) return content;
        var occupied = new HashSet<String>();
        var positions = new HashMap<JsonNode, Integer>();
        for (var anchor : content) {
            occupied.add(anchor.get("key").textValue());
            if (anchor.has("position")) positions.merge(anchor.get("position"), 1, Integer::sum);
        }
        var labels = new ArrayList<>(rows.keySet());
        if (queryRow != null) labels.add(rows.headMap(queryRow).size(), queryRow);
        var result = content.deepCopy();
        for (var anchor : result) {
            var position = anchor.get("position");
            if (position == null || !anchor.path("fullWidth").asBoolean() || positions.get(position) != 1
                    || "$query".equals(anchor.path("key").asText())) continue;
            int index = position.isTextual() ? labels.size() - 1 : position.intValue() - 1;
            if (index < 0 || index >= labels.size()) continue;
            var row = rows.get(labels.get(index));
            if (row == null || row.size() != 1) continue;
            String key = row.getFirst().key();
            if (declared.contains(key) && occupied.add(key)) ((ObjectNode) anchor).put("key", key);
        }
        return result;
    }

    // A type shorthand can accidentally capture the main KPI as well as its peers.
    // Only narrow that expansion if both the reviewed keys and the actual row agree.
    // An explicitly keyed placement, a missing peer or a new position still wins over inference.
    private static boolean separatesFocus(JsonNode content, JsonNode review, TreeMap<Integer, List<Chart>> rows,
                                          Integer queryRow) {
        if (review.isEmpty() || review.size() + 1 != content.size()) return false;
        var verified = new HashSet<JsonNode>();
        review.forEach(verified::add);
        JsonNode main = null;
        var peers = new HashSet<String>();
        for (var anchor : content) {
            if (!"indicator".equals(anchor.path("expandedType").textValue())) {
                if (!verified.contains(anchor)) return false;
                continue;
            }
            ObjectNode exact = anchor.deepCopy();
            exact.remove("expandedType");
            if (verified.contains(exact)) peers.add(exact.path("key").asText());
            else if (main == null) main = exact;
            else return false;
        }
        if (main == null || peers.isEmpty() || main.path("equalWidth").asBoolean() || main.path("fullWidth").asBoolean())
            return false;
        int position = main.path("position").asInt(-1);
        var group = rows.get(position);
        var above = rows.lowerEntry(position);
        if (group == null || group.size() != peers.size() || group.stream().anyMatch(chart -> !peers.contains(chart.key()))
                || above == null || above.getValue().size() != 1
                || queryRow != null && queryRow >= above.getKey() && queryRow <= position) return false;
        var focus = above.getValue().getFirst();
        return focus.key().equals(main.path("key").textValue()) && Boolean.TRUE.equals(focus.slot().focus());
    }

    static Plan merge(String canvasType, Plan original, String answer, JsonNode authorRows, String userText) {
        return merge(canvasType, original, answer, authorRows, userText, null);
    }

    static Plan merge(String canvasType, Plan original, String answer, JsonNode authorRows, String userText, Plan prior) {
        return merge(CreationSurface.of(canvasType, null), original, answer, authorRows, userText, prior);
    }

    // Geometry can be rejected while the independently validated artwork is usable.
    // Never inspect partial replies, duplicate properties or trailing content.
    static JsonNode designOf(String completeReply) {
        return attribute(completeReply, "design");
    }

    static JsonNode fallbackHints(JsonNode hints, String completeReply) {
        // Duplicate/missing slots invalidate the proposed geometry, not the
        // independent review of the author's quoted placement requirements.
        return regionalHints(hints, attribute(completeReply, "regionQuotes"));
    }

    private static JsonNode attribute(String completeReply, String field) {
        if (completeReply == null || completeReply.isBlank()) return null;
        try {
            JsonNode layout = JSON.readTree(completeReply);
            return layout == null ? null : layout.get(field);
        } catch (JsonProcessingException invalid) {
            return null;
        }
    }

    static Plan merge(CreationSurface surface, Plan original, String answer, JsonNode authorRows, String userText, Plan prior) {
        return merge(surface, original, answer, authorRows, userText, prior, null);
    }

    static Plan merge(CreationSurface surface, Plan original, String answer, JsonNode authorRows, String userText,
                      Plan prior, BiFunction<Plan, JsonNode, Plan> designer) {
        return merge(surface, original, answer, authorRows, userText, prior, designer, false);
    }

    // A region of the reference can span several rows. Let the independent
    // layout review retract a guessed physical row only on the same verbatim
    // evidence. Never discard a width, a whole type or an explicit query row.
    static JsonNode regionalHints(JsonNode hints, JsonNode quotes) {
        if (hints == null || hints.isEmpty() || quotes == null || !quotes.isArray() || quotes.size() > 65) return hints;
        var relative = new HashSet<String>();
        for (var quote : quotes) if (quote.isTextual()) relative.add(quote.textValue());
        var result = JSON.createArrayNode();
        for (var hint : hints) {
            if (hint.has("expandedType") || hint.path("fullWidth").asBoolean() || hint.path("equalWidth").asBoolean()
                    || "$query".equals(hint.path("key").textValue()) || !relative.contains(hint.path("quote").textValue()))
                result.add(hint);
        }
        return result;
    }

    static Plan merge(CreationSurface surface, Plan original, String answer, JsonNode authorRows, String userText,
                      Plan prior, BiFunction<Plan, JsonNode, Plan> designer, boolean reference) {
        boolean dashboard = surface.dashboard();
        String canvasType = dashboard ? "dashboard" : "dataV";
        require(eligible(original), "仅能编排已确认绑定的创建方案。");
        JsonNode layout;
        try {
            layout = answer == null ? null : VisualizationRepair.readPlan(JSON, answer);
        } catch (JsonProcessingException invalid) {
            throw new InvalidAnswer("只返回一个合法的布局 JSON 对象。");
        }
        if (reference && layout instanceof ObjectNode object) {
            authorRows = regionalHints(authorRows, object.remove("regionQuotes"));
        }
        var design = designer != null && layout instanceof ObjectNode object ? object.remove("design") : null;
        require(layout != null && layout.isObject() && layout.path("slots").isArray()
                        && layout.size() == 1 + (layout.has("queryRow") ? 1 : 0) + (layout.has("fixedRows") ? 1 : 0)
                        + (layout.has("authorRows") ? 1 : 0),
                "布局只接受 slots、queryRow 和有原文依据的 authorRows。");
        var slots = layout.get("slots");
        require(slots.size() == original.charts().size(), "每张图表须恰好出现一次。");
        var queries = original.queries() == null ? List.<Query>of() : original.queries();
        Integer queryRow = queries.isEmpty() ? null : integer(layout.path("queryRow"), 0, 65);
        // Some providers emit 0 for an absent filter bar. It does not
        // occupy a row. Keep validating every chart, quote and overlay.
        var supplied = layout.path("queryRow");
        require(queryRow != null || supplied.isMissingNode() || supplied.isNull()
                        || supplied.isIntegralNumber() && supplied.canConvertToInt() && supplied.intValue() == 0,
                "没有查询条件时请省略 queryRow。");

        var remaining = new HashMap<String, Chart>();
        original.charts().forEach(c -> remaining.put(c.key(), c));
        var rows = new TreeMap<Integer, List<Chart>>();
        var unquotedColumns = new HashMap<String, String>();
        var wholeRows = new HashSet<Integer>();
        var equalRows = new HashSet<Integer>();
        for (var slot : slots) {
            require(slot.isObject() && slot.path("key").isTextual()
                            && slot.size() == 2 + (slot.has("weight") ? 1 : 0) + (slot.has("focus") ? 1 : 0)
                                + (slot.has("overlay") ? 1 : 0) + (slot.has("fullWidth") ? 1 : 0)
                                + (slot.has("equalWidth") ? 1 : 0) + (slot.has("anchor") ? 1 : 0)
                                + (slot.has("anchorQuote") ? 1 : 0)
                            && (!slot.has("equalWidth") || slot.get("equalWidth").isBoolean())
                            && (!slot.has("fullWidth") || slot.get("fullWidth").isBoolean())
                            && (!slot.has("focus") || slot.get("focus").isBoolean()),
                    "每项接受 key、row、weight，可选 focus 和 anchor。仪表板分栏主图须附 anchorQuote，只有大屏可以 overlay。");
            var chart = remaining.remove(slot.get("key").textValue());
            require(chart != null, "只使用本页的图表 key，每个 key 恰好一次。");
            int row = integer(slot.path("row"), 1, 64);
            // A single in-flow chart fills the row for any valid weight. Accept an omitted
            // weight only in this unambiguous case, checked after collecting the whole row.
            int weight = slot.has("weight") ? integer(slot.get("weight"), 1, Math.max(12, surface.columns())) : 1;
            if (!slot.has("weight") || slot.path("fullWidth").asBoolean(false)) {
                require(!slot.has("overlay"), "全宽图表不能同时是悬浮卡片。");
                wholeRows.add(row);
            }
            if (slot.path("equalWidth").asBoolean(false)) equalRows.add(row);
            CreationOverlay overlay = null;
            if (slot.has("overlay")) {
                var layer = slot.path("overlay");
                String quote = layer.path("quote").textValue();
                overlay = new CreationOverlay(layer.path("host").textValue(), layer.path("corner").textValue());
                boolean inherited = prior != null && layer.size() == 2 && !layer.has("quote")
                        && hasOverlay(prior, chart.key(), overlay);
                boolean quoted = layer.size() == 3 && quote != null && !quote.isBlank() && quote.length() <= 1000
                        && userText != null && userText.contains(quote);
                require(!dashboard && (inherited || quoted), "新建或调整悬浮卡时须逐字引用本轮叠放要求。");
            }
            String anchor = slot.path("anchor").textValue();
            if (dashboard && slot.has("anchor")) {
                String side = anchor;
                boolean inherited = side != null && prior != null && prior.charts() != null && !slot.has("anchorQuote")
                        && prior.charts().stream().anyMatch(c -> c.key().equals(chart.key()) && c.slot() != null
                                && side.equals(c.slot().anchor()));
                require(anchor != null && Set.of("left", "right").contains(anchor), "仪表板分栏主图只能在左侧或右侧。");
                if (slot.has("anchorQuote")) {
                    require(VisualizationIntentRouter.quoted(slot.get("anchorQuote"), userText),
                            "请在主图的 anchorQuote 中逐字摘录分栏要求。");
                } else if (!inherited) {
                    unquotedColumns.put(chart.key(), side);
                }
            } else {
                require(!slot.has("anchorQuote"), "anchorQuote 只用于仪表板分栏主图。");
                if (slot.has("anchor")) {
                    require(anchor != null && Set.of("left", "center", "right").contains(anchor),
                            "大屏分析主图只允许 left、center 或 right 锚点。");
                    // An emphasized KPI is still in its normal row. It cannot be a host column.
                    if (indicator(chart)) anchor = null;
                }
            }
            Boolean focus = anchor != null || slot.path("focus").asBoolean() ? true : null;
            var placement = new CreationSlot(row, weight, focus, overlay, anchor, null);
            rows.computeIfAbsent(row, unused -> new ArrayList<>()).add(position(chart, placement));
        }
        if (dashboard) rows.values().forEach(row -> normalizeGridWeights(row, surface.columns()));
        // Some models repeat a row-level constraint on individual slots. Only accept the
        // annotation when the actual placement already satisfies it.
        for (int row : equalRows) {
            require(rows.get(row).stream().filter(chart -> chart.slot().overlay() == null)
                    .map(chart -> chart.slot().weight()).distinct().count() == 1, "等宽组件需要相同的宽度权重。");
        }
        for (int row : wholeRows) {
            require(rows.get(row).stream().filter(chart -> chart.slot().overlay() == null).count() == 1,
                    "全宽图表需要独占一行。");
        }
        authorRows = reviewedRows(authorRows, layout, userText, original, rows, queryRow);
        // Some replies quote the whole column group once instead of repeating it on the slot.
        // Only the reviewed group for that exact primary and side can supply missing evidence.
        if (!unquotedColumns.isEmpty()) {
            for (var hint : authorRows) {
                if (hint.has("stack")) unquotedColumns.remove(hint.get("key").textValue(), hint.get("anchor").textValue());
            }
            require(unquotedColumns.isEmpty(), "仪表板分栏主图须在 anchorQuote 或对应的分栏组中逐字引用作者要求。");
        }
        // A quoted column group can join split dashboard rows before the final overlay check.
        if (!dashboard || authorRows.isEmpty())
            require(VisualizationPlanValidator.validOverlays(canvasType, rows.values().stream().flatMap(List::stream).toList()),
                    dashboard ? "分栏主图与另一列的分析图必须在同一 row，只在主图上设置 anchor。指标、明细表和查询单独排列。"
                            : "大屏悬浮指标应指定同一行的分析图为底图，每张底图最多关联一个悬浮指标。");
        if (!authorRows.isEmpty() || queryRow != null && rows.containsKey(queryRow)) {
            var anchored = applyAuthorRows(original, surface, rows, queryRow, authorRows);
            require(VisualizationPlanValidator.validOverlays(canvasType, anchored.charts()),
                    dashboard ? "左右分栏是同一区内的位置关系，不应再用 authorRows 把主图与辅助图拆开或锁成一排。"
                            : "叠放的组件必须位于同一指定行。");
            return designer == null ? anchored : designer.apply(anchored, design);
        }
        var ordered = rows.values().stream().flatMap(List::stream).toList();
        String capacity = placementProblem(surface, ordered, queryRow, surface.queryHeight(queries));
        require(capacity == null, capacity);
        var positioned = withPositions(original, ordered, queryRow);
        return designer == null ? positioned : designer.apply(positioned, design);
    }

    static boolean hasOverlay(Plan plan, String key, CreationOverlay overlay) {
        return plan != null && plan.charts() != null && plan.charts().stream().anyMatch(c ->
                c.key().equals(key) && c.slot() != null && overlay.equals(c.slot().overlay()));
    }

    private static Plan applyAuthorRows(Plan plan, CreationSurface surface, TreeMap<Integer, List<Chart>> rows, Integer queryRow,
                                        JsonNode anchors) {
        var byKey = new HashMap<String, Integer>();
        var equalWidths = new HashSet<Integer>();
        var fullWidth = new HashSet<String>();
        for (var anchor : anchors) {
            String key = anchor.get("key").textValue();
            if (anchor.path("fullWidth").asBoolean(false)) fullWidth.add(key);
            var where = anchor.get("position");
            if (where == null) continue;
            int at = where.isTextual() ? -1 : where.intValue();
            byKey.put(key, at);
            if (anchor.path("equalWidth").asBoolean(false)) equalWidths.add(at);
        }
        CreationColumns.align(rows, queryRow, anchors, byKey, fullWidth, equalWidths);
        // A foreground card and its host are a single movable unit, including when splitting rows.
        var layers = new LinkedHashMap<String, Chart>();
        for (var row : rows.values()) {
            if (row.isEmpty()) continue;
            row.removeIf(c -> {
                if (c.slot() == null || c.slot().overlay() == null) return false;
                String host = c.slot().overlay().host();
                layers.put(host, c);
                if (fullWidth.remove(c.key())) fullWidth.add(host);
                Integer pinned = byKey.remove(c.key());
                if (pinned != null) {
                    Integer old = byKey.putIfAbsent(host, pinned);
                    require(old == null || pinned.equals(old), "悬浮指标与底图的指定行冲突。");
                }
                return true;
            });
        }
        // An exclusive width must survive regrouping. If another placement claims that row,
        // let the layout agent's order place the other chart. Multiple exclusive claims on the
        // same row retain their separate rows without forcing an impossible position.
        var exclusive = new HashMap<Integer, Integer>();
        fullWidth.forEach(key -> {
            var at = byKey.get(key);
            if (at != null) exclusive.merge(at, 1, Integer::sum);
        });
        byKey.entrySet().removeIf(entry -> exclusive.containsKey(entry.getValue())
                && (!fullWidth.contains(entry.getKey()) || exclusive.get(entry.getValue()) > 1));
        var counts = new HashMap<Integer, Integer>();
        byKey.values().forEach(at -> counts.merge(at, 1, Integer::sum));
        var pinned = new HashMap<Integer, List<Chart>>();
        var free = new ArrayList<List<Chart>>();
        // A query bar always occupies its own row. Insert it before a tied chart row without
        // replacing that row or discarding the specialist's remaining ordering and weights.
        var groups = new ArrayList<List<Chart>>();
        for (var entry : rows.entrySet()) {
            if (queryRow != null && entry.getKey() >= queryRow) {
                groups.add(List.of());
                queryRow = null;
            }
            var peers = new ArrayList<Chart>();
            for (var chart : entry.getValue()) {
                if (fullWidth.contains(chart.key())) groups.add(List.of(chart));
                else {
                    if (peers.isEmpty()) groups.add(peers);
                    peers.add(chart);
                }
            }
        }
        if (queryRow != null) groups.add(List.of());
        for (var row : groups) {
            if (row.isEmpty()) {
                var at = byKey.get("$query");
                if (at == null) free.add(row);
                else pinned.put(at, row);
                continue;
            }
            // A single representative keeps its same-row peers; when the author identifies several
            // charts, regroup exactly those keys even if the specialist placed them on different rows.
            var claims = new HashSet<Integer>();
            for (var chart : row) if (byKey.containsKey(chart.key())) claims.add(byKey.get(chart.key()));
            Integer representative = claims.size() == 1 ? claims.iterator().next() : null;
            if (representative != null && counts.get(representative) != 1) representative = null;
            var rest = new ArrayList<Chart>();
            for (var chart : row) {
                Integer at = byKey.getOrDefault(chart.key(), representative);
                if (at == null) rest.add(chart);
                else pinned.computeIfAbsent(at, unused -> new ArrayList<>()).add(chart);
            }
            if (!rest.isEmpty()) free.add(rest);
        }
        // Physical row numbers include the query bar. A later requested row may need another
        // unpinned row even when the specialist had put those unpinned charts side by side.
        int lastNumber = pinned.keySet().stream().mapToInt(Integer::intValue).max().orElse(0);
        while (free.size() + pinned.size() < lastNumber) {
            int largest = -1;
            for (int i = 0; i < free.size(); i++)
                if (free.get(i).size() > 1 && (largest < 0 || free.get(i).size() > free.get(largest).size())) largest = i;
            require(largest >= 0, "指定行位超出可用布局。");
            var row = free.get(largest);
            free.add(largest + 1, List.of(row.removeLast()));
        }
        int total = free.size() + pinned.size();
        boolean equalLast = equalWidths.contains(-1);
        if (pinned.containsKey(-1)) {
            require(!pinned.containsKey(total), "末行与另一条指定行位冲突。");
            pinned.put(total, pinned.remove(-1));
            if (equalLast) equalWidths.add(total);
        }
        var next = free.iterator();
        var ordered = new ArrayList<List<Chart>>(total);
        for (int at = 1; at <= total; at++) ordered.add(pinned.containsKey(at) ? pinned.get(at) : next.next());
        for (int i = 0; !layers.isEmpty() && i < ordered.size(); i++) {
            var group = new ArrayList<Chart>(ordered.get(i));
            for (var host : ordered.get(i)) if (layers.containsKey(host.key())) group.add(layers.get(host.key()));
            ordered.set(i, group);
        }
        int firstLabel = total == 65 && ordered.getFirst().isEmpty() ? 0 : 1;
        var charts = new ArrayList<Chart>();
        Integer queryLabel = null;
        for (int i = 0; i < total; i++) {
            int label = firstLabel + i;
            if (ordered.get(i).isEmpty()) { queryLabel = label; continue; }
            require(label >= 1 && label <= 64, "指定行位超出原生图表行号范围。");
            // Only corroborated author constraints can freeze a physical row. Keep the prefix of a
            // numbered row stable, but allow free analysis bands above a last-row table to reflow.
            var band = ordered.get(i);
            boolean fixed = i < lastNumber || pinned.containsKey(i + 1)
                    || band.stream().anyMatch(c -> fullWidth.contains(c.key()));
            // A single pinned focal chart places its whole band. The order has already
            // been resolved. fixedRow would additionally force every peer side by side.
            if (fixed && !equalWidths.contains(i + 1) && focalBand(band, byKey, fullWidth)) fixed = false;
            for (var chart : band) {
                int weight = equalWidths.contains(i + 1) || chart.slot() == null ? 1 : chart.slot().weight();
                var slot = chart.slot();
                charts.add(position(chart, new CreationSlot(label, weight, slot == null ? null : slot.focus(),
                        slot == null ? null : slot.overlay(), slot == null ? null : slot.anchor(), fixed ? true : null)));
            }
        }
        String capacity = placementProblem(surface, charts, queryLabel, surface.queryHeight(plan.queries()));
        require(capacity == null, capacity);
        return withPositions(plan, List.copyOf(charts), queryLabel);
    }

    private static boolean focalBand(List<Chart> band, Map<String, Integer> pinned, Set<String> fullWidth) {
        if (band.size() < 2) return false;
        boolean primary = false;
        for (var chart : band) {
            if (chart.slot() == null || chart.slot().overlay() != null || fullWidth.contains(chart.key())
                    || Set.of("indicator", "table", "detail").contains(chart.type())) return false;
            if (chart.slot().anchor() != null) {
                if (primary || !pinned.containsKey(chart.key())) return false;
                primary = true;
            } else if (pinned.containsKey(chart.key())) return false;
        }
        return primary;
    }

    record Fallback(Plan plan, String mode) { }

    static Fallback fallback(CreationSurface surface, Plan original, JsonNode authorRows) {
        var base = fallback(surface, original);
        if (authorRows == null || authorRows.isEmpty() || "capacity_limit".equals(base.mode())) return base;
        var plan = base.plan();
        boolean dashboard = surface.dashboard();
        var rows = new TreeMap<Integer, List<Chart>>();
        if ("compact".equals(base.mode())) {
            for (var chart : plan.charts()) rows.computeIfAbsent(chart.slot().row(), unused -> new ArrayList<>()).add(chart);
        } else {
            for (var row : nativeRows(plan, dashboard)) rows.put(rows.size() + 1, row);
        }
        try {
            Integer query = plan.queries() == null || plan.queries().isEmpty() ? null : 0;
            return new Fallback(applyAuthorRows(plan, surface, rows, query, authorRows), "author_rows");
        } catch (InvalidAnswer cannotFit) {
            return base;
        }
    }

    /** Keep the native wizard layout when it fits. Repack only an overflowing fixed-size screen. */
    private static Fallback fallback(CreationSurface surface, Plan original) {
        if (surface.dashboard()) return new Fallback(original, "native");
        int queryHeight = surface.queryHeight(original.queries());
        if (capacityProblem(surface, nativeRows(original, false), queryHeight) == null) return new Fallback(original, "native");

        var indicators = new ArrayList<Chart>();
        var analysis = new ArrayList<Chart>();
        for (Chart chart : original.charts()) {
            if (indicator(chart)) indicators.add(chart);
            else analysis.add(chart);
        }
        int gap = surface.gap();
        int width = surface.width() - 2 * surface.margin() + gap;
        int height = surface.height() - 2 * surface.margin() + gap;
        int maxIndicators = width / (surface.indicatorWidth() + gap);
        int maxAnalysis = width / (surface.chartWidth() + gap);
        if (maxIndicators < 1 || !analysis.isEmpty() && maxAnalysis < 1) return new Fallback(original, "capacity_limit");
        int maxAnalysisRows = Math.min(analysis.size(), height / (surface.chartHeight() + gap));
        for (int chartRows = Math.ceilDiv(analysis.size(), Math.max(1, maxAnalysis)); chartRows <= maxAnalysisRows; chartRows++) {
            for (int kpiRows = Math.ceilDiv(indicators.size(), maxIndicators); kpiRows >= 0; kpiRows--) {
                int used = Math.min(kpiRows * maxIndicators, indicators.size());
                var rows = balancedRows(indicators.subList(0, used), kpiRows);
                for (var row : balancedRows(analysis, chartRows)) {
                    int free = width - row.size() * (surface.chartWidth() + gap);
                    int end = Math.min(indicators.size(), used + free / (surface.indicatorWidth() + gap));
                    row.addAll(indicators.subList(used, end));
                    used = end;
                    rows.add(row);
                }
                if (used == indicators.size() && capacityProblem(surface, rows, queryHeight) == null) {
                    var positioned = new ArrayList<Chart>();
                    for (int i = 0; i < rows.size(); i++) {
                        for (var chart : rows.get(i)) positioned.add(position(chart, i + 1, 1));
                    }
                    return new Fallback(withPositions(original, List.copyOf(positioned), queryHeight == 0 ? null : 0), "compact");
                }
            }
        }
        return new Fallback(original, "capacity_limit");
    }

    private static boolean indicator(Chart chart) {
        return "indicator".equals(chart.type());
    }

    // Legacy unslotted screens start a new row on each group change, preserving the model's chart order.
    private static List<List<Chart>> nativeRows(Plan plan, boolean dashboard) {
        var rows = new ArrayList<List<Chart>>();
        int previousLimit = 0;
        for (Chart chart : plan.charts()) {
            int limit = dashboard ? 2 : 3;
            if (indicator(chart)) limit = 4;
            else if ("trend".equals(plan.layout()) && "line".equals(chart.type())) limit = 1;
            if (limit != previousLimit || rows.getLast().size() == limit) rows.add(new ArrayList<>());
            rows.getLast().add(chart);
            previousLimit = limit;
        }
        return rows;
    }

    private static List<List<Chart>> balancedRows(List<Chart> items, int rowCount) {
        var rows = new ArrayList<List<Chart>>(rowCount);
        int from = 0;
        for (int remaining = rowCount; remaining > 0; remaining--) {
            int end = from + Math.ceilDiv(items.size() - from, remaining);
            rows.add(new ArrayList<>(items.subList(from, end)));
            from = end;
        }
        return rows;
    }

    // Some models supply actual dashboard columns instead of relative weights.
    // Only a complete row with an exact ratio in the native range is unambiguous.
    private static void normalizeGridWeights(List<Chart> row, int columns) {
        int max = row.stream().mapToInt(chart -> chart.slot().weight()).max().orElse(0);
        if (max <= 12) return;
        require(row.stream().mapToInt(chart -> chart.slot().weight()).sum() == columns,
                "宽度权重为 1 至 12 的整数。使用实际列数时必须填满整行。");
        int unit = row.stream().map(chart -> BigInteger.valueOf(chart.slot().weight()))
                .reduce(BigInteger.ZERO, BigInteger::gcd).intValueExact();
        require(max / unit <= 12, "请按 1 至 12 的整数比例提供行内宽度。");
        row.replaceAll(chart -> position(chart, chart.slot().row(), chart.slot().weight() / unit));
    }

    private static Chart position(Chart chart, int row, int weight) {
        var old = chart.slot();
        return position(chart, old == null ? new CreationSlot(row, weight)
                : new CreationSlot(row, weight, old.focus(), old.overlay(), old.anchor(), old.fixedRow()));
    }

    static Chart position(Chart chart, CreationSlot slot) {
        return new Chart(chart.key(), chart.title(), chart.type(), chart.datasetId(), chart.dimensions(), chart.metrics(),
                chart.filters(), chart.basis(), chart.questions(), slot, chart.limit());
    }

    private static Plan withPositions(Plan original, List<Chart> ordered, Integer queryRow) {
        var positionedQueries = original.queries() == null ? List.<Query>of() : original.queries().stream()
                .map(q -> new Query(q.key(), q.title(), q.datasetId(), q.fieldId(), q.control(), q.targets(), q.defaults(), queryRow))
                .toList();
        return new Plan(original.name(), original.layout(), original.theme(), ordered, positionedQueries,
                original.questions(), original.advice(), original.fontSize(), original.placements(), original.changes(),
                original.contextReads(), original.filterChoices(), original.deletionMovableIds(), original.route(),
                original.readingSuggestions(), original.checkFocus(), original.layoutSuggestions(),
                original.verifiedGridCandidateIds(), original.verifiedLayoutComponentIds());
    }

    private static String placementProblem(CreationSurface surface, List<Chart> charts, Integer queryRow, int queryHeight) {
        var rows = new TreeMap<Integer, List<Chart>>();
        for (var chart : charts) rows.computeIfAbsent(chart.slot().row(), unused -> new ArrayList<>()).add(chart);
        var problem = capacityProblem(surface, rows.values(), queryHeight);
        if (problem == null) return null;

        // The grid can wrap free rows. Screens can also pack consecutive analytical charts, but
        // never move them through an authored row, table, filter or overlay to make them fit.
        if (surface.dashboard()) {
            return capacityProblem(surface, rows.values().stream().filter(CreationLayoutAgent::fixed).toList(), queryHeight);
        }
        if (queryRow != null) rows.put(queryRow, List.of());
        int width = surface.width() - 2 * surface.margin() + surface.gap();
        int limit = width / (surface.chartWidth() + surface.gap());
        if (limit < 1) return problem;
        var packed = new ArrayList<List<Chart>>();
        var pending = new ArrayList<Chart>();
        for (var row : rows.values()) {
            if (!row.isEmpty() && !fixed(row) && row.stream().allMatch(c ->
                    Set.of("line", "bar", "dual", "pie").contains(c.type()))) {
                pending.addAll(row);
                continue;
            }
            packed.addAll(balancedRows(pending, Math.ceilDiv(pending.size(), limit)));
            pending.clear();
            if (!row.isEmpty()) packed.add(row);
        }
        packed.addAll(balancedRows(pending, Math.ceilDiv(pending.size(), limit)));
        return capacityProblem(surface, packed, queryHeight);
    }

    private static boolean fixed(List<Chart> row) {
        return row.stream().anyMatch(c -> Boolean.TRUE.equals(c.slot().fixedRow()) || c.slot().overlay() != null);
    }

    private static String capacityProblem(CreationSurface surface, Collection<List<Chart>> rows, int queryHeight) {
        int gap = surface.gap();
        int rowCount = rows.size() + (queryHeight > 0 ? 1 : 0);
        int requiredHeight = 2 * surface.margin() + (rowCount - 1) * gap + queryHeight;
        for (var row : rows) {
            int requiredWidth = 2 * surface.margin() - gap;
            boolean hasOverlay = false;
            boolean onlyIndicators = true;
            // Match dashboardCreationLayout. Only shrink a short, author-pinned KPI strip.
            boolean compact = surface.dashboard() && row.size() <= 4 && row.stream().allMatch(CreationLayoutAgent::indicator)
                    && row.stream().anyMatch(c -> c.slot() != null && Boolean.TRUE.equals(c.slot().fixedRow()));
            for (var chart : row) {
                if (chart.slot() != null && chart.slot().overlay() != null) {
                    hasOverlay = true;
                    continue;
                }
                boolean indicator = indicator(chart);
                onlyIndicators &= indicator;
                int width = compact ? 112 : indicator ? surface.indicatorWidth() : surface.chartWidth();
                requiredWidth += gap + (surface.dashboard()
                        ? Math.min(surface.columns(), Math.ceilDiv(width * surface.columns(), surface.width())) : width);
            }
            if (requiredWidth > (surface.dashboard() ? surface.columns() : surface.width()))
                return "同行图表超过可读宽度，请调整分行。";
            requiredHeight += onlyIndicators ? surface.indicatorHeight() : hasOverlay
                    ? Math.max(360, surface.chartHeight() + 100) : surface.chartHeight();
        }
        return surface.dashboard() || requiredHeight <= surface.height() ? null : "各行的最小高度与间距已超过一屏，请调整分行。";
    }

    private static int integer(JsonNode value, int min, int max) {
        require(value.isIntegralNumber() && value.canConvertToInt() && value.intValue() >= min && value.intValue() <= max,
                "行号和宽度权重必须是协议范围内的整数。");
        return value.intValue();
    }

    private static void require(boolean valid, String reason) {
        if (!valid) throw new InvalidAnswer(reason);
    }
}

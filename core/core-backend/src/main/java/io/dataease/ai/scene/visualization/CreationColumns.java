package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Chart;
import io.dataease.api.ai.conversation.AiVisualizationDtos.CreationSlot;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Plan;

import java.util.*;

/** A quoted column group occupies one analysis band. Only its secondary column wraps. */
record CreationColumns(String primary, String side, List<String> stack) {
    static boolean valid(JsonNode hint, String text, Plan plan) {
        var stack = hint.path("stack");
        if (hint.size() != 4 || !hint.path("key").isTextual() || !Set.of("left", "right").contains(hint.path("anchor").asText(""))
                || !stack.isArray() || stack.isEmpty() || stack.size() > 6
                || !VisualizationIntentRouter.quoted(hint.get("quote"), text)) return false;
        var keys = new HashSet<String>();
        keys.add(hint.get("key").textValue());
        for (var key : stack) if (!key.isTextual() || !keys.add(key.textValue())) return false;
        for (var chart : plan.charts()) if (analytical(chart)) keys.remove(chart.key());
        return keys.isEmpty();
    }

    private static boolean analytical(Chart chart) {
        return chart.type() != null && !Set.of("indicator", "detail", "table").contains(chart.type())
                && (chart.slot() == null || chart.slot().overlay() == null);
    }

    static void align(TreeMap<Integer, List<Chart>> rows, Integer query, JsonNode hints,
                      Map<String, Integer> positions, Set<String> exclusive, Set<Integer> equal) {
        var quotes = new HashMap<String, String>();
        var groups = new ArrayList<CreationColumns>();
        boolean explicit = false;
        for (var hint : hints) {
            String key = hint.path("key").asText();
            if (hint.has("stack")) {
                explicit = true;
                var peers = new ArrayList<String>();
                hint.get("stack").forEach(peer -> peers.add(peer.textValue()));
                // A separately pinned peer is an independent instruction. Only the legacy
                // shape below provides evidence for converting peer positions to a stack.
                if (peers.stream().noneMatch(positions::containsKey)) {
                    groups.add(new CreationColumns(key, hint.get("anchor").textValue(), peers));
                }
            } else if (hint.has("position")) quotes.put(key, hint.path("quote").asText());
        }
        // Older replies sometimes number the two side panels as consecutive page rows.
        // Only reconcile an anchored main chart and peers sharing exactly one separate
        // piece of evidence. Distinct row instructions are independent constraints.
        if (!explicit) {
            for (var row : rows.values()) for (var chart : row) {
                var slot = chart.slot();
                Integer at = positions.get(chart.key());
                if (slot == null || slot.anchor() == null || "center".equals(slot.anchor()) || at == null || at < 1) continue;
                var peer = row.stream().filter(c -> !chart.key().equals(c.key()) && at.equals(positions.get(c.key())))
                        .findFirst().orElse(null);
                if (peer == null || !quotes.containsKey(peer.key()) || Objects.equals(quotes.get(chart.key()), quotes.get(peer.key()))) continue;
                var stack = quotes.keySet().stream().filter(key -> quotes.get(peer.key()).equals(quotes.get(key)))
                        .sorted(Comparator.comparingInt(positions::get)).toList();
                if (stack.size() < 2 || stack.size() > 6 || !peer.key().equals(stack.getFirst())) continue;
                boolean adjacent = true;
                for (int i = 0; i < stack.size(); i++) adjacent &= positions.get(stack.get(i)) == at + i;
                if (adjacent) groups.add(new CreationColumns(chart.key(), slot.anchor(), stack));
            }
        }
        var seen = new HashSet<String>();
        for (var group : groups) {
            if (!seen.add(group.primary()) || group.stack().stream().anyMatch(key -> !seen.add(key))) return;
        }
        for (var group : groups) group.align(rows, query, positions, exclusive, equal);
    }

    private void align(TreeMap<Integer, List<Chart>> rows, Integer query, Map<String, Integer> positions,
                       Set<String> exclusive, Set<Integer> equal) {
        var keys = new LinkedHashSet<String>();
        keys.add(primary);
        keys.addAll(stack);
        var members = new HashMap<String, Chart>();
        var labels = new TreeSet<Integer>();
        rows.forEach((label, row) -> {
            for (var chart : row) if (keys.contains(chart.key())) {
                labels.add(label);
                members.put(chart.key(), chart);
            }
        });
        if (!keys.equals(members.keySet()) || !Collections.disjoint(keys, exclusive)
                || query != null && query >= labels.first() && query <= labels.last()) return;
        for (var row : rows.subMap(labels.first(), true, labels.last(), true).values()) {
            for (var chart : row) {
                if (!keys.contains(chart.key()) || !analytical(chart)
                        || positions.containsKey(chart.key()) && equal.contains(positions.get(chart.key()))) return;
                if (chart.slot() != null && chart.slot().anchor() != null
                        && (!primary.equals(chart.key()) || !side.equals(chart.slot().anchor()))) return;
            }
        }
        var band = new ArrayList<Chart>();
        for (var key : keys) {
            var chart = members.get(key);
            boolean lead = primary.equals(key);
            int weight = chart.slot() != null ? chart.slot().weight() : lead ? 2 : 1;
            band.add(CreationLayoutAgent.position(chart, new CreationSlot(labels.first(), weight, lead ? true : null,
                    null, lead ? side : null, null)));
        }
        labels.forEach(rows::remove);
        rows.put(labels.first(), band);
        stack.forEach(positions::remove);
    }
}

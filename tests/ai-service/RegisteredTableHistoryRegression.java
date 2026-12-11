package io.dataease.ai.engine.conversation;

import java.util.List;
import java.util.Map;

public final class RegisteredTableHistoryRegression {
    public static void verify(AiConversationScene scene, AiConversationScene.Context context) {
        var legacy = "search_semantics";
        var current = "search_registered_tables";
        for (String recorded : List.of(legacy, current)) {
            var step = new AiConversationScene.HistoricalStep(1, "search", recorded, "SUCCEEDED",
                    Map.of("terms", "orders"), "{\"tables\":[],\"more\":false}", null);
            var history = new EditorStepHistory();
            history.record("answer", context, List.of(step));
            for (String action : List.of(legacy, current, "search_physical_tables")) {
                var result = EditorStepSearch.find(history.answers(), scene,
                        Map.of("action", action, "subject", "*", "fields", "*", "selection", "latest"));
                if ("search_physical_tables".equals(action)) {
                    if (!"MISSING".equals(result.get("lookup"))) throw new AssertionError(result);
                } else if (!"FOUND".equals(result.get("lookup")) || !recorded.equals(result.get("action"))
                        || !"SUCCEEDED".equals(result.get("status"))) {
                    throw new AssertionError("Looking up " + action + " in history recorded as " + recorded + ": " + result);
                }
            }
        }
        var history = new EditorStepHistory();
        var fields = "get_table_fields";
        var parameters = Map.of("table", "\"sales-test\".\"REL_ORDERS\"");
        var clues = Map.of("action", fields, "subject", "REL_ORDERS", "fields", "#names", "selection", "latest");
        for (String read : List.of("{\"status\":\"NO_MATCH\"}", "{\"table\":\"REL_ORDERS\",\"fields\":[{\"name\":\"ORDER_ID\"}]}")) {
            history.record("answer", context, List.of(new AiConversationScene.HistoricalStep(1, "read", fields,
                    "SUCCEEDED", parameters, read, null)));
            var result = EditorStepSearch.find(history.answers(), scene, clues);
            boolean matched = "FOUND".equals(result.get("lookup"));
            if (matched != read.contains("ORDER_ID")) throw new AssertionError(result);
        }
        var steps = history.answers().getFirst().steps();
        var completed = new EditorDialogue.Exchange("orders", "Which orders?", Map.of("status", "COMPLETED"));
        history.complete("answer", steps, completed);
        if (!history.previousReadTables(context).equals(List.of("REL_ORDERS"))) throw new AssertionError("Missing canonical table");
        for (var changed : List.of(
                new AiConversationScene.Context("other", context.resourceName(), context.revision(), ""),
                new AiConversationScene.Context(context.resourceId(), context.resourceName(), "another-revision", ""),
                new AiConversationScene.Context(context.resourceId(), context.resourceName(), context.revision(), "", null, !context.isCross()))) {
            if (!history.previousReadTables(changed).isEmpty()) throw new AssertionError("Table crossed its original target");
        }
        history.record("later", context, List.of());
        history.complete("later", steps, new EditorDialogue.Exchange("orders", "", Map.of("status", "CANCELLED")));
        if (!history.previousReadTables(context).isEmpty()) throw new AssertionError("Interrupted answer promoted an earlier table");
        history.complete("later", List.of(new AiConversationScene.HistoricalStep(1, "miss", fields, "SUCCEEDED",
                parameters, "{\"status\":\"NO_MATCH\"}", null)), completed);
        if (!history.previousReadTables(context).isEmpty()) throw new AssertionError("Missing field read promoted an earlier table");
    }
}

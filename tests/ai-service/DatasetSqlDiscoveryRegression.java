package io.dataease.ai;

import com.fasterxml.jackson.databind.JsonNode;
import io.dataease.extensions.datasource.dto.DatasetTableDTO;
import io.dataease.extensions.datasource.dto.TableField;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static io.dataease.ai.ToolConversationRegression.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/** Empty registrations, real H2 metadata and a controlled model using the ordinary SQL editor. */
final class DatasetSqlDiscoveryRegression {
    private static final String SQL = "SELECT id, account, name FROM per_user ORDER BY id";
    private static final String PARCEL_SQL = "SELECT tracking_no FROM parcel_archive";
    private static final String ARCHIVE_OPTION = "归档运单（附 dispatch_notes）";

    static List<DatasetTableDTO> tables(Connection database) throws SQLException {
        var tables = new ArrayList<DatasetTableDTO>();
        try (var rows = database.getMetaData().getTables(null, database.getSchema(), "%", new String[]{"TABLE"})) {
            while (rows.next()) {
                var table = new DatasetTableDTO();
                table.setTableName(rows.getString("TABLE_NAME"));
                table.setName(rows.getString("REMARKS"));
                tables.add(table);
            }
        }
        return tables;
    }

    static List<TableField> fields(Connection database, String table) throws SQLException {
        var fields = new ArrayList<TableField>();
        try (var statement = database.prepareStatement("SELECT column_name, data_type FROM information_schema.columns "
                + "WHERE table_schema = CURRENT_SCHEMA AND table_name = ? ORDER BY ordinal_position")) {
            statement.setString(1, table);
            try (var rows = statement.executeQuery()) {
                while (rows.next()) {
                    var field = new TableField();
                    field.setOriginName(rows.getString(1));
                    field.setFieldType(rows.getString(2));
                    fields.add(field);
                }
            }
        }
        return fields;
    }

    static String respond(JsonNode request) throws Exception {
        var messages = request.path("messages");
        var last = messages.path(messages.size() - 1);
        if ("user".equals(last.path("role").asText()))
            return call("registered", "search_registered_tables", "{\"terms\":\"用户,user\"}");
        var result = JSON.readTree(last.path("content").asText());
        String id = last.path("tool_call_id").asText();
        var candidates = result.path("candidates").findValuesAsText("table");
        switch (id) {
            case "registered" -> {
                if (result.path("tables").isArray() && result.path("tables").isEmpty())
                    return call("chinese", "search_physical_tables", "{\"terms\":\"用户\"}");
            }
            case "chinese" -> {
                if (result.path("more").asBoolean() && candidates.size() == 5 && candidates.contains("user_log")
                        && !candidates.contains("per_user"))
                    return call("english", "search_physical_tables", "{\"terms\":\"user\"}");
            }
            case "english" -> {
                if (candidates.containsAll(List.of("per_user", "per_user_role")) && !candidates.contains("user_log")
                        && result.path("previouslyReturned").asInt() == 1
                        && result.path("candidates").findValuesAsText("comment").stream().allMatch(String::isBlank))
                    return call("repeat", "search_physical_tables", "{\"terms\":\"user\"}");
            }
            case "repeat", "casefold" -> {
                if (candidates.isEmpty() && result.path("previouslyReturned").asInt() == 3) {
                    if ("repeat".equals(id)) return call("casefold", "search_physical_tables", "{\"terms\":\"USER\"}");
                    return call("roles", "get_table_fields", "{\"table\":\"per_user_role\"}");
                }
            }
            case "roles" -> {
                if (result.path("fields").findValuesAsText("name").equals(List.of("user_id", "role_id")))
                    return call("users", "get_table_fields", "{\"table\":\"per_user\"}");
            }
            case "users" -> {
                if (result.path("fields").findValuesAsText("name").equals(List.of("id", "account", "name")))
                    return call("offer", "propose_sql", JSON.writeValueAsString(Map.of("sql", SQL)));
            }
        }
        return frame(Map.of("content", "字段或检索证据不足，步骤 " + id + "。"), "stop");
    }

    static String parcelReply(JsonNode request, boolean clicked) throws Exception {
        var messages = request.path("messages");
        var last = messages.get(messages.size() - 1);
        if ("user".equals(last.path("role").asText())) {
            String question = last.path("content").asText();
            if (!question.startsWith("{") || !JSON.readTree(question).has("earlierDialogue"))
                return call("current", "get_table_fields", "{\"table\":\"parcel_current\"}");
            var input = JSON.readTree(question);
            var previousTables = new HashSet<String>();
            var readTables = input.path("previousReadTables");
            if (readTables.isArray()) readTables.forEach(table -> previousTables.add(table.textValue()));
            if (previousTables.equals(Set.of("parcel_current", "parcel_archive"))
                    && (clicked ? input.has("choice") : List.of("1", "　１　").contains(input.path("userMessage").asText()))) {
                if (clicked) return call("unchecked-label", "get_table_fields", "{\"table\":\"dispatch_notes\"}");
                return call("selected", "get_table_fields", "{\"table\":\"parcel_archive\"}");
            }
        } else {
            var result = JSON.readTree(last.path("content").asText());
            switch (last.path("tool_call_id").asText()) {
                case "current" -> {
                    return call("archive", "get_named_table_fields", "{\"table\":\"parcel_archive\",\"fields\":\"parcel_no\"}");
                }
                case "archive" -> {
                    if (result.path("fields").findValuesAsText("name").equals(List.of("parcel_no"))) {
                        String question = "您要哪本台账？\n1. " + ARCHIVE_OPTION + "\n2. 在途运单";
                        return frame(Map.of("content", clicked ? question : question + "\n回复 1 或 2 即可。"), "stop");
                    }
                }
                case "unchecked-label" -> {
                    if ("table_outside_task".equals(result.path("code").asText()))
                        return call("selected", "get_table_fields", "{\"table\":\"parcel_archive\"}");
                }
                case "selected" -> {
                    if (result.path("fields").findValuesAsText("name").equals(List.of("tracking_no")))
                        return call("offer", "propose_sql", JSON.writeValueAsString(Map.of("sql", PARCEL_SQL)));
                }
            }
        }
        return frame(Map.of("content", "未取得本轮选中表的字段。"), "stop");
    }

    private static void verifyParcelChoice(MockMvc mvc, AtomicReference<String> mode, Connection database, String reply) throws Exception {
        boolean clicked = reply.equals(ARCHIVE_OPTION);
        var opening = new LinkedHashMap<String, Object>(Map.of("scene", "dataset-sql", "resourceId", "11",
                "editorId", "parcel-" + clicked, "sql", ""));
        var session = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                .content(JSON.writeValueAsBytes(opening))).andReturn().getResponse().getContentAsByteArray());
        mode.set(clicked ? "sql-parcels-click" : "sql-parcels-typed");
        try (var statement = database.createStatement()) {
            var first = terminal(mvc, start(mvc, session, "列出 parcel_current 或 parcel_archive 的运单"));
            if (!first.at("/result/text").asText().contains(ARCHIVE_OPTION)) throw new AssertionError(first);
            statement.execute("ALTER TABLE parcel_archive RENAME COLUMN parcel_no TO tracking_no");
            opening.put("previousSessionId", session.path("sessionId").asText());
            session = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                    .content(JSON.writeValueAsBytes(opening))).andReturn().getResponse().getContentAsByteArray());
            var path = "/ai/conversations/" + session.path("sessionId").asText() + "/executions";
            var follow = new LinkedHashMap<String, Object>(Map.of("contextVersion", session.path("contextVersion").asText(),
                    "text", clicked ? "第 1 次回答的选项 1，" + ARCHIVE_OPTION : reply));
            if (clicked) follow.put("choice", Map.of("answerNumber", 1, "optionNumber", 1, "text", ARCHIVE_OPTION));
            var execution = JSON.readTree(mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON)
                    .content(JSON.writeValueAsBytes(follow))).andReturn().getResponse().getContentAsByteArray());
            var second = terminal(mvc, path + "/" + execution.path("executionId").asText());
            if (!"COMPLETED".equals(second.path("status").asText()) || !PARCEL_SQL.equals(second.at("/result/sql").asText())
                    || !second.at("/result/evidence").findValuesAsText("table").equals(List.of("parcel_archive")))
                throw new AssertionError("Expected fresh archive fields after the author's selection: " + second);
            statement.execute("ALTER TABLE parcel_archive RENAME COLUMN tracking_no TO parcel_no");
        } finally {
            mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
        }
    }

    static void verify(MockMvc mvc, AtomicReference<String> mode, AtomicReference<Connection> fixture) throws Exception {
        try (var database = DriverManager.getConnection("jdbc:h2:mem:discovery;MODE=MySQL;DATABASE_TO_LOWER=TRUE");
             var statement = database.createStatement()) {
            statement.execute("CREATE TABLE per_user(id BIGINT, account VARCHAR(20), name VARCHAR(20))");
            statement.execute("CREATE TABLE per_user_role(user_id BIGINT, role_id BIGINT)");
            statement.execute("INSERT INTO per_user VALUES (1, 'a01', 'Alpha'), (2, 'a02', 'Beta')");
            statement.execute("INSERT INTO per_user_role VALUES (1, 10), (1, 20)");
            statement.execute("CREATE TABLE user_log(event_id BIGINT)");
            statement.execute("COMMENT ON TABLE user_log IS '用户'");
            for (int i = 0; i < 6; i++) statement.execute("CREATE TABLE 用户快照_" + i + "(snapshot_id BIGINT)");
            fixture.set(database);
            mode.set("sql-user-discovery");
            var session = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                    .content(JSON.writeValueAsBytes(Map.of("scene", "dataset-sql", "resourceId", "11",
                            "editorId", "user-discovery", "sql", "")))).andReturn().getResponse().getContentAsByteArray());
            try {
                var answer = terminal(mvc, start(mvc, session, "查询所有用户"));
                String sql = answer.at("/result/sql").asText();
                if (!"COMPLETED".equals(answer.path("status").asText()) || !SQL.equals(sql)
                        || answer.path("suggestions").size() != 1 || !sql.equals(answer.at("/suggestions/0/sql").asText())
                        || !answer.at("/result/evidence").findValuesAsText("table").equals(List.of("per_user")))
                    throw new AssertionError("Expected an applicable SQL suggestion based on both inspected structures: " + answer);
                var searches = answer.path("events").findParents("callId").stream()
                        .filter(tool -> "SUCCEEDED".equals(tool.path("status").asText())
                                && "search_physical_tables".equals(tool.path("name").asText())).toList();
                if (searches.size() != 4) throw new AssertionError("Expected four physical search events: " + searches);
                for (var search : searches.subList(2, 4)) {
                    var details = JSON.readTree(search.path("result").asText());
                    if (details.path("previouslyReturned").asInt() != 3 || !details.path("message").asText().contains("3")
                            || details.has("tables") || details.has("candidates"))
                        throw new AssertionError("The author should see a repeat count and explanation without repeated table names: " + details);
                }
                try (var rows = statement.executeQuery(sql)) {
                    var found = new ArrayList<List<String>>();
                    while (rows.next()) found.add(List.of(rows.getString("id"), rows.getString("account"), rows.getString("name")));
                    if (!found.equals(List.of(List.of("1", "a01", "Alpha"), List.of("2", "a02", "Beta"))))
                        throw new AssertionError("All users must appear exactly once regardless of role assignments: " + found);
                }
                var audit = JSON.readTree(mvc.perform(get("/ai/audit/" + answer.path("executionId").asText() + "/entries"))
                        .andReturn().getResponse().getContentAsByteArray()).path("items");
                var names = audit.findParents("kind").stream().filter(row -> "TOOL".equals(row.path("kind").asText()))
                        .map(row -> row.path("toolName").asText()).toList();
                if (!names.containsAll(List.of("search_physical_tables", "get_table_fields", "propose_sql"))
                        || !audit.findValuesAsText("kind").contains("MODEL"))
                    throw new AssertionError("Discovery, field inspection and the proposal should be traceable in the audit");
            } finally {
                mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
            }
            statement.execute("CREATE TABLE parcel_current(parcel_no BIGINT)");
            statement.execute("CREATE TABLE parcel_archive(parcel_no BIGINT)");
            statement.execute("CREATE TABLE dispatch_notes(note VARCHAR(40))");
            for (String reply : List.of("1", "　１　", ARCHIVE_OPTION)) verifyParcelChoice(mvc, mode, database, reply);
            System.out.println("PASS reopened SQL editor: free-text numeric reply and clicked option reuse inspected tables, recheck renamed fields and reject unchecked label names");
        } finally {
            fixture.set(null);
            mode.set("general");
        }
        System.out.println("PASS 查询所有用户: empty registrations, bilingual incremental discovery, two field reads, verified SQL and two H2 rows");
    }
}

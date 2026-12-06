package io.dataease.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.ai.dialect.AiQueryDialect;
import io.dataease.ai.engine.conversation.AiConversationScene;
import io.dataease.ai.scene.sql.AiDatasetSqlScene;
import io.dataease.ai.tool.datasource.AiDatasourceTools;
import io.dataease.ai.tool.datasource.DatasetSqlSemanticTools;
import io.dataease.api.ai.conversation.AiConversationDtos.Open;
import io.dataease.api.ai.conversation.AiConversationDtos.Tool;
import io.dataease.dao.auto.entity.CoreDatasource;
import io.dataease.datasource.manage.EngineManage;
import io.dataease.i18n.Translator;
import org.springframework.context.support.StaticMessageSource;

import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/** Desktop routing, model-facing references and the values of the resulting drafts on H2. */
public final class H2DialectRegression {
    private static final ObjectMapper JSON = new ObjectMapper();

    public static void main(String[] args) throws Exception {
        new Translator().setMessageSource(new StaticMessageSource());
        var source = new AtomicReference<>("h2");
        var metadata = new AiDatasourceTools(null, null, null, null) {
            @Override public Datasource resolve(String id) {
                return new Datasource(id, "Orders", "1", source.get());
            }
            @Override public TableFields fields(Scope scope, String table, boolean nativeType) {
                return new TableFields(table, List.of(new Field("ID", "DECIMAL", "")));
            }
            @Override public TableFields editorFields(Scope scope, String table) {
                require("orders".equals(table), "Unexpected physical table " + table);
                return new TableFields(table, List.of(new Field("sold", "DATE", ""), new Field("price", "DECIMAL", "")));
            }
        };
        var dialects = new AiQueryDialect(new EngineManage() {
            @Override public CoreDatasource deEngine() {
                var engine = new CoreDatasource();
                engine.setType("h2");
                return engine;
            }
        }, null);
        var sql = new AiDatasetSqlScene(metadata, dialects, new DatasetSqlSemanticTools(metadata, DatasetSqlSemanticRegression.registry()), null);
        var fixture = new CalcFieldRegression();
        // Permission and draft preview are fixture boundaries. Execute the returned expression on H2 below.
        fixture.previewMode = "calc-column-policy";
        var field = fixture.scene(metadata, dialects);
        try (var connection = DriverManager.getConnection("jdbc:h2:mem:orders;MODE=MySQL;CASE_INSENSITIVE_IDENTIFIERS=TRUE;DATABASE_TO_UPPER=FALSE");
             var statement = connection.createStatement()) {
            statement.execute("CREATE TABLE orders (sold DATE, price DECIMAL(8,2))");
            statement.execute("INSERT INTO orders VALUES (DATE '2024-01-31', 10.40), (DATE '2025-01-01', 25.51)");
            for (var type : List.of("h2", "Excel", "ExcelRemote", "API")) {
                source.set(type);
                for (var scene : List.<AiConversationScene>of(sql, field)) {
                    Open request = scene == sql ? new Open(scene.code(), "11", "orders", "", null, null, false)
                            : JSON.readValue(CalcFieldRegression.opening(), Open.class);
                    var context = scene.resolve(request);
                    var turn = scene.beginTurn(context);
                    for (var entry : Map.of("自然年月", "date", "四舍五入", "ROUND(", "CHARACTER_LENGTH", "CHAR_LENGTH").entrySet()) {
                        var listing = JSON.readTree(turn.execute("list_dialect_topics", Map.of("query", entry.getKey(), "offset", "0"), () -> {}, Long.MAX_VALUE));
                        require("H2".equals(listing.path("dialect").asText()), type + " routed to " + listing);
                        var id = listing.path("topics").path(0).path("id").asText();
                        require(!id.isEmpty(), type + " missing topic " + entry.getKey());
                        var article = JSON.readTree(turn.execute("read_dialect_guide", Map.of("topic", id), () -> {}, Long.MAX_VALUE));
                        require(entry.getKey().equals("自然年月")
                                ? id.equals("date") && article.path("date").asText().contains("DATE_TRUNC")
                                : article.path("body").asText().contains(entry.getValue()), scene.code() + " missing " + entry.getKey());
                    }
                    Open cross = scene == sql ? new Open(scene.code(), "11", "orders", "", null, null, true)
                            : JSON.readValue(CalcFieldRegression.opening().replace("\"isCross\":false", "\"isCross\":true"), Open.class);
                    var crossTurn = scene.beginTurn(scene.resolve(cross));
                    var crossGuide = JSON.readTree(crossTurn.execute("read_dialect_guide", Map.of("topic", "desktop-mode"), () -> {}, Long.MAX_VALUE));
                    require("Apache Calcite".equals(crossGuide.path("dialect").asText())
                            && "UNKNOWN_TOPIC".equals(crossGuide.path("status").asText()), crossGuide.toString());
                    if (!type.equals("h2")) continue;
                    if (scene == sql) {
                        String template = JSON.readTree(turn.execute("read_sql_guide", Map.of("topic", "monthly"), () -> {}, Long.MAX_VALUE)).path("example").asText();
                        String expression = "DATE_TRUNC(MONTH, date_column)";
                        require(template.contains(expression), template);
                        String bucket = expression.replace("date_column", "\"sold\"");
                        String query = "WITH monthly AS (SELECT " + bucket + " AS period, SUM(\"price\") AS total FROM \"orders\" GROUP BY "
                                + bucket + ") SELECT period, SUM(total) OVER (ORDER BY period) AS running FROM monthly ORDER BY period";
                        turn.execute("get_table_fields", Map.of("table", "orders"), () -> {}, Long.MAX_VALUE);
                        var result = JSON.readTree(turn.execute("propose_sql", Map.of("sql", query), () -> {}, Long.MAX_VALUE));
                        require("NOT_RUN".equals(result.path("status").asText()), result.toString());
                        var unproved = JSON.readTree(turn.execute("propose_sql", Map.of("sql", query.replace("\"sold\"", "\"missing_date\"")),
                                () -> {}, Long.MAX_VALUE));
                        require("column_unchecked".equals(unproved.path("code").asText()), unproved.toString());
                        var values = new ArrayList<String>();
                        try (var rows = statement.executeQuery(query)) {
                            while (rows.next()) values.add(rows.getDate(1) + "=" + rows.getBigDecimal(2));
                        }
                        require(values.equals(List.of("2024-01-01=10.40", "2025-01-01=35.91")), values.toString());
                    } else {
                        var arguments = Map.of("expression", "ROUND([Price], 0)", "name", "Whole price", "groupType", "q", "deType", "2");
                        String response = turn.execute("propose_calc_field", arguments, () -> {}, Long.MAX_VALUE);
                        var result = scene.result(context, "", List.of(new Tool("calc", "propose_calc_field", "SUCCEEDED", arguments, response)), "node", "draft");
                        require(scene.applicable(result), response);
                        String bound = result.calcField().boundExpression();
                        require(bound.contains("[102]"), bound);
                        try (var rows = statement.executeQuery("SELECT " + bound.replace("[102]", "price") + " FROM orders ORDER BY sold")) {
                            require(rows.next() && rows.getInt(1) == 10 && rows.next() && rows.getInt(1) == 26 && !rows.next(), bound);
                        }
                    }
                }
            }
            System.out.println("PASS both editor tools on desktop H2/direct and imported data, monthly window totals and applied rounding values");
        } finally {
            field.close();
        }
    }

    private static void require(boolean condition, String failure) {
        if (!condition) throw new AssertionError(failure);
    }
}

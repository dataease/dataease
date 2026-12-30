package io.dataease.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.ai.dialect.AiQueryDialect;
import io.dataease.ai.engine.conversation.AiConversationScene;
import io.dataease.ai.scene.sql.AiDatasetSqlScene;
import io.dataease.ai.support.AiErrors;
import io.dataease.ai.tool.datasource.AiDatasourceTools;
import io.dataease.ai.tool.datasource.DatasetSqlSemanticTools;
import io.dataease.api.ai.conversation.AiConversationDtos.Open;
import io.dataease.api.ai.conversation.AiConversationDtos.Tool;
import io.dataease.extensions.datasource.api.PluginManageApi;
import io.dataease.extensions.datasource.factory.ProviderFactory;
import io.dataease.extensions.datasource.plugin.DataEaseDatasourcePlugin;
import io.dataease.i18n.Translator;
import org.springframework.context.support.StaticMessageSource;

import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.jar.JarFile;

/** Re-register the same connector in fresh host JVMs, as a product plugin update takes effect on restart. */
final class PluginTopicEditorRegression {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String TYPE = "orders-release";
    private static final String FIRST_TITLE = "Order pages";
    private static final String SECOND_TITLE = "Order pages by key";

    static void restartWithNewArticles(Path jar) throws Exception {
        var topics = new HashMap<String, byte[]>();
        var revisions = Files.createTempFile("de-plugin-editor-revisions", ".txt");
        try {
            verifyReleases(jar, topics, revisions);
        } finally {
            Files.deleteIfExists(revisions);
        }
    }

    private static void verifyReleases(Path jar, Map<String, byte[]> topics, Path revisions) throws Exception {
        List<String> prior = List.of();
        for (String release : List.of("undocumented", "initial", "upgrade", "relabel", "remove")) {
            switch (release) {
                case "initial" -> topics.put("order-pages", article(FIRST_TITLE, "Find the second page.",
                        "OFFSET 2 ROWS FETCH NEXT 2 ROWS ONLY returns orders 3 and 4 when ordered by order_id."));
                case "upgrade" -> {
                    topics.put("order-pages", article(SECOND_TITLE, "Continue after the previous order number.",
                            "WHERE order_id > 2 ORDER BY order_id FETCH FIRST 2 ROWS ONLY returns orders 3 and 4."));
                    topics.put("string-length", article("Length in code units", "Read for ORDER_LENGTH.",
                            "ORDER_LENGTH('abc') returns 3 code units."));
                }
                case "remove" -> topics.remove("order-pages");
                case "relabel" -> topics.put("order-pages", article("Keyset order pages", "Find a page by the last order number.",
                        "WHERE order_id > 2 ORDER BY order_id FETCH FIRST 2 ROWS ONLY returns orders 3 and 4."));
            }
            String base = release.equals("undocumented") || release.equals("initial") ? "" : "mysql";
            PluginJarDialectRegression.writeJar(jar, TYPE, base, topics);
            var child = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                    "-cp", System.getProperty("java.class.path"), PluginJarDialectRegression.class.getName(),
                    release, jar.toString(), revisions.toString()).inheritIO().start();
            if (child.waitFor() != 0) throw new AssertionError("Failed plugin registration on " + release);
            var current = Files.readAllLines(revisions);
            if (!prior.isEmpty()) {
                for (int i : List.of(0, 2)) {
                    check(!current.get(i).equals(prior.get(i)), "Native editor revision survived changed registration");
                    check(current.get(i + 1).equals(prior.get(i + 1)), "Plugin registration changed Calcite editor revision");
                }
            }
            prior = current;
        }
    }

    static void boot(String[] args) throws Exception {
        new Translator().setMessageSource(new StaticMessageSource());
        String release = args[0];
        Path jar = Path.of(args[1]);
        boolean undocumented = "undocumented".equals(release) || "legacy-no-guide".equals(release);
        boolean externalJar = "legacy".equals(release) || "legacy-no-guide".equals(release);
        String type = externalJar ? args[2] : TYPE;
        String registeredSql;
        var expected = new HashMap<String, String>();
        if (externalJar) {
            try (var loader = new URLClassLoader(new URL[]{jar.toUri().toURL()}, PluginTopicEditorRegression.class.getClassLoader());
                 var archive = new JarFile(jar.toFile())) {
                var plugin = loader.loadClass(args[3]).asSubclass(DataEaseDatasourcePlugin.class).getConstructor().newInstance();
                check(plugin.getClass().getClassLoader() == loader && type.equals(plugin.getConfig().getType())
                        && Path.of(plugin.getClass().getProtectionDomain().getCodeSource().getLocation().toURI()).toRealPath().equals(jar.toRealPath()), "Wrong plugin artifact");
                ProviderFactory.loadPlugin(type, plugin);
                var config = plugin.getConfig();
                String prefix = config.getPrefix();
                String suffix = config.getSuffix();
                registeredSql = prefix == null || suffix == null ? null
                        : "SELECT " + prefix + "ID" + suffix + " FROM " + prefix + "AI_PROBE" + suffix;
                if (undocumented) {
                    check(config.getAiSqlBaseDialect() == null && archive.stream().noneMatch(
                            entry -> entry.getName().startsWith("plugin/ai-dialect/")), "Expected an original plugin without dialect metadata or articles");
                } else {
                    for (String id : List.of("date", "identifiers")) {
                        try (var in = archive.getInputStream(archive.getJarEntry("plugin/ai-dialect/" + id + ".md"))) {
                            expected.put(id, new String(in.readAllBytes(), StandardCharsets.UTF_8).strip());
                        }
                    }
                }
            }
        } else {
            PluginJarDialectRegression.register(jar);
            registeredSql = null;
        }
        var visible = new AtomicBoolean(true);
        var allowed = new AtomicBoolean(true);
        PluginManageApi plugins = () -> visible.get() ? ProviderFactory.getDsConfigList() : List.of();
        var dialects = new AiQueryDialect(null, plugins);
        var metadata = new AiDatasourceTools(null, null, null, null) {
            String connector = type;
            @Override public Datasource resolve(String id) {
                if (!allowed.get()) throw AiErrors.error("forbidden");
                return new Datasource(id, "Orders", "same-resource-version", connector);
            }
            @Override public TableFields fields(Scope scope, String table, boolean nativeType) {
                return new TableFields(table, List.of(new Field("ID", "INTEGER", "")));
            }
            @Override public TableFields editorFields(Scope scope, String table) {
                check("AI_PROBE".equals(table), "Unexpected physical table " + table);
                return fields(scope, table, true);
            }
        };
        var sql = new AiDatasetSqlScene(metadata, dialects, new DatasetSqlSemanticTools(metadata, DatasetSqlSemanticRegression.registry()), null, DatasetSqlPreviewRegression.assistantPreview());
        var calcFixture = new CalcFieldRegression();
        var calc = calcFixture.scene(metadata, dialects);
        var revisions = new java.util.ArrayList<String>();
        try {
            for (var scene : List.<AiConversationScene>of(sql, calc)) {
                boolean checkDraft = undocumented || externalJar && scene == sql;
                var direct = open(scene, false);
                var turn = scene.beginTurn(direct);
                var catalog = list(turn, "*");
                var directory = catalog.path("topics");
                if (undocumented) {
                    var article = read(turn, "date");
                    check("NO_DIALECT_REFERENCE".equals(catalog.path("status").asText()) && directory.isArray()
                            && directory.isEmpty() && "NO_DIALECT_REFERENCE".equals(article.path("status").asText())
                            && !article.has("date") && !article.has("body"), "Undocumented plugin received a dialect article: " + catalog + article);
                    if (scene == calc) {
                        calcFixture.writable.set(false);
                        denied("forbidden", () -> scene.authorize(direct));
                        denied("forbidden", () -> propose(scene, turn, null));
                        calcFixture.writable.set(true);
                    }
                } else if (externalJar) {
                    check(directory.size() == 2, "Expected the legacy date and identifiers topics");
                    for (var item : expected.entrySet()) {
                        String intent = item.getKey().equals("date") ? "月份数字" : "物理名称";
                        var entry = list(turn, intent).path("topics").path(0);
                        check(item.getKey().equals(entry.path("id").asText()) && !entry.path("title").asText().isBlank()
                                && entry.path("whenToRead").asText().contains(intent), "Missing legacy reading condition: " + intent);
                        var guide = read(turn, item.getKey());
                        String field = item.getKey().equals("date") ? "date" : "body";
                        check(item.getValue().equals(guide.path(field).asText()), "Legacy guide differs from JAR");
                    }
                } else {
                    var matches = list(turn, "order-pages").path("topics");
                    var page = read(turn, "order-pages");
                    if (release.equals("remove")) {
                        check(matches.isEmpty() && "UNKNOWN_TOPIC".equals(page.path("status").asText()), "Removed article still visible");
                    } else {
                        String title = release.equals("initial") ? FIRST_TITLE : release.equals("upgrade") ? SECOND_TITLE : "Keyset order pages";
                        check(matches.size() == 1 && title.equals(matches.get(0).path("title").asText()) && matches.get(0).size() == 3,
                                "Incorrect catalog metadata: " + matches);
                        String example = release.equals("initial") ? "OFFSET 2 ROWS" : "WHERE order_id > 2";
                        check(page.path("body").asText().contains(example) && page.path("body").asText().contains("orders 3 and 4"),
                                "Wrong current body: " + page);
                    }
                    if (release.equals("initial")) {
                        check(directory.size() == 1, "Unexpected native topics in independent catalog");
                    } else {
                        check(list(turn, "ORDER_LENGTH").path("topics").get(0).path("id").asText().equals("string-length"), "Missing plugin function");
                        check(list(turn, "ORDER_LENGTH SUM").path("topics").findValuesAsText("id").contains("string-length"),
                                "Combined search lost the plugin function");
                        check(read(turn, "string-length").path("body").asText().equals("ORDER_LENGTH('abc') returns 3 code units."), "Inherited body overrides the plugin");
                        check(!read(turn, "identifiers").path("body").asText().isBlank(), "Missing inherited identifier topic");
                    }
                }
                if (checkDraft) checkPluginDraft(scene, direct, turn, calcFixture, registeredSql);
                denied("cross_unsupported", () -> open(scene, true));
                metadata.connector = "mysql";
                var crossContext = open(scene, true);
                revisions.add(direct.revision());
                revisions.add(crossContext.revision());
                var cross = scene.beginTurn(crossContext);
                check("Apache Calcite".equals(list(cross, "*").path("dialect").asText())
                        && "UNKNOWN_TOPIC".equals(read(cross, "order-pages").path("status").asText()), "Cross-source leaked plugin topics");
                if (checkDraft) checkPluginDraft(scene, crossContext, cross, calcFixture, null);
                metadata.connector = type;
                allowed.set(false);
                denied("forbidden", () -> list(turn, "*"));
                if (checkDraft) denied("forbidden", () -> propose(scene, turn, registeredSql));
                allowed.set(true);
                visible.set(false);
                denied("scope_changed", () -> scene.authorize(direct));
                visible.set(true);
                System.out.println("PASS " + type + " " + release + " " + scene.code() + " catalog=" + directory.findValuesAsText("id"));
            }
            if (!externalJar) Files.write(Path.of(args[2]), revisions);
        } finally {
            calc.close();
        }
    }

    private static Tool propose(AiConversationScene scene, AiConversationScene.ToolExecution turn, String nativeSql) {
        boolean sql = "dataset-sql".equals(scene.code());
        String tool = sql ? "propose_sql" : "propose_calc_field";
        var args = sql ? Map.of("sql", nativeSql == null ? "SELECT ID FROM AI_PROBE" : nativeSql)
                : Map.of("expression", "[Price] * 2", "name", "Double price", "groupType", "q", "deType", "2");
        String payload = turn.execute(tool, args, () -> {}, Long.MAX_VALUE);
        return new Tool("proposal", tool, "SUCCEEDED", args, payload);
    }

    private static void checkPluginDraft(AiConversationScene scene, AiConversationScene.Context context,
                                         AiConversationScene.ToolExecution turn, CalcFieldRegression fixture, String nativeSql) throws Exception {
        int before = fixture.previews.get();
        boolean sql = "dataset-sql".equals(scene.code());
        boolean supported = !sql || context.isCross() || nativeSql != null;
        if (sql && supported) turn.execute("get_table_fields", Map.of("table", "AI_PROBE"), () -> {}, Long.MAX_VALUE);
        var tool = propose(scene, turn, nativeSql);
        var result = scene.result(context, "", List.of(tool), "node", "draft");
        String status = JSON.readTree(tool.result()).path("status").asText();
        scene.authorize(context);
        if (!supported) {
            check("UNSUPPORTED_DIALECT".equals(status) && "EXPLANATION".equals(result.type()) && result.sql() == null,
                    "The native plugin needs a known identifier grammar before proposing SQL: " + tool.result());
            System.out.println("PASS dataset-sql undocumented native plugin explains without a suggestion");
            return;
        }
        check(scene.applicable(result), "The author must be able to apply the suggestion to the draft");
        if (sql) {
            check("PREVIEW_PASS".equals(status) && "SQL_SUGGESTION".equals(result.type()) && tool.parameters().get("sql").equals(result.sql()),
                    "Expected an unexecuted SQL draft: " + result);
        } else {
            String expected = "DETAIL_PASS";
            var field = result.calcField();
            check("CALC_FIELD_SUGGESTION".equals(result.type()) && expected.equals(status) && expected.equals(field.validation())
                            && "[Price] * 2".equals(field.expression()) && "[102] * 2".equals(field.boundExpression()),
                    "Wrong calculated-field draft: " + result);
            check(fixture.previews.get() - before == 1, "Wrong number of automatic previews");
        }
        System.out.println("PASS " + scene.code() + (context.isCross() ? " cross" : " native") + " draft=" + status);
    }

    private static AiConversationScene.Context open(AiConversationScene scene, boolean cross) throws Exception {
        var request = scene.code().equals("dataset-sql") ? new Open(scene.code(), "11", "orders", "", null, null, cross)
                : JSON.readValue(CalcFieldRegression.opening().replace("\"isCross\":false", "\"isCross\":" + cross), Open.class);
        return scene.resolve(request);
    }

    private static JsonNode list(AiConversationScene.ToolExecution turn, String query) throws Exception {
        return JSON.readTree(turn.execute("list_dialect_topics", Map.of("query", query, "offset", "0"), () -> {}, Long.MAX_VALUE));
    }

    private static JsonNode read(AiConversationScene.ToolExecution turn, String id) throws Exception {
        return JSON.readTree(turn.execute("read_dialect_guide", Map.of("topic", id), () -> {}, Long.MAX_VALUE));
    }

    private interface Checked { void run() throws Exception; }

    private static void denied(String code, Checked action) throws Exception {
        try { action.run(); throw new AssertionError("Expected " + code); }
        catch (AiErrors.Failure failure) { if (!code.equals(failure.safeCode())) throw failure; }
    }

    private static byte[] article(String title, String when, String body) {
        return ("# " + title + "\n> " + when + "\n\n" + body).getBytes(StandardCharsets.UTF_8);
    }

    private static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
}

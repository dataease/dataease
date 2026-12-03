package io.dataease.ai;

import io.dataease.extensions.datasource.api.PluginManageApi;
import io.dataease.ai.dialect.AiQueryDialect;
import io.dataease.extensions.datasource.dto.*;
import io.dataease.extensions.datasource.factory.ProviderFactory;
import io.dataease.extensions.datasource.plugin.DataEaseDatasourcePlugin;
import io.dataease.extensions.datasource.vo.DatasourceAiDialect;
import io.dataease.license.bo.F2CLicResult;
import io.dataease.license.utils.LicenseUtil;
import io.dataease.license.utils.CommonBeanFactory;
import io.dataease.exception.DEException;
import io.dataease.license.utils.JsonUtil;
import org.springframework.context.support.StaticApplicationContext;

import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

public class PluginJarDialectRegression {
    private static final PluginManageApi PLUGINS = ProviderFactory::getDsConfigList;

    public static void main(String[] args) throws Exception {
        new CommonBeanFactory().setApplicationContext(new StaticApplicationContext());
        var previous = LicenseUtil.get();
        var licensed = new F2CLicResult();
        licensed.setStatus(F2CLicResult.Status.valid);
        LicenseUtil.set(licensed);
        var jar = Files.createTempFile("de-ai-plugin", ".jar");
        try {
            if (args.length > 0) {
                PluginTopicEditorRegression.boot(args);
                return;
            }
            writeJar(jar, "single-topic", "", Map.of("order-pages", bytes("""
                    # Order pagination
                    > Read to select a page by order number.

                    ORDER BY order_id OFFSET 2 ROWS FETCH NEXT 2 ROWS ONLY returns orders 3 and 4.
                    """)));
            register(jar);
            var catalog = new AiQueryDialect(null, PLUGINS).resolve("single-topic", false);
            var page = catalog.topics().get("order-pages");
            if (!catalog.supported() || catalog.topics().size() != 1 || page == null
                    || !"Order pagination".equals(page.title()) || !page.whenToRead().contains("order number")
                    || !page.body().contains("orders 3 and 4"))
                throw new AssertionError("An independent JAR can publish a single self-described topic: " + catalog.topics());
            String literals = "\\\"".repeat(3900);
            writeJar(jar, "quoted-topic", "", Map.of("literals", bytes("# Literals\n> Read for escaped text.\n\n" + literals)));
            register(jar);
            var quotes = new AiQueryDialect(null, PLUGINS).resolve("quoted-topic", false).topics().get("literals");
            if (quotes == null || !literals.equals(quotes.body()))
                throw new AssertionError("New plugin topics share the built-in 8 KiB raw Markdown budget");
            String oldDate = "# Order calendar\n\nOrders use their booking date.";
            writeJar(jar, "orders-plugin", "pg", Map.of("date", bytes(oldDate)));
            register(jar);
            var dialect = PLUGINS.queryAiDialect("orders-plugin");
            if (dialect == null || !dialect.valid() || !"pg".equals(dialect.baseDialect())
                    || !oldDate.equals(dialect.date()) || dialect.identifiers() != null)
                throw new AssertionError("Expected the registered plugin's date override and its declared base");
            var resolver = new AiQueryDialect(null, PLUGINS);
            var inherited = resolver.resolve("orders-plugin", false).topics();
            var base = resolver.resolve("pg", false).topics();
            if (!inherited.keySet().equals(base.keySet()) || !inherited.get("identifiers").equals(base.get("identifiers"))
                    || !inherited.get("identifiers").body().contains("\"sales\".\"Orders\"")
                    || !inherited.get("identifiers").body().contains("search_path")
                    || !oldDate.equals(inherited.get("date").body()))
                throw new AssertionError("Plugins inherit assembled topics and can still replace an entire topic");
            if (JsonUtil.toJSONString(PLUGINS.queryPluginDs()).toString().contains("Order calendar"))
                throw new AssertionError("The public datasource list contains the guide");
            PluginManageApi restricted = List::of;
            if (restricted.queryAiDialect("orders-plugin") != null)
                throw new AssertionError("A registry which hides a connector must also hide its guide");
            writeJar(jar, "future-plugin", "mysql", Map.of("identifiers", bytes("New quotes"), "date", bytes("Future calendar")));
            if (!dialect.equals(PLUGINS.queryAiDialect("orders-plugin")) || PLUGINS.queryAiDialect("future-plugin") != null)
                throw new AssertionError("Replacing a file on disk must not change the active registration");
            var listed = PLUGINS.queryPluginDs().stream().filter(config -> "orders-plugin".equals(config.getType())).findFirst().orElseThrow();
            if (!"pg".equals(listed.getAiSqlBaseDialect()) || !"original".equals(listed.getStaticMap().get("item")))
                throw new AssertionError("Active descriptor changed before registration");
            listed.setType("mutated");
            listed.getStaticMap().clear();
            var reread = PLUGINS.queryPluginDs().stream().filter(config -> "orders-plugin".equals(config.getType())).findFirst().orElseThrow();
            if (!"orders-plugin".equals(reread.getType()) || !"original".equals(reread.getStaticMap().get("item")))
                throw new AssertionError("Mutating the public list changed the active registration");
            register(jar);
            var unrelated = Files.createTempFile("de-other-plugin", ".jar");
            try {
                writeJar(unrelated, "other", "mysql", Map.of());
                register(unrelated);
            } finally {
                Files.deleteIfExists(unrelated);
            }
            var future = PLUGINS.queryAiDialect("future-plugin");
            if (!future.valid() || !"Future calendar".equals(future.date()) || !"New quotes".equals(future.identifiers()))
                throw new AssertionError("A new registered provider must read its own JAR");
            for (var invalid : Map.of("empty", bytes("   "), "size", bytes("x".repeat(8193)), "escaped", bytes("\"".repeat(4100)),
                    "encoding", new byte[]{(byte) 0xff}, "control", new byte[]{0}).entrySet()) {
                String type = "invalid-" + invalid.getKey();
                writeJar(jar, type, "pg", Map.of("date", invalid.getValue()));
                register(jar);
                if (PLUGINS.queryAiDialect(type).valid() || !"Success".equals(ProviderFactory.getProvider(type).checkStatus(null)))
                    throw new AssertionError("Bad topic must disable AI and retain ordinary provider operations: " + type);
            }
            var largeCatalog = new java.util.HashMap<String, byte[]>();
            byte[] article = bytes("# Probe\n> Catalog size boundary.\n\n" + "x".repeat(8100));
            for (int n = 0; n < 500; n++) largeCatalog.put("article-" + n, article);
            writeJar(jar, "many-topics", "", largeCatalog);
            register(jar);
            if (new AiQueryDialect(null, PLUGINS).resolve("many-topics", false).topics().size() != 500)
                throw new AssertionError("Hundreds of valid articles within the catalog budget must remain available");
            for (int n = 0; n < 1040; n++) largeCatalog.put("article-" + n, article);
            writeJar(jar, "large-plugin", "mysql", largeCatalog);
            register(jar);
            if (PLUGINS.queryAiDialect("large-plugin").valid())
                throw new AssertionError("An archive over the 8 MiB catalog budget must disable its optional reference");
            writeJar(jar, "missing-metadata", "mysql", Map.of("order-pages", bytes("Undescribed new topic")));
            register(jar);
            if (PLUGINS.queryAiDialect("missing-metadata").valid())
                throw new AssertionError("An arbitrary topic must describe when to read it");
            var oldPartial = new DatasourceAiDialect("Old", null, null, "Old date only", true);
            if (!oldPartial.valid() || !"Old date only".equals(oldPartial.date()))
                throw new AssertionError("The earlier five-argument API must preserve its data");
            PluginTopicEditorRegression.restartWithNewArticles(jar);
            LicenseUtil.set(null);
            try {
                PLUGINS.queryAiDialect("orders-plugin");
                throw new AssertionError("An unlicensed reader obtained registered topics");
            } catch (DEException expected) {
                // Same license boundary as an ordinary provider lookup.
            }
            System.out.println("PASS JAR topics, version-bound registration, malformed documents, manual provider and license boundary");
        } finally {
            LicenseUtil.set(previous);
            Files.deleteIfExists(jar);
        }
    }

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    static void writeJar(Path jar, String type, String base, Map<String, byte[]> topics) throws Exception {
        String descriptor = """
                {"moduleName":"%s","config":{"name":"Orders","type":"%s","aiSqlBaseDialect":"%s","staticMap":{"item":"original"}}}
                """.formatted(type, type, base);
        String classFile = OrdersPlugin.class.getName().replace('.', '/') + ".class";
        try (var out = new JarOutputStream(Files.newOutputStream(jar));
             var compiled = OrdersPlugin.class.getClassLoader().getResourceAsStream(classFile)) {
            entry(out, classFile, compiled.readAllBytes());
            entry(out, "plugin/extensions-orders.json", bytes(descriptor));
            entry(out, "plugin/" + type + ".svg", bytes("<svg/>"));
            for (var topic : topics.entrySet()) {
                entry(out, "plugin/ai-dialect/" + topic.getKey() + ".md", topic.getValue());
            }
        }
    }

    private static void entry(JarOutputStream out, String name, byte[] bytes) throws Exception {
        out.putNextEntry(new JarEntry(name));
        out.write(bytes);
        out.closeEntry();
    }

    static void register(Path jar) throws Exception {
        try (var loader = new URLClassLoader(new URL[]{jar.toUri().toURL()}, OrdersPlugin.class.getClassLoader()) {
            DataEaseDatasourcePlugin instance() throws Exception {
                return findClass(OrdersPlugin.class.getName()).asSubclass(DataEaseDatasourcePlugin.class).getConstructor().newInstance();
            }
        }) {
            loader.instance().loadPlugin();
        }
    }

    public static class OrdersPlugin extends DataEaseDatasourcePlugin {
        @Override public List<DatasetTableDTO> getTables(DatasourceRequest request) { return List.of(); }
        @Override public ConnectionObj getConnection(DatasourceDTO datasource) { throw new UnsupportedOperationException(); }
        @Override public String checkStatus(DatasourceRequest request) { return "Success"; }
        @Override public Map<String, Object> fetchResultField(DatasourceRequest request) { return Map.of(); }
        @Override public List<TableField> fetchTableField(DatasourceRequest request) { return List.of(); }
        @Override public void hidePW(DatasourceDTO datasource) {}
    }
}

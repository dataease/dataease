import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import io.dataease.dao.auto.entity.CoreDatasource;
import io.dataease.datasource.dao.auto.entity.CoreDeEngine;
import io.dataease.datasource.dao.auto.repository.CoreDatasourceRepository;
import io.dataease.datasource.provider.ExcelUtils;
import io.dataease.exception.DEException;
import io.dataease.utils.CodingUtil;
import io.dataease.utils.EncryptUtils;
import io.dataease.utils.LocalModelUtils;
import jakarta.persistence.PersistenceException;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.slf4j.LoggerFactory;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;

import java.util.Map;
import java.util.UUID;

/** Run in its own JVM with the compiled backend, SDK and H2 on the classpath. */
public class StorageJpaRegression {
    private static final String SHEETS = """
            [{"tableName":"表一","deTableName":"sheet1","fileName":"test.xlsx"}]""";
    private static final String REMOTE = "{\"sheets\":" + SHEETS + "}";
    private static int checks;

    private static void check(boolean valid, String message) {
        if (!valid) throw new AssertionError(message);
        checks++;
    }

    private static void rejected(Runnable action) {
        try {
            action.run();
            throw new AssertionError("Expected a storage error");
        } catch (IllegalStateException expected) {
            checks++;
        }
    }

    private static String stored(SessionFactory factory, String table) {
        return factory.fromTransaction(session -> session.createNativeQuery(
                "select configuration from " + table + " where id=1", String.class).getSingleResult());
    }

    private static void excel(String type, String value) {
        var source = new CoreDatasource();
        source.setType(type);
        source.setConfiguration(value);
        Logger logger = (Logger) LoggerFactory.getLogger(EncryptUtils.class);
        var events = new ListAppender<ILoggingEvent>();
        events.start();
        logger.addAppender(events);
        try {
            check("test.xlsx".equals(ExcelUtils.getFileName(source)), "Excel file name");
            check(Map.of("表一", "sheet1").equals(ExcelUtils.getTableNamesMap(type, value)), "Excel sheet names");
            check(events.list.stream().noneMatch(event -> event.getLevel().isGreaterOrEqual(Level.WARN)),
                    type + " should not warn on valid configuration");
        } finally {
            logger.detachAppender(events);
            events.stop();
        }
    }

    private static void missingSheets(String configuration) {
        try {
            ExcelUtils.getTableNamesMap("ExcelRemote", configuration);
            throw new AssertionError("Missing sheets must not silently skip remote table mapping");
        } catch (DEException expected) {
            check(expected.getMessage().contains("sheets"), "missing sheets diagnostic");
        }
    }

    public static void main(String[] args) throws Exception {
        var model = LocalModelUtils.class.getDeclaredField("modelValue");
        model.setAccessible(true);
        model.set(null, "standalone");
        String key = UUID.randomUUID().toString().substring(0, 16);
        EncryptUtils.initKeys(key);
        var deriveIv = EncryptUtils.class.getDeclaredMethod("deriveIv", String.class);
        deriveIv.setAccessible(true);
        String old = CodingUtil.aesEncrypt(SHEETS, key, (String) deriveIv.invoke(null, key));
        try (var factory = new Configuration()
                .setProperty("hibernate.connection.url", "jdbc:h2:mem:storage;MODE=MySQL")
                .setProperty("hibernate.hbm2ddl.auto", "create-drop")
                .addAnnotatedClass(CoreDatasource.class)
                .addAnnotatedClass(CoreDeEngine.class)
                .buildSessionFactory()) {
            factory.inTransaction(session -> {
                var source = new CoreDatasource();
                source.setId(1L);
                source.setName("source");
                source.setType("Excel");
                source.setCreateTime(1L);
                source.setUpdateTime(1L);
                source.setConfiguration(SHEETS);
                session.persist(source);
                var engine = new CoreDeEngine();
                engine.setId(1L);
                engine.setType("test");
                engine.setConfiguration(SHEETS);
                session.persist(engine);
            });
            String first = stored(factory, "core_datasource");
            String second = stored(factory, "core_de_engine");
            check(first.startsWith("de:enc:v2:") && second.startsWith("de:enc:v2:"), "both converters");
            check(!first.equals(second), "independent writes");
            excel("Excel", first);
            excel("Excel", SHEETS);
            excel("Excel", " \n" + SHEETS);
            excel("Excel", factory.fromTransaction(session -> session.find(CoreDatasource.class, 1L).getConfiguration()));
            excel("Excel", old);
            excel("ExcelRemote", REMOTE);
            excel("ExcelRemote", "\t" + REMOTE);
            excel("ExcelRemote", CodingUtil.aesEncrypt(REMOTE, key, (String) deriveIv.invoke(null, key)));
            excel("ExcelRemote", (String) EncryptUtils.aesEncrypt(REMOTE));
            check(ExcelUtils.getTableNamesMap("ExcelRemote", "{\"sheets\":[]}").isEmpty(), "empty sheet list");
            check(Map.of("表一", "sheet1").equals(ExcelUtils.getTableNamesMap("ExcelRemote", SHEETS)),
                    "legacy top-level sheet array");
            String missing = "{\"maxFileSizeMb\":10}";
            missingSheets(missing);
            missingSheets("{}");
            missingSheets(CodingUtil.aesEncrypt(missing, key, (String) deriveIv.invoke(null, key)));
            missingSheets((String) EncryptUtils.aesEncrypt(missing));
            factory.inTransaction(session -> session.createNativeMutationQuery(
                    "update core_datasource set configuration=:old where id=1").setParameter("old", old).executeUpdate());
            factory.inTransaction(session -> {
                check(SHEETS.equals(session.find(CoreDatasource.class, 1L).getConfiguration()), "legacy read");
                check(SHEETS.equals(session.find(CoreDeEngine.class, 1L).getConfiguration()), "new read");
                check(SHEETS.equals(session.createQuery("select d.configuration from CoreDatasource d", String.class)
                        .getSingleResult()), "scalar projection");
            });
            check(old.equals(stored(factory, "core_datasource")), "no read migration");
            check(second.equals(stored(factory, "core_de_engine")), "no read rewrite");
            factory.inTransaction(session -> {
                var repository = new JpaRepositoryFactory(session).getRepository(CoreDatasourceRepository.class);
                repository.rename(1L, 2L, "renamed", 1L);
                repository.updateStatusById("ready", 1L);
                var source = session.find(CoreDatasource.class, 1L);
                check("renamed".equals(source.getName()) && "ready".equals(source.getStatus()), "partial updates");
            });
            check(old.equals(stored(factory, "core_datasource")), "partial updates preserve raw configuration");
            factory.inTransaction(session -> session.find(CoreDatasource.class, 1L).setDescription("entity update"));
            String rewritten = stored(factory, "core_datasource");
            check(rewritten.startsWith("de:enc:v2:") && !first.equals(rewritten), "rewrite on entity update");
            check(SHEETS.equals(EncryptUtils.aesDecrypt(rewritten)), "content preserved");
            for (String bad : new String[]{"de:enc:v2:invalid", "de:enc:v3:unknown"}) {
                factory.inTransaction(session -> session.createNativeMutationQuery(
                        "update core_datasource set configuration=:bad where id=1").setParameter("bad", bad).executeUpdate());
                try {
                    factory.inTransaction(session -> session.find(CoreDatasource.class, 1L));
                    throw new AssertionError("Malformed configuration was loaded");
                } catch (PersistenceException e) {
                    check(e.getCause() instanceof IllegalStateException, "JPA rejects invalid storage");
                }
                check(bad.equals(stored(factory, "core_datasource")), "failed load preserves stored value");
                check(EncryptUtils.tryDecryptWithCurrentKey(bad) == null, "SDK probe");
                rejected(() -> EncryptUtils.aesDecrypt(bad));
                for (String type : new String[]{"Excel", "ExcelRemote"}) {
                    var source = new CoreDatasource();
                    source.setType(type);
                    source.setConfiguration(bad);
                    rejected(() -> ExcelUtils.getFileName(source));
                    rejected(() -> ExcelUtils.getTableNamesMap(type, bad));
                }
            }
        }
        System.out.println("PASS JPA and Excel checks=" + checks);
    }
}

package io.dataease.ai;

import io.dataease.ai.dialect.AiQueryDialect;
import io.dataease.ai.engine.conversation.AiConversationScene.Context;
import io.dataease.ai.scene.sql.AiDatasetSqlScene;
import io.dataease.ai.support.AiErrors;
import io.dataease.ai.tool.datasource.AiDatasourceTools;
import io.dataease.ai.tool.datasource.DatasetSqlSemanticTools;
import io.dataease.api.ai.conversation.AiConversationDtos.Open;
import io.dataease.datasource.manage.EngineManage;
import io.dataease.extensions.datasource.api.PluginManageApi;
import io.dataease.extensions.datasource.vo.DatasourceAiDialect;
import io.dataease.extensions.datasource.vo.DatasourceAiTopicCatalog;
import io.dataease.extensions.datasource.vo.XpackPluginsDatasourceVO;
import io.dataease.i18n.Translator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.context.support.StaticMessageSource;

/** Reauthorization used for SQL editor continuations, historical steps and applying an offered query. */
public final class DatasetSqlDialectSessionRegression {
    public static void main(String[] args) {
        new Translator().setMessageSource(new StaticMessageSource());
        var mysql = new DatasourceAiDialect("Orders", "mysql", null, null, true);
        var registration = new AtomicReference<>(DatasourceAiTopicCatalog.legacy(mysql));
        var plugins = new PluginManageApi() {
            @Override public List<XpackPluginsDatasourceVO> queryPluginDs() { return List.of(); }
            @Override public DatasourceAiTopicCatalog queryAiTopicCatalog(String type) {
                return "orders_fixture".equals(type) ? registration.get() : null;
            }
        };
        var metadata = new AiDatasourceTools(null, null, null, null) {
            @Override public TableFields editorFields(Scope scope, String table) {
                return new TableFields(table, List.of(new Field("created_at", "DATE", "")));
            }
            @Override public Datasource resolve(String id) {
                return new Datasource(id, "orders", "same-source-revision", "orders_fixture");
            }
        };
        var dialects = new AiQueryDialect(new EngineManage(), plugins);
        var scene = new AiDatasetSqlScene(metadata, dialects,
                new DatasetSqlSemanticTools(metadata, DatasetSqlSemanticRegression.registry()),
                DatasetSqlRelationRegression.registry(List.of()));
        Context single = open(scene, false);
        Context cross = open(scene, true);
        var turn = scene.beginTurn(single, "Check orders", List.of());
        turn.execute("get_table_fields", Map.of("table", "orders"), () -> {}, Long.MAX_VALUE);
        var offered = turn.execute("propose_sql", Map.of("sql", "SELECT MONTH(created_at) FROM orders"), () -> {}, Long.MAX_VALUE);
        if (!offered.contains("NOT_RUN")) throw new AssertionError("Expected an unrun MySQL proposal");
        scene.authorize(single);

        var monthly = Map.of("topic", "monthly");
        if (!scene.execute(single, "read_sql_guide", monthly).contains("\"example\""))
            throw new AssertionError("The inherited MySQL guide must offer a monthly SQL example");
        var sameDate = dialects.resolve("mysql", false).topics().get("date");
        registration.set(new DatasourceAiTopicCatalog(mysql, Map.of("date", sameDate)));
        var overridden = open(scene, false);
        if (scene.execute(overridden, "read_sql_guide", monthly).contains("\"example\""))
            throw new AssertionError("A plugin date topic must suppress the host's monthly SQL example");
        expectScopeChanged(scene, single);

        registration.set(DatasourceAiTopicCatalog.legacy(new DatasourceAiDialect("Orders", "pg", null, null, true)));
        expectScopeChanged(scene, overridden);
        Context current = open(scene, false);
        scene.authorize(current);
        if (single.revision().equals(current.revision())
                || !scene.execute(current, "read_sql_guide", Map.of("topic", "date")).contains("EXTRACT(MONTH FROM"))
            throw new AssertionError("The replacement single-source editor must use the current plugin dialect");
        scene.authorize(cross);
        if (!cross.revision().equals(open(scene, true).revision()))
            throw new AssertionError("A plugin's native syntax changed the cross-source execution scope");
        System.out.println("PASS SQL editor rejects stale native suggestions and keeps the Calcite scope");
    }

    private static void expectScopeChanged(AiDatasetSqlScene scene, Context old) {
        try {
            scene.authorize(old);
            throw new AssertionError("An old SQL suggestion remained available after the plugin guide changed");
        } catch (AiErrors.Failure changed) {
            if (!"scope_changed".equals(changed.safeCode())) throw changed;
        }
    }

    private static Context open(AiDatasetSqlScene scene, boolean cross) {
        return scene.resolve(new Open("dataset-sql", "11", "node", "", null, null, cross));
    }
}

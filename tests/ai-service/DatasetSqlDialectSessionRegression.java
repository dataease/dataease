package io.dataease.ai;

import io.dataease.ai.dialect.AiQueryDialect;
import io.dataease.ai.engine.conversation.AiConversationScene.Context;
import io.dataease.ai.scene.sql.AiDatasetSqlScene;
import io.dataease.ai.support.AiErrors;
import io.dataease.ai.tool.datasource.AiDatasourceTools;
import io.dataease.ai.tool.datasource.DatasetSqlSemanticTools;
import io.dataease.api.ai.conversation.AiConversationDtos.Open;
import io.dataease.datasource.manage.EngineManage;
import io.dataease.extensions.datasource.vo.XpackPluginsDatasourceVO;
import io.dataease.i18n.Translator;
import java.util.List;
import java.util.Map;
import org.springframework.context.support.StaticMessageSource;

/** Reauthorization used for SQL editor continuations, historical steps and applying an offered query. */
public final class DatasetSqlDialectSessionRegression {
    public static void main(String[] args) {
        new Translator().setMessageSource(new StaticMessageSource());
        var plugin = new XpackPluginsDatasourceVO();
        plugin.setType("orders_fixture");
        plugin.setName("Orders");
        plugin.setAiSqlBaseDialect("mysql");
        var metadata = new AiDatasourceTools(null, null, null, null) {
            @Override public Datasource resolve(String id) {
                return new Datasource(id, "orders", "same-source-revision", plugin.getType());
            }
        };
        var dialects = new AiQueryDialect(new EngineManage(), () -> List.of(plugin));
        var scene = new AiDatasetSqlScene(metadata, dialects,
                new DatasetSqlSemanticTools(metadata, DatasetSqlSemanticRegression.registry()),
                DatasetSqlRelationRegression.registry(List.of()));
        Context single = open(scene, false);
        Context cross = open(scene, true);
        var offered = scene.execute(single, "propose_sql", Map.of("sql", "SELECT MONTH(created_at) FROM orders"));
        if (!offered.contains("NOT_RUN")) throw new AssertionError("Expected an unrun MySQL proposal");
        scene.authorize(single);

        plugin.setAiSqlBaseDialect("pg");
        try {
            scene.authorize(single);
            throw new AssertionError("An old SQL suggestion remained available after the plugin changed dialect");
        } catch (AiErrors.Failure changed) {
            if (!"scope_changed".equals(changed.safeCode())) throw changed;
        }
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

    private static Context open(AiDatasetSqlScene scene, boolean cross) {
        return scene.resolve(new Open("dataset-sql", "11", "node", "", null, null, cross));
    }
}

package io.dataease.ai.scene.sql;

import io.dataease.ai.engine.runtime.AiToolProtocol;
import io.dataease.ai.security.identity.AiAccess;
import io.dataease.ai.tool.AiTool;
import io.dataease.ai.tool.datasource.AiDatasourceTools;
import io.dataease.ai.tool.datasource.AiDatasourceTools.Scope;
import io.dataease.ai.tool.datasource.DatasetSqlTableSearch;
import io.dataease.ai.tool.sql.AiSqlStaticValidator;
import io.dataease.api.ds.DatasourceApi;
import io.dataease.api.permissions.auth.api.InteractiveAuthApi;
import io.dataease.datasource.provider.PhysicalTableCatalog;
import io.dataease.extensions.datasource.dto.DatasetTableDTO;
import io.dataease.extensions.datasource.dto.DatasetTableFieldRequest;
import io.dataease.system.manage.CorePermissionManage;
import org.springframework.beans.factory.ObjectProvider;

import java.util.List;
import java.util.Map;

/** Non-editor protocol fixture. Its isolated bean registry has no visualization scene. */
public final class ToolSceneFixture extends AbstractSqlConversationScene {
    public static final String CODE = "visualization-read";

    public static class Metadata extends AiDatasourceTools {
        private final DatasourceApi datasource;

        public Metadata(DatasourceApi datasource, ObjectProvider<InteractiveAuthApi> authorization,
                        AiAccess access, CorePermissionManage permissions) {
            super(datasource, authorization, access, permissions);
            this.datasource = datasource;
        }

        @Override protected PhysicalTableCatalog openCatalog(long id) {
            var request = new DatasetTableDTO();
            request.setDatasourceId(id);
            return new PhysicalTableCatalog(datasource.getTables(request),
                    table -> datasource.getTableField(new DatasetTableFieldRequest(id, table)));
        }
    }

    public ToolSceneFixture(AiDatasourceTools metadata, AiSqlStaticValidator validator) {
        super(metadata, tools(metadata, validator));
    }

    private static List<AiTool<Scope>> tools(AiDatasourceTools metadata, AiSqlStaticValidator validator) {
        var search = DatasetSqlTableSearch.tool(metadata);
        AiTool.Action<Scope> validate = (scope, args, active, deadline) -> AiToolProtocol.result(
                validator.validate(args.get("sql"), "mysql", table -> metadata.fields(editor(scope), table, true)
                        .fields().stream().map(AiDatasourceTools.Field::name).toList(), active, deadline));
        return List.of(
                new AiTool<>(definition("list_tables", Map.of()), (scope, args, active, deadline) ->
                        search.execute(editor(scope), Map.of("terms", "AI_PROBE"), active, deadline)),
                new AiTool<>(definition("get_table_fields", Map.of("table", "Table name")), (scope, args, active, deadline) ->
                        AiToolProtocol.result(metadata.fields(editor(scope), args.get("table"), true))),
                new AiTool<>(definition("validate_sql", Map.of("sql", "Query")), validate),
                new AiTool<>(definition("propose_sql", Map.of("sql", "Query")), validate));
    }

    private static Scope editor(Scope scope) { return Scope.editor(scope.resourceId(), scope.revision(), false); }

    private static AiToolProtocol.Definition definition(String name, Map<String, String> parameters) {
        return new AiToolProtocol.Definition(name, "Controlled metadata probe " + name, parameters, AiToolProtocol.RetrySafety.READ_ONLY);
    }

    @Override public String code() { return CODE; }
    @Override protected String proposalStatus() { return "PASS"; }
    @Override protected String unboundInstruction(String sql) { return "Explain the draft. " + sql; }
    @Override protected Context boundContext(AiDatasourceTools.Datasource source, String sql, boolean cross) {
        return new Context(source.id(), source.name(), source.revision(), "Use only supplied tools. " + sql);
    }
}

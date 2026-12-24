package io.dataease.ai.scene.sql;

import io.dataease.ai.engine.conversation.AiConversationScene;
import io.dataease.ai.engine.runtime.AiToolProtocol;
import io.dataease.ai.support.AiErrors;
import io.dataease.ai.support.AiPromptResources;
import io.dataease.ai.tool.AiTool;
import io.dataease.ai.tool.datasource.AiDatasourceTools;
import io.dataease.api.ai.conversation.AiConversationDtos;
import java.util.*;

/** SQL context, tool selection and application-result policy. */
abstract class AbstractSqlConversationScene implements AiConversationScene {
    protected final AiDatasourceTools metadata;
    private final List<AiTool<AiDatasourceTools.Scope>> tools;
    protected AbstractSqlConversationScene(AiDatasourceTools metadata, List<AiTool<AiDatasourceTools.Scope>> tools) {
        this.metadata = metadata;
        this.tools = List.copyOf(tools);
    }
    @Override public List<Resource> resources() {
        return metadata.resources().stream().map(resource -> new Resource(resource.id(), resource.name())).toList();
    }
    @Override public List<AiToolProtocol.Definition> tools() { return tools.stream().map(AiTool::definition).toList(); }
    @Override public List<AiToolProtocol.Definition> tools(Context context) {
        return context.resourceId().isBlank() ? List.of() : tools();
    }
    @Override public AiConversationDtos.Result result(Context context, String text, List<AiConversationDtos.Tool> tools, String editorId, String draftVersion) {
        String sql = null;
        for (var tool : tools) if ("propose_sql".equals(tool.name()) && "SUCCEEDED".equals(tool.status())) {
            try {
                var verdict = new com.fasterxml.jackson.databind.ObjectMapper().readTree(tool.result());
                sql = acceptsProposal(verdict) ? tool.parameters().get("sql") : null;
            } catch (java.io.IOException invalid) { throw AiErrors.error("tool_result_invalid"); }
        }
        return new AiConversationDtos.Result(sql == null ? "EXPLANATION" : "SQL_SUGGESTION", text, sql,
                context.resourceId(), context.resourceName(), context.revision(), editorId, draftVersion);
    }
    @Override public String execute(Context context, String name, Map<String, String> arguments) {
        return execute(context, name, arguments, () -> { }, System.currentTimeMillis() + 750);
    }
    @Override public String execute(Context context, String name, Map<String, String> arguments, Runnable active, long deadline) {
        return beginTurn(context).execute(name, arguments, active, deadline);
    }
    @Override public ToolExecution beginTurn(Context context) {
        return beginTurn(context, scope(context));
    }

    protected ToolExecution beginTurn(Context context, AiDatasourceTools.Scope scope) {
        return (name, arguments, active, deadline) -> {
            if (context.resourceId().isBlank()) throw AiErrors.error("tool_datasource_required");
            return AiTool.execute(tools, scope, name, arguments, active, deadline);
        };
    }
    protected AiDatasourceTools.Scope scope(Context context) {
        return new AiDatasourceTools.Scope(context.resourceId(), context.revision(), context.isCross());
    }
    @Override public Context resolve(String resourceId, String sql) {
        return resolve(resourceId, sql, false);
    }
    protected Context resolve(String resourceId, String sql, boolean isCross) {
        if (resourceId.isBlank()) return new Context("", "", "unbound", unboundInstruction(sql));
        return boundContext(metadata.resolve(resourceId), sql, isCross);
    }
    protected String unboundInstruction(String sql) {
        return AiPromptResources.section("sql-demo.md", "unselected").formatted(sql);
    }
    protected abstract Context boundContext(AiDatasourceTools.Datasource resource, String sql, boolean isCross);
    protected abstract String proposalStatus();

    protected boolean acceptsProposal(com.fasterxml.jackson.databind.JsonNode verdict) {
        return proposalStatus().equals(verdict.path("status").asText());
    }
    @Override public void authorize(Context context) {
        if (context.resourceId().isBlank()) metadata.authorizeUnbound();
        else metadata.authorize(scope(context));
    }
}

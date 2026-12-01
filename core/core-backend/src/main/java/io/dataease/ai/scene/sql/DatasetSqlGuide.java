package io.dataease.ai.scene.sql;

import io.dataease.ai.dialect.AiQueryDialect;
import io.dataease.ai.engine.runtime.AiToolProtocol;
import io.dataease.ai.support.AiErrors;
import io.dataease.ai.support.AiPromptResources;
import io.dataease.ai.tool.AiTool;
import io.dataease.ai.tool.datasource.AiDatasourceTools;

import java.util.LinkedHashMap;
import java.util.Map;

final class DatasetSqlGuide {
    private static final String DIR = "dataset-sql-guide/";
    private static final String RULES = AiPromptResources.read(DIR + "rules.md");
    private static final Map<String, String> EXAMPLES = Map.of(
            "projection", AiPromptResources.read(DIR + "projection.md"),
            "aggregate", AiPromptResources.read(DIR + "aggregate.md"),
            "join", AiPromptResources.read(DIR + "join.md"),
            "monthly", AiPromptResources.read(DIR + "monthly.md"),
            "parameters", AiPromptResources.read(DIR + "parameters.md"));

    private DatasetSqlGuide() {}

    static AiTool<AiDatasourceTools.Scope> tool(AiDatasourceTools metadata, AiQueryDialect dialects) {
        var definition = AiTool.readOnly("tools/dataset-sql.md", "read_sql_guide", "topic");
        return new AiTool<>(definition, (scope, arguments, active, deadline) -> {
            var source = metadata.authorize(scope);
            var topic = arguments.get("topic");
            String example = EXAMPLES.get(topic);
            var dialect = dialects.resolve(source.type(), scope.isCross());
            if (!dialect.canGenerateDraft()) return AiToolProtocol.result(unsupported(dialect));

            var guide = new LinkedHashMap<String, String>();
            guide.put("dialect", dialect.displayName());
            guide.put("topic", topic);
            if (dialect.modelOnly()) guide.put("status", "NO_DIALECT_REFERENCE");
            if (example == null) {
                if (dialect.modelOnly()) return AiToolProtocol.result(guide);
                var article = dialect.topics().get(topic);
                if (article == null) throw AiErrors.error("invalid");
                // Retain the two legacy response keys. Other IDs can coincide with metadata keys.
                guide.put("date".equals(topic) || "identifiers".equals(topic) ? topic : "body", article.body());
                return AiToolProtocol.result(guide);
            }
            guide.put("rules", RULES);
            if (dialect.identifiers() != null) guide.put("identifiers", dialect.identifiers());
            if ("monthly".equals(topic)) {
                if (dialect.date() != null) guide.put("date", dialect.date());
                String bucket = dialect.monthBucket();
                example = bucket == null ? null : example.replace("{{month_bucket}}", bucket);
            }
            if (example != null) guide.put("example", example);
            return AiToolProtocol.result(guide);
        });
    }

    static Map<String, String> unsupported(AiQueryDialect.Dialect dialect) {
        return Map.of("status", "UNSUPPORTED_DIALECT", "dialect", dialect.displayName(),
                "message", AiPromptResources.section("tools/dataset-sql.md", "unsupported"));
    }
}

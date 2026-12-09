package io.dataease.ai.scene.sql;

import io.dataease.ai.dialect.AiQueryDialect;
import io.dataease.ai.security.credential.AiSecrets;
import io.dataease.ai.security.identity.AiAccess;
import io.dataease.ai.support.AiErrors;
import io.dataease.ai.tool.datasource.AiDatasourceTools;
import io.dataease.api.ai.conversation.AiConversationDtos.PreviewOutcome;
import io.dataease.api.ai.conversation.AiConversationDtos.SqlPreview;
import io.dataease.api.ai.runtime.AiPromptFingerprint;
import io.dataease.api.dataset.dto.PreviewSqlDTO;
import io.dataease.dataset.manage.DatasetDataManage.PreviewQueryFailure;
import org.apache.calcite.sql.parser.SqlParseException;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.sql.SQLTimeoutException;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Component
public class DatasetSqlPreviewEvidence {
    private static final String PURPOSE = "dataset-sql-preview";
    private static final String RUN_ID = "[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}";
    private static final long LIFETIME = Duration.ofMinutes(10).toMillis();

    private final AiAccess access;
    private final AiSecrets secrets;
    private final AiDatasourceTools metadata;
    private final AiQueryDialect dialects;

    public DatasetSqlPreviewEvidence(AiAccess access, AiSecrets secrets, AiDatasourceTools metadata, AiQueryDialect dialects) {
        this.access = access;
        this.secrets = secrets;
        this.metadata = metadata;
        this.dialects = dialects;
    }

    public record Capture(String binding, String executionType, String parameters) {}

    record Diagnosis(PreviewOutcome outcome, long expiresAt) {
        PreviewOutcome currentOutcome() {
            return System.currentTimeMillis() < expiresAt ? outcome : null;
        }
    }

    /** Evidence is optional for the manual preview and never grants access to the source. */
    public Capture capture(PreviewSqlDTO request) {
        if (request == null || request.getDraftRevision() == null || request.getDraftRevision() < 0
                || !validRun(request.getPreviewRunId()) || request.getDatasourceId() == null || request.getIsCross() == null || request.getSql() == null) return null;
        try {
            String sql = new String(Base64.getDecoder().decode(request.getSql()), StandardCharsets.UTF_8);
            if (sql.isBlank() || sql.length() > 30000) return null;
            var source = metadata.resolve(request.getDatasourceId().toString());
            var execution = dialects.execution(source.type(), request.getIsCross());
            String binding = binding(source, execution, sql, request.getDraftRevision(), request.getPreviewRunId());
            String parameters = secrets.fingerprint(secrets.activeKey(),
                    List.of(PURPOSE, binding, Objects.toString(request.getSqlVariableDetails(), "")));
            return new Capture(binding, execution.type(), parameters);
        } catch (RuntimeException unavailable) {
            // The original preview may still be usable when AI evidence is unavailable.
            return null;
        }
    }

    public String issue(PreviewSqlDTO request, Capture before, Exception failure) {
        if (before == null || !before.equals(capture(request))) return null;
        try {
            var outcome = failure == null ? PreviewOutcome.SUCCESS : PreviewOutcome.FAILED;
            if (failure instanceof PreviewQueryFailure queryFailure) outcome = classify(queryFailure.getCause(), before.executionType());
            return secrets.sign(PURPOSE, Map.of("scope", before.binding(), "parameters", before.parameters(),
                    "outcome", outcome.name()), LIFETIME);
        } catch (AiErrors.Failure unavailable) {
            return null;
        }
    }

    Diagnosis verify(SqlPreview preview, String sql, AiDatasourceTools.Scope scope) {
        if (preview.evidence() == null || !validRun(preview.runId())) return new Diagnosis(null, 0);
        try {
            var facts = secrets.verify(preview.evidence(), PURPOSE);
            var source = metadata.authorize(scope);
            var execution = dialects.execution(source.type(), preview.isCross());
            if (binding(source, execution, sql, preview.revision(), preview.runId()).equals(facts.get("scope"))
                    && facts.get("parameters") instanceof String parameters && !parameters.isBlank()
                    && facts.get("outcome") instanceof String outcome && facts.get("exp") instanceof Number expiration)
                return new Diagnosis(PreviewOutcome.valueOf(outcome), expiration.longValue());
        } catch (AiErrors.Failure | IllegalArgumentException invalid) {
            // Invalid and expired evidence cannot establish which run failed or why.
        }
        return new Diagnosis(null, 0);
    }

    private static boolean validRun(String runId) {
        return runId != null && runId.matches(RUN_ID);
    }

    private String binding(AiDatasourceTools.Datasource source, AiQueryDialect.Execution execution, String sql, int revision, String runId) {
        return AiPromptFingerprint.of(new Prompt(AiAccess.binding(access.capture()) + ":" + source.id() + ":"
                + source.revision() + ":" + execution.cross() + ":" + execution.fingerprint(execution.base()) + ":"
                + revision + ":" + runId + ":" + sql));
    }

    private static PreviewOutcome classify(Throwable failure, String executionType) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if ("calcite".equals(executionType) && cause instanceof SqlParseException) return PreviewOutcome.SYNTAX;
            if (cause instanceof SQLTimeoutException) return PreviewOutcome.TIMEOUT;
            if (!(cause instanceof SQLException jdbc)) continue;
            if ("oracle".equals(executionType)) {
                return switch (jdbc.getErrorCode()) {
                    case 942 -> PreviewOutcome.UNKNOWN_TABLE;
                    case 904 -> PreviewOutcome.UNKNOWN_COLUMN;
                    case 918 -> PreviewOutcome.AMBIGUOUS_COLUMN;
                    case 900, 933, 936 -> PreviewOutcome.SYNTAX;
                    default -> PreviewOutcome.FAILED;
                };
            }
            String state = jdbc.getSQLState();
            if (state != null) {
                var outcome = switch (state) {
                    case "42P01", "42S02" -> PreviewOutcome.UNKNOWN_TABLE;
                    case "42703", "42S22" -> PreviewOutcome.UNKNOWN_COLUMN;
                    case "42702" -> PreviewOutcome.AMBIGUOUS_COLUMN;
                    case "42601" -> PreviewOutcome.SYNTAX;
                    default -> PreviewOutcome.FAILED;
                };
                if (outcome != PreviewOutcome.FAILED) return outcome;
            }
        }
        return PreviewOutcome.FAILED;
    }
}

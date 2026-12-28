package io.dataease.api.ai.conversation;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.dataease.api.dataset.dto.SqlOutputFields;
import io.dataease.api.dataset.union.DatasetGroupInfoDTO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Map;

/** 临时开发验收契约：客户端不提供身份、模型配置或历史消息。 */
public final class AiConversationDtos {
    private AiConversationDtos() { }
    public record Resource(String id, String name) { }
    /** A manual preview reference. The server derives the outcome from evidence. */
    public enum PreviewOutcome { SUCCESS, UNKNOWN_COLUMN, UNKNOWN_TABLE, AMBIGUOUS_COLUMN, SYNTAX, TIMEOUT, FAILED }
    public record SqlPreview(String resourceId, Boolean isCross, PreviewOutcome outcome, Integer revision, Integer currentRevision,
                             String currentResourceId, Boolean currentIsCross, @Size(max = 36) String runId, @Size(max = 8192) String evidence) {
        public SqlPreview(String resourceId, Boolean isCross, PreviewOutcome outcome, Integer revision, Integer currentRevision,
                          String currentResourceId, Boolean currentIsCross) {
            this(resourceId, isCross, outcome, revision, currentRevision, currentResourceId, currentIsCross, null, null);
        }
    }
    /** currentExpression freezes the editor's visible text when it differs from the selected Open.sql basis. */
    public record CalcFieldDraft(Long fieldId, DatasetGroupInfoDTO dataset, Boolean preserveType, String currentExpression,
                                 @JsonInclude(JsonInclude.Include.NON_NULL) Map<Long, SqlOutputFields.Evidence> sqlOutputEvidence) {
        public CalcFieldDraft(Long fieldId, DatasetGroupInfoDTO dataset, Boolean preserveType, String currentExpression) {
            this(fieldId, dataset, preserveType, currentExpression, null);
        }
        public CalcFieldDraft(Long fieldId, DatasetGroupInfoDTO dataset, Boolean preserveType) { this(fieldId, dataset, preserveType, null); }
        public CalcFieldDraft(Long fieldId, DatasetGroupInfoDTO dataset) { this(fieldId, dataset, null); }
    }
    /** A suggestion previously delivered in this editing activity. */
    public record SuggestionReference(@NotBlank @Size(max = 100) String sessionId,
                                      @NotBlank @Size(max = 100) String executionId,
                                      @Size(max = 100) String candidateId) { }
    public record Open(@NotBlank @Pattern(regexp = "sql|dataset-sql|dataset-calc-field|visualization-design|visualization-read") String scene,
                       @Pattern(regexp = "(?:[0-9]{1,20}|" + AiVisualizationDtos.UNSAVED_CANVAS + ")?") String resourceId,
                       @NotBlank @Size(max = 100) String editorId,
                       // Admission checks the 30,000-character limit so lookups can replay the same refusal.
                       String sql, @Size(max = 100) String openKey,
                       @Size(max = 100) String previousSessionId, Boolean isCross,
                       @Size(max = 64) java.util.List<@NotBlank @Size(max = 256) String> systemVariableNames, @Valid SqlPreview preview, CalcFieldDraft calcField,
                       @Size(max = 100) String previousExecutionId, @Valid SuggestionReference suggestionReference,
                       @JsonInclude(JsonInclude.Include.NON_NULL) Boolean lookupOnly,
                       @JsonInclude(JsonInclude.Include.NON_NULL) String sqlVariableDetails,
                       @JsonInclude(JsonInclude.Include.NON_NULL) Long datasetId,
                       @JsonInclude(JsonInclude.Include.NON_NULL) java.util.UUID datasetDraftId,
                       @JsonInclude(JsonInclude.Include.NON_NULL) @Size(max = 64)
                       java.util.Map<@NotBlank @Size(max = 256) String, @NotBlank @Size(max = 64) String> systemVariableIds,
                       @JsonInclude(JsonInclude.Include.NON_NULL) AiVisualizationDtos.Open visualization,
                       @JsonInclude(JsonInclude.Include.NON_NULL) AiVisualizationDtos.Read interpretation) {
        public Open(String scene, String resourceId, String editorId, String sql, String openKey, String previousSessionId, Boolean isCross,
                    java.util.List<String> systemVariableNames, SqlPreview preview, CalcFieldDraft calcField, String previousExecutionId,
                    AiVisualizationDtos.Open visualization, AiVisualizationDtos.Read interpretation, SuggestionReference suggestionReference) {
            this(scene, resourceId, editorId, sql, openKey, previousSessionId, isCross, systemVariableNames, preview, calcField,
                    previousExecutionId, suggestionReference, null, null, null, null, null, visualization, interpretation);
        }
        public Open(String scene, String resourceId, String editorId, String sql, String openKey, String previousSessionId, Boolean isCross,
                    java.util.List<String> systemVariableNames, SqlPreview preview, CalcFieldDraft calcField, String previousExecutionId,
                    AiVisualizationDtos.Open visualization, AiVisualizationDtos.Read interpretation) {
            this(scene, resourceId, editorId, sql, openKey, previousSessionId, isCross, systemVariableNames, preview, calcField,
                    previousExecutionId, visualization, interpretation, null);
        }
        public Open(String scene, String resourceId, String editorId, String sql, String openKey, String previousSessionId, Boolean isCross,
                    java.util.List<String> systemVariableNames, SqlPreview preview, CalcFieldDraft calcField, String previousExecutionId,
                    AiVisualizationDtos.Open visualization) {
            this(scene, resourceId, editorId, sql, openKey, previousSessionId, isCross, systemVariableNames, preview, calcField,
                    previousExecutionId, visualization, null);
        }
        public Open(String scene, String resourceId, String editorId, String sql, String openKey, String previousSessionId, Boolean isCross,
                    java.util.List<String> systemVariableNames, SqlPreview preview, CalcFieldDraft calcField, String previousExecutionId,
                    SuggestionReference suggestionReference, Boolean lookupOnly, String sqlVariableDetails, Long datasetId,
                    java.util.UUID datasetDraftId, java.util.Map<String, String> systemVariableIds) {
            this(scene, resourceId, editorId, sql, openKey, previousSessionId, isCross, systemVariableNames, preview, calcField,
                    previousExecutionId, suggestionReference, lookupOnly, sqlVariableDetails, datasetId, datasetDraftId, systemVariableIds, null, null);
        }
        public Open(String scene, String resourceId, String editorId, String sql, String openKey, String previousSessionId, Boolean isCross,
                    java.util.List<String> systemVariableNames, SqlPreview preview, CalcFieldDraft calcField, String previousExecutionId,
                    SuggestionReference suggestionReference, Boolean lookupOnly, String sqlVariableDetails, Long datasetId, java.util.UUID datasetDraftId) {
            this(scene, resourceId, editorId, sql, openKey, previousSessionId, isCross, systemVariableNames, preview, calcField,
                    previousExecutionId, suggestionReference, lookupOnly, sqlVariableDetails, datasetId, datasetDraftId, null);
        }
        public Open(String scene, String resourceId, String editorId, String sql, String openKey, String previousSessionId, Boolean isCross,
                    java.util.List<String> systemVariableNames, SqlPreview preview, CalcFieldDraft calcField, String previousExecutionId,
                    SuggestionReference suggestionReference, Boolean lookupOnly, String sqlVariableDetails) {
            this(scene, resourceId, editorId, sql, openKey, previousSessionId, isCross, systemVariableNames, preview, calcField,
                    previousExecutionId, suggestionReference, lookupOnly, sqlVariableDetails, null, null);
        }
        public Open(String scene, String resourceId, String editorId, String sql, String openKey, String previousSessionId, Boolean isCross,
                    java.util.List<String> systemVariableNames, SqlPreview preview, CalcFieldDraft calcField, String previousExecutionId,
                    SuggestionReference suggestionReference, Boolean lookupOnly) {
            this(scene, resourceId, editorId, sql, openKey, previousSessionId, isCross, systemVariableNames, preview, calcField,
                    previousExecutionId, suggestionReference, lookupOnly, null);
        }
        public Open(String scene, String resourceId, String editorId, String sql, String openKey, String previousSessionId, Boolean isCross,
                    java.util.List<String> systemVariableNames, SqlPreview preview, CalcFieldDraft calcField, String previousExecutionId,
                    SuggestionReference suggestionReference) {
            this(scene, resourceId, editorId, sql, openKey, previousSessionId, isCross, systemVariableNames, preview, calcField,
                    previousExecutionId, suggestionReference, null);
        }
        public Open(String scene, String resourceId, String editorId, String sql, String openKey, String previousSessionId, Boolean isCross,
                    java.util.List<String> systemVariableNames, SqlPreview preview, CalcFieldDraft calcField, String previousExecutionId) {
            this(scene, resourceId, editorId, sql, openKey, previousSessionId, isCross, systemVariableNames, preview, calcField, previousExecutionId, (SuggestionReference) null);
        }
        public Open(String scene, String resourceId, String editorId, String sql, String openKey, String previousSessionId, Boolean isCross,
                    java.util.List<String> systemVariableNames, SqlPreview preview, CalcFieldDraft calcField) {
            this(scene, resourceId, editorId, sql, openKey, previousSessionId, isCross, systemVariableNames, preview, calcField, null);
        }
        public Open(String scene, String resourceId, String editorId, String sql, String openKey, String previousSessionId, Boolean isCross,
                    java.util.List<String> systemVariableNames, SqlPreview preview) {
            this(scene, resourceId, editorId, sql, openKey, previousSessionId, isCross, systemVariableNames, preview, null);
        }
        public Open(String scene, String resourceId, String editorId, String sql, String openKey, String previousSessionId, Boolean isCross,
                    java.util.List<String> systemVariableNames) {
            this(scene, resourceId, editorId, sql, openKey, previousSessionId, isCross, systemVariableNames, null);
        }
        public Open(String scene, String resourceId, String editorId, String sql, String openKey, String previousSessionId, Boolean isCross) {
            this(scene, resourceId, editorId, sql, openKey, previousSessionId, isCross, null);
        }
        public Open(String scene, String resourceId, String editorId, String sql, String openKey, String previousSessionId) {
            this(scene, resourceId, editorId, sql, openKey, previousSessionId, null);
        }
        public Open(String scene, String resourceId, String editorId, String sql, String openKey) { this(scene, resourceId, editorId, sql, openKey, null); }
        public Open(String scene, String resourceId, String editorId, String sql) { this(scene, resourceId, editorId, sql, null, null); }
    }
    /** expiresAt is zero for editors whose lifetime follows their WebSocket binding. */
    public record Session(String sessionId, String contextVersion, String scene, String resourceId,
                          String resourceName, String editorId, long expiresAt, String resourceVersion, String draftVersion,
                          @JsonInclude(JsonInclude.Include.NON_NULL) Boolean isCross) {
        public Session(String sessionId, String contextVersion, String scene, String resourceId, String resourceName, String editorId,
                       long expiresAt, String resourceVersion, String draftVersion) {
            this(sessionId, contextVersion, scene, resourceId, resourceName, editorId, expiresAt, resourceVersion, draftVersion, null);
        }
        public Session(String sessionId, String contextVersion, String scene, String resourceId, String resourceName, String editorId, long expiresAt) {
            this(sessionId, contextVersion, scene, resourceId, resourceName, editorId, expiresAt, null, null);
        }
    }
    public enum BasisKind { DRAFT, SUGGESTION, MANUAL_PREVIEW, NONE }
    /** Display provenance of the author's frozen Open.sql. Carries no additional editor content or authority. */
    public record GenerationBasis(BasisKind kind, Integer number, boolean matchesDraft,
                                  @JsonInclude(JsonInclude.Include.NON_NULL) Integer candidateNumber) {
        public GenerationBasis(BasisKind kind, Integer number, boolean matchesDraft) { this(kind, number, matchesDraft, null); }
    }
    /** A shortcut reported by the editor. Its label and number are conversational input only. */
    public record ReplyChoice(int answerNumber, int optionNumber, @NotBlank @Size(max = 30000) String text) {}
    public record Turn(@NotBlank @Size(max = 100) String contextVersion,
                       // Both turn paths enforce the same 30,000-character limit in the conversation service.
                       @NotBlank String text, @Size(max = 100) String submissionKey, GenerationBasis generationBasis,
                       @Size(max = 64) String subscription, @Valid @JsonInclude(JsonInclude.Include.NON_NULL) ReplyChoice choice) {
        public Turn(String contextVersion, String text, String submissionKey, GenerationBasis generationBasis, String subscription) {
            this(contextVersion, text, submissionKey, generationBasis, subscription, null);
        }
        public Turn(String contextVersion, String text, String submissionKey, GenerationBasis generationBasis) {
            this(contextVersion, text, submissionKey, generationBasis, null);
        }
        public Turn(String contextVersion, String text, String submissionKey) { this(contextVersion, text, submissionKey, null); }
        public Turn(String contextVersion, String text) { this(contextVersion, text, null); }
    }
    public record Invoke(@NotBlank @Pattern(regexp = "sql") String scene,
                         @Pattern(regexp = "[0-9]{1,20}|") String resourceId,
                         @NotBlank @Size(max = 100) String editorId,
                         @Size(max = 30000) String sql,
                         @NotBlank @Size(max = 30000) String text, @Size(max = 100) String submissionKey) {
        public Invoke(String scene, String resourceId, String editorId, String sql, String text) { this(scene, resourceId, editorId, sql, text, null); }
    }
    public record Retry(@NotBlank @Size(max = 100) String retryKey, @NotBlank @Size(max = 100) String expectedAttemptId,
                        @Size(max = 64) String subscription) {
        public Retry(String retryKey, String expectedAttemptId) { this(retryKey, expectedAttemptId, null); }
    }
    public record RecoveryProgress(String stepId, String stepKind, int technicalRetries, int corrections, String reason) { }
    public record Execution(String sessionId, String executionId, String contextVersion, String status, long deadline, Session context,
                            String taskId, String attemptId, int attemptNumber, String sourceAttemptId, boolean retryEligible, RecoveryProgress recovery,
                            Long acceptedAt, Long queueDeadline, Long startedAt, String question) {
        public Execution(String sessionId, String executionId, String contextVersion, String status, long deadline, Session context,
                         String taskId, String attemptId, int attemptNumber, String sourceAttemptId, boolean retryEligible, RecoveryProgress recovery) {
            this(sessionId, executionId, contextVersion, status, deadline, context, taskId, attemptId, attemptNumber, sourceAttemptId, retryEligible, recovery, null, null, null, null);
        }
        public Execution(String sessionId, String executionId, String contextVersion, String status, long deadline, Session context,
                         String taskId, String attemptId, int attemptNumber, String sourceAttemptId, boolean retryEligible) {
            this(sessionId, executionId, contextVersion, status, deadline, context, taskId, attemptId, attemptNumber, sourceAttemptId, retryEligible, null);
        }
        public Execution(String sessionId, String executionId, String contextVersion, String status, long deadline, Session context) {
            this(sessionId, executionId, contextVersion, status, deadline, context, null, null, 1, null, false);
        }
        public Execution(String sessionId, String executionId, String contextVersion, String status, long deadline) {
            this(sessionId, executionId, contextVersion, status, deadline, null);
        }
    }
    public record Tool(String callId, String name, String status, java.util.Map<String, String> parameters, String result,
                       Long resultSequence, String outcome, Integer stepNumber, Integer fieldCount) {
        public Tool(String callId, String name, String status, java.util.Map<String, String> parameters, String result,
                    Long resultSequence, String outcome) {
            this(callId, name, status, parameters, result, resultSequence, outcome, null, null);
        }
        public Tool(String callId, String name, String status, java.util.Map<String, String> parameters, String result) {
            this(callId, name, status, parameters, result, null, null);
        }
    }
    public record Event(long sequence, String type, String text, String error, Tool tool,
                        @JsonInclude(JsonInclude.Include.NON_NULL) Integer modelRequests,
                        @JsonInclude(JsonInclude.Include.NON_NULL) Integer maxModelRequests) {
        public Event(long sequence, String type, String text, String error, Tool tool) {
            this(sequence, type, text, error, tool, null, null);
        }
        public Event(long sequence, String type, String text, String error) { this(sequence, type, text, error, null); }
    }
    public record ValueMeaning(String value, String meaning) { }
    public record FieldEvidence(String name, String type, String comment, String businessName, String description,
                                java.util.List<ValueMeaning> values) { }
    public record JoinKey(String leftField, String rightField) {}
    public record SqlJoin(String leftTable, String joinType, String rightTable) {}
    public record RelationEvidence(String name, String description, String leftTable, String rightTable,
                                   java.util.List<JoinKey> conditions, String cardinality, String joinType, SqlJoin actual) {}
    public record TableEvidence(String table, boolean inspected, String description, String grain,
                                java.util.List<FieldEvidence> fields, java.util.List<RelationEvidence> relations) {
        public TableEvidence(String table, boolean inspected, String description, String grain, java.util.List<FieldEvidence> fields) {
            this(table, inspected, description, grain, fields, java.util.List.of());
        }
    }
    public record CalcFieldSuggestion(String expression, String name, String groupType, int deType, String validation, String reason,
                                      String boundExpression, String function) {
        public CalcFieldSuggestion(String expression, String name, String groupType, int deType, String validation, String reason, String boundExpression) {
            this(expression, name, groupType, deType, validation, reason, boundExpression, null);
        }
        public CalcFieldSuggestion(String expression, String name, String groupType, int deType, String validation, String reason) {
            this(expression, name, groupType, deType, validation, reason, null);
        }
    }
    public record Result(String type, String text, String sql, String resourceId, String resourceName,
                         String resourceVersion, String editorId, String draftVersion, java.util.List<TableEvidence> evidence, CalcFieldSuggestion calcField,
                         @JsonInclude(JsonInclude.Include.NON_NULL) String candidateId,
                         @JsonInclude(JsonInclude.Include.NON_NULL) String sqlValidation,
                         @JsonInclude(JsonInclude.Include.NON_NULL) String sqlValidationReason,
                         @JsonInclude(JsonInclude.Include.NON_NULL) AiVisualizationDtos.Plan visualization,
                         @JsonInclude(JsonInclude.Include.NON_NULL) AiVisualizationDtos.CreationAnalysis analysis) {
        public Result(String type, String text, String sql, String resourceId, String resourceName,
                      String resourceVersion, String editorId, String draftVersion, java.util.List<TableEvidence> evidence,
                      CalcFieldSuggestion calcField, String candidateId, String sqlValidation, String sqlValidationReason,
                      AiVisualizationDtos.Plan visualization) {
            this(type, text, sql, resourceId, resourceName, resourceVersion, editorId, draftVersion, evidence, calcField,
                    candidateId, sqlValidation, sqlValidationReason, visualization, null);
        }
        public Result withAnalysis(AiVisualizationDtos.Plan page, AiVisualizationDtos.CreationAnalysis report) {
            return new Result(type, text, sql, resourceId, resourceName, resourceVersion, editorId, draftVersion, evidence,
                    calcField, candidateId, sqlValidation, sqlValidationReason, page, report);
        }

        public Result(String type, String text, String sql, String resourceId, String resourceName,
                      String resourceVersion, String editorId, String draftVersion, java.util.List<TableEvidence> evidence,
                      CalcFieldSuggestion calcField, AiVisualizationDtos.Plan visualization, String candidateId) {
            this(type, text, sql, resourceId, resourceName, resourceVersion, editorId, draftVersion, evidence, calcField,
                    candidateId, null, null, visualization);
        }
        public Result(String type, String text, String sql, String resourceId, String resourceName,
                      String resourceVersion, String editorId, String draftVersion, java.util.List<TableEvidence> evidence,
                      CalcFieldSuggestion calcField, String candidateId, String sqlValidation, String sqlValidationReason) {
            this(type, text, sql, resourceId, resourceName, resourceVersion, editorId, draftVersion, evidence, calcField,
                    candidateId, sqlValidation, sqlValidationReason, null);
        }
        public Result(String type, String text, String sql, String resourceId, String resourceName,
                      String resourceVersion, String editorId, String draftVersion, java.util.List<TableEvidence> evidence,
                      CalcFieldSuggestion calcField, String candidateId) {
            this(type, text, sql, resourceId, resourceName, resourceVersion, editorId, draftVersion, evidence, calcField, candidateId, null, null);
        }
        public Result(String type, String text, String sql, String resourceId, String resourceName,
                      String resourceVersion, String editorId, String draftVersion, java.util.List<TableEvidence> evidence, CalcFieldSuggestion calcField) {
            this(type, text, sql, resourceId, resourceName, resourceVersion, editorId, draftVersion, evidence, calcField, null);
        }
        public Result asCandidate(String id, String answer) {
            return new Result(type, answer, sql, resourceId, resourceName, resourceVersion, editorId, draftVersion, evidence, calcField, id, sqlValidation, sqlValidationReason, visualization);
        }
        public Result(String type, String text, String sql, String resourceId, String resourceName,
                      String resourceVersion, String editorId, String draftVersion, java.util.List<TableEvidence> evidence) {
            this(type, text, sql, resourceId, resourceName, resourceVersion, editorId, draftVersion, evidence, null);
        }
        public Result(String type, String text, String sql, String resourceId, String resourceName,
                      String resourceVersion, String editorId, String draftVersion) {
            this(type, text, sql, resourceId, resourceName, resourceVersion, editorId, draftVersion, java.util.List.of());
        }
    }
    public record Application(@NotBlank String contextVersion, @NotBlank String draftVersion,
                              @Pattern(regexp = "[0-9]{1,20}") String targetResourceId, @Size(max = 100) String candidateId,
                              Boolean targetIsCross) {
        public Application(String contextVersion, String draftVersion, String targetResourceId, String candidateId) {
            this(contextVersion, draftVersion, targetResourceId, candidateId, null);
        }
        public Application(String contextVersion, String draftVersion, String targetResourceId) {
            this(contextVersion, draftVersion, targetResourceId, null);
        }
        public Application(String contextVersion, String draftVersion) { this(contextVersion, draftVersion, null); }
    }
    /** One upstream request, including a provider retry. Reasoning is part of output, never added to it. */
    public record ModelExchange(String stage, long elapsedMillis, Long firstResponseMillis, Long firstContentMillis,
                                Integer inputTokens, Integer outputTokens, Integer reasoningTokens) { }
    public record Metering(long elapsedMillis, Long inputTokens, Long outputTokens, String usageStatus,
                           @JsonInclude(JsonInclude.Include.NON_EMPTY) java.util.List<ModelExchange> exchanges) {
        public Metering(long elapsedMillis, Long inputTokens, Long outputTokens, String usageStatus) {
            this(elapsedMillis, inputTokens, outputTokens, usageStatus, null);
        }
    }
    public record Events(String sessionId, String executionId, String contextVersion, String status, long cursor, java.util.List<Event> events, Result result,
                         String taskId, String attemptId, int attemptNumber, String sourceAttemptId, boolean retryEligible, RecoveryProgress recovery, Metering metering,
                         @JsonInclude(JsonInclude.Include.NON_EMPTY) java.util.List<Result> suggestions, Long acceptedAt, Long queueDeadline, Long startedAt, Long deadline,
                         String question, @JsonInclude(JsonInclude.Include.NON_NULL) String diagnosticId) {
        public Events(String sessionId, String executionId, String contextVersion, String status, long cursor, java.util.List<Event> events, Result result,
                      String taskId, String attemptId, int attemptNumber, String sourceAttemptId, boolean retryEligible, RecoveryProgress recovery, Metering metering,
                      java.util.List<Result> suggestions, Long acceptedAt, Long queueDeadline, Long startedAt, Long deadline, String question) {
            this(sessionId, executionId, contextVersion, status, cursor, events, result, taskId, attemptId, attemptNumber, sourceAttemptId, retryEligible,
                    recovery, metering, suggestions, acceptedAt, queueDeadline, startedAt, deadline, question, null);
        }
        public Events(String sessionId, String executionId, String contextVersion, String status, long cursor, java.util.List<Event> events, Result result,
                      String taskId, String attemptId, int attemptNumber, String sourceAttemptId, boolean retryEligible, RecoveryProgress recovery, Metering metering,
                      java.util.List<Result> suggestions) {
            this(sessionId, executionId, contextVersion, status, cursor, events, result, taskId, attemptId, attemptNumber, sourceAttemptId, retryEligible, recovery,
                    metering, suggestions, null, null, null, null, null);
        }
        public Events(String sessionId, String executionId, String contextVersion, String status, long cursor, java.util.List<Event> events, Result result,
                      String taskId, String attemptId, int attemptNumber, String sourceAttemptId, boolean retryEligible, RecoveryProgress recovery, Metering metering) {
            this(sessionId, executionId, contextVersion, status, cursor, events, result, taskId, attemptId, attemptNumber, sourceAttemptId, retryEligible, recovery, metering, java.util.List.of());
        }
        public Events(String sessionId, String executionId, String contextVersion, String status, long cursor, java.util.List<Event> events, Result result,
                      String taskId, String attemptId, int attemptNumber, String sourceAttemptId, boolean retryEligible, RecoveryProgress recovery) {
            this(sessionId, executionId, contextVersion, status, cursor, events, result, taskId, attemptId, attemptNumber, sourceAttemptId, retryEligible, recovery, null);
        }
        public Events(String sessionId, String executionId, String contextVersion, String status, long cursor, java.util.List<Event> events, Result result,
                      String taskId, String attemptId, int attemptNumber, String sourceAttemptId, boolean retryEligible) {
            this(sessionId, executionId, contextVersion, status, cursor, events, result, taskId, attemptId, attemptNumber, sourceAttemptId, retryEligible, null);
        }
        public Events(String sessionId, String executionId, String contextVersion, String status, long cursor, java.util.List<Event> events, Result result) {
            this(sessionId, executionId, contextVersion, status, cursor, events, result, null, null, 1, null, false);
        }
        public Events(String sessionId, String executionId, String contextVersion, String status, long cursor, java.util.List<Event> events) {
            this(sessionId, executionId, contextVersion, status, cursor, events, null);
        }
    }
    public record Answer(String sessionId, String executionId, String contextVersion, String status, String text) { }
}

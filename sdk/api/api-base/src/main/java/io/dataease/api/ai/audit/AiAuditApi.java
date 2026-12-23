package io.dataease.api.ai.audit;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.dataease.api.ds.DatasourceMetadataAiApi.MetadataResult;
import org.springframework.web.bind.annotation.*;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import java.math.BigInteger;
import java.util.List;

/** Execution audit for authorized AI Records viewers. Task/result APIs retain their own owner checks. */
@RequestMapping("/ai/audit")
public interface AiAuditApi {
    /** One-based page and exclusive upper timestamp bound, in epoch milliseconds. */
    record Search(Integer page, Integer pageSize, Long startedFrom, Long startedBefore,
            String actorName, String actorAccount, String resourceName, String resourceId,
            String organizationId, String feature, String modelId, String status,
            String sortBy, String sortDirection, String modelIdentifier, String keyword) {
        public Search(Integer page, Integer pageSize, Long startedFrom, Long startedBefore,
                String actorName, String actorAccount, String resourceName, String resourceId,
                String organizationId, String feature, String modelId, String status,
                String sortBy, String sortDirection, String modelIdentifier) {
            this(page, pageSize, startedFrom, startedBefore, actorName, actorAccount, resourceName, resourceId,
                    organizationId, feature, modelId, status, sortBy, sortDirection, modelIdentifier, null);
        }
        public Search(Integer page, Integer pageSize, Long startedFrom, Long startedBefore,
                String actorName, String actorAccount, String resourceName, String resourceId,
                String organizationId, String feature, String modelId, String status,
                String sortBy, String sortDirection) {
            this(page, pageSize, startedFrom, startedBefore, actorName, actorAccount, resourceName, resourceId,
                    organizationId, feature, modelId, status, sortBy, sortDirection, null);
        }
        public Search(Integer page, Integer pageSize, Long startedFrom, Long startedBefore) {
            this(page, pageSize, startedFrom, startedBefore, null, null, null, null,
                    null, null, null, null, null, null);
        }
    }
    record Option(String id, String label,
            @JsonInclude(JsonInclude.Include.NON_NULL) String modelIdentifier,
            @JsonInclude(JsonInclude.Include.NON_DEFAULT) boolean deleted,
            @JsonInclude(JsonInclude.Include.NON_NULL) Long deletedAt) {
        public Option(String id, String label, String modelIdentifier, boolean deleted) {
            this(id, label, modelIdentifier, deleted, null);
        }
        public Option(String id, String label) { this(id, label, null, false); }
    }
    record FilterOptions(List<Option> organizations, List<String> features, List<Option> models, List<String> statuses,
            List<String> modelIdentifiers) {
        public FilterOptions(List<Option> organizations, List<String> features, List<Option> models, List<String> statuses) {
            this(organizations, features, models, statuses, List.of());
        }
    }
    record Page(List<Summary> items, long total, int page, int pageSize, FilterOptions options) {
        public Page(List<Summary> items, long total, int page, int pageSize) {
            this(items, total, page, pageSize, new FilterOptions(List.of(), List.of(), List.of(), List.of()));
        }
    }
    record FailedItem(String item, String errorCode, String stage, Integer httpStatus, String providerCode) { }
    record TaskDiagnostics(String stage, Integer httpStatus, String providerCode, List<FailedItem> failedItems,
            boolean partialResult,
            @JsonInclude(JsonInclude.Include.NON_NULL) String responseType,
            @JsonInclude(JsonInclude.Include.NON_NULL) String fieldPath,
            @JsonInclude(JsonInclude.Include.NON_NULL) String expectedType,
            @JsonInclude(JsonInclude.Include.NON_NULL) String actualType,
            @JsonInclude(JsonInclude.Include.NON_NULL) String reason,
            @JsonInclude(JsonInclude.Include.NON_NULL) MetadataResult metadata) {
        public TaskDiagnostics(String stage, Integer httpStatus, String providerCode, List<FailedItem> failedItems,
                               boolean partialResult, String responseType, String fieldPath, String expectedType,
                               String actualType, String reason) {
            this(stage, httpStatus, providerCode, failedItems, partialResult, responseType, fieldPath, expectedType,
                    actualType, reason, null);
        }
        public TaskDiagnostics withMetadata(MetadataResult result) {
            return new TaskDiagnostics(stage, httpStatus, providerCode, failedItems, partialResult, responseType,
                    fieldPath, expectedType, actualType, reason, result);
        }
        public TaskDiagnostics(String stage, Integer httpStatus, String providerCode, List<FailedItem> failedItems, boolean partialResult) {
            this(stage, httpStatus, providerCode, failedItems, partialResult, null, null, null, null, null);
        }
    }
    /** Visible current path, or only an identifier and status if the resource is unavailable. */
    record Resource(String id, String path, String status, String name) { }
    /** modelName is the current display name, modelIdentifier is the value recorded at execution. */
    record Summary(String executionId, String taskId, String attemptId, String sourceAttemptId, Integer attemptNumber,
            @JsonSerialize(using = ToStringSerializer.class) Long actorId,
            @JsonSerialize(using = ToStringSerializer.class) Long organizationId,
            @JsonSerialize(using = ToStringSerializer.class) Long proxyOrganizationId,
            String feature, String resourceReference, String deploymentMode,
            @JsonSerialize(using = ToStringSerializer.class) Long modelId,
            Long modelRevision, Long credentialRevision, Long settingRevision, String modelIdentifier,
            Long startedAt, Long finishedAt, Long retentionExpiresAt, String status,
            Boolean incomplete, Long gapCount, Integer lastSequence,
            String actorName, String actorAccount, String organizationName, String resourceId, String resourceName,
            Long durationMillis, TokenUsage tokenUsage, int modelCount, String cancellationReason, String failureCode, Long runStartedAt,
            TaskDiagnostics taskDiagnostics, String modelName, Resource dataset, Resource datasource) {
        public Summary(String executionId, String taskId, String attemptId, String sourceAttemptId, Integer attemptNumber,
                Long actorId, Long organizationId, Long proxyOrganizationId, String feature, String resourceReference,
                String deploymentMode, Long modelId, Long modelRevision, Long credentialRevision, Long settingRevision,
                String modelIdentifier, Long startedAt, Long finishedAt, Long retentionExpiresAt, String status,
                Boolean incomplete, Long gapCount, Integer lastSequence,
                String actorName, String actorAccount, String organizationName, String resourceId, String resourceName,
                Long durationMillis, TokenUsage tokenUsage, int modelCount, String cancellationReason, String failureCode,
                Long runStartedAt, TaskDiagnostics taskDiagnostics, String modelName) {
            this(executionId, taskId, attemptId, sourceAttemptId, attemptNumber, actorId, organizationId, proxyOrganizationId,
                    feature, resourceReference, deploymentMode, modelId, modelRevision, credentialRevision, settingRevision,
                    modelIdentifier, startedAt, finishedAt, retentionExpiresAt, status, incomplete, gapCount, lastSequence,
                    actorName, actorAccount, organizationName, resourceId, resourceName, durationMillis, tokenUsage, modelCount,
                    cancellationReason, failureCode, runStartedAt, taskDiagnostics, modelName, null, null);
        }
        public Summary(String executionId, String taskId, String attemptId, String sourceAttemptId, Integer attemptNumber,
                Long actorId, Long organizationId, Long proxyOrganizationId, String feature, String resourceReference,
                String deploymentMode, Long modelId, Long modelRevision, Long credentialRevision, Long settingRevision,
                String modelIdentifier, Long startedAt, Long finishedAt, Long retentionExpiresAt, String status,
                Boolean incomplete, Long gapCount, Integer lastSequence,
                String actorName, String actorAccount, String organizationName, String resourceId, String resourceName,
                Long durationMillis, TokenUsage tokenUsage, int modelCount, String cancellationReason, String failureCode,
                Long runStartedAt, TaskDiagnostics taskDiagnostics) {
            this(executionId, taskId, attemptId, sourceAttemptId, attemptNumber, actorId, organizationId, proxyOrganizationId,
                    feature, resourceReference, deploymentMode, modelId, modelRevision, credentialRevision, settingRevision,
                    modelIdentifier, startedAt, finishedAt, retentionExpiresAt, status, incomplete, gapCount, lastSequence,
                    actorName, actorAccount, organizationName, resourceId, resourceName, durationMillis, tokenUsage, modelCount,
                    cancellationReason, failureCode, runStartedAt, taskDiagnostics, null);
        }
        public Summary(String executionId, String taskId, String attemptId, String sourceAttemptId, Integer attemptNumber,
                Long actorId, Long organizationId, Long proxyOrganizationId, String feature, String resourceReference,
                String deploymentMode, Long modelId, Long modelRevision, Long credentialRevision, Long settingRevision,
                String modelIdentifier, Long startedAt, Long finishedAt, Long retentionExpiresAt, String status,
                Boolean incomplete, Long gapCount, Integer lastSequence,
                String actorName, String actorAccount, String organizationName, String resourceId, String resourceName,
                Long durationMillis, TokenUsage tokenUsage, int modelCount, String cancellationReason, String failureCode, Long runStartedAt) {
            this(executionId, taskId, attemptId, sourceAttemptId, attemptNumber, actorId, organizationId, proxyOrganizationId,
                    feature, resourceReference, deploymentMode, modelId, modelRevision, credentialRevision, settingRevision,
                    modelIdentifier, startedAt, finishedAt, retentionExpiresAt, status, incomplete, gapCount, lastSequence,
                    actorName, actorAccount, organizationName, resourceId, resourceName, durationMillis, tokenUsage, modelCount,
                    cancellationReason, failureCode, runStartedAt, null);
        }
        public Summary(String executionId, String taskId, String attemptId, String sourceAttemptId, Integer attemptNumber,
                Long actorId, Long organizationId, Long proxyOrganizationId, String feature, String resourceReference,
                String deploymentMode, Long modelId, Long modelRevision, Long credentialRevision, Long settingRevision,
                String modelIdentifier, Long startedAt, Long finishedAt, Long retentionExpiresAt, String status,
                Boolean incomplete, Long gapCount, Integer lastSequence,
                String actorName, String actorAccount, String organizationName, String resourceId, String resourceName,
                Long durationMillis, TokenUsage tokenUsage, int modelCount, String cancellationReason, String failureCode) {
            this(executionId, taskId, attemptId, sourceAttemptId, attemptNumber, actorId, organizationId, proxyOrganizationId,
                    feature, resourceReference, deploymentMode, modelId, modelRevision, credentialRevision, settingRevision,
                    modelIdentifier, startedAt, finishedAt, retentionExpiresAt, status, incomplete, gapCount, lastSequence,
                    actorName, actorAccount, organizationName, resourceId, resourceName, durationMillis, tokenUsage, modelCount,
                    cancellationReason, failureCode, null);
        }
        public Summary(String executionId, String taskId, String attemptId, String sourceAttemptId, Integer attemptNumber,
                Long actorId, Long organizationId, Long proxyOrganizationId, String feature, String resourceReference,
                String deploymentMode, Long modelId, Long modelRevision, Long credentialRevision, Long settingRevision,
                String modelIdentifier, Long startedAt, Long finishedAt, Long retentionExpiresAt, String status,
                Boolean incomplete, Long gapCount, Integer lastSequence,
                String actorName, String actorAccount, String organizationName, String resourceId, String resourceName,
                Long durationMillis, TokenUsage tokenUsage, int modelCount) {
            this(executionId, taskId, attemptId, sourceAttemptId, attemptNumber, actorId, organizationId,
                    proxyOrganizationId, feature, resourceReference, deploymentMode, modelId, modelRevision,
                    credentialRevision, settingRevision, modelIdentifier, startedAt, finishedAt, retentionExpiresAt,
                    status, incomplete, gapCount, lastSequence, actorName, actorAccount, organizationName, resourceId,
                    resourceName, durationMillis, tokenUsage, modelCount, null, null);
        }
        public Summary(String executionId, String taskId, String attemptId, String sourceAttemptId, Integer attemptNumber,
                Long actorId, Long organizationId, Long proxyOrganizationId, String feature, String resourceReference,
                String deploymentMode, Long modelId, Long modelRevision, Long credentialRevision, Long settingRevision,
                String modelIdentifier, Long startedAt, Long finishedAt, Long retentionExpiresAt, String status,
                Boolean incomplete, Long gapCount, Integer lastSequence) {
            this(executionId, taskId, attemptId, sourceAttemptId, attemptNumber, actorId, organizationId,
                    proxyOrganizationId, feature, resourceReference, deploymentMode, modelId, modelRevision,
                    credentialRevision, settingRevision, modelIdentifier, startedAt, finishedAt, retentionExpiresAt,
                    status, incomplete, gapCount, lastSequence, null, null, null, null, null, null, null,
                    modelId == null && modelIdentifier == null ? 0 : 1);
        }
    }
    enum UsageCoverage { COMPLETE, PARTIAL, UNKNOWN }
    record TokenUsage(UsageCoverage coverage, @JsonSerialize(using = ToStringSerializer.class) BigInteger totalTokens,
            long modelRequests, long reportedRequests) { }
    record EntrySearch(Integer page, Integer pageSize) { }
    record EntryPage(List<EntryMetadata> items, long total, int page, int pageSize, long missingEntries) { }
    record EntryMetadata(@JsonSerialize(using = ToStringSerializer.class) Long id, Integer sequence, String stepId,
            @JsonSerialize(using = ToStringSerializer.class) Long previousEntryId, Integer previousSequence, String kind, String toolName,
            Integer technicalRetries, Integer corrections, String recoveryReason, Long startedAt, Long finishedAt, Long durationMillis,
            String status, String errorCode, Boolean incomplete, Boolean captureTruncated, Boolean validationFailed,
            @JsonSerialize(using = ToStringSerializer.class) Long modelId, Long modelRevision, Long credentialRevision,
            Long settingRevision, String modelIdentifier, TokenUsage tokenUsage, String modelName) {
        public EntryMetadata(Long id, Integer sequence, String stepId, Long previousEntryId, Integer previousSequence,
                String kind, String toolName, Integer technicalRetries, Integer corrections, String recoveryReason,
                Long startedAt, Long finishedAt, Long durationMillis, String status, String errorCode, Boolean incomplete,
                Boolean captureTruncated, Boolean validationFailed, Long modelId, Long modelRevision, Long credentialRevision,
                Long settingRevision, String modelIdentifier, TokenUsage tokenUsage) {
            this(id, sequence, stepId, previousEntryId, previousSequence, kind, toolName, technicalRetries, corrections,
                    recoveryReason, startedAt, finishedAt, durationMillis, status, errorCode, incomplete, captureTruncated,
                    validationFailed, modelId, modelRevision, credentialRevision, settingRevision, modelIdentifier, tokenUsage, null);
        }
    }
    record EntryEvidence(String requestBody, String responseBody, String usageJson) { }

    record Entry(@JsonSerialize(using = ToStringSerializer.class) Long id, Integer sequence, String stepId, @JsonSerialize(using = ToStringSerializer.class) Long previousEntryId, String kind,
            Integer technicalRetries, Integer corrections, String requestBody, String responseBody,
            String usageJson, Long startedAt, Long finishedAt, String status, String errorCode, Boolean incomplete,
            @JsonSerialize(using = ToStringSerializer.class) Long modelId, Long modelRevision, Long credentialRevision, Long settingRevision, String modelIdentifier) { }
    record Detail(String executionId, String taskId, String attemptId, String sourceAttemptId, Integer attemptNumber,
            @JsonSerialize(using = ToStringSerializer.class) Long actorId, @JsonSerialize(using = ToStringSerializer.class) Long organizationId, @JsonSerialize(using = ToStringSerializer.class) Long proxyOrganizationId, String feature, String resourceReference,
            String deploymentMode, @JsonSerialize(using = ToStringSerializer.class) Long modelId, Long modelRevision, Long credentialRevision, Long settingRevision,
            String modelIdentifier, Long startedAt, Long finishedAt, Long retentionExpiresAt, String status,
            Boolean incomplete, Long gapCount, Integer lastSequence, boolean entriesTruncated, List<Entry> entries) { }
    @GetMapping Page list(@ModelAttribute Search search);

    /** Exact diagnostic lookup over retained executions, independent of list filters. */
    @GetMapping("/lookup") List<Summary> lookup(@RequestParam("number") String number);

    @GetMapping("/{executionId}/summary") Summary summary(@PathVariable("executionId") String executionId);

    @GetMapping("/{executionId}/entries")
    EntryPage entries(@PathVariable("executionId") String executionId, @ModelAttribute EntrySearch search);

    @GetMapping("/{executionId}/entries/{entryId}")
    EntryEvidence evidence(@PathVariable("executionId") String executionId, @PathVariable("entryId") long entryId);

    @GetMapping("/{executionId}") Detail get(@PathVariable("executionId") String executionId);
}

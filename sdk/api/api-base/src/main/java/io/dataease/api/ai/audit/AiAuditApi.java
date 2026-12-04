package io.dataease.api.ai.audit;

import org.springframework.web.bind.annotation.*;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import java.math.BigInteger;
import java.util.List;

/** Administrator-only execution audit. Task/result APIs expose their own owner-safe projections. */
@RequestMapping("/ai/audit")
public interface AiAuditApi {
    /** One-based page and exclusive upper timestamp bound, in epoch milliseconds. */
    record Search(Integer page, Integer pageSize, Long startedFrom, Long startedBefore) { }
    record Page(List<Summary> items, long total, int page, int pageSize) { }
    record Summary(String executionId, String taskId, String attemptId, String sourceAttemptId, Integer attemptNumber,
            @JsonSerialize(using = ToStringSerializer.class) Long actorId,
            @JsonSerialize(using = ToStringSerializer.class) Long organizationId,
            @JsonSerialize(using = ToStringSerializer.class) Long proxyOrganizationId,
            String feature, String resourceReference, String deploymentMode,
            @JsonSerialize(using = ToStringSerializer.class) Long modelId,
            Long modelRevision, Long credentialRevision, Long settingRevision, String modelIdentifier,
            Long startedAt, Long finishedAt, Long retentionExpiresAt, String status,
            Boolean incomplete, Long gapCount, Integer lastSequence, Long durationMillis, TokenUsage tokenUsage) { }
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
            Long settingRevision, String modelIdentifier, TokenUsage tokenUsage) { }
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

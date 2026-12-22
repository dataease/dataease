package io.dataease.ai.support;

import com.fasterxml.jackson.databind.JsonNode;
import io.dataease.api.ai.audit.AiAuditApi.TaskDiagnostics;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.exception.ErrorResponses;
import io.dataease.i18n.Translator;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class AiErrors {
    private AiErrors() { }
    // These explicit refusals keep their legacy HTTP 500 but settle the editor's submission.
    private static final Set<String> ADMISSION_REFUSALS = Set.of(
            "scope_changed", "key_unavailable", "configuration_unavailable", "policy_blocked", "input_limit");
    // Some existing business codes differ from their HTTP category's default code.
    private record Contract(int businessCode, ErrorCategory category, String safeCode) {
        private Contract(int businessCode, ErrorCategory category) { this(businessCode, category, null); }
    }
    private static Contract contract(String code) {
        return switch (code) {
            case "execution_route_unavailable" -> new Contract(60002, ErrorCategory.UPSTREAM);
            case "physical_fields_incomplete",
                    "response_truncated", "model_refusal", "content_filter", "legacy_function_call", "mixed_tool_protocols",
                    "response_empty", "response_content_invalid", "response_incomplete", "response_finish_invalid",
                    "response_not_stream", "response_service_error", "response_limit" ->
                    new Contract(500, ErrorCategory.UPSTREAM);
            case "model_idle_timeout", "execution_timeout", "provider_request_timeout", "provider_gateway_timeout" ->
                    new Contract(60005, ErrorCategory.UPSTREAM_TIMEOUT);
            case "request_input_limit", "cross_unsupported" -> new Contract(10001, ErrorCategory.VALIDATION);
            case "metadata_selection_invalid", "legacy_limits", "draft_expired", "model_required",
                    "calc_sql_manual", "calc_dialect_manual", "calc_canvas_manual",
                    "sql_preview_invalid", "calc_parameter_invalid", "calc_parameter_conflict", "calc_parameter_duplicate",
                    "calc_field_type_mismatch", "calc_field_selection_mismatch",
                    "calc_table_invalid", "calc_fields_invalid", "calc_field_limit", "calc_join_invalid", "calc_date_format_invalid" ->
                    new Contract(500, ErrorCategory.VALIDATION);
            case "result_expired", "editor_ended" -> new Contract(50001, ErrorCategory.NOT_FOUND);
            case "forbidden", "permission_unconfirmed", "disabled", "organization_disabled", "session_invalidated" ->
                    new Contract(70001, ErrorCategory.FORBIDDEN);
            case "editor_disconnected", "session_capacity", "conversation_turn_limit", "conflict", "concurrency", "task_resource_busy",
                    "interactive_queue_full", "interactive_queue_timeout", "task_queue_full", "task_user_queue_full" -> new Contract(50005, ErrorCategory.CONFLICT);
            case null, default -> new Contract(500, null);
        };
    }
    // Only protocol constants and JSON types belong in diagnostics. Never retain the offending value.
    private static final class ProtocolEvidence {
        String responseType;
        String fieldPath;
        String expectedType;
        String actualType;
        String reason;

        TaskDiagnostics snapshot(String stage, Integer httpStatus, String providerCode) {
            return new TaskDiagnostics(stage, httpStatus, providerCode, List.of(), false,
                    responseType, fieldPath, expectedType, actualType, reason);
        }
    }
    public static final class Failure extends DEException {
        private final String safeCode;
        private long retryAfterMillis;
        private Integer httpStatus;
        private String providerCode;
        private String stage;
        private final ProtocolEvidence evidence = new ProtocolEvidence();
        private Failure(String code) {
            this(code, contract(code));
        }
        private Failure(String code, Contract contract) {
            this(code, contract, "");
        }
        private Failure(String code, Contract contract, String prefix) {
            super(contract.businessCode(), prefix + Translator.get("i18n_ai_" + code));
            safeCode = contract.safeCode() == null ? code : contract.safeCode();
            if (contract.category() != null) setCategory(contract.category());
            if (contract.category() != null || code != null && ADMISSION_REFUSALS.contains(code)) setMessageKey("i18n_ai_" + code);
        }
        public String safeCode() { return safeCode; }
        // The retry policy can group several model conflicts under one code. Retain the
        // specific public reason for a refusal without storing a localized message or args.
        public String admissionCode() {
            if (getMessageKey() == null || !getMessageKey().startsWith("i18n_ai_")) return null;
            String reason = getMessageKey().substring("i18n_ai_".length());
            if (getCategory() == ErrorCategory.VALIDATION || ADMISSION_REFUSALS.contains(reason)) return reason;
            return switch (reason) {
                case "physical_fields_incomplete", "permission_unconfirmed",
                        "forbidden", "disabled", "organization_disabled", "session_capacity", "conversation_turn_limit", "interactive_queue_full",
                        "task_queue_full", "task_user_queue_full", "task_resource_busy",
                        "model_disabled", "model_not_configured", "model_unverified", "model_unavailable",
                        "conversation_unavailable", "retry_unavailable", "concurrency", "conflict" -> reason;
                default -> null;
            };
        }
        public long retryAfterMillis() { return retryAfterMillis; }
        public Integer httpStatus() { return httpStatus; }
        public String providerCode() { return providerCode; }
        public Failure withHttpStatus(int status) {
            this.httpStatus = status;
            return this;
        }
    }
    public static Failure streamError(String providerCode) {
        var failure = new Failure("response_service_error");
        failure.stage = "RESPONSE";
        failure.providerCode = providerCode;
        return failure;
    }
    public static Failure missingStream(int status, String responseType) {
        var failure = new Failure("response_not_stream");
        failure.httpStatus = status;
        failure.stage = "RESPONSE";
        failure.evidence.responseType = responseType;
        return failure;
    }
    public static Failure diagnostic(String code, String stage, String fieldPath, String reason) {
        var failure = new Failure(code);
        failure.stage = stage;
        failure.evidence.fieldPath = fieldPath;
        failure.evidence.reason = reason;
        return failure;
    }
    public static Failure diagnostic(String code, String stage, String fieldPath, String expectedType, JsonNode actual) {
        var failure = diagnostic(code, stage, fieldPath, null);
        failure.evidence.expectedType = expectedType;
        if (actual == null || actual.isMissingNode()) failure.evidence.reason = "missing";
        else failure.evidence.actualType = actual.isIntegralNumber() ? "integer" : actual.getNodeType().name().toLowerCase(Locale.ROOT);
        return failure;
    }
    // Keep transport classification (including retry eligibility) separate from the final author message.
    public static String conversationCode(String code, Throwable cause) {
        if (cause instanceof Failure failure && failure.httpStatus != null) {
            if ("provider_rejected".equals(code) && "unsupported_parameter".equals(failure.providerCode)) return "provider_unsupported";
            if ("upstream_failed".equals(code) && failure.httpStatus >= 300) return "provider_failed";
        }
        return code;
    }
    public static TaskDiagnostics diagnostics(String code, Throwable failure, String step) {
        String stage = switch (code) {
            case "interactive_queue_timeout", "interactive_queue_full" -> "QUEUE";
            case "input_limit" -> "PREPARE";
            case "output_limit", "response_truncated" -> "OUTPUT";
            case "execution_timeout", "step_limit" -> "EXECUTION";
            case "response_empty", "response_invalid", "model_refusal", "content_filter",
                    "legacy_function_call", "mixed_tool_protocols" -> "RESPONSE";
            case "sql_read_query_required", "sql_references_unverified", "sql_unsupported_shape", "sql_validation_failed" -> "VALIDATE";
            case "tool_result_limit", "tool_result_invalid" -> "TOOL_RESULT";
            case "table_outside_task", "invalid_formula", "formula_execution_failed" -> "VALIDATE";
            case "tool_datasource_required", "tool_configuration_invalid", "outcome_unknown" -> "TOOL";
            case "tool_batch_limit", "duplicate_tool_call" -> "TOOL_VALIDATION";
            case null, default -> step;
        };
        if (!(failure instanceof Failure known)) return new TaskDiagnostics(stage, null, null, List.of(), false);
        return known.evidence.snapshot(known.stage == null ? stage : known.stage, known.httpStatus, known.providerCode);
    }
    public static String code(Exception error) { return error instanceof Failure failure ? failure.safeCode() : "upstream_failed"; }
    public static String taskCode(Throwable error) {
        if (!(error instanceof Failure failure)) return "upstream_failed";
        if (Integer.valueOf(408).equals(failure.httpStatus())) return "provider_request_timeout";
        if (Integer.valueOf(504).equals(failure.httpStatus())) return "provider_gateway_timeout";
        return failure.safeCode();
    }
    public static RuntimeException providerFailure(String code, long millis, int status, String providerCode) {
        var failure = new Failure(code);
        failure.retryAfterMillis = Math.max(0, millis);
        failure.httpStatus = status;
        failure.providerCode = providerCode;
        return failure;
    }
    // Show the specific admission failure while retaining the task cancellation and recovery reason.
    public static RuntimeException modelConflict(String reason) {
        return new Failure(reason, new Contract(500, ErrorCategory.CONFLICT, "model_unavailable"));
    }
    // Local capability checks keep their existing SDK code and expose only the confirmed restriction.
    public static Failure unsupported(String reason) {
        var failure = new Failure(reason, new Contract(500, null, "unsupported"));
        failure.setMessageKey("i18n_ai_" + reason);
        return failure;
    }
    public record Refusal(String code, String diagnosticId) {
        public void attach(Failure failure) {
            failure.setErrorData(diagnosticId == null ? Map.of("admission", "REJECTED")
                    : Map.of("admission", "REJECTED", "diagnosticId", diagnosticId));
        }
        public Failure replay() {
            Failure failure = switch (code) {
                case "model_disabled", "model_not_configured", "model_unverified", "model_unavailable" ->
                        new Failure(code, new Contract(500, ErrorCategory.CONFLICT, "model_unavailable"));
                case "conversation_unavailable", "retry_unavailable" -> unsupported(code);
                default -> new Failure(code);
            };
            attach(failure);
            return failure;
        }
    }

    // A failed provider check cannot confirm revocation for a new question or task.
    public static Failure usageFailure(Failure denied) {
        if (!"forbidden".equals(denied.safeCode()) || !(denied.getCause() instanceof RuntimeException cause)) return denied;
        var failure = editorPermissionFailure(cause);
        if (failure instanceof Failure known) return known;
        throw failure;
    }

    public static RuntimeException editorPermissionFailure(Exception failure) {
        if (failure instanceof Failure known) return known;
        if (failure instanceof DEException denied) {
            if (ErrorResponses.category(denied) == ErrorCategory.FORBIDDEN) return error("forbidden");
            // Keep the existing recheck for permission reads concurrent with a resource update.
            if (denied.getCategory() == ErrorCategory.CONFLICT && "i18n_error_conflict".equals(denied.getMessageKey()))
                return denied;
        }
        return error("permission_unconfirmed");
    }

    // Only display names already authorized for this request. Replays and audit summaries keep the code alone.
    public static Failure located(String code, String... labels) {
        String location = java.util.Arrays.stream(labels).filter(label -> !label.isBlank())
                .collect(java.util.stream.Collectors.joining(" / "));
        return new Failure(code, contract(code), location.isEmpty() ? "" : location + " — ");
    }

    public static RuntimeException error(String code) {
        return new Failure(code);
    }
}

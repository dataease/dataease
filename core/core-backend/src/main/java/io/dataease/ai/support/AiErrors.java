package io.dataease.ai.support;

import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.i18n.Translator;

public final class AiErrors {
    private AiErrors() { }
    // Some existing business codes differ from their HTTP category's default code.
    private record Contract(int businessCode, ErrorCategory category, String safeCode) {
        private Contract(int businessCode, ErrorCategory category) { this(businessCode, category, null); }
    }
    private static Contract contract(String code) {
        return switch (code) {
            case "execution_route_unavailable" -> new Contract(60002, ErrorCategory.UPSTREAM);
            case "response_truncated", "model_refusal", "content_filter", "legacy_function_call", "mixed_tool_protocols" ->
                    new Contract(500, ErrorCategory.UPSTREAM);
            case "model_idle_timeout", "execution_timeout", "provider_request_timeout", "provider_gateway_timeout" ->
                    new Contract(60005, ErrorCategory.UPSTREAM_TIMEOUT);
            case "legacy_limits", "draft_expired", "model_required", "calc_sql_manual", "calc_dialect_manual", "calc_canvas_manual" ->
                    new Contract(500, ErrorCategory.VALIDATION);
            case "result_expired", "editor_ended" -> new Contract(50001, ErrorCategory.NOT_FOUND);
            case "forbidden", "disabled", "organization_disabled", "session_invalidated" -> new Contract(70001, ErrorCategory.FORBIDDEN);
            case "editor_disconnected", "session_capacity", "conflict", "concurrency", "task_resource_busy",
                    "interactive_queue_full", "interactive_queue_timeout", "task_queue_full", "task_user_queue_full" -> new Contract(50005, ErrorCategory.CONFLICT);
            case null, default -> new Contract(500, null);
        };
    }
    public static final class Failure extends DEException {
        private final String safeCode;
        private long retryAfterMillis;
        private Integer httpStatus;
        private String providerCode;
        private Failure(String code) {
            this(code, contract(code));
        }
        private Failure(String code, Contract contract) {
            super(contract.businessCode(), Translator.get("i18n_ai_" + code));
            safeCode = contract.safeCode() == null ? code : contract.safeCode();
            if (contract.category() != null) setCategory(contract.category());
            if (contract.category() != null || "scope_changed".equals(code)) setMessageKey("i18n_ai_" + code);
        }
        public String safeCode() { return safeCode; }
        public long retryAfterMillis() { return retryAfterMillis; }
        public Integer httpStatus() { return httpStatus; }
        public String providerCode() { return providerCode; }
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
    public static RuntimeException error(String code) {
        return new Failure(code);
    }
}

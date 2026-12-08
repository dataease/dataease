package io.dataease.ai.support;

import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.i18n.Translator;

public final class AiErrors {
    private AiErrors() { }
    // Some existing business codes differ from their HTTP category's default code.
    private record Contract(int businessCode, ErrorCategory category) { }
    private static Contract contract(String code) {
        return switch (code) {
            case "execution_route_unavailable" -> new Contract(60002, ErrorCategory.UPSTREAM);
            case "response_truncated" -> new Contract(500, ErrorCategory.UPSTREAM);
            case "draft_expired", "model_required", "calc_sql_manual", "calc_dialect_manual", "calc_canvas_manual" ->
                    new Contract(500, ErrorCategory.VALIDATION);
            case "result_expired", "editor_ended" -> new Contract(50001, ErrorCategory.NOT_FOUND);
            case "forbidden", "disabled", "organization_disabled", "session_invalidated" -> new Contract(70001, ErrorCategory.FORBIDDEN);
            case "editor_disconnected", "session_capacity", "conflict", "concurrency", "task_resource_busy",
                    "task_queue_full", "task_user_queue_full" -> new Contract(50005, ErrorCategory.CONFLICT);
            case null, default -> new Contract(500, null);
        };
    }
    public static final class Failure extends DEException {
        private final String safeCode;
        private final boolean missingConversation;
        private long retryAfterMillis;
        private Failure(String code) {
            this(code, false);
        }
        private Failure(String code, boolean missingConversation) {
            this(code, contract(code), missingConversation);
        }
        private Failure(String code, Contract contract, boolean missingConversation) {
            super(contract.businessCode(), Translator.get("i18n_ai_" + code));
            safeCode = code;
            this.missingConversation = missingConversation;
            if (contract.category() != null) setCategory(contract.category());
            if (contract.category() != null || "scope_changed".equals(code)) setMessageKey("i18n_ai_" + code);
        }
        public String safeCode() { return safeCode; }
        public boolean missingConversation() { return missingConversation; }
        public long retryAfterMillis() { return retryAfterMillis; }
    }
    public static String code(Exception error) { return error instanceof Failure failure ? failure.safeCode() : "upstream_failed"; }
    public static Failure missingConversation() { return new Failure("forbidden", true); }
    public static RuntimeException retryAfter(String code, long millis) { var failure = new Failure(code); failure.retryAfterMillis = Math.max(0, millis); return failure; }
    public static RuntimeException error(String code) {
        return new Failure(code);
    }
}

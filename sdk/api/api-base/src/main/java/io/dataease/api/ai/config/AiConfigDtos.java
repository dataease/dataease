package io.dataease.api.ai.config;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JacksonAnnotationsInside;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import jakarta.validation.constraints.*;
import jakarta.validation.Valid;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;
import java.util.List;

/** 管理 HTTP 契约不包含 Spring AI 对象、密文或凭据摘要。 */
public final class AiConfigDtos {
    private AiConfigDtos() { }
    public static final int MAX_RUNNING_PER_CATEGORY = 100;
    private static final int MODEL_REQUESTS_2_68 = 30;
    public static final int DEFAULT_MAX_MODEL_REQUESTS = MODEL_REQUESTS_2_68;
    /** Values round-tripped by the retired model-request controls in older clients. */
    public static final int LEGACY_TIMEOUT = 60, LEGACY_INTERACTIVE = 5, LEGACY_BACKGROUND = 2;

    public record CallLimitDefaults(int modelIdleTimeoutSeconds, int interactiveTimeoutSeconds, int backgroundTimeoutSeconds,
            int maxModelRequests, int maxInputChars, int maxOutputTokens, String maxInputCharsText, String maxOutputTokensText,
            int interactiveMaxRunning, int interactiveMaxWaitSeconds, TaskScheduling taskScheduling, Recovery recovery, Retention retention) { }

    /** Historical migration input. Future defaults must leave this version unchanged. */
    public static final CallLimitDefaults CALL_LIMITS_2_68 = new CallLimitDefaults(180, 600, 1800,
            MODEL_REQUESTS_2_68, 0, 0, "0", "0", 20, 30, new TaskScheduling(5, 200, 20, 1800),
            new Recovery(2, 3, 1000), new Retention(30, 7));
    public static final CallLimitDefaults CALL_LIMIT_DEFAULTS = CALL_LIMITS_2_68;

    // Jackson's default integer coercion truncates fractions before Jakarta validation.
    @java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)
    @JacksonAnnotationsInside
    @JsonDeserialize(using = ExactIntegerReader.class)
    private @interface ExactInteger { }

    public static final class ExactIntegerReader extends JsonDeserializer<Integer> {
        @Override
        public Integer deserialize(JsonParser parser, DeserializationContext context) throws java.io.IOException {
            if (parser.currentToken().isNumeric()) {
                try { return parser.getDecimalValue().intValueExact(); }
                catch (ArithmeticException ignored) { /* Report a field validation error without echoing the input. */ }
            }
            return context.reportInputMismatch(Integer.class, "Expected an exact integer");
        }
    }
    @Getter @Setter
    public static class Candidate {
        @JsonSerialize(using = ToStringSerializer.class)
        private Long id;
        private Long expectedVersion;
        private Long expectedConfigRevision;
        private String draftHandle;
        @Size(max = 128) private String name;
        @NotBlank @Pattern(regexp = "OPENAI_COMPATIBLE") private String provider;
        @NotBlank @Size(max = 2048) private String baseUrl;
        @Size(max = 4096) private String apiKey;
        @Size(max = 256) private String modelIdentifier;
        @Pattern(regexp = "UNKNOWN|PUBLIC|PRIVATE|GATEWAY|UNVERIFIED")
        private String processingLocation = "UNKNOWN";
        @Size(max = 512) private String processingNote;
        private String testProof;
    }
    public record Draft(@JsonSerialize(using = ToStringSerializer.class) Long id, String draftHandle) { }
    public record Model(@JsonSerialize(using = ToStringSerializer.class) Long id, String name,
            String provider, String baseUrl, String modelIdentifier, boolean keyConfigured,
            boolean enabled, boolean validated, Long configRevision, Long rowVersion,
            String processingLocation, String processingNote, String outputTokenParameter, String lastTestStatus,
            Long lastTestTime, String lastTestErrorCode, long organizationReferences, boolean systemDefault, List<String> organizationNames, long historicalOrganizationReferences) { }
    public record TestResult(boolean basic, boolean structured, String errorCode, String testProof) { }
    public record Recovery(@ExactInteger @Min(0) @Max(5) int stepRetries, @ExactInteger @Min(0) @Max(5) int attemptRetries,
                           @ExactInteger @Min(100) @Max(10000) int initialDelayMillis) { }
    public record TaskScheduling(@ExactInteger @Min(1) @Max(MAX_RUNNING_PER_CATEGORY) int maxRunning, @ExactInteger @Min(1) @Max(10000) int maxQueued,
            @ExactInteger @Min(1) @Max(1000) int maxQueuedPerUser, @ExactInteger @Min(1) @Max(86400) int maxWaitSeconds) { }
    public record Retention(@ExactInteger @Min(1) @Max(3650) int auditDays, @ExactInteger @Min(1) @Max(3650) int deliveryDays) { }
    public record Settings(boolean enabled, @JsonSerialize(using = ToStringSerializer.class) Long defaultModelId,
            boolean allowSamples, int requestTimeoutSeconds, int maxInputChars, int maxOutputTokens,
            int interactiveConcurrency, int backgroundConcurrency, long revision, long rowVersion,
            long persistedRevision, long appliedRevision, String runtimeState, boolean organizationPolicyAvailable,
            TaskScheduling taskScheduling, Recovery recovery, Retention retention, int maxModelRequests,
            int modelIdleTimeoutSeconds, int interactiveTimeoutSeconds, int backgroundTimeoutSeconds, int interactiveMaxWaitSeconds,
            String maxInputCharsText, String maxOutputTokensText, int interactiveMaxRunning, CallLimitDefaults defaults) {
        public Settings(boolean enabled, Long defaultModelId, boolean allowSamples, int requestTimeoutSeconds, int maxInputChars,
                int maxOutputTokens, int interactiveConcurrency, int backgroundConcurrency, long revision, long rowVersion,
                long persistedRevision, long appliedRevision, String runtimeState, boolean organizationPolicyAvailable,
                TaskScheduling taskScheduling, Recovery recovery, Retention retention, int maxModelRequests) {
            this(enabled, defaultModelId, allowSamples, requestTimeoutSeconds, maxInputChars, maxOutputTokens, interactiveConcurrency,
                    backgroundConcurrency, revision, rowVersion, persistedRevision, appliedRevision, runtimeState, organizationPolicyAvailable,
                    taskScheduling, recovery, retention, maxModelRequests, CALL_LIMIT_DEFAULTS.modelIdleTimeoutSeconds(),
                    CALL_LIMIT_DEFAULTS.interactiveTimeoutSeconds(), CALL_LIMIT_DEFAULTS.backgroundTimeoutSeconds(),
                    CALL_LIMIT_DEFAULTS.interactiveMaxWaitSeconds(), Integer.toString(maxInputChars), Integer.toString(maxOutputTokens),
                    CALL_LIMIT_DEFAULTS.interactiveMaxRunning(), CALL_LIMIT_DEFAULTS);
        }
        public Settings(boolean enabled, Long defaultModelId, boolean allowSamples, int requestTimeoutSeconds, int maxInputChars,
                int maxOutputTokens, int interactiveConcurrency, int backgroundConcurrency, long revision, long rowVersion,
                long persistedRevision, long appliedRevision, String runtimeState, boolean organizationPolicyAvailable,
                TaskScheduling taskScheduling, Recovery recovery, Retention retention) {
            this(enabled, defaultModelId, allowSamples, requestTimeoutSeconds, maxInputChars, maxOutputTokens, interactiveConcurrency,
                    backgroundConcurrency, revision, rowVersion, persistedRevision, appliedRevision, runtimeState, organizationPolicyAvailable,
                    taskScheduling, recovery, retention, DEFAULT_MAX_MODEL_REQUESTS);
        }
        public Settings(boolean enabled, Long defaultModelId, boolean allowSamples, int requestTimeoutSeconds, int maxInputChars,
                int maxOutputTokens, int interactiveConcurrency, int backgroundConcurrency, long revision, long rowVersion,
                long persistedRevision, long appliedRevision, String runtimeState, boolean organizationPolicyAvailable, TaskScheduling taskScheduling, Recovery recovery) {
            this(enabled, defaultModelId, allowSamples, requestTimeoutSeconds, maxInputChars, maxOutputTokens, interactiveConcurrency,
                    backgroundConcurrency, revision, rowVersion, persistedRevision, appliedRevision, runtimeState, organizationPolicyAvailable,
                    taskScheduling, recovery, CALL_LIMIT_DEFAULTS.retention());
        }
        public Settings(boolean enabled, Long defaultModelId, boolean allowSamples, int requestTimeoutSeconds, int maxInputChars,
                int maxOutputTokens, int interactiveConcurrency, int backgroundConcurrency, long revision, long rowVersion,
                long persistedRevision, long appliedRevision, String runtimeState, boolean organizationPolicyAvailable) {
            this(enabled, defaultModelId, allowSamples, requestTimeoutSeconds, maxInputChars, maxOutputTokens, interactiveConcurrency,
                    backgroundConcurrency, revision, rowVersion, persistedRevision, appliedRevision, runtimeState, organizationPolicyAvailable,
                    CALL_LIMIT_DEFAULTS.taskScheduling(), CALL_LIMIT_DEFAULTS.recovery());
        }
        public Settings(boolean enabled, Long defaultModelId, boolean allowSamples, int requestTimeoutSeconds, int maxInputChars,
                int maxOutputTokens, int interactiveConcurrency, int backgroundConcurrency, long revision, long rowVersion,
                long persistedRevision, long appliedRevision, String runtimeState, boolean organizationPolicyAvailable, TaskScheduling taskScheduling) {
            this(enabled, defaultModelId, allowSamples, requestTimeoutSeconds, maxInputChars, maxOutputTokens, interactiveConcurrency,
                    backgroundConcurrency, revision, rowVersion, persistedRevision, appliedRevision, runtimeState, organizationPolicyAvailable,
                    taskScheduling, CALL_LIMIT_DEFAULTS.recovery());
        }
    }
    public record SettingsChange(@NotNull Long expectedVersion, @NotNull Boolean enabled,
            @JsonSerialize(using = ToStringSerializer.class) Long defaultModelId, @NotNull Boolean allowSamples,
            @JsonProperty("requestTimeoutSeconds") @ExactInteger Integer legacyTimeout,
            @JsonProperty("maxInputChars") @ExactInteger @Min(0) Integer inputChars,
            @JsonProperty("maxOutputTokens") @ExactInteger @Min(0) Integer outputTokens,
            @JsonProperty("interactiveConcurrency") @ExactInteger Integer legacyInteractiveConcurrency,
            @JsonProperty("backgroundConcurrency") @ExactInteger Integer legacyBackgroundConcurrency,
            String impactToken, @Valid TaskScheduling taskScheduling, @Valid Recovery recovery, @Valid Retention retention,
            @Min(1) @Max(Integer.MAX_VALUE) @Digits(integer = 10, fraction = 0) BigDecimal maxModelRequests,
            @ExactInteger @Min(5) @Max(3600) Integer modelIdleTimeoutSeconds, @ExactInteger @Min(10) @Max(7200) Integer interactiveTimeoutSeconds,
            @ExactInteger @Min(10) @Max(86400) Integer backgroundTimeoutSeconds, @ExactInteger @Min(0) @Max(600) Integer interactiveMaxWaitSeconds,
            String maxInputCharsText, String maxOutputTokensText,
            @ExactInteger @Min(1) @Max(MAX_RUNNING_PER_CATEGORY) Integer interactiveMaxRunning) {
        // Keep binary accessors used by older extension clients. New code uses the nullable components to distinguish omission.
        public int requestTimeoutSeconds() { return legacyTimeout == null ? LEGACY_TIMEOUT : legacyTimeout; }
        public int interactiveConcurrency() { return legacyInteractiveConcurrency == null ? LEGACY_INTERACTIVE : legacyInteractiveConcurrency; }
        public int backgroundConcurrency() { return legacyBackgroundConcurrency == null ? LEGACY_BACKGROUND : legacyBackgroundConcurrency; }
        public int maxInputChars() { return inputChars == null ? 0 : inputChars; }
        public int maxOutputTokens() { return outputTokens == null ? 0 : outputTokens; }
        public SettingsChange(Long expectedVersion, Boolean enabled, Long defaultModelId, Boolean allowSamples, int requestTimeoutSeconds,
                int maxInputChars, int maxOutputTokens, int interactiveConcurrency, int backgroundConcurrency, String impactToken,
                TaskScheduling taskScheduling, Recovery recovery, Retention retention, BigDecimal maxModelRequests) {
            this(expectedVersion, enabled, defaultModelId, allowSamples, requestTimeoutSeconds, maxInputChars, maxOutputTokens,
                    interactiveConcurrency, backgroundConcurrency, impactToken, taskScheduling, recovery, retention, maxModelRequests,
                    null, null, null, null, null, null, null);
        }
        public SettingsChange(Long expectedVersion, Boolean enabled, Long defaultModelId, Boolean allowSamples, int requestTimeoutSeconds,
                int maxInputChars, int maxOutputTokens, int interactiveConcurrency, int backgroundConcurrency, String impactToken,
                TaskScheduling taskScheduling, Recovery recovery, Retention retention) {
            this(expectedVersion, enabled, defaultModelId, allowSamples, requestTimeoutSeconds, maxInputChars, maxOutputTokens,
                    interactiveConcurrency, backgroundConcurrency, impactToken, taskScheduling, recovery, retention, null);
        }
        public SettingsChange(Long expectedVersion, Boolean enabled, Long defaultModelId, Boolean allowSamples, int requestTimeoutSeconds,
                int maxInputChars, int maxOutputTokens, int interactiveConcurrency, int backgroundConcurrency, String impactToken, TaskScheduling taskScheduling, Recovery recovery) {
            this(expectedVersion, enabled, defaultModelId, allowSamples, requestTimeoutSeconds, maxInputChars, maxOutputTokens,
                    interactiveConcurrency, backgroundConcurrency, impactToken, taskScheduling, recovery, null);
        }
        public SettingsChange(Long expectedVersion, Boolean enabled, Long defaultModelId, Boolean allowSamples, int requestTimeoutSeconds,
                int maxInputChars, int maxOutputTokens, int interactiveConcurrency, int backgroundConcurrency, String impactToken) {
            this(expectedVersion, enabled, defaultModelId, allowSamples, requestTimeoutSeconds, maxInputChars, maxOutputTokens,
                    interactiveConcurrency, backgroundConcurrency, impactToken, null, null);
        }
        public SettingsChange(Long expectedVersion, Boolean enabled, Long defaultModelId, Boolean allowSamples, int requestTimeoutSeconds,
                int maxInputChars, int maxOutputTokens, int interactiveConcurrency, int backgroundConcurrency, String impactToken, TaskScheduling taskScheduling) {
            this(expectedVersion, enabled, defaultModelId, allowSamples, requestTimeoutSeconds, maxInputChars, maxOutputTokens,
                    interactiveConcurrency, backgroundConcurrency, impactToken, taskScheduling, null);
        }
    }
    public record ModelAction(@NotNull Long expectedVersion, Boolean enabled, String impactToken) { }
    public record Impact(String token, boolean systemDefault, long organizationCount, List<String> organizations) { }
    public record Org(@JsonSerialize(using = ToStringSerializer.class) Long id, String name, String parentName,
            String mode, @JsonSerialize(using = ToStringSerializer.class) Long modelId,
            Long rowVersion, String effectiveModel, String unavailableReason) { }
    public record ExpectedOrg(@JsonSerialize(using = ToStringSerializer.class) Long id, Long expectedVersion) { }
    public record OrgBatch(@NotEmpty @Size(max = 2000) List<ExpectedOrg> organizations,
            @NotBlank @Pattern(regexp = "INHERIT|SPECIFIED|DISABLED") String mode,
            @JsonSerialize(using = ToStringSerializer.class) Long modelId) { }
    public record Page<T>(List<T> items, long total) { }
    public record OrgPage(List<Org> items, long total, boolean available) { }
}

package io.dataease.ai.dao.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Comment;

import static io.dataease.api.ai.config.AiConfigDtos.*;

@Getter
@Setter
@Entity
@Table(name = "core_ai_setting")
@Comment("AI 服务配置")
public class CoreAiSetting extends AiConfigEntity {
    @Column(name = "usage_epoch", nullable = false)
    @Comment("Monotonic AI shutdown fence; capacity/recovery/retention do not change it")
    private Long usageEpoch = 0L;

    @Id
    @Column(name = "id", nullable = false)
    @Comment("id")
    private Long id = 1L;

    @Column(name = "enabled", nullable = false)
    @Comment("enabled")
    private Boolean enabled = false;

    @Column(name = "default_model_id")
    @Comment("default_model_id")
    private Long defaultModelId;

    @Column(name = "allow_samples", nullable = false)
    @Comment("allow_samples")
    private Boolean allowSamples = false;

    @Column(name = "allow_review_images")
    @Comment("无组织策略时允许制作助手发送脱敏预览缩略图，空值视为关闭")
    private Boolean allowReviewImages = false;

    @Column(name = "allow_original_review_images")
    @Comment("无组织上下文允许发送未脱敏画布截图，仅在启用图片评审时生效，空值视为关闭")
    private Boolean allowOriginalReviewImages = false;

    @Column(name = "allow_online_materials")
    @Comment("管理员允许制作助手从审核清单导入图片")
    private Boolean allowOnlineMaterials = false;

    @Column(name = "request_timeout_seconds", nullable = false)
    @Comment("Legacy timeout retained for earlier clients and historical compatibility")
    private Integer requestTimeoutSeconds = LEGACY_TIMEOUT;

    @Column(name = "model_idle_timeout_seconds")
    @Comment("Longest interval without new model output, in seconds")
    private Integer modelIdleTimeoutSeconds = CALL_LIMIT_DEFAULTS.modelIdleTimeoutSeconds();

    @Column(name = "interactive_timeout_seconds")
    @Comment("Interactive execution time after starting, in seconds")
    private Integer interactiveTimeoutSeconds = CALL_LIMIT_DEFAULTS.interactiveTimeoutSeconds();

    @Column(name = "background_timeout_seconds")
    @Comment("Background execution time after starting, in seconds")
    private Integer backgroundTimeoutSeconds = CALL_LIMIT_DEFAULTS.backgroundTimeoutSeconds();

    @Column(name = "interactive_max_wait_seconds")
    @Comment("Maximum interactive queue wait in seconds, zero disables queueing")
    private Integer interactiveMaxWaitSeconds = CALL_LIMIT_DEFAULTS.interactiveMaxWaitSeconds();

    @Column(name = "max_input_unit", length = 1)
    @Comment("Preferred K/M unit for the input character limit, null for plain numbers")
    private String maxInputUnit;

    @Column(name = "max_output_unit", length = 1)
    @Comment("Preferred K/M unit for the output token limit, null for plain numbers")
    private String maxOutputUnit;

    @Column(name = "call_limits_version")
    @Comment("Applied one-time pre-release call limits migration")
    private Integer callLimitsVersion = 1;

    @Column(name = "max_model_requests", nullable = false)
    @org.hibernate.annotations.ColumnDefault("" + DEFAULT_MAX_MODEL_REQUESTS)
    @Comment("Maximum model requests per conversation attempt, including resends")
    private Integer maxModelRequests = CALL_LIMIT_DEFAULTS.maxModelRequests();

    @Column(name = "max_input_chars", nullable = false)
    @Comment("max_input_chars")
    private Integer maxInputChars = CALL_LIMIT_DEFAULTS.maxInputChars();

    @Column(name = "max_output_tokens", nullable = false)
    @Comment("max_output_tokens")
    private Integer maxOutputTokens = CALL_LIMIT_DEFAULTS.maxOutputTokens();

    @Column(name = "interactive_concurrency", nullable = false)
    @Comment("Shared interactive task capacity")
    private Integer interactiveConcurrency = CALL_LIMIT_DEFAULTS.interactiveMaxRunning();

    @Column(name = "background_concurrency", nullable = false)
    @Comment("Legacy background model request capacity")
    private Integer backgroundConcurrency = LEGACY_BACKGROUND;

    @Column(name = "task_max_running", nullable = false)
    @Comment("Shared complete background task capacity")
    private Integer taskMaxRunning = CALL_LIMIT_DEFAULTS.taskScheduling().maxRunning();
    @Column(name = "task_max_queued", nullable = false)
    @Comment("Shared accepted waiting task limit")
    private Integer taskMaxQueued = CALL_LIMIT_DEFAULTS.taskScheduling().maxQueued();
    @Column(name = "task_max_queued_per_user", nullable = false)
    @Comment("Waiting task limit per real actor across workspaces")
    private Integer taskMaxQueuedPerUser = CALL_LIMIT_DEFAULTS.taskScheduling().maxQueuedPerUser();
    @Column(name = "task_max_wait_seconds", nullable = false)
    @Comment("Waiting deadline snapshotted at acceptance")
    private Integer taskMaxWaitSeconds = CALL_LIMIT_DEFAULTS.taskScheduling().maxWaitSeconds();
    @Column(name = "recovery_step_retries", nullable = false)
    @Comment("Maximum technical retries per failed step")
    private Integer recoveryStepRetries = CALL_LIMIT_DEFAULTS.recovery().stepRetries();

    @Column(name = "recovery_attempt_retries", nullable = false)
    @Comment("Maximum technical retries in one attempt")
    private Integer recoveryAttemptRetries = CALL_LIMIT_DEFAULTS.recovery().attemptRetries();

    @Column(name = "recovery_initial_delay_millis", nullable = false)
    @Comment("Initial technical retry wait, milliseconds")
    private Integer recoveryInitialDelayMillis = CALL_LIMIT_DEFAULTS.recovery().initialDelayMillis();

    @Column(name = "audit_retention_days", nullable = false)
    @Comment("Audit retention days, snapshotted when execution starts")
    private Integer auditRetentionDays = CALL_LIMIT_DEFAULTS.retention().auditDays();

    @Column(name = "delivery_retention_days", nullable = false)
    @Comment("Result and pending notice retention days, snapshotted when attempt ends")
    private Integer deliveryRetentionDays = CALL_LIMIT_DEFAULTS.retention().deliveryDays();

    @Column(name = "revision", nullable = false)
    @Comment("revision")
    private Long revision = 1L;

    @JsonIgnore
    @Column(name = "key_source", length = 16)
    @Comment("AI 密钥来源，非空表示已经初始化")
    private String keySource;

    @JsonIgnore
    @Column(name = "key_ring", length = 4000)
    @Comment("数据库模式的独立 AI 密钥集合，不通过配置接口读写")
    private String keyRing;

    @JsonIgnore
    @Column(name = "active_key_id", length = 32)
    @Comment("当前 AI 加密和签名密钥标识")
    private String activeKeyId;

    @JsonIgnore
    @Column(name = "key_revision")
    @Comment("AI 密钥版本")
    private Long keyRevision;

    @JsonIgnore
    @Column(name = "key_fingerprint", length = 64)
    @Comment("AI 密钥集合及当前密钥的一致性摘要")
    private String keyFingerprint;
}

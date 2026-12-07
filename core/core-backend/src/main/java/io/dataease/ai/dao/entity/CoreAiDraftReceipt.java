package io.dataease.ai.dao.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.Comment;

@Entity
@Getter
@Table(name = "core_ai_draft_receipt")
@Comment("AI 创建草稿的幂等回执")
public class CoreAiDraftReceipt {
    @Id
    @Column(name = "receipt_key", nullable = false, length = 64)
    @Comment("操作者、组织上下文和请求标识的摘要")
    private String receiptKey;

    @Column(name = "payload_hash", nullable = false, length = 64)
    @Comment("用户确认的页面方案和原生配置的摘要")
    private String payloadHash;

    @Column(name = "resource_id", nullable = false)
    @Comment("已创建的可视化资源")
    private Long resourceId;

    protected CoreAiDraftReceipt() {
    }

    public CoreAiDraftReceipt(String receiptKey, String payloadHash, Long resourceId) {
        this.receiptKey = receiptKey;
        this.payloadHash = payloadHash;
        this.resourceId = resourceId;
    }
}

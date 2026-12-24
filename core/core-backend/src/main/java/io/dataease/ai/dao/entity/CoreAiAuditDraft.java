package io.dataease.ai.dao.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Comment;

@Entity
@Table(name = "core_ai_audit_draft")
@Getter
@Setter
public class CoreAiAuditDraft {
    @Id
    @Column(name = "draft_key", length = 64)
    @Comment("Identity-scoped reference shared by the two dataset editors")
    private String draftKey;

    @Column(name = "dataset_id", nullable = false)
    @Comment("Dataset created on first save")
    private Long datasetId;

    @Column(name = "created_at", nullable = false)
    @Comment("Time of first save in milliseconds")
    private Long createdAt;
}

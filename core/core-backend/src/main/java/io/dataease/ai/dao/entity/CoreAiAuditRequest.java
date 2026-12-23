package io.dataease.ai.dao.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Comment;

@Getter
@Setter
@Entity
@Table(name = "core_ai_audit_request")
public class CoreAiAuditRequest {
    @Id
    @Column(name = "id", length = 32)
    @Comment("Server-issued HTTP request ID or internal background refusal lookup hash")
    private String id;
    @Column(name = "execution_id", length = 100)
    @Comment("Accepted foreground execution ID")
    private String executionId;
    @Column(name = "task_id", length = 100)
    @Comment("Accepted background task ID")
    private String taskId;
    @Column(name = "attempt_id", length = 100)
    @Comment("Accepted background attempt ID, independent of result delivery")
    private String attemptId;
    @Column(name = "created_at", nullable = false)
    @Comment("Time of request association, for pruning requests without captured evidence")
    private Long createdAt;
}

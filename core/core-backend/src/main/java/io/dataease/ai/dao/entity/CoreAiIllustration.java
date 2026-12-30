package io.dataease.ai.dao.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Comment;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Optional material metadata, never used to grant access to a file. */
@Entity
@Getter
@Setter
@Table(name = "core_ai_illustration")
@Comment("制作助手插画构图与联网素材来源")
public class CoreAiIllustration {
    @Id
    @Column(name = "material_id", nullable = false)
    @Comment("已授权入库的原生素材 ID")
    private Long materialId;

    @Column(name = "source_url", length = 512)
    @Comment("审核清单中来源说明页，仅联网素材有值")
    private String sourceUrl;

    @Column(name = "creator", length = 128)
    @Comment("外部素材署名")
    private String creator;

    @Column(name = "license_name", length = 72)
    @Comment("外部素材使用许可")
    private String license;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "drawing", length = 131072)
    @Comment("本地矢量图的有界绘制参数与随机种子，不保存用户指令或业务数据")
    private String drawing;
}

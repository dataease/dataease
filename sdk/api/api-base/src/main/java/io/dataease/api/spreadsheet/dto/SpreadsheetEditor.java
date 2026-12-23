package io.dataease.api.spreadsheet.dto;

import io.dataease.resource.move.ResourceMoveOptions;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;

@Schema(description = "电子表格编辑DTO")
@Data
public class SpreadsheetEditor implements Serializable, ResourceMoveOptions {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "ID")
    private Long id;

    @Schema(description = "名称")
    private String name;

    @Schema(description = "父目录ID")
    private Long pid;

    @Schema(description = "节点类型: folder/sheet")
    private String nodeType;

    @Schema(description = "所属组织ID")
    private Long orgId;

    @Schema(description = "sheet数据")
    private String sheetData;

    @Schema(description = "旧版客户端传入的工作簿数据版本", deprecated = true)
    private Integer version;

    @Schema(description = "本次操作所依据的电子表格版本")
    private Integer expectedVersion;

    @Schema(description = "状态: 0-未发布, 1-已发布, 2-已保存未发布")
    private Integer status;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "组织根节点")
    private Boolean orgRoot;

    private Boolean keepUser;
    private Boolean keepRole;
    private Boolean cascade;
    private Long expectedTargetOrgId;
    private Long expectedSourcePid;
    private Long expectedSourceOrgId;
}

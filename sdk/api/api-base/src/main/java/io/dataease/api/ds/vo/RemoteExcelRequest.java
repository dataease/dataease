package io.dataease.api.ds.vo;

import lombok.Data;

@Data
public class RemoteExcelRequest extends ExcelConfiguration {
    private Long datasourceId;
    private Long pid;
    private Long copySourceId;
    private int editType;
    /** true 时保留下载的临时文件快照，供追加预览/校验复用；默认 false 解析后即清理。 */
    private Boolean persist;
}

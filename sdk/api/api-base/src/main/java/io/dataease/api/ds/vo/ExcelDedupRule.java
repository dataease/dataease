package io.dataease.api.ds.vo;

import lombok.Data;

import java.util.List;

@Data
public class ExcelDedupRule {
    /** 去重键；空集合表示按整文件追加。 */
    private List<String> keys;
}

package io.dataease.api.ds.vo;

import lombok.Data;

@Data
public class ExcelSourceFieldValidate {
    private String name;
    /** 字段类型：TEXT / LONG / DOUBLE */
    private String fieldType;
    /** TEXT 字段的最大长度，未设置时为空 */
    private Integer length;
}

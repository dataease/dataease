package io.dataease.api.ds.vo;

import lombok.Data;

@Data
public class ExcelAppendError {
    private String sheet;
    private Integer rowNumber;
    private String field;
    private String errorType;
    private String message;
}

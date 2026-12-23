package io.dataease.api.spreadsheet.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
public class SpreadsheetOuterParamsDTO {
    @NotNull
    @JsonSerialize(using = ToStringSerializer.class)
    private Long spreadsheetId;

    /** 读取或保存外参后返回的电子表格版本。 */
    private Integer version;

    /** 保存外参时必须与当前电子表格版本一致。 */
    private Integer expectedVersion;

    @NotNull
    private Boolean checked;

    @Valid
    @NotNull
    private List<SpreadsheetOuterParamsInfoDTO> outerParamsInfoArray;
}

package io.dataease.extensions.view.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;
import lombok.experimental.Accessors;

/**
 * @Author Junjun
 */
@Data
@Accessors(chain = true)
public class FormatterCfgDTO {
    private String type = "auto"; // auto,value,percent
    private String unitLanguage = "ch";
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Boolean explicitUnitLanguage; // 使用已明确指定的单位体系
    private Integer unit = 1; // 换算单位
    private String suffix = ""; // 单位后缀
    private Integer decimalCount = 0; // 小数位数
    private Boolean thousandSeparator = false; // 千分符
}

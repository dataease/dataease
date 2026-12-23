package io.dataease.extensions.view.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * @Author gin
 */
@Data
public class ChartViewDTO extends ChartViewBaseDTO {
    /**
     * 画布读取单个图表失败时的错误摘要，仅供前端展示，不属于持久化配置
     * 有值时其余配置不可用，不能补默认值后保存；服务端还会校验原记录以防误覆盖
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String configError;
    private Map<String, Object> data;
    private String privileges;
    private Boolean isLeaf;
    @JsonSerialize(using = ToStringSerializer.class)
    private Long pid;
    private String sql;
    private boolean drill;
    private List<ChartExtFilterDTO> drillFilters;
    private String position;

    private long totalPage;
    private long totalItems;
    private int datasetMode;
    private String datasourceType;

    private ChartExtRequest chartExtRequest;
    private Boolean isExcelExport = false;
    private Boolean exportDatasetOriginData = false;
    private boolean cache;
    /**
     * 原始数据集表ID
     */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long sourceTableId;

    // 数据下载模式 dataset 指的是现在原始数据
    private String downloadType;
}

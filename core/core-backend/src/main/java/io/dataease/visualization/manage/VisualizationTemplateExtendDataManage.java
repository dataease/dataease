package io.dataease.visualization.manage;

import io.dataease.extensions.view.dto.ChartViewDTO;
import io.dataease.chart.manage.ChartConfigConverter;
import io.dataease.exception.DEException;
import io.dataease.template.dao.auto.entity.VisualizationTemplateExtendData;
import io.dataease.template.dao.auto.mapper.VisualizationTemplateExtendDataRepository;
import jakarta.annotation.Resource;
import org.apache.commons.collections4.CollectionUtils;
import org.springframework.stereotype.Service;

import java.util.List;


/**
 * @author : WangJiaHao
 * @date : 2023/11/13 13:25
 */
@Service
public class VisualizationTemplateExtendDataManage {

    @Resource
    private VisualizationTemplateExtendDataRepository extendDataRepository;

    public ChartViewDTO getChartDataInfo(Long viewId, ChartViewDTO view) {
        List<VisualizationTemplateExtendData> extendDataList = extendDataRepository.findByViewId(viewId);
        if (CollectionUtils.isNotEmpty(extendDataList)) {
            ChartViewDTO chartViewTemplate = ChartConfigConverter.fromJson(extendDataList.get(0).getViewDetails());
            view.setData(chartViewTemplate.getData());

        } else {
            DEException.throwException("模板缓存数据中未获取指定图表数据：" + viewId);
        }
        return view;
    }
}

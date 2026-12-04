package io.dataease.chart.manage;
import io.dataease.utils.LogUtil;

import io.dataease.dao.auto.entity.CoreChartView;
import io.dataease.chart.dao.auto.mapper.CoreChartViewRepository;
import io.dataease.extensions.view.dto.ChartFieldCustomFilterDTO;
import io.dataease.extensions.view.filter.FilterTreeItem;
import io.dataease.extensions.view.filter.FilterTreeObj;
import io.dataease.utils.JsonUtil;
import jakarta.annotation.Resource;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * @Author Junjun
 */
@Service
public class ChartViewOldDataMergeService {

    @Resource
    private CoreChartViewRepository coreChartViewRepository;

    /**
     * 视图过滤器重构，合并老数据，将list变成tree
     */
    public void mergeOldData() {
        // 获取所有视图数据
        // 把一个视图中的过滤器，即customFilter字段进行重构
        // 之前是以list形式储存，一个字段是一个item
        // 现在把一个字段当做tree中的一个节点
        // 节点中如果是logic且length>1，保留and或or，每一条都变成一个子节点；如果是枚举或只有1条，则当做and处理并保留值
        // 最后把字段之间通过and的逻辑合并
        List<CoreChartView> chartViewWithBLOBs = coreChartViewRepository.findAll();
        if (CollectionUtils.isEmpty(chartViewWithBLOBs)) {
            return;
        }

        for (CoreChartView view : chartViewWithBLOBs) {
            try {
                FilterTreeObj tree = ChartConfigConverter.readFilter(view.getCustomFilter());
                view.setCustomFilter((String) JsonUtil.toJSONString(tree));
            } catch (io.dataease.exception.DEException e) {
                // 损坏配置保留原文，继续处理其他记录，不把解析失败写成空过滤器
                LogUtil.error("Invalid chart filter: " + view.getId());
                continue;
            }

            try {
                coreChartViewRepository.saveAndFlush(view);
            } catch (Exception e) {
                // do nothing,to continue
                LogUtil.error(e);
            }
        }
    }

    public FilterTreeObj transArr2Obj(List<ChartFieldCustomFilterDTO> fieldCustomFilter) {
        return ChartConfigConverter.readFilter((String) JsonUtil.toJSONString(fieldCustomFilter));
    }

    /**
     * 视图过滤器动态时间兼容老数据
     */
    public void refreshFilter() {
        // 获取所有视图数据
        // 在filter中增加filterTypeTime = dateValue
        List<CoreChartView> chartViewWithBLOBs = coreChartViewRepository.findAll();
        if (CollectionUtils.isEmpty(chartViewWithBLOBs)) {
            return;
        }

        for (CoreChartView view : chartViewWithBLOBs) {
            FilterTreeObj filterTreeObj;
            try {
                filterTreeObj = ChartConfigConverter.readFilter(view.getCustomFilter());
            } catch (Exception e) {
                continue;
            }

            if (ObjectUtils.isNotEmpty(filterTreeObj)) {
                if (ObjectUtils.isEmpty(filterTreeObj.getItems())) {
                    continue;
                }
                FilterTreeObj tree = fixFilter(filterTreeObj);
                view.setCustomFilter((String) JsonUtil.toJSONString(tree));
            }

            try {
                coreChartViewRepository.saveAndFlush(view);
            } catch (Exception e) {
                // do nothing,to continue
                LogUtil.error(e);
            }
        }
    }

    public FilterTreeObj fixFilter(FilterTreeObj filterTreeObj) {
        doFix(filterTreeObj.getItems());
        return filterTreeObj;
    }

    public void doFix(List<FilterTreeItem> items) {
        if (ObjectUtils.isEmpty(items)) {
            return;
        }
        for (FilterTreeItem item : items) {
            if (StringUtils.equalsIgnoreCase(item.getType(), "item")) {
                if (item.getFilterTypeTime() == null) item.setFilterTypeTime("dateValue");
            } else {
                doFix(item.getSubTree().getItems());
            }
        }
    }
}

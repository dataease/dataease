package io.dataease.chart.util;

import io.dataease.extensions.view.dto.ChartExtRequest;
import io.dataease.extensions.view.dto.ChartViewDTO;
import io.dataease.extensions.view.filter.FilterTreeObj;

import java.util.*;

/** Small uncached aggregate, executed through the same permissions and query engine as the final chart. */
public final class NativeAggregate {
    private NativeAggregate() { }

    public static ChartViewDTO view(long dataset, FilterTreeObj filters, int cap) {
        var view = new ChartViewDTO();
        view.setTableId(dataset);
        view.setSceneId(0L);
        view.setRender("antv");
        view.setType("bar");
        view.setIsPlugin(false);
        view.setXAxis(new ArrayList<>());
        view.setYAxis(new ArrayList<>());
        view.setXAxisExt(new ArrayList<>());
        view.setYAxisExt(new ArrayList<>());
        view.setExtLabel(new ArrayList<>());
        view.setExtTooltip(new ArrayList<>());
        view.setExtStack(new ArrayList<>());
        view.setDrillFields(new ArrayList<>());
        view.setViewFields(new ArrayList<>());
        view.setCalParams(new ArrayList<>());
        view.setCustomAttr(new HashMap<>());
        view.setCustomStyle(new HashMap<>());
        view.setSenior(new HashMap<>());
        view.setCustomFilter(filters);
        var request = new ChartExtRequest();
        request.setCache(false);
        request.setFilter(List.of());
        request.setLinkageFilters(List.of());
        request.setDrill(List.of());
        request.setResultMode("custom");
        request.setResultCount(cap + 1);
        view.setChartExtRequest(request);
        return view;
    }
}

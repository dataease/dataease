package io.dataease.visualization.manage;

import com.fasterxml.jackson.core.type.TypeReference;
import io.dataease.api.visualization.vo.DataVisualizationVO;
import io.dataease.chart.constant.ChartConstants;
import io.dataease.chart.manage.ChartDataManage;
import io.dataease.chart.manage.ChartViewManege;
import io.dataease.constant.CommonConstants;
import io.dataease.constant.DeTypeConstants;
import io.dataease.dataset.server.DatasetFieldServer;
import io.dataease.exception.DEException;
import io.dataease.exportCenter.util.ExportCenterUtils;
import io.dataease.exportCenter.manage.ExportCenterDownLoadManage;
import io.dataease.extensions.view.dto.ChartExtFilterDTO;
import io.dataease.extensions.view.dto.ChartExtRequest;
import io.dataease.extensions.view.dto.ChartViewDTO;
import io.dataease.extensions.view.dto.ChartViewFieldDTO;
import io.dataease.permission.util.V3UserUtil;
import io.dataease.utils.JsonUtil;
import io.dataease.visualization.bo.ExcelSheetModel;
import io.dataease.visualization.template.FilterBuildTemplate;
import io.dataease.visualization.utils.VisualizationExcelUtils;
import jakarta.annotation.Resource;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;


@Component
public class CoreVisualizationExportManage {

    @Resource
    private ChartViewManege chartViewManege;

    @Resource
    private ChartDataManage chartDataManage;

    @Resource
    private VisualizationTemplateExtendDataManage extendDataManage;

    @Resource
    private CoreVisualizationManage coreVisualizationManage;

    @Resource
    private DatasetFieldServer datasetFieldServer;

    @Resource
    private ExportCenterDownLoadManage exportCenterDownLoadManage;

    public String getResourceName(Long dvId, String busiFlag) {
        DataVisualizationVO visualization = coreVisualizationManage.findDvInfo(dvId, busiFlag, "core");
        if (ObjectUtils.isEmpty(visualization)) DEException.throwException("资源不存在或已经被删除...");
        return visualization.getName();
    }

    public File exportExcel(Long dvId, String busiFlag, List<Long> viewIdList, boolean onlyDisplay, String filterJson) throws Exception {
        return exportExcelWithHeaderMode(dvId, busiFlag, viewIdList, onlyDisplay, filterJson, "dataset");
    }

    public File exportExcelWithHeaderMode(Long dvId, String busiFlag, List<Long> viewIdList,
                                         boolean onlyDisplay, String filterJson, String headerMode) throws Exception {
        return exportExcelWithWatermark(dvId, busiFlag, viewIdList, onlyDisplay, filterJson, headerMode, false);
    }

    public File exportExcelWithWatermark(Long dvId, String busiFlag, List<Long> viewIdList,
                                         boolean onlyDisplay, String filterJson, String headerMode,
                                         boolean showWatermark) throws Exception {
        if (headerMode != null && !"dataset".equals(headerMode) && !"display".equals(headerMode)) {
            DEException.throwException("Invalid Excel header mode");
        }
        DataVisualizationVO visualization = coreVisualizationManage.findDvInfo(dvId, busiFlag, "core");
        if (ObjectUtils.isEmpty(visualization)) DEException.throwException("资源不存在或已经被删除...");
        List<ChartViewDTO> chartViewDTOS = chartViewManege.listBySceneId(dvId, CommonConstants.RESOURCE_TABLE.CORE);

        String componentsJson = visualization.getComponentData();
        List<Map<String, Object>> components = JsonUtil.parseList(componentsJson, tokenType);
        components = components.stream().flatMap(item -> {
            if (ObjectUtils.isNotEmpty(item.get("innerType")) && StringUtils.equalsIgnoreCase(item.get("innerType").toString(), "DeTabs")) {
                if (ObjectUtils.isNotEmpty(item.get("propValue"))) {
                    List<Map<String, Object>> deTabs = (List<Map<String, Object>>) item.get("propValue");
                    return deTabs.stream().flatMap(tab -> ((List<Map<String, Object>>) tab.get("componentData")).stream());
                }
            }
            return Stream.of(item);
        }).toList();
        List<Long> idList = components.stream().filter(c -> ObjectUtils.isNotEmpty(c.get("id"))).map(component -> Long.parseLong(component.get("id").toString())).toList();

        if (CollectionUtils.isNotEmpty(viewIdList)) {
            Map<Long, Integer> selectionOrder = new HashMap<>();
            for (int i = 0; i < viewIdList.size(); i++) {
                selectionOrder.putIfAbsent(viewIdList.get(i), i);
            }
            chartViewDTOS = chartViewDTOS.stream()
                    .filter(item -> idList.contains(item.getId()) && selectionOrder.containsKey(item.getId()))
                    .sorted(Comparator.comparingInt(item -> selectionOrder.get(item.getId())))
                    .collect(Collectors.toList());
        }
        if (CollectionUtils.isEmpty(chartViewDTOS)) return null;
        Map<Long, ChartExtRequest> chartExtRequestMap = buildViewRequest(filterJson);
        List<ExcelSheetModel> sheets = new ArrayList<>();
        for (int i = 0; i < chartViewDTOS.size(); i++) {
            ChartViewDTO view = chartViewDTOS.get(i);
            ChartExtRequest extRequest = chartExtRequestMap.get(view.getId());
            if (ObjectUtils.isNotEmpty(extRequest)) {
                view.setChartExtRequest(extRequest);
            } else {
                view.setChartExtRequest(buildDefaultRequest());
            }
            view.getChartExtRequest().setUser(V3UserUtil.getUid());
            view.setTitle((i + 1) + "-" + view.getTitle());
            sheets.addAll(exportViewData(view, "display".equals(headerMode)));
        }

        return VisualizationExcelUtils.exportExcel(sheets, visualization.getName(), visualization.getId().toString(),
                showWatermark ? exportCenterDownLoadManage::addWatermarkTools : null);
    }

    private ExcelSheetModel exportSingleData(Map<String, Object> chart, String title, boolean displayHeader, boolean filterHidden) {
        return exportSingleData(chart, title, displayHeader, filterHidden, false);
    }

    private ExcelSheetModel exportSingleData(Map<String, Object> chart, String title, boolean displayHeader,
                                            boolean filterHidden, boolean metricBoard) {
        ExcelSheetModel result = new ExcelSheetModel();
        Map<Integer, String> percentFormats = new HashMap<>();
        Object objectFields = chart.get("fields");
        List<ChartViewFieldDTO> fields = (List<ChartViewFieldDTO>) objectFields;
        List<String> heads = new ArrayList<>();
        List<String> headKeys = new ArrayList<>();
        List<Integer> fieldTypes = new ArrayList<>();
        if (CollectionUtils.isNotEmpty(fields)) {
            fields.forEach(field -> {
                // Keep headers, types and row values aligned through the same field keys.
                if (filterHidden && field.isHide()) {
                    return;
                }
                Object name = field.getName();
                Object dataeaseName = field.getDataeaseName();
                Object deType = field.getDeType();
                if (ObjectUtils.isNotEmpty(name) && ObjectUtils.isNotEmpty(dataeaseName)) {
                    heads.add(displayHeader ? StringUtils.defaultIfBlank(field.getChartShowName(), name.toString()) : name.toString());
                    headKeys.add(dataeaseName.toString());
                    if (deType == null) {
                        field.setDeType(DeTypeConstants.DE_STRING);
                        deType = DeTypeConstants.DE_STRING;
                    }
                    var formatter = field.getFormatterCfg();
                    if (metricBoard && formatter != null && "percent".equals(formatter.getType())) {
                        int decimals = formatter.getDecimalCount() == null ? 0 : Math.min(15, formatter.getDecimalCount());
                        percentFormats.put(fieldTypes.size(), decimals > 0 ? "0." + "0".repeat(decimals) + "%" : "0%");
                    }
                    fieldTypes.add((int) deType);
                }
            });
        }
        Object objectTableRow = chart.get("tableRow");
        if (objectTableRow == null) {
            objectTableRow = chart.get("sourceData");
        }
        List<Map<String, Object>> tableRow = (List<Map<String, Object>>) objectTableRow;

        List<List<String>> details = tableRow.stream().map(row -> {
            List<String> tempList = new ArrayList<>();
            for (int i = 0; i < headKeys.size(); i++) {
                String key = headKeys.get(i);
                Object val = row.get(key);
                if (ObjectUtils.isEmpty(val)) {
                    tempList.add(StringUtils.EMPTY);
                } else if (fieldTypes.get(i) == 3) {
                    tempList.add(filterInvalidDecimal(val.toString()));
                } else {
                    tempList.add(val.toString());
                }
            }
            return tempList;
        }).collect(Collectors.toList());
        result.setHeads(heads);
        result.setData(details);
        result.setFiledTypes(fieldTypes);
        result.setPercentFormats(percentFormats);
        result.setSheetName(title);
        return result;
    }

    private List<ExcelSheetModel> exportViewData(ChartViewDTO request, boolean displayHeader) {

        ChartViewDTO chartViewDTO = null;
        request.setIsExcelExport(true);
        String type = request.getType();
        if (StringUtils.equalsAnyIgnoreCase(type, "table-info", "table-normal")) {
            request.setResultCount(Math.toIntExact(ExportCenterUtils.getExportLimit("view")));
            request.setResultMode(ChartConstants.VIEW_RESULT_MODE.ALL);
        }
        if (CommonConstants.VIEW_DATA_FROM.TEMPLATE.equalsIgnoreCase(request.getDataFrom())) {
            chartViewDTO = extendDataManage.getChartDataInfo(request.getId(), request);
        } else {
            try {
                chartViewDTO = chartDataManage.calcData(request);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }
        boolean filterHidden = StringUtils.equalsAnyIgnoreCase(type, "table-info", "table-normal");
        String title = chartViewDTO.getTitle();
        Map<String, Object> chart = chartViewDTO.getData();
        List<ExcelSheetModel> resultList = new ArrayList<>();
        boolean leftExist = ObjectUtils.isNotEmpty(chart.get("left"));
        boolean rightExist = ObjectUtils.isNotEmpty(chart.get("right"));
        if (!leftExist && !rightExist) {
            ExcelSheetModel sheetModel = exportSingleData(chart, title, displayHeader, filterHidden, "metric-board".equals(type));
            resultList.add(sheetModel);
            return resultList;
        }
        if (leftExist) {
            ExcelSheetModel sheetModel = exportSingleData((Map<String, Object>) chart.get("left"), title + "_left", displayHeader, filterHidden);
            resultList.add(sheetModel);
        }
        if (rightExist) {
            ExcelSheetModel sheetModel = exportSingleData((Map<String, Object>) chart.get("right"), title + "_right", displayHeader, filterHidden);
            resultList.add(sheetModel);
        }
        return resultList;
    }

    private String filterInvalidDecimal(String sourceNumberStr) {
        if (StringUtils.isNotBlank(sourceNumberStr) && StringUtils.contains(sourceNumberStr, ".")) {
            sourceNumberStr = sourceNumberStr.replaceAll("0+?$", "");
            sourceNumberStr = sourceNumberStr.replaceAll("[.]$", "");
        }
        return sourceNumberStr;
    }

    private final TypeReference<List<Map<String, Object>>> tokenType = new TypeReference<List<Map<String, Object>>>() {
    };

    private Map<Long, ChartExtRequest> buildViewRequest(String filterJson) {
        if (StringUtils.isBlank(filterJson)) {
            return new HashMap<>();
        }
        Map<Long, ChartExtRequest> extRequestMap = JsonUtil.parseObject(filterJson, new TypeReference<Map<Long, ChartExtRequest>>() {
        });
        extRequestMap.forEach((key, chartExtRequest) -> {
            chartExtRequest.setQueryFrom("panel");
            chartExtRequest.setResultCount(Math.toIntExact(ExportCenterUtils.getExportLimit("view")));
            chartExtRequest.setResultMode(ChartConstants.VIEW_RESULT_MODE.ALL);
            chartExtRequest.setPageSize(ExportCenterUtils.getExportLimit("view"));
        });
        return extRequestMap;
    }

    private ChartExtRequest buildDefaultRequest() {
        ChartExtRequest chartExtRequest = new ChartExtRequest();
        chartExtRequest.setQueryFrom("panel");
        chartExtRequest.setFilter(new ArrayList<>());
        chartExtRequest.setResultCount(Math.toIntExact(ExportCenterUtils.getExportLimit("view")));
        chartExtRequest.setResultMode(ChartConstants.VIEW_RESULT_MODE.ALL);
        chartExtRequest.setPageSize(ExportCenterUtils.getExportLimit("view"));
        return chartExtRequest;
    }

    private Map<String, ChartExtRequest> buildViewRequest(DataVisualizationVO panelDto, Boolean justView) {
        String componentsJson = panelDto.getComponentData();
        List<Map<String, Object>> components = JsonUtil.parseList(componentsJson, tokenType);
        Map<String, ChartExtRequest> result = new HashMap<>();
        Map<String, List<ChartExtFilterDTO>> panelFilters = FilterBuildTemplate.buildEmpty(components);
        for (Map.Entry<String, List<ChartExtFilterDTO>> entry : panelFilters.entrySet()) {
            List<ChartExtFilterDTO> chartExtFilterRequests = entry.getValue();
            ChartExtRequest chartExtRequest = new ChartExtRequest();
            chartExtRequest.setQueryFrom("panel");
            chartExtRequest.setFilter(chartExtFilterRequests);
            chartExtRequest.setResultCount(Math.toIntExact(ExportCenterUtils.getExportLimit("view")));
            chartExtRequest.setResultMode(ChartConstants.VIEW_RESULT_MODE.ALL);
            chartExtRequest.setPageSize(ExportCenterUtils.getExportLimit("view"));
            result.put(entry.getKey(), chartExtRequest);
        }
        return result;
    }

}

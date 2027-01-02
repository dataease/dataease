package io.dataease.chart.manage;

import com.fasterxml.jackson.core.type.TypeReference;
import io.dataease.api.chart.ChartDataApi;
import io.dataease.api.chart.dto.ViewDetailField;
import io.dataease.api.chart.request.ChartCalcFieldValidateRequest;
import io.dataease.api.chart.request.ChartExcelRequest;
import io.dataease.api.chart.request.ChartExcelRequestInner;
import io.dataease.auth.DeLinkPermit;
import io.dataease.chart.constant.ChartConstants;
import io.dataease.chart.manage.ChartDataManage;
import io.dataease.constant.*;
import io.dataease.dataset.manage.PermissionManage;
import io.dataease.dataset.server.DatasetFieldServer;
import io.dataease.dataset.utils.DatasetUtils;
import io.dataease.exception.DEException;
import io.dataease.exportCenter.manage.ExportCenterDownLoadManage;
import io.dataease.exportCenter.manage.ExportCenterManage;
import io.dataease.exportCenter.manage.ExportContentService;
import io.dataease.exportCenter.util.ExportCenterUtils;
import io.dataease.extensions.datasource.dto.DatasetTableFieldDTO;
import io.dataease.extensions.view.dto.*;
import io.dataease.i18n.Lang;
import io.dataease.license.manage.F2CLicLimitedManage;
import io.dataease.log.DeLog;
import io.dataease.result.ResultCode;
import io.dataease.utils.CommonBeanFactory;
import io.dataease.utils.JsonUtil;
import io.dataease.utils.LogUtil;
import io.dataease.visualization.manage.VisualizationTemplateExtendDataManage;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.ArrayUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.ss.util.RegionUtil;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.beans.factory.annotation.Value;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static io.dataease.chart.manage.ChartDataManage.START_END_SEPARATOR;

import org.springframework.stereotype.Component;

@Component
public class ExcelExportContentService {

    public String valueFormatter(BigDecimal value, FormatterCfgDTO formatter) {
        if (value == null) {
            return null;
        }
        String result;
        if (formatter.getType().equals("auto")) {
            result = transSeparatorAndSuffix(String.valueOf(transUnit(value, formatter)), formatter);
        } else if (formatter.getType().equals("value")) {
            result = transSeparatorAndSuffix(transDecimal(transUnit(value, formatter), formatter), formatter);
        } else if (formatter.getType().equals("percent")) {
            value = value.multiply(BigDecimal.valueOf(100));
            result = transSeparatorAndSuffix(transDecimal(value, formatter), formatter);
        } else {
            result = value.toString();
        }
        return result;
    }

    private BigDecimal transUnit(BigDecimal value, FormatterCfgDTO formatter) {
        if (formatter.getSourceUnit() != null) value = value.multiply(formatter.getSourceUnit());
        return value.divide(BigDecimal.valueOf(formatter.getUnit()));
    }

    private String transDecimal(BigDecimal value, FormatterCfgDTO formatter) {
        DecimalFormat df = new DecimalFormat("0." + new String(new char[formatter.getDecimalCount()]).replace('\0', '0'));
        return df.format(value);
    }

    private String transSeparatorAndSuffix(String value, FormatterCfgDTO formatter) {
        StringBuilder sb = new StringBuilder(value);

        if (formatter.getThousandSeparator()) {
            Pattern thousandsPattern = Pattern.compile("(\\d)(?=(\\d{3})+$)");
            String[] numArr = value.split("\\.");
            numArr[0] = addThousandSeparator(numArr[0], thousandsPattern);
            sb = new StringBuilder(String.join(".", numArr));
        }
        if (formatter.getType().equals("percent")) {
            sb.append('%');
        } else {
            switch (formatter.getUnit()) {
                case 1000:
                    sb.append("千");
                    break;
                case 10000:
                    sb.append("万");
                    break;
                case 1000000:
                    sb.append("百万");
                    break;
                case 100000000:
                    sb.append('亿');
                    break;
                default:
                    break;
            }
        }
        String suffix = formatter.getSuffix().trim();
        if (!suffix.isEmpty()) {
            if (suffix.equals("%")) {
                sb.append("\"%\"");
            } else {
                sb.append(suffix);
            }
        }
        return sb.toString();
    }


    private String addThousandSeparator(String numStr, Pattern pattern) {
        Matcher matcher = pattern.matcher(numStr);
        StringBuffer sb = new StringBuffer();
        while (matcher.find()) {
            matcher.appendReplacement(sb, matcher.group(1) + ",");
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    public void setExcelData(Sheet detailsSheet, CellStyle cellStyle, Object[] header, List<Object[]> details, ViewDetailField[] detailFields, Integer[] excelTypes, ChartViewDTO viewInfo, Workbook wb) {
        setExcelData(detailsSheet, cellStyle, header, details, detailFields, excelTypes, null, viewInfo, wb);
    }


    public void setExcelData(Sheet detailsSheet, CellStyle cellStyle, Object[] header, List<Object[]> details, ViewDetailField[] detailFields, Integer[] excelTypes, Comment comment, ChartViewDTO viewInfo, Workbook wb) {
        setExcelData(detailsSheet, cellStyle, header, details, detailFields, excelTypes, comment, viewInfo, wb, false);
    }

    public void setExcelData(Sheet detailsSheet, CellStyle cellStyle, Object[] header, List<Object[]> details, ViewDetailField[] detailFields, Integer[] excelTypes, Comment comment, ChartViewDTO viewInfo, Workbook wb, boolean hasSummaryRow) {
        List<CellStyle> styles = new ArrayList<>();
        Map<String, CellStyle> autoFormatterStyles = new HashMap<>();
        Map<String, CellStyle> numericStyles = new HashMap<>();
        List<ChartViewFieldDTO> exportFields = resolveExportFields(viewInfo, header);
        Workbook styleWorkbook = wb != null ? wb : detailsSheet.getWorkbook();
        TableHeader tableHeader = null;
        Integer totalDepth = 0;
        List<CellRangeAddress> mergeConfig = new ArrayList<>();
        if (StringUtils.equalsAnyIgnoreCase(viewInfo.getType(), "table-normal", "table-info")) {
            exportFields = exportFields.stream().filter(tmpAxis -> !tmpAxis.isHide()).toList();
            for (ChartViewFieldDTO tmpAxis : exportFields) {
                if (tmpAxis.getDeType().equals(DeTypeConstants.DE_INT) || tmpAxis.getDeType().equals(DeTypeConstants.DE_FLOAT)) {
                    FormatterCfgDTO formatterCfg = tmpAxis.getFormatterCfg();
                    CellStyle formatterCellStyle = formatterCfg != null && "auto".equalsIgnoreCase(formatterCfg.getType()) ? null : createCellStyle(styleWorkbook, formatterCfg, null);
                    styles.add(formatterCellStyle);
                } else {
                    styles.add(null);
                }
            }

            Map<String, Object> customAttr = viewInfo.getCustomAttr();
            Map<String, Object> tableHeaderMap = (Map<String, Object>) customAttr.get("tableHeader");
            if (tableHeaderMap.get("headerGroup") != null && Boolean.parseBoolean(tableHeaderMap.get("headerGroup").toString())) {
                var tmpHeader = JsonUtil.parseObject((String) JsonUtil.toJSONString(customAttr.get("tableHeader")), TableHeader.class);
                // 校验字段数量和顺序
                var allAxis = new ArrayList<>(exportFields);
                if (validateHeaderGroup(tmpHeader, allAxis)) {
                    tableHeader = tmpHeader;
                    for (TableHeader.ColumnInfo column : tableHeader.getHeaderGroupConfig().getColumns()) {
                        totalDepth = Math.max(totalDepth, getDepth(column, 1));
                    }
                    for (TableHeader.ColumnInfo column : tableHeader.getHeaderGroupConfig().getColumns()) {
                        setWidth(column, 1);
                    }
                }
            }
            if (!"dataset".equalsIgnoreCase(viewInfo.getDownloadType())) {
                Map<String, Object> tableCell = (Map<String, Object>) viewInfo.getCustomAttr().get("tableCell");
                Boolean mergeCells = tableCell == null ? false : (Boolean) tableCell.get("mergeCells");
                if (mergeCells != null && mergeCells) {
                    // 使用实际导出列顺序，兼容隐藏字段和汇总表的指标列。
                    var tmpAxis = exportFields;
                    var mergeIndex = tmpAxis.size();
                    for (int i = 0; i < tmpAxis.size(); i++) {
                        if ("q".equalsIgnoreCase(tmpAxis.get(i).getGroupType())) {
                            mergeIndex = i;
                            break;
                        }
                    }
                    // 仅最后一张工作表包含总计，不能仅凭开关扣除最后一行。
                    int dataEnd = details.size() - (hasSummaryRow ? 1 : 0);
                    if (mergeIndex >= 1 && dataEnd > 1) {
                        mergeConfig = getMergeConfig(details.subList(1, dataEnd), mergeIndex - 1, totalDepth == 0 ? 1 : totalDepth);
                    }
                }
            }
        }

        boolean mergeHead = false;
        if (ArrayUtils.isNotEmpty(detailFields)) {
            cellStyle.setBorderTop(BorderStyle.THIN);
            cellStyle.setBorderRight(BorderStyle.THIN);
            cellStyle.setBorderBottom(BorderStyle.THIN);
            cellStyle.setBorderLeft(BorderStyle.THIN);
            String[] detailField = Arrays.stream(detailFields).map(ViewDetailField::getName).toList().toArray(new String[detailFields.length]);

            Row row = detailsSheet.createRow(0);
            int headLen = header.length;
            int detailFieldLen = detailField.length;
            for (int i = 0; i < headLen; i++) {
                Cell cell = row.createCell(i);
                cell.setCellValue(header[i].toString());
                if (i < headLen - 1) {
                    CellRangeAddress cellRangeAddress = new CellRangeAddress(0, 1, i, i);
                    detailsSheet.addMergedRegion(cellRangeAddress);
                } else {
                    for (int j = i + 1; j < detailFieldLen + i; j++) {
                        row.createCell(j).setCellStyle(cellStyle);
                    }
                    CellRangeAddress cellRangeAddress = new CellRangeAddress(0, 0, i, i + detailFieldLen - 1);
                    detailsSheet.addMergedRegion(cellRangeAddress);
                }
                cell.setCellStyle(cellStyle);
                detailsSheet.setColumnWidth(i, 255 * 20);
            }

            Row detailRow = detailsSheet.createRow(1);
            for (int i = 0; i < headLen - 1; i++) {
                Cell cell = detailRow.createCell(i);
                cell.setCellStyle(cellStyle);
            }
            for (int i = 0; i < detailFieldLen; i++) {
                int colIndex = headLen - 1 + i;
                Cell cell = detailRow.createCell(colIndex);
                cell.setCellValue(detailField[i]);
                cell.setCellStyle(cellStyle);
                detailsSheet.setColumnWidth(colIndex, 255 * 20);
            }
            details.add(1, detailField);
            mergeHead = true;
        }
        if (CollectionUtils.isNotEmpty(details) && (!mergeHead || details.size() > 2)) {
            int realDetailRowIndex = tableHeader == null ? 2 : totalDepth;
            if (tableHeader != null) {
                cellStyle.setBorderTop(BorderStyle.THIN);
                cellStyle.setBorderRight(BorderStyle.THIN);
                cellStyle.setBorderBottom(BorderStyle.THIN);
                cellStyle.setBorderLeft(BorderStyle.THIN);
                Map<String, Row> rowMap = new HashMap<>();
                for (Integer i = 0; i < totalDepth; i++) {
                    rowMap.put("row" + i, detailsSheet.createRow(i));
                }
                int width = 0;
                Integer depth = 0;
                for (TableHeader.ColumnInfo column : tableHeader.getHeaderGroupConfig().getColumns()) {
                    createCell(tableHeader, column, width, depth, detailsSheet, cellStyle, totalDepth, rowMap, exportFields);
                    width = width + column.getWidth();
                }
            }
            for (int i = (mergeHead ? 2 : 0); i < details.size(); i++) {
                int rowIndex = i;
                if (tableHeader != null) {
                    rowIndex = realDetailRowIndex - 1 + i;
                } else {
                    rowIndex = realDetailRowIndex > 2 ? realDetailRowIndex : i;
                }
                Row row = detailsSheet.createRow(rowIndex);
                Object[] rowData = details.get(i);
                if (rowData != null) {
                    // 分页方言/插件可能附加 ROWNUM 等内部列，只导出表头声明的列。
                    int exportColumnCount = header == null ? rowData.length : Math.min(rowData.length, header.length);
                    for (int j = 0; j < exportColumnCount; j++) {
                        Object cellValObj = rowData[j];
                        if (mergeHead && j == rowData.length - 1 && (cellValObj.getClass().isArray() || cellValObj instanceof ArrayList)) {
                            Object[] detailRowArray = ((List<Object>) cellValObj).toArray(new Object[((List<?>) cellValObj).size()]);
                            int detailRowArrayLen = detailRowArray.length;
                            int temlJ = j;
                            while (detailRowArrayLen > 1 && temlJ-- > 0) {
                                CellRangeAddress cellRangeAddress = new CellRangeAddress(realDetailRowIndex, realDetailRowIndex + detailRowArrayLen - 1, temlJ, temlJ);
                                detailsSheet.addMergedRegion(cellRangeAddress);
                            }

                            for (int k = 0; k < detailRowArrayLen; k++) {
                                List<Object> detailRows = (List<Object>) detailRowArray[k];
                                Row curRow = row;
                                if (k > 0) {
                                    curRow = detailsSheet.createRow(realDetailRowIndex + k);
                                }

                                for (int l = 0; l < detailRows.size(); l++) {
                                    Object col = detailRows.get(l);
                                    Cell cell = curRow.createCell(j + l);
                                    cell.setCellValue(col.toString());
                                }
                            }
                            realDetailRowIndex += detailRowArrayLen;
                            break;
                        }

                        Cell cell = row.createCell(j);
                        if (i == 0) {// 头部
                            cell.setCellValue(cellValObj.toString());
                            cell.setCellStyle(cellStyle);
                            //设置列的宽度
                            detailsSheet.setColumnWidth(j, 255 * 20);
                        } else if (cellValObj != null) {
                            try {
                                if (StringUtils.equalsAnyIgnoreCase(viewInfo.getType(), "table-info", "table-normal")
                                        && j < exportFields.size()
                                        && Arrays.asList(DeTypeConstants.DE_INT, DeTypeConstants.DE_FLOAT).contains(exportFields.get(j).getDeType())) {
                                    try {
                                        FormatterCfgDTO formatterCfgDTO = exportFields.get(j).getFormatterCfg() == null ? new FormatterCfgDTO().setUnitLanguage(Lang.isChinese() ? "ch" : "en") : exportFields.get(j).getFormatterCfg();
                                        String exportNumericValue = cellValue(formatterCfgDTO, new BigDecimal(cellValObj.toString()));
                                        BigDecimal numericValue = new BigDecimal(exportNumericValue);
                                        CellStyle currentStyle = styles.get(j);
                                        if (formatterCfgDTO != null && "auto".equalsIgnoreCase(formatterCfgDTO.getType())) {
                                            currentStyle = autoFormatterStyles.computeIfAbsent(
                                                    buildFormatterStyleCacheKey(formatterCfgDTO, exportNumericValue),
                                                    key -> createCellStyle(styleWorkbook, formatterCfgDTO, exportNumericValue)
                                            );
                                        }
                                        if (currentStyle != null) {
                                            row.getCell(j).setCellStyle(currentStyle);
                                        } else {
                                            row.getCell(j).setCellStyle(getNumericCellStyle(styleWorkbook, numericValue, numericStyles));
                                        }
                                        if (!tryWriteNumber(cell, numericValue)) {
                                            cell.setCellValue(exportFields.get(j).getFormatterCfg() == null
                                                    ? cellValObj.toString() : preciseDetailText(numericValue, formatterCfgDTO));
                                        }
                                    } catch (Exception e) {
                                        cell.setCellValue(cellValObj.toString());
                                    }
                                } else {
                                    Integer excelType = getExcelType(j, excelTypes, exportFields, viewInfo);
                                    if ((Objects.equals(excelType, DeTypeConstants.DE_INT) || Objects.equals(excelType, DeTypeConstants.DE_FLOAT)) && StringUtils.isNotEmpty(cellValObj.toString())) {
                                        BigDecimal numericValue = new BigDecimal(cellValObj.toString());
                                        boolean percent = "metric-board".equals(viewInfo.getType()) && j < exportFields.size()
                                                && exportFields.get(j).getFormatterCfg() != null
                                                && "percent".equals(exportFields.get(j).getFormatterCfg().getType());
                                        if (percent) {
                                            // Excel 以原始比率存储百分比，由单元格格式负责显示
                                            var formatter = exportFields.get(j).getFormatterCfg();
                                            cell.setCellStyle(autoFormatterStyles.computeIfAbsent("percent-" + j,
                                                    key -> createCellStyle(styleWorkbook, formatter, null)));
                                        } else {
                                            cell.setCellStyle(getNumericCellStyle(styleWorkbook, numericValue, numericStyles));
                                        }
                                        if (!tryWriteNumber(cell, numericValue)) {
                                            cell.setCellValue(percent ? preciseDetailText(numericValue, exportFields.get(j).getFormatterCfg())
                                                    : cellValObj.toString());
                                        }
                                    } else if (cellValObj != null) {
                                        cell.setCellValue(cellValObj.toString());
                                    }
                                }
                            } catch (Exception e) {
                                LogUtil.warn("export excel data transform error");
                            }
                        } else {
                            if (!viewInfo.getType().equalsIgnoreCase("circle-packing")) {
                                Map<String, Object> senior = viewInfo.getSenior();
                                viewInfo.getCustomAttr().get("");
                                ChartSeniorFunctionCfgDTO functionCfgDTO = JsonUtil.parseObject((String) JsonUtil.toJSONString(senior.get("functionCfg")), ChartSeniorFunctionCfgDTO.class);
                                if (functionCfgDTO != null && StringUtils.isNotEmpty(functionCfgDTO.getEmptyDataStrategy()) && functionCfgDTO.getEmptyDataStrategy().equalsIgnoreCase("setZero")) {
                                    if ((viewInfo.getType().equalsIgnoreCase("table-normal") || viewInfo.getType().equalsIgnoreCase("table-info"))) {
                                        if (j < exportFields.size() && functionCfgDTO.getEmptyDataFieldCtrl().contains(exportFields.get(j).getDataeaseName())) {
                                            cell.setCellValue(0);
                                        }
                                    } else {
                                        cell.setCellValue(0);
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (CollectionUtils.isNotEmpty(mergeConfig)) {
                mergeConfig.forEach(detailsSheet::addMergedRegionUnsafe);
            }
        }
    }

    private Integer getExcelType(int columnIndex, Integer[] excelTypes, List<ChartViewFieldDTO> exportFields, ChartViewDTO viewInfo) {
        if (viewInfo != null
                && StringUtils.equalsAnyIgnoreCase(viewInfo.getType(), "table-info", "table-normal")
                && columnIndex < exportFields.size()) {
            return exportFields.get(columnIndex).getDeType();
        }
        return ArrayUtils.isNotEmpty(excelTypes) && columnIndex < excelTypes.length ? excelTypes[columnIndex] : null;
    }

    public List<ChartViewFieldDTO> resolveExportFields(ChartViewDTO viewInfo, Object[] header) {
        List<ChartViewFieldDTO> fields = new ArrayList<>();
        if (viewInfo != null && viewInfo.getData() != null && viewInfo.getData().get("fields") != null) {
            Object fieldsObj = viewInfo.getData().get("fields");
            if (fieldsObj instanceof List<?> fieldList && !fieldList.isEmpty() && fieldList.getFirst() instanceof ChartViewFieldDTO) {
                fields.addAll(fieldList.stream().map(ChartViewFieldDTO.class::cast).toList());
            } else {
                fields.addAll(JsonUtil.parseList(JsonUtil.toJSONString(fieldsObj).toString(), new TypeReference<List<ChartViewFieldDTO>>() {
                }));
            }
        }
        if (CollectionUtils.isEmpty(fields)) {
            appendFields(fields, viewInfo == null ? null : viewInfo.getXAxis());
            appendFields(fields, viewInfo == null ? null : viewInfo.getYAxis());
            appendFields(fields, viewInfo == null ? null : viewInfo.getXAxisExt());
            appendFields(fields, viewInfo == null ? null : viewInfo.getYAxisExt());
            appendFields(fields, viewInfo == null ? null : viewInfo.getExtStack());
            appendFields(fields, viewInfo == null ? null : viewInfo.getDrillFields());
        }
        if (ArrayUtils.isEmpty(header) || CollectionUtils.isEmpty(fields)) {
            return fields;
        }
        Map<String, Deque<ChartViewFieldDTO>> fieldMap = new HashMap<>();
        fields.forEach(field -> fieldMap.computeIfAbsent(getExportFieldName(field), key -> new ArrayDeque<>()).add(field));
        List<ChartViewFieldDTO> orderedFields = new ArrayList<>();
        for (Object headerItem : header) {
            if (headerItem == null) {
                continue;
            }
            Deque<ChartViewFieldDTO> matchedFields = fieldMap.get(headerItem.toString());
            if (matchedFields != null && !matchedFields.isEmpty()) {
                orderedFields.add(matchedFields.removeFirst());
            }
        }
        return CollectionUtils.isNotEmpty(orderedFields) ? orderedFields : fields;
    }

    public Object[] filterExportHeader(Object[] header, ChartViewDTO viewInfo) {
        if (ArrayUtils.isEmpty(header)) {
            return ArrayUtils.EMPTY_OBJECT_ARRAY;
        }
        List<ChartViewFieldDTO> exportFields = resolveExportFields(viewInfo, header);
        if (CollectionUtils.isEmpty(exportFields)) {
            return header;
        }
        Set<String> exportFieldNames = exportFields.stream().map(field -> getExportFieldName(field)).collect(Collectors.toSet());
        return Arrays.stream(header).filter(Objects::nonNull).filter(item -> exportFieldNames.contains(item.toString())).toArray();
    }

    public List<Integer> getHiddenExportColumnIndexes(Object[] header, ChartViewDTO viewInfo) {
        List<ChartViewFieldDTO> exportFields = resolveExportFields(viewInfo, header);
        List<Integer> columnIndexes = new ArrayList<>();
        for (int i = 0; i < exportFields.size(); i++) {
            if (exportFields.get(i).isHide()) {
                columnIndexes.add(i);
            }
        }
        return columnIndexes;
    }

    private void appendFields(List<ChartViewFieldDTO> target, List<ChartViewFieldDTO> source) {
        if (CollectionUtils.isNotEmpty(source)) {
            target.addAll(source);
        }
    }

    private String getExportFieldName(ChartViewFieldDTO field) {
        return StringUtils.isNotBlank(field.getChartShowName()) ? field.getChartShowName() : field.getName();
    }

    private List<CellRangeAddress> getMergeConfig(List<Object[]> data, int colIndex, int offsetHeight) {
        var result = new ArrayList<CellRangeAddress>();
        var preRange = new ArrayList<Integer[]>();
        var initRange = new Integer[]{0, data.size() - 1};
        preRange.add(initRange);
        for (int curColIndex = 0; curColIndex <= colIndex; curColIndex++) {
            var curRange = new ArrayList<Integer[]>();
            for (int preRangeIndex = 0; preRangeIndex < preRange.size(); preRangeIndex++) {
                var preRowRange = preRange.get(preRangeIndex);
                var start = preRowRange[0];
                var end = preRowRange[1];
                var lastColValue = data.get(start)[curColIndex];
                if (lastColValue != null) {
                    lastColValue = lastColValue.toString();
                } else {
                    lastColValue = "";
                }
                var lastRowIndex = start;
                for (Integer curRowIndex = start + 1; curRowIndex <= end; curRowIndex++) {
                    var curRow = data.get(curRowIndex);
                    var curColValue = curRow[curColIndex];
                    if (curColValue != null) {
                        curColValue = curColValue.toString();
                    } else {
                        curColValue = "";
                    }
                    if (!StringUtils.equals(lastColValue.toString(), curColValue.toString()) && (curRowIndex - lastRowIndex > 1)) {
                        curRange.add(new Integer[]{lastRowIndex, curRowIndex - 1});
                        result.add(new CellRangeAddress(lastRowIndex + offsetHeight, curRowIndex + offsetHeight - 1, curColIndex, curColIndex));
                    }
                    if (curRowIndex.equals(end) && curColValue.equals(lastColValue) && curRowIndex - lastRowIndex > 0) {
                        curRange.add(new Integer[]{lastRowIndex, curRowIndex});
                        result.add(new CellRangeAddress(lastRowIndex + offsetHeight, curRowIndex + offsetHeight, curColIndex, curColIndex));
                    }
                    if (!StringUtils.equals(lastColValue.toString(), curColValue.toString())) {
                        lastColValue = curColValue;
                        lastRowIndex = curRowIndex;
                    }
                }
            }
            preRange = curRange;
        }
        return result;
    }

    private boolean validateHeaderGroup(TableHeader header, List<ChartViewFieldDTO> fields) {
        if (header == null) {
            return false;
        }
        var columns = header.getHeaderGroupConfig().getColumns();
        if (CollectionUtils.isEmpty(columns)) {
            return false;
        }
        var leafColumn = getHeaderLeafColumn(columns);
        if (CollectionUtils.isEmpty(leafColumn) || leafColumn.size() != fields.size()) {
            return false;
        }
        for (int i = 0; i < leafColumn.size(); i++) {
            var a = leafColumn.get(i);
            var b = fields.get(i).getDataeaseName();
            if (!StringUtils.equals(a, b)) {
                return false;
            }
        }
        return true;
    }

    private List<String> getHeaderLeafColumn(List<TableHeader.ColumnInfo> columns) {
        var result = new ArrayList<String>();
        for (TableHeader.ColumnInfo column : columns) {
            if (CollectionUtils.isEmpty(column.getChildren())) {
                result.add(getHeaderColumnField(column));
            } else {
                result.addAll(getHeaderLeafColumn(column.getChildren()));
            }
        }
        return result;
    }

    private String getHeaderColumnField(TableHeader.ColumnInfo column) {
        // 新版表头使用 field，历史配置仍使用 key，校验和导出统一按此规则读取。
        return StringUtils.isNotBlank(column.getField()) ? column.getField() : column.getKey();
    }

    private Integer getDepth(TableHeader.ColumnInfo column, Integer parentDepth) {
        if (org.springframework.util.CollectionUtils.isEmpty(column.getChildren())) {
            return parentDepth;
        } else {
            Integer depth = 0;
            for (TableHeader.ColumnInfo child : column.getChildren()) {
                depth = Math.max(depth, getDepth(child, parentDepth + 1));
            }
            return depth;
        }
    }

    private CellStyle getNumericCellStyle(Workbook workbook, BigDecimal value, Map<String, CellStyle> numericStyles) {
        // 默认数值格式按实际小数位生成，避免大数显示为科学计数法；同一导出内复用样式。
        String numberFormat = buildAutoNumberFormat(value.stripTrailingZeros().toPlainString());
        return numericStyles.computeIfAbsent(numberFormat, key -> {
            CellStyle style = workbook.createCellStyle();
            style.setDataFormat(workbook.createDataFormat().getFormat(key));
            return style;
        });
    }

    /** Excel 只保留 15 位有效数字。超出精度或数值范围时由调用方写入原文或带单位的文本。 */
    public static boolean tryWriteNumber(Cell cell, BigDecimal value) {
        BigDecimal number = value.stripTrailingZeros();
        double converted = number.doubleValue();
        if (number.precision() > 15 || !Double.isFinite(converted)
                || (number.signum() != 0 && Math.abs(converted) < Double.MIN_NORMAL)) {
            return false;
        }
        cell.setCellValue(converted);
        return true;
    }

    private void createCell(TableHeader tableHeader, TableHeader.ColumnInfo column, Integer width, Integer depth, Sheet sheet, CellStyle cellStyle, Integer totalDepth, Map<String, Row> rowMap, List<ChartViewFieldDTO> xAxis) {
        if (org.springframework.util.CollectionUtils.isEmpty(column.getChildren())) {
            Integer toDepth = totalDepth - 1 > depth ? totalDepth - 1 : depth;
            if (depth.equals(toDepth)) {
                Cell cell = rowMap.get("row" + depth).createCell(width);
                cell.setCellStyle(cellStyle);
                cell.setCellValue(getDeFieldName(xAxis, getHeaderColumnField(column)));
            } else {
                for (int i = depth; i <= toDepth; i++) {
                    Cell cell1 = rowMap.get("row" + i).createCell(width);
                    cell1.setCellValue(getDeFieldName(xAxis, getHeaderColumnField(column)));
                    cell1.setCellStyle(cellStyle);
                }
                CellRangeAddress region = new CellRangeAddress(depth, toDepth, width, width);
                sheet.addMergedRegion(region);
                RegionUtil.setBorderTop(BorderStyle.THIN, region, sheet);
                RegionUtil.setBorderRight(BorderStyle.THIN, region, sheet);
                RegionUtil.setBorderBottom(BorderStyle.THIN, region, sheet);
                RegionUtil.setBorderLeft(BorderStyle.THIN, region, sheet);
                Cell mergedCell = rowMap.get("row" + depth).getCell(width);
                mergedCell.setCellStyle(cellStyle);

            }
        } else {
            Cell cell1 = rowMap.get("row" + depth).createCell(width);
            cell1.setCellValue(getGroupName(tableHeader, column));
            cell1.setCellStyle(cellStyle);
            Cell cell2 = rowMap.get("row" + depth).createCell(width + column.getWidth() - 1);
            cell2.setCellValue(getGroupName(tableHeader, column));
            cell2.setCellStyle(cellStyle);
            CellRangeAddress region = new CellRangeAddress(depth, depth, width, width + column.getWidth() - 1);
            sheet.addMergedRegion(region);
            RegionUtil.setBorderTop(BorderStyle.THIN, region, sheet);
            RegionUtil.setBorderRight(BorderStyle.THIN, region, sheet);
            RegionUtil.setBorderBottom(BorderStyle.THIN, region, sheet);
            RegionUtil.setBorderLeft(BorderStyle.THIN, region, sheet);
            Cell mergedCell = rowMap.get("row" + depth).getCell(width);
            mergedCell.setCellStyle(cellStyle);
            int subWith = width;
            for (TableHeader.ColumnInfo child : column.getChildren()) {
                createCell(tableHeader, child, subWith, depth + 1, sheet, cellStyle, totalDepth, rowMap, xAxis);
                subWith = subWith + child.getWidth();
            }
        }
    }

    private String getGroupName(TableHeader tableHeader, TableHeader.ColumnInfo column) {
        // 新版分组名称直接保存在节点上，旧配置才从 meta 中查找。
        if (column.getTitle() != null) {
            return column.getTitle();
        }
        List<TableHeader.MetaInfo> meta = tableHeader.getHeaderGroupConfig().getMeta();
        if (CollectionUtils.isEmpty(meta)) {
            return "";
        }
        String field = getHeaderColumnField(column);
        for (TableHeader.MetaInfo metaInfo : meta) {
            if (StringUtils.equals(metaInfo.getField(), field)) {
                return metaInfo.getName();
            }
        }
        return "";
    }

    private String getDeFieldName(List<ChartViewFieldDTO> xAxis, String key) {
        for (ChartViewFieldDTO xAxi : xAxis) {
            if (xAxi.getDataeaseName().equals(key)) {
                return StringUtils.isNotBlank(xAxi.getChartShowName()) ? xAxi.getChartShowName() : xAxi.getName();
            }
        }
        return "";
    }

    private Integer setWidth(TableHeader.ColumnInfo column, Integer parentWidth) {
        if (org.springframework.util.CollectionUtils.isEmpty(column.getChildren())) {
            column.setWidth(parentWidth);
            return parentWidth;
        } else {
            Integer depth = 0;
            for (TableHeader.ColumnInfo child : column.getChildren()) {
                depth = depth + setWidth(child, 1);
            }
            column.setWidth(depth);
            return depth;
        }
    }

    private String cellValue(FormatterCfgDTO formatterCfgDTO, BigDecimal value) {
        if (formatterCfgDTO.getType().equalsIgnoreCase("percent")) {
            return value.stripTrailingZeros().toPlainString();
        } else {
            return transUnit(value, formatterCfgDTO).stripTrailingZeros().toPlainString();
        }
    }

    private CellStyle createCellStyle(Workbook workbook, FormatterCfgDTO formatter, String value) {
        return createCellStyle(workbook, formatter, value, false);
    }

    private CellStyle createCellStyle(Workbook workbook, FormatterCfgDTO formatter, String value, boolean scientific) {
        CellStyle cellStyle = workbook.createCellStyle();
        DataFormat format = workbook.createDataFormat();

        if (formatter == null) {
            cellStyle.setDataFormat(format.getFormat("General"));
            return cellStyle;
        }
        boolean percent = "percent".equals(formatter.getType());
        String formatStr;
        if ("auto".equals(formatter.getType())) {
            formatStr = scientific ? "0.##############E+00" : buildAutoNumberFormat(value);
        } else if ("value".equals(formatter.getType()) || percent) {
            formatStr = formatter.getDecimalCount() > 0 ? "0." + "0".repeat(formatter.getDecimalCount()) : "0";
        } else {
            return null;
        }
        if (percent) {
            formatStr += "%";
        } else {
            if (!scientific && formatter.getThousandSeparator()) {
                formatStr = "#,##" + formatStr;
            }
            String unit = unitLabel(formatter);
            if (!unit.isEmpty()) {
                formatStr += "\"" + unit + "\"";
            }
            if (StringUtils.isNotEmpty(formatter.getSuffix())) {
                formatStr += "\"" + formatter.getSuffix() + "\"";
            }
        }
        cellStyle.setDataFormat(format.getFormat(formatStr));
        return cellStyle;
    }

    private static String unitLabel(FormatterCfgDTO formatter) {
        return switch (formatter.getUnit()) {
            case 1000 -> "ch".equalsIgnoreCase(formatter.getUnitLanguage()) ? "千" : "K";
            case 10000 -> "万";
            case 1000000 -> "ch".equalsIgnoreCase(formatter.getUnitLanguage()) ? "百万" : "M";
            case 100000000 -> "亿";
            case 1000000000 -> "B";
            default -> "";
        };
    }

    // Excel 数字格式对文本单元格无效。沿用数值列的单位和后缀，同时保留超出 Excel 精度的有效位。
    public static String preciseDetailText(BigDecimal scaled, FormatterCfgDTO formatter) {
        boolean percent = "percent".equals(formatter.getType());
        BigDecimal value = percent ? scaled.movePointRight(2) : scaled;
        if (!"auto".equals(formatter.getType()) && value.scale() < formatter.getDecimalCount()) {
            value = value.setScale(formatter.getDecimalCount());
        }
        StringBuilder text = new StringBuilder(value.toPlainString());
        if (percent) {
            return text.append('%').toString();
        }
        if (formatter.getThousandSeparator()) {
            int end = text.indexOf(".");
            int start = value.signum() < 0 ? 1 : 0;
            for (int i = (end < 0 ? text.length() : end) - 3; i > start; i -= 3) {
                text.insert(i, ',');
            }
        }
        return text.append(unitLabel(formatter)).append(StringUtils.defaultString(formatter.getSuffix())).toString();
    }

    // A sheet with many distinct auto formats can exceed POI's 250-format budget.
    // Keep decimal notation through 8 fractional digits plus the largest unit shift (10^9).
    // The last style is scientific, so smaller amounts still carry their numeric value and unit.
    private static final int SCIENTIFIC_STYLE = 18;

    private int detailStyleCount(FormatterCfgDTO formatter) {
        return "auto".equals(formatter.getType()) ? SCIENTIFIC_STYLE + 1 : 1;
    }

    // Fall back before querying: the paged writer only allocates actually used scales.
    public boolean supportsDetailStyles(List<? extends DatasetTableFieldDTO> fields) {
        var formats = new java.util.HashSet<String>();
        for (var field : fields) {
            var chart = (ChartViewFieldDTO) field;
            if (chart.isHide() || !(DeTypeConstants.DE_INT.equals(field.getDeType())
                    || DeTypeConstants.DE_FLOAT.equals(field.getDeType()))) {
                continue;
            }
            var formatter = detailFormatter(chart.getFormatterCfg());
            if (!StringUtils.equalsAny(formatter.getType(), "auto", "value", "percent")) {
                return false;
            }
            int count = detailStyleCount(formatter);
            for (int i = 0; i < count; i++) {
                formats.add(buildFormatterStyleCacheKey(formatter, BigDecimal.ZERO.setScale(i).toPlainString()));
            }
            if (formats.size() >= 250) {
                return false;
            }
        }
        return true;
    }

    private FormatterCfgDTO detailFormatter(FormatterCfgDTO formatter) {
        return formatter == null ? new FormatterCfgDTO().setUnitLanguage(Lang.isChinese() ? "ch" : "en") : formatter;
    }

    // Share formats across columns and sheets. The preflight above counts the same keys.
    public CellStyle[] detailStyles(Workbook workbook, FormatterCfgDTO config, Map<String, CellStyle> cache) {
        var formatter = detailFormatter(config);
        int count = detailStyleCount(formatter);
        CellStyle[] styles = new CellStyle[count];
        for (int scale = 0; scale < count; scale++) {
            String sample = BigDecimal.ZERO.setScale(scale).toPlainString();
            String key = buildFormatterStyleCacheKey(formatter, sample);
            boolean scientific = scale == SCIENTIFIC_STYLE;
            styles[scale] = cache.computeIfAbsent(key, ignored -> createCellStyle(workbook, formatter, sample, scientific));
        }
        return styles;
    }

    private String buildAutoNumberFormat(String value) {
        String formatStr = "0";
        if (StringUtils.isBlank(value)) {
            return formatStr;
        }
        int decimalIndex = value.indexOf('.');
        if (decimalIndex < 0 || decimalIndex == value.length() - 1) {
            return formatStr;
        }
        int decimalCount = value.length() - decimalIndex - 1;
        return formatStr + "." + new String(new char[decimalCount]).replace('\0', '#');
    }

    private String buildFormatterStyleCacheKey(FormatterCfgDTO formatter, String value) {
        return String.join("|",
                StringUtils.defaultString(formatter.getType()),
                StringUtils.defaultString(formatter.getUnitLanguage()),
                String.valueOf(formatter.getUnit()),
                String.valueOf(formatter.getDecimalCount()),
                String.valueOf(formatter.getThousandSeparator()),
                StringUtils.defaultString(formatter.getSuffix()),
                buildAutoNumberFormat(value)
        );
    }

    public boolean isSummaryEnabled(ChartViewDTO viewInfo) {
        if (viewInfo == null || viewInfo.getCustomAttr() == null) return false;
        String type = viewInfo.getType();
        if (!StringUtils.equalsAnyIgnoreCase(type, "table-info", "table-normal")) return false;
        Map<String, Object> basicStyle = (Map<String, Object>) viewInfo.getCustomAttr().get("basicStyle");
        if (basicStyle == null) return false;
        return basicStyle.get("showSummary") != null && (Boolean) basicStyle.get("showSummary");
    }

    public SummaryConfig parseSummaryConfig(ChartViewDTO viewInfo) {
        SummaryConfig config = new SummaryConfig();
        config.tableInfo = viewInfo.getType().equalsIgnoreCase("table-info");
        Map<String, Object> basicStyle = (Map<String, Object>) viewInfo.getCustomAttr().get("basicStyle");
        config.summaryLabel = (basicStyle.get("summaryLabel") != null && StringUtils.isNotBlank(basicStyle.get("summaryLabel").toString()))
                ? basicStyle.get("summaryLabel").toString()
                : (Lang.isChinese() ? "总计" : "Total");

        List<Map<String, Object>> seriesSummary = basicStyle.get("seriesSummary") != null
                ? (List<Map<String, Object>>) basicStyle.get("seriesSummary") : null;

        List<ChartViewFieldDTO> summaryFields;
        if (viewInfo.getType().equalsIgnoreCase("table-info")) {
            summaryFields = viewInfo.getXAxis().stream()
                    .filter(field -> Arrays.asList(DeTypeConstants.DE_INT, DeTypeConstants.DE_FLOAT).contains(field.getDeType()))
                    .collect(Collectors.toList());
        } else {
            summaryFields = viewInfo.getYAxis();
        }

        for (ChartViewFieldDTO field : summaryFields) {
            String fName = field.getDataeaseName();
            String sType = "sum";
            boolean sShow = true;
            if (seriesSummary != null) {
                for (Map<String, Object> s : seriesSummary) {
                    if (fName.equals(s.get("field"))) {
                        sType = s.get("summary") == null ? "sum" : s.get("summary").toString();
                        sShow = s.get("show") == null || (Boolean) s.get("show");
                        break;
                    }
                }
            }
            config.summaryTypeMap.put(fName, sType);
            config.summaryShowMap.put(fName, sShow);
        }
        return config;
    }

    public void accumulatePageStats(SummaryAccumulator acc, List<Object[]> pageDetails,
                                           List<ChartViewFieldDTO> allColumns, SummaryConfig config) {
        if (pageDetails == null) return;
        for (Object[] row : pageDetails) {
            acc.totalCount++;
            for (int j = 0; j < allColumns.size() && j < row.length; j++) {
                ChartViewFieldDTO field = allColumns.get(j);
                String fName = field.getDataeaseName();
                if (!config.summaryShowMap.containsKey(fName) || !config.summaryShowMap.get(fName)) continue;
                String sType = config.summaryTypeMap.get(fName);
                if (sType == null || "custom".equals(sType)) continue;
                Object valObj = row[j];
                if (valObj == null || StringUtils.isBlank(valObj.toString())) continue;
                try {
                    BigDecimal val = new BigDecimal(valObj.toString());
                    switch (sType) {
                        case "max":
                            BigDecimal curMax = acc.maxMap.get(fName);
                            if (curMax == null || val.compareTo(curMax) > 0) acc.maxMap.put(fName, val);
                            break;
                        case "min":
                            BigDecimal curMin = acc.minMap.get(fName);
                            if (curMin == null || val.compareTo(curMin) < 0) acc.minMap.put(fName, val);
                            break;
                        default:
                            acc.sumMap.merge(fName, val, BigDecimal::add);
                            acc.countMap.merge(fName, 1L, Long::sum);
                            if ("var_pop".equals(sType) || "stddev_pop".equals(sType)) {
                                acc.sumOfSquaresMap.merge(fName, val.multiply(val), BigDecimal::add);
                            }
                            break;
                    }
                } catch (Exception ignored) {
                }
            }
        }
    }

    @SuppressWarnings("unchecked")
    public Object[] buildSummaryRow(List<ChartViewFieldDTO> allColumns, SummaryConfig config,
                                           SummaryAccumulator acc, Map<String, BigDecimal> customSumResult) {
        Object[] totalRow = new Object[allColumns.size()];
        for (int j = 0; j < allColumns.size(); j++) {
            ChartViewFieldDTO field = allColumns.get(j);
            String fName = field.getDataeaseName();
            if (config.summaryShowMap.containsKey(fName) && config.summaryShowMap.get(fName)) {
                String sType = config.summaryTypeMap.get(fName);
                switch (sType) {
                    case "custom":
                        totalRow[j] = customSumResult != null && customSumResult.get(fName) != null
                                ? customSumResult.get(fName).toPlainString() : null;
                        break;
                    case "max":
                        totalRow[j] = acc.maxMap.get(fName) != null ? acc.maxMap.get(fName).toPlainString() : null;
                        break;
                    case "min":
                        totalRow[j] = acc.minMap.get(fName) != null ? acc.minMap.get(fName).toPlainString() : null;
                        break;
                    case "avg":
                        BigDecimal sum = acc.sumMap.get(fName);
                        Long cnt = acc.countMap.get(fName);
                        if (sum != null && cnt != null && cnt > 0) {
                            totalRow[j] = sum.divide(BigDecimal.valueOf(cnt), 8, java.math.RoundingMode.HALF_UP).toPlainString();
                        }
                        break;
                    case "sum":
                        totalRow[j] = acc.sumMap.get(fName) != null ? acc.sumMap.get(fName).toPlainString() : null;
                        break;
                    case "var_pop":
                        totalRow[j] = calcVariance(acc, fName, false);
                        break;
                    case "stddev_pop":
                        totalRow[j] = calcVariance(acc, fName, true);
                        break;
                    default:
                        break;
                }
            }
        }
        int summaryLabelColumnIndex = getSummaryLabelColumnIndex(allColumns, config);
        if (summaryLabelColumnIndex >= 0) {
            totalRow[summaryLabelColumnIndex] = config.summaryLabel;
        }
        return totalRow;
    }

    private int getSummaryLabelColumnIndex(List<ChartViewFieldDTO> allColumns, SummaryConfig config) {
        if (CollectionUtils.isEmpty(allColumns)) {
            return -1;
        }
        int firstVisibleColumnIndex = -1;
        for (int i = 0; i < allColumns.size(); i++) {
            if (!allColumns.get(i).isHide()) {
                firstVisibleColumnIndex = i;
                break;
            }
        }
        if (firstVisibleColumnIndex < 0) {
            return -1;
        }
        ChartViewFieldDTO firstColumn = allColumns.get(firstVisibleColumnIndex);
        String firstFieldName = firstColumn.getDataeaseName();
        boolean firstColumnSummaryVisible = config.summaryShowMap.containsKey(firstFieldName)
                && config.summaryShowMap.get(firstFieldName);
        if (config.tableInfo) {
            return firstColumnSummaryVisible ? -1 : firstVisibleColumnIndex;
        }
        return (!firstColumnSummaryVisible || !Arrays.asList(DeTypeConstants.DE_INT, DeTypeConstants.DE_FLOAT).contains(firstColumn.getDeType()))
                ? firstVisibleColumnIndex : -1;
    }

    private String calcVariance(SummaryAccumulator acc, String fName, boolean isSqrt) {
        Long cnt = acc.countMap.get(fName);
        BigDecimal sum = acc.sumMap.get(fName);
        BigDecimal sumSq = acc.sumOfSquaresMap.get(fName);
        if (cnt == null || cnt < 2 || sum == null || sumSq == null) return null;
        BigDecimal mean = sum.divide(BigDecimal.valueOf(cnt), 16, java.math.RoundingMode.HALF_UP);
        BigDecimal variance = sumSq.divide(BigDecimal.valueOf(cnt), 16, java.math.RoundingMode.HALF_UP)
                .subtract(mean.multiply(mean));
        BigDecimal sampleVariance = variance.multiply(BigDecimal.valueOf(cnt))
                .divide(BigDecimal.valueOf(cnt - 1), 8, java.math.RoundingMode.HALF_UP);
        if (isSqrt) {
            return BigDecimal.valueOf(Math.sqrt(sampleVariance.doubleValue()))
                    .setScale(8, java.math.RoundingMode.HALF_UP).toPlainString();
        }
        return sampleVariance.toPlainString();
    }

    public List<ChartViewFieldDTO> getAllExportColumns(ChartViewDTO viewInfo) {
        List<ChartViewFieldDTO> allColumns = new ArrayList<>();
        allColumns.addAll(viewInfo.getXAxis());
        allColumns.addAll(viewInfo.getYAxis());
        allColumns.addAll(viewInfo.getXAxisExt());
        allColumns.addAll(viewInfo.getYAxisExt());
        allColumns.addAll(viewInfo.getExtStack());
        return allColumns;
    }

    public static class SummaryConfig {
        public boolean tableInfo;
        public String summaryLabel;
        public Map<String, String> summaryTypeMap = new HashMap<>();
        public Map<String, Boolean> summaryShowMap = new HashMap<>();
    }

    public static class SummaryAccumulator {
        public long totalCount = 0;
        public Map<String, BigDecimal> sumMap = new HashMap<>();
        public Map<String, BigDecimal> maxMap = new HashMap<>();
        public Map<String, BigDecimal> minMap = new HashMap<>();
        public Map<String, Long> countMap = new HashMap<>();
        public Map<String, BigDecimal> sumOfSquaresMap = new HashMap<>();
    }

}

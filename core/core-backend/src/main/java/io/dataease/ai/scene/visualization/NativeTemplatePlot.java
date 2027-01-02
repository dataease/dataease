package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.api.ai.conversation.AiVisualizationTemplate.FieldStyle;
import io.dataease.api.ai.conversation.AiVisualizationTemplate.Plot;
import io.dataease.extensions.view.dto.ChartViewDTO;
import io.dataease.extensions.view.dto.ChartViewFieldDTO;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Extract visual properties and field slots only, never the example view's queries or data. */
final class NativeTemplatePlot {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Set<String> BLOCKS = Set.of("""
            text legend label tooltip basicStyle xAxis yAxis yAxisExt tableHeader tableCell tableTotal
            indicator indicatorName misc background centerContent quadrant axisLine axisLabel splitLine
            lineStyle axisTick splitArea labelLine proportionSeriesFormatter titleStyle contentStyle
            suffixStyle row col grandTotalStyle boxPlotMean carousel rankBands flowMapConfig pointConfig
            lineConfig point rail bullet bar measures ranges target
            """.strip().split("\\s+"));

    // These keys are presentation primitives. Numeric limits, formatters, category names, links,
    // filters and custom labels must instead come from the newly authorized fields.
    private static final Set<String> VISUAL = Set.of("""
            show color fontSize fontFamily fontShadow letterSpace isBolder isItalic fontColor backgroundColor
            hPosition vPosition position orient icon size sort showRange displayMode tileOverflow remarkBackgroundColor
            alpha nameShow showTick rotate lengthLimit width style type length margin axisColor splitNumber colorMode
            tableBorderColor tableScrollBarColor tableColumnMode tableColumnWidth tablePageMode tablePageStyle
            tablePageSize tableLayoutMode defaultExpandLevel quotaPosition tableRowHeaderMode tableRowHeaderWidth
            tableRowHeaderWidthPercent gaugeStyle gaugeAxisLine gaugePercentLabel colorScheme gradient
            lineWidth lineSymbol lineSymbolSize lineSmooth lineArea lineAreaGradient barDefault barWidth barGap
            radiusColumnBar columnBarRightAngleRadius columnWidthRatio lineType scatterSymbol scatterSymbolSize
            showOutliers showMean meanSymbol showMeanLabel outlierColorMode outlierColor outlierSize radarShape
            mapVendor mapStyle heatMapType heatMapIntensity heatMapRadius areaBorderColor suspension areaBaseColor
            mapSymbol mapSymbolSize mapSymbolOpacity mapSymbolStrokeWidth innerRadius radius showZoom zoomButtonColor
            zoomBackground layout mapSymbolSizeMin mapSymbolSizeMax showLabel autoFit showHoverStyle autoWrap maxLines
            radarShowPoint radarPointSize radarAreaColor circleBorderColor circleBorderWidth circlePadding
            subAlpha subColorScheme leftLineWidth leftLineSymbol leftLineSymbolSize leftLineSmooth leftLineArea
            leftLineAreaGradient themeContrastColor tableEmptyFontColor tableHeaderBgColor tableHeaderCornerBgColor
            tableHeaderColBgColor tableTitleFontSize tableTitleCornerFontSize tableTitleColFontSize tableHeaderFontColor
            tableHeaderCornerFontColor tableHeaderColFontColor tableTitleHeight tableHeaderAlign tableHeaderCornerAlign
            tableHeaderColAlign showIndex tableHeaderSort showRowTooltip showColTooltip showTableHeader showHorizonBorder
            showVerticalBorder isCornerItalic isColItalic isCornerBolder isColBolder rowHeaderFreeze showSingleQuotaName
            tableItemBgColor tableItemFontSize tableFontColor tableItemAlign tableItemHeight enableTableCrossBG
            tableItemSubBgColor showTooltip tableFreeze tableColumnFreezeHead tableRowFreezeHead tableColumnFreezeTail
            tableRowFreezeTail mergeCells customBackground customFont reverseLayout reverseSubLayout pieInnerRadius
            pieOuterRadius radarSize gaugeStartAngle gaugeEndAngle treemapWidth treemapHeight liquidSize liquidShape
            liquidShowBorder liquidBorderWidth liquidBorderDistance mapPitch valueFontFamily valueFontSize valueFontColor
            valueFontIsBolder valueFontIsItalic valueLetterSpace valueFontShadow showName nameFontFamily nameFontSize
            nameFontColor nameFontIsBolder nameFontIsItalic nameLetterSpace nameFontShadow nameValueSpace wordSpacing
            mapLineType mapLineWidth mapLineAnimate mapLineAnimateDuration mapLineGradient mapLineSourceColor
            mapLineTargetColor animate speed outsideGap boxPlotShowMedian childrenShow showDimension showQuota
            showProportion labelShadow labelBgColor labelShadowColor seriesLabelPositionEnabled showGap showExtremum
            showTotal totalFontSize totalColor showStackQuota fullDisplay trigger confine showBoxPlotDetails
            suffixEnable suffixFontSize formatUnitAsSuffix suffixColor suffixIsItalic suffixIsBolder suffixFontFamily
            suffixLetterSpace suffixFontShadow nameValueSpacing namePosition titlePosition contentType accent track
            top enable intervalTime stayTime fill fillOpacity stroke opacity defaultLength symbol symbolSize showType
            """.strip().split("\\s+"));

    private record Slot(String axis, int index) {}

    // Maps exist for this projection alone. No old id, column alias or business value leaves the reader.
    private final Map<String, Slot> slots = new LinkedHashMap<>();
    private final Map<String, Integer> counts = new LinkedHashMap<>();
    private final Map<String, List<FieldStyle>> fields = new LinkedHashMap<>();

    static Plot from(ChartViewDTO view) {
        var reader = new NativeTemplatePlot();
        reader.axis("xAxis", view.getXAxis());
        reader.axis("xAxisExt", view.getXAxisExt());
        reader.axis("yAxis", view.getYAxis());
        reader.axis("yAxisExt", view.getYAxisExt());
        reader.axis("extStack", view.getExtStack());
        reader.axis("extBubble", view.getExtBubble());
        reader.axis("extLabel", view.getExtLabel());
        reader.axis("extTooltip", view.getExtTooltip());
        reader.axis("extColor", view.getExtColor());
        return new Plot(view.getType(), reader.counts.get("xAxis"), reader.counts.get("yAxis"),
                reader.project(JSON.valueToTree(view.getCustomAttr()), 0).toString(),
                reader.project(JSON.valueToTree(view.getCustomStyle()), 0).toString(), reader.counts, reader.fields);
    }

    private void axis(String axis, List<ChartViewFieldDTO> values) {
        counts.put(axis, values == null ? 0 : values.size());
        if (values == null || values.isEmpty()) return;
        for (int i = 0; i < values.size(); i++) {
            var f = values.get(i);
            var slot = new Slot(axis, i);
            if (f.getId() != null) {
                slots.putIfAbsent(f.getId().toString(), slot);
                // A mixed chart may use the same measure on both axes.
                slots.putIfAbsent(f.getId() + "-" + axis, slot);
            }
            if (f.getDataeaseName() != null) slots.putIfAbsent(f.getDataeaseName(), slot);
        }
        fields.put(axis, values.stream().map(f -> new FieldStyle(f.getDeType(), token(f.getGroupType()),
                token(f.getDateStyle()), token(f.getSummary()), token(f.getSort()), token(f.getChartType()))).toList());
    }

    private static String token(String value) {
        return value != null && value.matches("[A-Za-z][A-Za-z_0-9-]{0,40}") ? value : null;
    }

    private ObjectNode project(JsonNode source, int depth) {
        ObjectNode result = JSON.createObjectNode();
        if (source == null || !source.isObject() || depth > 8) return result;
        for (var entry : source.properties()) {
            var key = entry.getKey();
            var value = entry.getValue();
            if (BLOCKS.contains(key) && value.isObject()) {
                result.set(key, project(value, depth + 1));
            } else if (VISUAL.contains(key) && primitive(value)) {
                result.set(key, value);
            } else if (value.isArray()) {
                switch (key) {
                    case "colors", "subColors", "wordSizeRange", "fill" -> {
                        var array = result.putArray(key);
                        for (var item : value) if (primitive(item)) array.add(item);
                    }
                    case "seriesColor", "subSeriesColor", "tableFieldWidth", "alignConfig",
                         "seriesLabelFormatter", "seriesTooltipFormatter" -> rows(key, value, result.putArray(key));
                    case "regionStyle" -> {
                        var array = result.putArray(key);
                        for (var item : value) array.add(project(item, depth + 1));
                    }
                    default -> { }
                }
            }
        }
        return result;
    }

    private static boolean primitive(JsonNode node) {
        if (!node.isTextual()) return node.isNumber() || node.isBoolean();
        String text = node.textValue();
        return text.length() <= 128 && !text.contains("://") && !text.contains("<") && !text.contains(";");
    }

    private void rows(String key, JsonNode values, ArrayNode target) {
        for (var value : values) {
            if (!value.isObject()) continue;
            var row = target.addObject();
            var properties = switch (key) {
                case "seriesColor", "subSeriesColor" -> List.of("color");
                case "alignConfig" -> List.of("align");
                case "tableFieldWidth" -> List.of("width");
                default -> List.of("color", "fontSize", "show", "position", "showExtremum", "isBolder", "isItalic");
            };
            for (String name : properties) {
                if (primitive(value.path(name))) row.set(name, value.get(name));
            }
            String id = value.path("fieldId").asText(value.path("id").asText());
            String axis = switch (key) {
                case "seriesColor" -> "yAxis";
                case "subSeriesColor" -> "yAxisExt";
                default -> value.path("axisType").asText();
            };
            Slot slot = slots.get(value.path("seriesId").asText());
            if (slot == null) slot = slots.get(id + "-" + axis);
            if (slot == null) slot = "$$series_number$$".equals(id) ? new Slot("index", 0) : slots.get(id);
            if (slot != null) row.put("axis", slot.axis()).put("index", slot.index());
        }
    }
}

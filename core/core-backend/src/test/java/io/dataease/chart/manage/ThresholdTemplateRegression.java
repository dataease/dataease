package io.dataease.chart.manage;

import io.dataease.api.chart.request.ThresholdCheckRequest;
import io.dataease.api.chart.vo.ThresholdCheckVO;
import io.dataease.constant.DeTypeConstants;
import io.dataease.extensions.datasource.dto.DatasetTableFieldDTO;
import io.dataease.extensions.view.dto.ChartViewDTO;
import io.dataease.extensions.view.dto.ChartViewFieldDTO;
import io.dataease.i18n.Translator;
import io.dataease.utils.JsonUtil;
import org.springframework.context.support.StaticMessageSource;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Standalone regression; synthetic chart boundary, no application, database or notification sending. */
public class ThresholdTemplateRegression {
    private static final String DATA = "<span id=\"changeText-2\" style=\"color: black\">"
            + "<span data-mce-content=\"[告警数据]\">[告警数据]</span></span>";
    private static final String RULES = "{\"logic\":\"and\",\"items\":[{\"type\":\"item\","
            + "\"fieldId\":100,\"filterType\":\"logic\",\"term\":\"gt\",\"value\":\"0\"}]}";
    private static int cases;

    public static void main(String[] args) throws Exception {
        new Translator().setMessageSource(new StaticMessageSource());
        var manage = new ChartViewThresholdManage();
        var boundary = ChartViewThresholdManage.class.getDeclaredField("chartViewManege");
        boundary.setAccessible(true);
        boundary.set(manage, new ChartViewManege() {
            @Override
            public ChartViewDTO getChart(Long id, String resourceTable, boolean forThreshold) {
                var field = new DatasetTableFieldDTO();
                field.setId(100L);
                field.setName("sales_amount");
                field.setDataeaseName("amount");
                field.setDeType(DeTypeConstants.DE_INT);
                var axis = new ChartViewFieldDTO();
                axis.setId(100L);
                axis.setName("sales_amount");
                axis.setDeType(DeTypeConstants.DE_INT);
                var rows = new ArrayList<Map<String, Object>>();
                for (int i = 1; i <= 12; i++) {
                    rows.add(new HashMap<>(Map.of("amount", i)));
                }
                var chart = new ChartViewDTO();
                chart.setXAxis(List.of(axis));
                chart.setData(new HashMap<>(Map.of("fields", List.of(field), "tableRow", rows)));
                return chart;
            }
        });
        String valid = "<span id=\"changeText-100\"><span style=\"font-weight:bold\">[sales_amount]</span></span>";
        for (boolean showValue : new boolean[]{false, true}) {
            check(manage, DATA, null, showValue, 12);
            for (String empty : new String[]{"", " \n\t", "&nbsp;<br>", "&#160;&#x200B;&#65279;",
                    "<b><i>&nbsp;</i></b>", "\u200B\uFEFF"}) {
                String tag = "<span style=\"color:red\" id=\"changeText-100\">" + empty + "</span>";
                check(manage, tag + DATA, 5, showValue, 12);
                check(manage, DATA + tag, 5, showValue, 12);
                check(manage, tag + valid + DATA, 5, showValue, 5);
            }
            check(manage, valid + DATA, null, showValue, 5);
            check(manage, DATA + valid, 8, showValue, 8);
            check(manage, valid + DATA, 0, showValue, 5);
            check(manage, valid + DATA, 20, showValue, 12);
            check(manage, "<b>普通文字" + "长内容".repeat(500) + "</b>[检测时间][触发告警]" + DATA,
                    5, showValue, 12);
        }
        checkLiteralReplacements();
        System.out.println("PASS: " + cases + " actual checkThreshold message generation cases");
    }

    private static void checkLiteralReplacements() throws Exception {
        String fieldTag = "<span id=\"changeText-100\">[field]</span>";
        String plainText = "<p>custom $ $1 ${literal} C:\\Finance \\$1</p>";
        String baselineTable = render(textChart("plain_name", "plain_value"), DATA,
                textRules("plain_value"), false).getContent();
        List<String> failures = new ArrayList<>();
        for (String literal : new String[]{"ordinary text", "$", "US$ 25", "$1", "${name}",
                "C:\\Finance", "trailing\\", "\\$1", "US$ 25 / $1 / ${name} / C:\\Finance"}) {
            for (int path = 0; path < 4; path++) {
                String name = path == 1 ? "plain_name" : literal;
                String value = path == 0 ? "plain_value" : literal;
                boolean showValue = path != 0;
                boolean withField = path != 2;
                boolean withTable = path >= 2;
                String template = plainText + (withField ? fieldTag + "|" + fieldTag : "")
                        + (withTable ? DATA + DATA : "");
                String fieldText = name + (showValue
                        ? ": " + JsonUtil.toJSONString(Collections.singletonList(value)) : "");
                String table = baselineTable.replace("plain_name", name).replace("plain_value", value);
                String expected = plainText + (withField ? fieldText + "|" + fieldText : "")
                        + (withTable ? table + table : "");
                ThresholdCheckVO result = render(textChart(name, value), template, textRules(value), showValue);
                if (!result.isValid() || !expected.equals(result.getContent())) {
                    failures.add("path=" + path + ", literal=" + literal + ", error=" + result.getMsg());
                }
                cases++;
            }
        }
        ThresholdCheckVO noMatch = render(textChart("plain_name", "plain_value"), fieldTag + DATA,
                textRules("not matched"), true);
        if (noMatch.isValid() || noMatch.getContent() != null || noMatch.getMsg() != null) {
            throw new AssertionError("Non-matching data must remain invalid without an error or body");
        }
        cases++;
        ThresholdCheckVO nullValue = render(textChart("plain_name", null), fieldTag,
                "{\"logic\":\"and\",\"items\":[{\"type\":\"item\",\"fieldId\":100,"
                        + "\"filterType\":\"logic\",\"term\":\"null\"}]}", true);
        if (!nullValue.isValid() || !"plain_name: [null]".equals(nullValue.getContent())) {
            throw new AssertionError("Null field serialization changed");
        }
        cases++;
        if (!failures.isEmpty()) throw new AssertionError(String.join("\n", failures));
    }

    private static String textRules(String value) {
        Map<String, Object> rules = Map.of("logic", "and", "items", List.of(Map.of(
                "type", "item", "fieldId", 100, "filterType", "enum", "enumValue", List.of(value))));
        return JsonUtil.toJSONString(rules).toString();
    }

    private static ChartViewThresholdManage textChart(String name, String value) throws Exception {
        var manage = new ChartViewThresholdManage();
        var boundary = ChartViewThresholdManage.class.getDeclaredField("chartViewManege");
        boundary.setAccessible(true);
        boundary.set(manage, new ChartViewManege() {
            @Override
            public ChartViewDTO getChart(Long id, String resourceTable, boolean forThreshold) {
                var field = new DatasetTableFieldDTO();
                field.setId(100L);
                field.setName(name);
                field.setDataeaseName("note");
                field.setDeType(DeTypeConstants.DE_STRING);
                var axis = new ChartViewFieldDTO();
                axis.setId(100L);
                axis.setName(name);
                axis.setDeType(DeTypeConstants.DE_STRING);
                var row = new HashMap<String, Object>();
                row.put("note", value);
                var chart = new ChartViewDTO();
                chart.setXAxis(List.of(axis));
                chart.setData(new HashMap<>(Map.of("fields", List.of(field), "tableRow", List.of(row))));
                return chart;
            }
        });
        return manage;
    }

    private static ThresholdCheckVO render(ChartViewThresholdManage manage, String template, String rules,
                                           boolean showValue) throws Exception {
        var request = new ThresholdCheckRequest();
        request.setChartId(1L);
        request.setThresholdRules(rules);
        request.setThresholdTemplate(template);
        request.setShowFieldValue(showValue);
        return manage.checkThreshold(request);
    }

    private static void check(ChartViewThresholdManage manage, String template, Integer limit,
                              boolean showValue, int expectedRows) throws Exception {
        var request = new ThresholdCheckRequest();
        request.setChartId(1L);
        request.setThresholdRules(RULES);
        request.setThresholdTemplate(template);
        request.setThresholdLimit(limit);
        request.setShowFieldValue(showValue);
        var result = manage.checkThreshold(request);
        if (!result.isValid()) throw new AssertionError(result.getMsg());
        String content = result.getContent();
        int rows = content.split("<tr ", -1).length - 2;
        if (rows != expectedRows) throw new AssertionError("Expected " + expectedRows + " rows, got " + rows);
        if (content.contains("[检测时间]") || content.contains("[触发告警]") || content.contains("[告警数据]")) {
            throw new AssertionError("Unreplaced built-in placeholder");
        }
        if (template.contains("普通文字") && !content.contains("<b>普通文字" + "长内容".repeat(500) + "</b>")) {
            throw new AssertionError("Styled long text changed");
        }
        cases++;
    }
}

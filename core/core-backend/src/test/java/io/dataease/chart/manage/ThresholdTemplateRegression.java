package io.dataease.chart.manage;

import io.dataease.api.chart.request.ThresholdCheckRequest;
import io.dataease.constant.DeTypeConstants;
import io.dataease.extensions.datasource.dto.DatasetTableFieldDTO;
import io.dataease.extensions.view.dto.ChartViewDTO;
import io.dataease.extensions.view.dto.ChartViewFieldDTO;
import io.dataease.i18n.Translator;
import io.dataease.utils.JsonUtil;
import org.springframework.context.support.StaticMessageSource;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Standalone regression; synthetic chart boundary, no application, database or notification sending. */
public class ThresholdTemplateRegression {
    private static final String DATA = "<span id=\"changeText-2\" style=\"color: black\">"
            + "<span data-mce-content=\"[告警数据]\">[告警数据]</span></span>";
    private static final String RULES = "{\"logic\":\"and\",\"items\":[{\"type\":\"item\","
            + "\"fieldId\":100,\"filterType\":\"logic\",\"term\":\"gt\",\"value\":\"0\"},"
            + "{\"type\":\"item\",\"fieldId\":101,\"filterType\":\"logic\",\"term\":\"not_null\"}]}";
    private static int cases;

    public static void main(String[] args) throws Exception {
        new Translator().setMessageSource(new StaticMessageSource());
        var manage = createManage("sales_amount", "plain text");
        String valid = "<span id=\"changeText-100\"><span style=\"font-weight:bold\">[sales_amount]</span></span>";
        for (boolean showValue : new boolean[]{false, true}) {
            check(manage, DATA, 5, showValue, 12);
            for (String empty : new String[]{"", " \n\t", "&nbsp;<br>", "&#160;&#x200B;&#65279;",
                    "<b><i>&nbsp;</i></b>", "\u200B\uFEFF"}) {
                String tag = "<span style=\"color:red\" id=\"changeText-100\">" + empty + "</span>";
                check(manage, tag + DATA, 5, showValue, 12);
                check(manage, DATA + tag, 5, showValue, 12);
                check(manage, tag + valid + DATA, 5, showValue, 5);
            }
            check(manage, valid + DATA, 5, showValue, 5);
            check(manage, DATA + valid, 8, showValue, 8);
            check(manage, valid + DATA, 20, showValue, 12);
            check(manage, "<b>普通文字" + "长内容".repeat(500) + "</b>[检测时间][触发告警]" + DATA,
                    5, showValue, 12);
        }
        for (String literal : new String[]{"$", "$1", "${name}", "C:\\reports\\file", "trailing\\",
                "金额$1 ${name} C:\\reports\\"}) {
            checkLiterals(literal, "plain text");
            checkLiterals("sales_amount", literal);
            checkLiterals(literal, literal);
        }
        System.out.println("PASS: " + cases + " actual checkThreshold message generation cases");
    }

    private static ChartViewThresholdManage createManage(String fieldName, String textValue) throws Exception {
        var manage = new ChartViewThresholdManage();
        var boundary = ChartViewThresholdManage.class.getDeclaredField("chartViewManege");
        boundary.setAccessible(true);
        boundary.set(manage, new ChartViewManege() {
            @Override
            public ChartViewDTO getChart(Long id, String resourceTable, boolean forThreshold) {
                var field = new DatasetTableFieldDTO();
                field.setId(100L);
                field.setName(fieldName);
                field.setDataeaseName("amount");
                field.setDeType(DeTypeConstants.DE_INT);
                var axis = new ChartViewFieldDTO();
                axis.setId(100L);
                axis.setName(fieldName);
                axis.setDeType(DeTypeConstants.DE_INT);
                var text = new ChartViewFieldDTO();
                text.setId(101L);
                text.setName("text " + fieldName);
                text.setDataeaseName("text");
                text.setDeType(DeTypeConstants.DE_STRING);
                var rows = new ArrayList<Map<String, Object>>();
                for (int i = 1; i <= 12; i++) {
                    rows.add(new HashMap<>(Map.of("amount", i, "text", textValue)));
                }
                var chart = new ChartViewDTO();
                chart.setXAxis(List.of(axis, text));
                chart.setData(new HashMap<>(Map.of("fields", List.of(field, text), "tableRow", rows)));
                return chart;
            }
        });
        return manage;
    }

    private static String fieldTag(long id) {
        return "<span id=\"changeText-" + id + "\">[field]</span>";
    }

    private static void checkLiterals(String name, String value) throws Exception {
        var manage = createManage(name, value);
        for (boolean showValue : new boolean[]{false, true}) {
            String numeric = name + (showValue ? ": [\"1\",\"2\"]" : "");
            String text = "text " + name + (showValue ? ": " + JsonUtil.toJSONString(List.of(value, value)) : "");
            String fields = fieldTag(100) + "|" + fieldTag(101);
            String expected = numeric + "|" + text;
            String content = render(manage, "before|" + fields + "|" + fields + "|after", 2, showValue);
            if (!content.equals("before|" + expected + "|" + expected + "|after")) {
                throw new AssertionError("Field replacement changed literal text: " + content);
            }
            content = check(manage, DATA, 2, showValue, 12);
            if (!content.contains(">" + name + "</th>") || !content.contains(">" + value + "</td>")) {
                throw new AssertionError("Table replacement changed literal text: " + content);
            }
            String single = check(manage, fields + DATA, 2, showValue, 2);
            content = render(manage, fields + DATA + DATA, 2, showValue);
            String table = single.substring(expected.length());
            if (!content.equals(expected + table + table)) {
                throw new AssertionError("Repeated table replacement changed content");
            }
        }
    }

    private static String render(ChartViewThresholdManage manage, String template, Integer limit,
                                 boolean showValue) throws Exception {
        var request = new ThresholdCheckRequest();
        request.setChartId(1L);
        request.setThresholdRules(RULES);
        request.setThresholdTemplate(template);
        request.setThresholdLimit(limit);
        request.setShowFieldValue(showValue);
        var result = manage.checkThreshold(request);
        if (!result.isValid()) throw new AssertionError(result.getMsg());
        cases++;
        return result.getContent();
    }

    private static String check(ChartViewThresholdManage manage, String template, Integer limit,
                                boolean showValue, int expectedRows) throws Exception {
        String content = render(manage, template, limit, showValue);
        int rows = content.split("<tr ", -1).length - 2;
        if (rows != expectedRows) throw new AssertionError("Expected " + expectedRows + " rows, got " + rows);
        if (content.contains("[检测时间]") || content.contains("[触发告警]") || content.contains("[告警数据]")) {
            throw new AssertionError("Unreplaced built-in placeholder");
        }
        if (template.contains("普通文字") && !content.contains("<b>普通文字" + "长内容".repeat(500) + "</b>")) {
            throw new AssertionError("Styled long text changed");
        }
        return content;
    }
}

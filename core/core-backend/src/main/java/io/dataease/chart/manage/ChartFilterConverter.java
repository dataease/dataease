/*
 * 旧过滤器兼容处理：把字段条件数组转为当前过滤树，供图表配置转换入口内部调用
 * 例如“城市为杭州或上海，并且金额大于 100”保留原来的 OR 分组与 AND 关系
 */
package io.dataease.chart.manage;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.List;

/**
 * 把旧过滤条件数组转换为现有过滤树，由 ChartConfigConverter 统一调用
 * 例如“城市为杭州或上海，并且销售额大于 100”，升级后仍保留字段内部 OR、字段之间 AND
 * 输入只包含 customFilter 这一段 JSON，输出新树；不修改原对象、不查询数据、不写数据库
 * 已有过滤树只补缺失的日期模式，未知成员继续保留，避免读取旧图表或模板时丢失过滤条件
 */
final class ChartFilterConverter {
    private ChartFilterConverter() {
    }

    /**
     * 缺失值或旧空数组转为空对象；旧条件数组转树；现有树复制后补缺失日期模式
     * 多个字段之间保持原 and 关系，每个字段内部保留原 logic，避免升级改变筛选结果
     * 损坏的容器或节点结构抛出配置错误，不用空过滤器代替
     */
    static JsonNode upgrade(JsonNode source) {
        if (source == null || source.isNull()) {
            return JsonNodeFactory.instance.objectNode();
        }
        ObjectNode tree;
        if (source.isArray()) {
            tree = convertLegacyArray((ArrayNode) source);
        } else if (source.isObject()) {
            tree = source.deepCopy();
        } else {
            throw ChartConfigConverter.invalid("customFilter");
        }
        fillTimeDefaults(tree);
        return tree;
    }

    /**
     * 把旧字段数组转换为过滤树：单字段使用该字段的 logic，多字段之间使用 and
     * 多字段中某一字段有多个条件时，将这些条件放入子树，保留该字段内部的 and/or
     */
    private static ObjectNode convertLegacyArray(ArrayNode fields) {
        ObjectNode tree = JsonNodeFactory.instance.objectNode();
        if (fields.isEmpty()) {
            return tree;
        }
        boolean multipleFields = fields.size() > 1;
        String logic = multipleFields ? "and" : fields.get(0).path("logic").asText("and");
        tree.put("logic", logic);
        ArrayNode items = tree.putArray("items");

        for (JsonNode field : fields) {
            if (!field.isObject() || !field.hasNonNull("id")) {
                throw ChartConfigConverter.invalid("customFilter");
            }
            if ("enum".equalsIgnoreCase(field.path("filterType").asText())) {
                ObjectNode item = baseItem(field);
                item.set("enumValue", field.path("enumCheckField").deepCopy());
                items.add(item);
                continue;
            }

            JsonNode conditions = field.get("filter");
            if (conditions == null || conditions.isNull()) {
                continue;
            }
            if (!conditions.isArray()) {
                throw ChartConfigConverter.invalid("customFilter");
            }
            ArrayNode destination = items;
            if (multipleFields && conditions.size() > 1) {
                // 例如“城市=杭州 OR 城市=上海”单独成组，再与其他字段做 AND
                ObjectNode branch = items.addObject().put("type", "tree");
                branch.putArray("enumValue");
                ObjectNode subTree = branch.putObject("subTree");
                subTree.set("logic", field.path("logic").deepCopy());
                destination = subTree.putArray("items");
            }
            for (JsonNode condition : conditions) {
                if (!condition.isObject()) {
                    throw ChartConfigConverter.invalid("customFilter");
                }
                ObjectNode item = baseItem(field);
                item.setAll((ObjectNode) condition.deepCopy());
                item.putArray("enumValue");
                destination.add(item);
            }
        }
        return tree;
    }

    /**
     * 将旧字段级配置复制成一个叶子节点，重命名 id 为 fieldId，并去掉已迁移的容器属性
     * 其他成员继续保留，供插件等扩展在后续读写中使用
     */
    private static ObjectNode baseItem(JsonNode field) {
        ObjectNode item = ((ObjectNode) field).deepCopy();
        item.remove(List.of("id", "filter", "logic", "enumCheckField"));
        item.put("type", "item");
        item.set("fieldId", field.get("id"));
        return item;
    }

    /**
     * 遍历已有树并检查节点结构，只为叶子缺失的 filterTypeTime 补 dateValue
     * dynamicDate 等已配置模式保持原值，不将动态时间过滤改成固定时间
     * 节点类型沿用原查询的大小写兼容规则，只比较类型，不改写历史配置中的原值
     */
    private static void fillTimeDefaults(ObjectNode tree) {
        JsonNode items = tree.get("items");
        if (items == null || items.isNull()) {
            return;
        }
        if (!items.isArray()) {
            throw ChartConfigConverter.invalid("customFilter.items");
        }
        for (JsonNode node : items) {
            if (!(node instanceof ObjectNode item)) {
                throw ChartConfigConverter.invalid("customFilter.items");
            }
            if ("item".equalsIgnoreCase(item.path("type").asText())) {
                if (!item.hasNonNull("filterTypeTime")) {
                    item.put("filterTypeTime", "dateValue");
                }
            } else if ("tree".equalsIgnoreCase(item.path("type").asText()) && item.get("subTree") instanceof ObjectNode subTree) {
                fillTimeDefaults(subTree);
            } else {
                throw ChartConfigConverter.invalid("customFilter.items");
            }
        }
    }
}

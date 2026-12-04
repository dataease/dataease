/*
 * 图表配置读写入口：将数据库 JSON 列与业务 DTO 相互转换，并检查结构、升级旧格式
 * 例如 xAxis 的 JSON 字符串读取为字段数组；具体转换边界和示例见类说明
 */
package io.dataease.chart.manage;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.StreamReadConstraints;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.dao.auto.entity.CoreChartView;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.extensions.view.dto.ChartViewDTO;
import io.dataease.extensions.view.filter.FilterTreeObj;
import io.dataease.visualization.dao.auto.entity.SnapshotCoreChartView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 统一转换图表配置，供保存、读取、复制和模板入口共用
 * 例如：数据库 xAxis 列中的 JSON 字符串读取为 DTO 数组，保存时再编码为 JSON 字符串
 * 转换时检查数组和对象的结构，并升级旧过滤器；不检查具体字号、颜色或图表字段规则
 * 输入可以是图表实体、DTO 或模板对象，返回转换后的新对象，不修改原对象、不读写数据库
 * 新增持久化顶层配置时仍需同步 DTO、实体和字段清单，不能仅依靠未知属性透传入库
 */
public final class ChartConfigConverter {
    /**
     * 配置格式版本，存放在 customAttr.configVersion，与画布保存的 expectedContentId 无关
     * 未标记的历史格式为 0，版本 1 将旧过滤器数组转换为树
     * 读取只在内存升级，正常保存才写回；大于当前版本的配置拒绝转换，避免被旧程序覆盖
     * 将来增加版本时必须同时定义升级规则，不能只递增常量
     */
    public static final int CURRENT_CONFIG_VERSION = 1;

    /**
     * 在 DTO 中为数组、在数据库中为 JSON 字符串的配置列，统一用于读写与结构检查
     * 包含轴字段及排序项，不包含仅供前端或取数使用的运行态列表
     */
    private static final List<String> ARRAY_FIELDS = List.of(
            "xAxis", "xAxisExt", "yAxis", "yAxisExt", "extStack", "extBubble", "extLabel",
            "extTooltip", "drillFields", "viewFields", "flowMapStartName", "flowMapEndName",
            "extColor", "sortPriority");
    /**
     * 在 DTO 中为对象、在数据库中为 JSON 字符串的配置列
     * customFilter 单独支持旧数组升级；两个 Mobile 列各自判断是否提供值
     */
    private static final List<String> OBJECT_FIELDS = List.of(
            "customAttr", "customAttrMobile", "customStyle", "customStyleMobile", "senior", "customFilter");
    /**
     * 仅供此转换边界使用的 Jackson 配置，不修改全局 JsonUtil 或接口序列化约定
     * 拒绝 JSON 后附带多余内容；忽略不属于目标 DTO/实体的运行态根属性
     * Map 及有 JsonAnySetter 的指定子 DTO 自行保留未知成员，不代表所有根字段都会存储
     */
    private static final ObjectMapper MAPPER = JsonMapper.builder()
            // 实体的 Lombok 访问器和 DTO 的 JsonProperty 采用不同大小写
            .enable(MapperFeature.ACCEPT_CASE_INSENSITIVE_PROPERTIES)
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    static {
        MAPPER.getFactory().setStreamReadConstraints(StreamReadConstraints.builder()
                .maxStringLength(50_000_000).build());
    }

    private ChartConfigConverter() {
    }

    /**
     * 主表与快照表读取使用相同格式规则
     */
    public static ChartViewDTO fromRecord(CoreChartView record) {
        return fromRecordNode(MAPPER.valueToTree(record));
    }

    /**
     * 草稿快照与正式图表采用相同的读取契约
     */
    public static ChartViewDTO fromRecord(SnapshotCoreChartView record) {
        return fromRecordNode(MAPPER.valueToTree(record));
    }

    /**
     * 将实体的字符串配置列解码后进入公共规范化，主表和快照表不分别维护字段转换
     */
    private static ChartViewDTO fromRecordNode(ObjectNode node) {
        try {
            canonicalizeColumns(node);
            for (String field : ARRAY_FIELDS) {
                readColumn(node, field, true);
            }
            for (String field : OBJECT_FIELDS) {
                readColumn(node, field, false);
            }
            return fromNode(node);
        } catch (DEException error) {
            if (!"i18n_chart_config_invalid".equals(error.getMessageKey())) {
                throw error;
            }
            // 多图表资源需要定位具体图表，只追加身份和字段名，不带配置正文
            throw invalid(node.path("title").asText("") + " [" + node.path("id").asText() + "] "
                    + error.getArgs()[0]);
        }
    }

    /**
     * 模板、复制过程中的完整图表 JSON 也必须经过同一校验与升级
     */
    public static ChartViewDTO fromJson(String json) {
        JsonNode node = readJson(json, "chart");
        if (!(node instanceof ObjectNode object)) {
            throw invalid("chart");
        }
        return fromNode(object);
    }

    /**
     * 模板动态数据既有对象形式，也有逐图表 JSON 字符串形式
     */
    public static ChartViewDTO fromTemplate(Object source) {
        if (source instanceof String json) {
            return fromJson(json);
        }
        JsonNode node = MAPPER.valueToTree(source);
        if (!(node instanceof ObjectNode object)) {
            throw invalid("chart");
        }
        return fromNode(object);
    }

    /**
     * 导出复制与模板缓存使用的完整图表 JSON，配置列在这里仍是对象或数组
     */
    public static String toJson(ChartViewDTO chart) {
        return normalizedNode(chart).toString();
    }

    /**
     * 编码草稿快照的 JSON 列，保存与事务仍由原管理器执行
     */
    public static SnapshotCoreChartView toSnapshot(ChartViewDTO chart) {
        return convert(toRecordNode(chart), SnapshotCoreChartView.class, "chart");
    }

    /**
     * 编码正式图表的 JSON 列，与快照保存共用字段清单
     */
    public static CoreChartView toRecord(ChartViewDTO chart) {
        return convert(toRecordNode(chart), CoreChartView.class, "chart");
    }

    /**
     * 先校验、升级 DTO 副本，再把配置对象编码为实体需要的 JSON 字符串
     */
    private static ObjectNode toRecordNode(ChartViewDTO chart) {
        ObjectNode node = normalizedNode(chart);
        for (String field : ARRAY_FIELDS) {
            writeColumn(node, field);
        }
        for (String field : OBJECT_FIELDS) {
            writeColumn(node, field);
        }
        return node;
    }

    /**
     * 通过 Jackson 建立可修改的树副本，避免给调用方持有的 DTO 原地补版本或改过滤器
     */
    private static ObjectNode normalizedNode(ChartViewDTO chart) {
        ObjectNode node = MAPPER.valueToTree(chart);
        normalize(node);
        return node;
    }

    /**
     * 完整图表对象的统一入口，先校验升级，再还原强类型 DTO
     */
    private static ChartViewDTO fromNode(ObjectNode node) {
        normalize(node);
        return convert(node, ChartViewDTO.class, "chart");
    }

    /**
     * 解码单个持久化配置列，array 表示该列是否应为数组
     * SQL 空值对数组补 []、对象保留 null；字符串形式的 JSON null 交给后续规范化处理
     * 仅旧数组列的空字符串沿用空列表约定，其余损坏 JSON 明确拒绝
     */
    private static void readColumn(ObjectNode node, String field, boolean array) {
        JsonNode raw = node.remove(field);
        if (raw == null) {
            raw = node.remove(field.toLowerCase(Locale.ROOT));
        }
        if (raw == null || raw.isNull()) {
            if (array) {
                node.putArray(field);
            } else {
                node.putNull(field);
            }
            return;
        }
        if (!raw.isTextual()) {
            throw invalid(field);
        }
        // 旧 parseList 将数据库空字符串视为空轴，仅保留这一已存在的兼容约定
        if (array && raw.textValue().isEmpty()) {
            node.putArray(field);
            return;
        }
        node.set(field, readJson(raw.textValue(), field));
    }

    /**
     * 将一个已规范化的配置列编码为字符串
     * Mobile 缺失值保持 SQL null，沿用 JpaUpdateNonNullAspect 的“未提交此列”更新语义
     * 这里不新增显式清空移动列的接口，也不让移动样式依赖移动属性是否存在
     */
    private static void writeColumn(ObjectNode node, String field) {
        JsonNode value = node.get(field);
        // 移动配置缺失时保留原有非空更新语义，移动属性和移动样式分别处理
        if (field.endsWith("Mobile") && (value == null || value.isNull())) {
            node.putNull(field);
        } else {
            node.put(field, value == null ? "null" : value.toString());
        }
    }

    /**
     * 只升级已知旧格式，未知新版本拒绝写回，防止旧程序覆盖新配置
     * Map 内的未知扩展键完整保留；身份、运行态与权限仍由原调用方管理
     * 这里只检查数组/对象形状及格式版本，不复刻前端字段规则或后端查询权限
     * 原地修改的 node 必须是转换过程建立的树副本，不直接修改业务对象
     */
    private static void normalize(ObjectNode node) {
        // 错误占位图没有完整配置，复制组件或导出时也不能把它转换成可保存的空图
        if (node.hasNonNull("configError")) {
            // 只使用图表身份，不回显客户端提交的错误正文
            throw invalid(node.path("title").asText("") + " [" + node.path("id").asText() + "] configError");
        }
        canonicalizeColumns(node);
        validateColumnStructure(node);
        upgradeConfigVersion(node);
    }

    /**
     * 检查配置列的容器结构：轴必须是对象数组，样式必须是对象
     * 缺失的轴补为空数组；已有的 null、空数组及对象成员原样保留
     * 过滤器同时存在旧数组和新树两种格式，留到版本升级时单独处理
     */
    private static void validateColumnStructure(ObjectNode node) {
        for (String field : ARRAY_FIELDS) {
            JsonNode value = node.get(field);
            if (value == null) {
                node.putArray(field);
                continue;
            }
            if (value.isNull()) {
                continue;
            }
            if (!value.isArray()) {
                throw invalid(field);
            }
            for (JsonNode item : value) {
                if (!item.isObject()) {
                    throw invalid(field);
                }
            }
        }
        for (String field : OBJECT_FIELDS) {
            if (field.equals("customFilter")) {
                continue;
            }
            JsonNode value = node.get(field);
            if (value != null && !value.isNull() && !value.isObject()) {
                throw invalid(field);
            }
        }
    }

    /**
     * 将未标记版本或版本 0 的旧过滤器升级到版本 1，再记录当前格式版本
     * 已声明版本 1 却仍使用旧数组、非法版本及未来版本均拒绝转换，不猜测数据含义
     * 调用前已完成容器结构检查，customAttr 在这里可以安全作为对象使用
     */
    private static void upgradeConfigVersion(ObjectNode node) {
        ObjectNode attr;
        JsonNode value = node.get("customAttr");
        if (value == null || value.isNull()) {
            attr = node.putObject("customAttr");
        } else {
            attr = (ObjectNode) value;
        }
        JsonNode version = attr.get("configVersion");
        if (version != null) {
            if (!version.isIntegralNumber() || !version.canConvertToInt()) {
                throw invalid("customAttr.configVersion");
            }
            int configVersion = version.intValue();
            if (configVersion < 0 || configVersion > CURRENT_CONFIG_VERSION) {
                throw invalid("customAttr.configVersion");
            }
            if (configVersion == CURRENT_CONFIG_VERSION && node.path("customFilter").isArray()) {
                throw invalid("customFilter");
            }
        }
        node.set("customFilter", ChartFilterConverter.upgrade(node.get("customFilter")));
        attr.put("configVersion", CURRENT_CONFIG_VERSION);
    }

    /**
     * Lombok 的 getXAxisExt 会产生 xaxisExt，DTO 注解则使用 xAxisExt
     * 进入转换时统一为现有接口名，不能留下第二个未编码的同义字段
     */
    private static void canonicalizeColumns(ObjectNode node) {
        List<String> configFields = new ArrayList<>(ARRAY_FIELDS);
        configFields.addAll(OBJECT_FIELDS);
        // 先复制属性名，避免重命名时修改正在遍历的对象
        List<String> names = new ArrayList<>();
        node.fieldNames().forEachRemaining(names::add);
        for (String name : names) {
            for (String field : configFields) {
                if (field.equals(name) || !field.equalsIgnoreCase(name)) {
                    continue;
                }
                JsonNode value = node.remove(name);
                // 同时出现 xAxis 和 xaxis 时只能接受相同值，不能悄悄选择其中一个
                if (node.has(field) && !node.get(field).equals(value)) {
                    throw invalid(field);
                }
                node.set(field, value);
                break;
            }
        }
    }

    /**
     * 严格解析 JSON，field 仅用于错误定位，不将配置正文带入错误响应
     */
    private static JsonNode readJson(String json, String field) {
        if (json == null || json.isBlank()) {
            throw invalid(field);
        }
        try {
            JsonNode node = MAPPER.readTree(json);
            if (node == null) {
                throw invalid(field);
            }
            return node;
        } catch (JsonProcessingException e) {
            // 只暴露配置字段名，不把 JSON 原文或解析器截取的业务数据带到响应或日志
            throw invalid(field);
        }
    }

    /**
     * 树转换为 DTO 或实体时，将类型不匹配统一转换为配置校验错误
     */
    private static <T> T convert(JsonNode node, Class<T> type, String field) {
        try {
            return MAPPER.treeToValue(node, type);
        } catch (JsonProcessingException e) {
            throw invalid(field);
        }
    }

    /**
     * 保留历史迁移服务入口，但与模板、普通读取共用过滤器升级
     */
    public static FilterTreeObj readFilter(String json) {
        return convert(ChartFilterConverter.upgrade(readJson(json, "customFilter")),
                FilterTreeObj.class, "customFilter");
    }

    /**
     * 与过滤器升级共用的错误入口，只提供可公开的字段名，具体提示由现有国际化处理
     */
    static DEException invalid(String field) {
        return DEException.of(ErrorCategory.VALIDATION, "i18n_chart_config_invalid", field);
    }
}

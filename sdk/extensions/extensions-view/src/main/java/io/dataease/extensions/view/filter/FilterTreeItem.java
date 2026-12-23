package io.dataease.extensions.view.filter;

import com.fasterxml.jackson.annotation.JsonAnyGetter;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnore;
import java.util.LinkedHashMap;
import java.util.Map;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.dataease.extensions.datasource.dto.DatasetTableFieldDTO;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * @Author Junjun
 */
@Data
public class FilterTreeItem implements Serializable {
    private String type;// 'item' or 'tree'
    // item
    @JsonSerialize(using = ToStringSerializer.class)
    private Long fieldId;
    private DatasetTableFieldDTO field;// field object
    private String filterType;// 'logic' or 'enum'
    private String term;//'eq','not_eq','lt','le','gt','ge','in','not in','like','not like','null','not_null','empty','not_empty','between'
    private String value;// 'a'
    private List<String> enumValue;// ['a','b']
    private String filterTypeTime;// dateValue | dynamicDate
    private DynamicTimeSetting dynamicTimeSetting;

    private String timeType; // 时间细粒度

    // tree
    private FilterTreeObj subTree;

    private String valueType;

    /**
     * 保存当前过滤条件节点中未声明为 Java 属性的 JSON 成员，避免转换后丢失插件扩展
     * JsonIgnore 防止额外生成 extensionProperties 包装键，读写使用原位置的原始键
     * 此 Map 只保存数据，不绕过字段权限、查询校验或新增数据库列
     */
    @JsonIgnore
    private Map<String, Object> extensionProperties = new LinkedHashMap<>();

    /**
     * Jackson 序列化时将扩展成员展开到当前对象，与已知属性保持同层结构
     */
    @JsonAnyGetter
    public Map<String, Object> configurationExtensions() {
        return extensionProperties;
    }

    /**
     * Jackson 反序列化遇到未知属性时保存原键和值，已声明的属性仍走原有绑定
     */
    @JsonAnySetter
    public void configurationExtension(String name, Object value) {
        extensionProperties.put(name, value);
    }
}

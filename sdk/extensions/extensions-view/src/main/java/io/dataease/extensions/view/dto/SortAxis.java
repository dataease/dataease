package io.dataease.extensions.view.dto;

import com.fasterxml.jackson.annotation.JsonAnyGetter;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnore;
import java.util.LinkedHashMap;
import java.util.Map;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;

@Data
public class SortAxis {
    @JsonSerialize(using = ToStringSerializer.class)
    private Long id;
    private String name;

    /**
     * 保存当前排序项中未声明为 Java 属性的 JSON 成员，避免转换后丢失插件扩展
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

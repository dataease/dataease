# semi_structured · ARRAY 至 STRUCT

> 在 StarRocks 3.5 按数组下标、MAP 键、JSON 路径或 STRUCT 字段取值时读。

### ARRAY

`ARRAY<element_type>`

数组包含同一类型的元素，下标从 1 开始。

示例 `SELECT ARRAY_LENGTH([10, 20])`

### JSON

`JSON`

保存结构化 JSON 值。PARSE_JSON 解析 VARCHAR 文本，JSON_STRING 将 JSON 值序列化为字符串。

示例 `SELECT PARSE_JSON('{"qty":3}')`

### MAP

`MAP<key_type,value_type>`

MAP 是一种复杂数据类型，用于存储无序的键值对 (key-value pair)，例如 `{a:1, b:2, c:3}`。Map 中的 Key 不能重复。一个 Map 最多支持 14 层嵌套。

### STRUCT

`STRUCT<field_name field_type, ...>`

结构体中每个字段有自己的名称和类型。通过表达式访问结构体对应字段。

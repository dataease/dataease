# semi structured · ARRAY | Semi Structured 至 VARIANT Workload Guide

> 在 Apache Doris 3.x 查询 semi structured 的参数、写法或返回值时读。

### ARRAY | Semi Structured

`ARRAY<T>`

保存有序、同类型的元素。数组整体的 NULL 与数组中的 NULL 元素有不同含义。

示例 `SELECT [10, 20]`

### JSON | Semi Structured

`json_column_name JSON`

`12 {"k1":"v31", "k2": 300} 13 [] 14 [123, 456]`

JSON 数据类型，用二进制格式高效存储 JSON 数据，通过 JSON 函数访问其内部字段。

### MAP | Semi Structured

`MAP<K, V>`

键和值分别有各自的类型。可用 MAP_KEYS 提取所有键。

示例 `SELECT MAP_KEYS(MAP('a', 1))`

### Overview | Sql Data Types

`CAST(expr AS type)`

数据类型包括数值、时间、字符串、半结构化和聚合状态。转换前确认目标精度与 NULL 语义。

### STRUCT | Semi Structured

STRUCT<field_name:field_type [COMMENT 'comment_string'], ... >

### VARIANT

VARIANT 类型用于存储半结构化 JSON 数据，可包含不同基础类型（整数、字符串、布尔等）以及一层数组与嵌套对象。写入时会自动基于 JSON Path 推断子列结构与类型，并对高频路径执行子列列式提取（Subcolumnization），使其以独立子列的形式参与分析，兼顾灵活性与性能。

### VARIANT Workload Guide

`v['key']`

按路径读取半结构化列中的子字段，参与数值计算前可显式转换目标类型。

# json query and processing functions · Arrow function 至 to_json

> 在 StarRocks 3.5 按 JSON 路径找值、区分缺键与 JSON null、提取标量或把对象展开为行时读。

### Arrow function

`json_object_expr -> json_path`

查询可以通过 `json_path` 表达式在 JSON 对象中定位的元素，并返回一个 JSON 值。箭头函数 `->` 比 json_query 函数更简洁且易于使用。

### cast

`cast(json_expr AS sql_data_type)`

`cast(sql_expr AS JSON)`

在 JSON 类型和 SQL 类型之间转换值。

### get_json_bool

`BOOLEAN get_json_bool(VARCHAR json_str, VARCHAR json_path)`

从 JSON 字符串中指定的 JSON 路径解析并获取布尔值。

### get_json_double

`DOUBLE get_json_double(VARCHAR json_str, VARCHAR json_path)`

此函数用于分析并从 JSON 字符串中指定路径获取浮点值。json_path 必须以 `$` 开头，并使用 `.` 作为路径分隔符。

### get_json_int

`BIGINT get_json_int(VARCHAR json_str, VARCHAR json_path)`

此函数用于分析并从 JSON 字符串中指定路径获取整数值。

### get_json_string,get_json_object

`VARCHAR get_json_string(VARCHAR json_str, VARCHAR json_path)`

从 JSON 字符串的指定路径获取 SQL 字符串。如果没有找到匹配的值，该函数返回 NULL。无效输入能否返回 NULL 取决于版本和异常处理设置。

### json_each

`json_each(json_object_expr)`

将 JSON 对象的最外层元素展开为一组包含在两列中的键值对，并返回一个由每个元素组成一行的表。

### json_exists

`json_exists(json_object_expr, json_path)`

路径存在返回 1，缺键返回 0，输入文档为 SQL NULL 返回 SQL NULL。对 `{"n":null}`，`JSON_EXISTS(doc,'$.n')` 为 1；对 `{}` 为 0。3.5.21 实测两者的 `JSON_QUERY(doc,'$.n') IS NULL` 均为真。要区分显式 JSON null 和缺键，请保留存在标记。

计算字段需要数值时，在单源数据集 SQL 中用 `CAST(JSON_QUERY(doc,'$.qty') AS INT)` 输出数值列，再在公式中引用。
JSON_EACH 属于生成多行的表函数。

### json_keys

`json_keys(json_doc[, path])`

返回 JSON 对象的顶级键作为 JSON 数组，或者如果指定了 `path`，则返回路径中的顶级键。

示例 `select json_keys('{}')`

### json_length

`json_length(json_doc[, path])`

返回 JSON 文档的长度。如果指定了路径，该函数返回路径所标识的值的长度。

示例 `select json_length('1')`

### json_query

`json_query(json_object_expr, json_path)`

查询可以通过 JSON 对象中的 `json_path` 表达式定位的元素值，并返回一个 JSON 值。

### json_string

`json_string(json_object_expr)`

将 JSON 对象转换为 JSON 字符串

示例 `select json_string('{"Name": "Alice"}')`

### to_json

`TO_JSON(map_or_struct)`

将 MAP 或 STRUCT 转为 JSON 类型。需要 VARCHAR 文本时，可以再用 JSON_STRING 序列化。

示例 `SELECT TO_JSON(MAP('qty', 3))`

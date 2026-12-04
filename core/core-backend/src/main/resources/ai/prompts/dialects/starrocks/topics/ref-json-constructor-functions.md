# json constructor functions · json_array 至 parse_json

> 在 StarRocks 3.5 从文本解析 JSON、用键值对构造对象或生成 JSON 数组时读。

### json_array

`json_array(value, ...)`

将参数依次组成 JSON 数组，SQL NULL 作为 JSON null 保留。例如 `JSON_ARRAY('A',NULL)` 得到 `["A",null]`。

### json_object

`json_object(key, value, ...)`

将一个或多个键值对转换为由这些键值对组成的 JSON 对象。键值对按字典顺序排序。

### parse_json

`parse_json(string_expr)`

将字符串转换为 JSON 值。

示例 `SELECT parse_json('1')`

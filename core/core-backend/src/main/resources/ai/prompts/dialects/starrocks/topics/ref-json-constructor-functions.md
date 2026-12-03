# json constructor functions · json_array 至 parse_json

> 在 StarRocks 3.5 查询 json constructor functions 的参数、写法或返回值时读。

### json_array

`json_array(value, ...)`

将 SQL 数组的每个元素转换为 JSON 值，并返回由这些 JSON 值组成的 JSON 数组。

### json_object

`json_object(key, value, ...)`

将一个或多个键值对转换为由这些键值对组成的 JSON 对象。键值对按字典顺序排序。

### parse_json

`parse_json(string_expr)`

将字符串转换为 JSON 值。

示例 `SELECT parse_json('1')`

# map functions · MAP | Map Functions 至 STR_TO_MAP

> 在 Apache Doris 3.x 查询 map functions 的参数、写法或返回值时读。

### MAP | Map Functions

`MAP( <key1> , <value1> [, <key2>,<value2> ... ])`

使用若干组键值对构造一个特定类型的 `Map<K, V>`

### MAP_CONTAINS_KEY

`MAP_CONTAINS_KEY(<map>, <key>)`

判断给定 `map` 中是否包含特定的键 `key`

示例 `select map_contains_key(map(null, 1, 2, null), null),map_contains_key(map(1, "100", 0.1, 2), 0.11)`

### MAP_CONTAINS_VALUE

`MAP_CONTAINS_VALUE(<map>, <value>)`

判断给定 `map` 中是否包含特定的值 `value`

示例 `select map_contains_value(map(null, 1, 2, null), null),map_contains_value(map(1, "100", 0.1, 2), 101)`

### MAP_KEYS

`MAP_KEYS(<map>)`

将给定 `map` 的键提取成一个对应类型的 `ARRAY`

示例 `select map_keys(map()),map_keys(map(1, "100", 0.1, 2))`

### MAP_SIZE

`MAP_SIZE(<map>)`

计算 Map 中元素的个数

示例 `select map_size(map()),map_size(map(1, "100", 0.1, 2))`

### MAP_VALUES

`MAP_VALUES(<map>)`

将给定 `map` 的值提取成一个对应类型的 `ARRAY`

示例 `select map_values(map()),map_values(map(1, "100", 0.1, 2))`

### STR_TO_MAP

`STR_TO_MAP(<str> [, <pair_delimiter> [, <key_value_delimiter>]])`

将字符串转换为 `Map<String, String>` 类型。

示例 `select str_to_map('a=1&b=2&c=3', '&', '=') as map1, str_to_map('x:10|y:20|z:30', '|', ':') as map2`

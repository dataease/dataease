# 注册表 Map · MAP_FROM_ARRAYS 至 str_to_map

> 在 ClickHouse 26.11 查 注册表 Map 的参数、写法或返回结果时读。

### MAP_FROM_ARRAYS

`MAP_FROM_ARRAYS(keys, values)`

等价名称 mapFromArrays。起始版本 23.3.0。参数类型 keys Array / Map；values Array / Map。返回 Map。

示例 `SELECT mapFromArrays(['a', 'b', 'c'], [1, 2, 3])`

### mapContains

`mapContains(map, key)`

等价名称 mapContainsKey。起始版本 21.2.0。参数类型 map Map(K, V)；key Any。返回 UInt8。

示例 `SELECT mapContainsKey(map('k1', 'v1', 'k2', 'v2'), 'k1')`

### mapContainsKeyValue

`mapContainsKeyValue(map, key, value)`

起始版本 26.9.0。参数类型 map Map(K, V)；key Any；value Any。返回 UInt8。

示例 `SELECT mapContainsKeyValue(map('k1', 'v1', 'k2', 'v2'), 'k1', 'v1')`

### mapEntries

`mapEntries(map)`

起始版本 26.10.0。参数类型 map Map(K, V)。返回 Array(Tuple(key K, value V))。

示例 `SELECT mapEntries(map('k1', 'v1', 'k2', 'v2'))`

### mapFromString

`mapFromString(data, [key_value_delimiter], [pair_delimiter], [quoting_character], [unexpected_quoting_character_strategy])`

等价名称 extractKeyValuePairs。起始版本 23.4.0。

### mapRemove

`mapRemove(map, key)`

起始版本 26.10.0。参数类型 map Map(K, V)；key Any。返回 Map(K, V)。

示例 `SELECT mapRemove(map('k1', 1, 'k2', 2), 'k1')`

### map_keys

`map_keys(map)`

等价名称 mapKeys。起始版本 21.2.0。参数类型 map Map(K, V)。返回 Array(T)。

示例 `SELECT mapKeys(map('k1', 'v1', 'k2', 'v2'))`

### map_values

`map_values(map)`

等价名称 mapValues。起始版本 21.2.0。参数类型 map Map(K, V)。返回 Array(T)。

示例 `SELECT mapValues(map('k1', 'v1', 'k2', 'v2'))`

### str_to_map

`str_to_map(data, [key_value_delimiter], [pair_delimiter], [quoting_character], [unexpected_quoting_character_strategy])`

等价名称 extractKeyValuePairs。起始版本 23.4.0。

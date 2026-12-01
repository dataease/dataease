# tuple-map-functions · extractKeyValuePairs 至 mapValues

> 在 ClickHouse 查 tuple-map-functions 的参数、写法或返回结果时读。

### extractKeyValuePairs

`extractKeyValuePairs(data, [key_value_delimiter], [pair_delimiter], [quoting_character])`

适用于 23.4.0 起。别名 str_to_map, mapFromString。* 以 Map(String, String) 形式返回提取出的键值对。

示例 `SELECT extractKeyValuePairs('name:neymar, age:31 team:psg,nationality:brazil') as kv`

### extractKeyValuePairsWithEscaping

`extractKeyValuePairsWithEscaping(input)`

适用于 23.4.0 起。**示例**

### map

`map(key1, value1[, key2, value2, ...])`

适用于 21.1.0 起。返回一个包含键值对的 Map。Map(Any, Any)

示例 `SELECT map('key1', number, 'key2', number * 2) FROM numbers(3)`

### mapAdd

`mapAdd(arg1[, arg2, ...])`

返回一个 Map 或元组，其中第一个数组包含已排序的键，第二个数组包含对应的值。Map(K, V) 或 Tuple(Array(T), Array(T))

示例 `SELECT mapAdd(map(1, 1), map(1, 1))`

### mapAll

`mapAll([func,] map)`

适用于 23.4.0 起。如果所有键值对都满足条件，则返回 1，否则返回 0。UInt8

示例 `SELECT mapAll((k, v) -> v = 1, map('k1', 1, 'k2', 2))`

### mapApply

`mapApply(func, map)`

适用于 22.3.0 起。返回一个新的 Map，通过对原始 Map 的每个元素应用 func 得到。Map(K, V)

示例 `SELECT mapApply((k, v) -> (k, v * 2), map('k1', 1, 'k2', 2))`

### mapConcat

`mapConcat(maps)`

返回一个 Map，其中包含作为参数传入的所有 Map 的合并结果。Map

示例 `SELECT mapConcat(map('k1', 'v1'), map('k2', 'v2'))`

### mapContainsKey

`mapContainsKey(map, key)`

适用于 21.2.0 起。别名 mapContains。如果 Map 中包含该键，则返回 1，否则返回 0。UInt8

示例 `SELECT mapContainsKey(map('k1', 'v1', 'k2', 'v2'), 'k1')`

### mapContainsKeyLike

`mapContainsKeyLike(map, pattern)`

适用于 23.4.0 起。如果 map 中包含与 pattern 匹配的键，则返回 1，否则返回 0。UInt8

示例 `SELECT mapContainsKeyLike(a, 'a%') FROM tab`

### mapContainsValue

`mapContainsValue(map, value)`

适用于 25.6.0 起。如果 map 中包含该值则返回 1，否则返回 0。UInt8

示例 `SELECT mapContainsValue(map('k1', 'v1', 'k2', 'v2'), 'v1')`

### mapContainsValueLike

`mapContainsValueLike(map, pattern)`

如果 map 中包含与 pattern 匹配的值，则返回 1，否则返回 0。UInt8

示例 `SELECT mapContainsValueLike(a, 'a%') FROM tab`

### mapExists

`mapExists([func,] map)`

适用于 23.4.0 起。如果至少有一个键值对满足条件，则返回 1，否则返回 0。UInt8

示例 `SELECT mapExists((k, v) -> v = 1, map('k1', 1, 'k2', 2))`

### mapExtractKeyLike

`mapExtractKeyLike(map, pattern)`

适用于 23.4.0 起。返回一个 map，其中包含键与指定模式匹配的元素。如果没有元素匹配该模式，则返回一个空 map。Map(K, V)

示例 `SELECT mapExtractKeyLike(a, 'a%') FROM tab`

### mapExtractValueLike

`mapExtractValueLike(map, pattern)`

适用于 25.5.0 起。返回一个 Map，其中仅包含值与指定模式匹配的元素。如果没有元素匹配该模式，则返回空 Map。Map(K, V)

示例 `SELECT mapExtractValueLike(a, 'a%') FROM tab`

### mapFilter

`mapFilter(func, map)`

返回一个 map，仅包含那些使 func 返回非 0 值的元素。Map(K, V)

示例 `SELECT mapFilter((k, v) -> v > 1, map('k1', 1, 'k2', 2))`

### mapFromArrays

`mapFromArrays(keys, values)`

适用于 23.3.0 起。别名 MAP_FROM_ARRAYS。返回一个 Map，其键和值由键数组和值数组/Map 构造而成。Map

示例 `SELECT mapFromArrays(['a', 'b', 'c'], [1, 2, 3])`

### mapKeys

`mapKeys(map)`

适用于 21.2.0 起。返回一个包含该 map 所有键的数组。Array(T)

示例 `SELECT mapKeys(map('k1', 'v1', 'k2', 'v2'))`

### mapPartialReverseSort

`mapPartialReverseSort([func,] limit, map)`

返回一个按降序部分排序后的 map。Map(K, V)

示例 `SELECT mapPartialReverseSort((k, v) -> v, 2, map('k1', 3, 'k2', 1, 'k3', 2))`

### mapPartialSort

`mapPartialSort([func,] limit, map)`

返回一个部分有序的 Map。Map(K, V)

示例 `SELECT mapPartialSort((k, v) -> v, 2, map('k1', 3, 'k2', 1, 'k3', 2))`

### mapPopulateSeries

`mapPopulateSeries(map[, max]) | mapPopulateSeries(keys, values[, max])`

适用于 20.10.0 起。返回一个 Map，或由两个数组组成的元组：第一个数组包含按排序后顺序排列的键，第二个数组包含对应键的值。Map(K, V) 或 Tuple(Array(UInt*), Array(Any))

示例 `SELECT mapPopulateSeries(map(1, 10, 5, 20), 6)`

### mapReverseSort

`mapReverseSort([func,] map)`

适用于 23.4.0 起。返回按降序排序后的 Map。Map(K, V)

示例 `SELECT mapReverseSort((k, v) -> v, map('k1', 3, 'k2', 1, 'k3', 2))`

### mapSort

`mapSort([func,] map)`

适用于 23.4.0 起。返回按升序排序的 Map。Map(K, V)

示例 `SELECT mapSort((k, v) -> v, map('k1', 3, 'k2', 1, 'k3', 2))`

### mapSubtract

`mapSubtract(arg1[, arg2, ...])`

返回一个 Map 或 Tuple，其中第一个数组包含排序后的键，第二个数组包含对应的值。Map(K, V) 或 Tuple(Array(T), Array(T))

示例 `SELECT mapSubtract(map(1, 1), map(1, 1))`

### mapUpdate

`mapUpdate(map1, map2)`

适用于 22.3.0 起。返回按 map2 中对应键的值更新后的 map1。Map(K, V)

示例 `SELECT mapUpdate(map('key1', 0, 'key3', 0), map('key1', 10, 'key2', 10))`

### mapValues

`mapValues(map)`

返回一个数组，包含该 Map 中的所有值。Array(T)

示例 `SELECT mapValues(map('k1', 'v1', 'k2', 'v2'))`

# map functions · cardinality 至 transform_values

> 在 StarRocks 3.5 按键读取 MAP 的值、判断缺键、列出键或合并映射时读。

### cardinality

`INT cardinality(any_map)`

计算 Map 中元素的个数，返回值类型是 INT。MAP 中保存的是键值对 (key-value pair)，比如 `{"a":1, "b":2}`。一个键值对算作一个元素，`{"a":1, "b":2}` 的元素个数为 2。

### distinct_map_keys

`distinct_map_keys(any_map)`

删除 Map 中重复的 Key。从语义上讲，Map 中的 Key 不可以重复，Value 可以重复。对于 Key 相同的键值对，该函数仅保留最后一个出现的键值对 (LAST WIN 原则)。比如，`SELECT distinct_map_keys(map{1:3,1:'4'});` 返回 `{1:"4"}`。

示例 `select distinct_map_keys(map{"a":1,"a":2})`

### element_at

`element_at(any_map, any_key)`

返回键对应的值。缺键和值为 SQL NULL 的键都可能返回 SQL NULL。
对非空 MAP，可用 `ARRAY_CONTAINS(MAP_KEYS(m),'qty')` 区分键是否存在。

示例 `select element_at(map{1:3,2:4},1)`

### map_apply

`MAP map_apply(lambda_func, any_map)`

返回 Map 中所有 Key 或 Value 进行 Lambda 函数运算后的 Map 值。

### map_concat

`ANY_MAP map_concat(any_map0, any_map1...)`

将多个 Map 合并成一个 Map。如果多个 Map 中都存在 Key 值相同的键值对，该函数仅保留最后一个出现的键值对（LAST WIN 原则）。比如，`SELECT map_concat(map{1:3},map{1:'4'});` 返回 `{1:"4"}`。

示例 `SELECT map_concat(map('a',1, 'b',2), map('c',3))`

### map_filter

`MAP map_filter(any_map, array<boolean>)`

`MAP map_filter(lambda_func, any_map)`

Returns a map whose data type is the same as any_map.

### map_from_arrays

`MAP map_from_arrays(ARRAY keys, ARRAY values)`

将两个 ARRAY 数组作为 Key 和 Value 组合成一个 MAP 对象。

示例 `select map_from_arrays([1, 2], ['Star', 'Rocks'])`

### map_keys

`map_keys(any_map)`

返回 Map 中所有 key 组成的数组。MAP 里保存的是键值对 (key-value pair)，比如 `{"a":1, "b":2}`。

### map_size

`INT map_size(any_map)`

计算 Map 中元素的个数。MAP 里保存的是键值对 (key-value pair)，比如 `{"a":1, "b":2}`。一个键值对算作一个元素，比如 `{"a":1, "b":2}` 的元素个数为 2。

### map_values

`map_values(any_map)`

返回 Map 中所有 Value 组成的数组。MAP 里保存的是键值对 (key-value pair)，比如 `{"a":1, "b":2}`。

### transform_keys

`MAP transform_keys(lambda_func, any_map)`

`MAP transform_keys(any_map, lambda_func)`

Transforms keys in a map using a Lambda expression and produces a new key for each entry in the map.

### transform_values

`MAP transform_values(lambda_func, any_map)`

`MAP transform_values(any_map, lambda_func)`

Transforms values in a map using a Lambda expression and produces a new value for each entry in the map.

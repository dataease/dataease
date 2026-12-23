# hll functions · HLL_CARDINALITY 至 HLL_TO_BASE64

> 在 Apache Doris 3.x 查询 hll functions 的参数、写法或返回值时读。

### HLL_CARDINALITY

`HLL_CARDINALITY(<hll>)`

`HLL_CARDINALITY` 用于计算 HLL（HyperLogLog）类型值的基数。HLL 是一种近似计数的算法，适用于大规模数据集的基数估算。

### HLL_EMPTY

`HLL_EMPTY()`

`HLL_EMPTY` 用于返回一个 HLL（HyperLogLog）类型的空值，表示一个没有任何元素的数据集合。

示例 `select hll_cardinality(hll_empty())`

### HLL_FROM_BASE64

`HLL_FROM_BASE64(<input>)`

将一个 base64 编码的字符串（通常由 `HLL_TO_BASE64` 函数生成）转换为 HLL 类型。如果输入字符串不合法或为 NULL，则返回 NULL。

### HLL_HASH

`HLL_HASH(<value>)`

将一个值转换为 HLL（HyperLogLog）类型。该函数通常用于数据加载时，将普通类型的值转换为 HLL 类型，常用于处理大数据集的去重和计数操作。

示例 `SELECT HLL_CARDINALITY(HLL_HASH('abc'))`

### HLL_TO_BASE64

`HLL_TO_BASE64(<hll_input>)`

将一个 HLL 类型转换为一个 base64 编码的字符串。如果输入为 NULL，则返回 NULL。

示例 `select hll_to_base64(NULL)`

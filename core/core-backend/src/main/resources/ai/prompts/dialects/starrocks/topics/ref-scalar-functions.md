# scalar functions · hll_cardinality 至 hll_hash

> 在 StarRocks 3.5 查询 scalar functions 的参数、写法或返回值时读。

### hll_cardinality

`HLL_CARDINALITY(hll)`

用于计算 HLL 类型值的基数。

### hll_empty

`HLL_EMPTY()`

生成空 HLL 列，用于 INSERT 或导入数据时补充默认值。

### hll_hash

`HLL_HASH(column_name)`

将一个数值转换为 HLL 类型。通常用于导入中，将源数据中的数值映射到 StarRocks 表中的 HLL 列类型。

示例 `select hll_cardinality(hll_hash("a"))`

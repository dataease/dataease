# scalar functions · hll_cardinality 至 hll_hash

> 在 StarRocks 3.5 用 HLL 估算不同用户数、构造近似去重状态或读取估算基数时读。

### hll_cardinality

`HLL_CARDINALITY(hll)`

从一个 HLL 状态读取不同值个数的估计值，返回 BIGINT。若每行保存一个状态，先按业务分组合并，再取基数：`HLL_CARDINALITY(HLL_UNION(hll_col))`。直接相加各行的估计会重复计算重合用户。

### hll_empty

`HLL_EMPTY()`

生成空 HLL 列，用于 INSERT 或导入数据时补充默认值。

### hll_hash

`HLL_HASH(column_name)`

将输入值哈希为 HLL 状态。例如以 `HLL_HASH(CAST(user_id AS VARCHAR))` 逐行构造用户状态。3.5.21 上
`HLL_CARDINALITY(HLL_EMPTY())` 与 `HLL_CARDINALITY(HLL_HASH(NULL))` 均为 0。

示例 `SELECT HLL_CARDINALITY(HLL_HASH('a'))`

# aggregate · AGG_STATE 至 QUANTILE_STATE

> 在 Apache Doris 3.x 查询 aggregate 的参数、写法或返回值时读。

### AGG_STATE

`AGG_STATE<aggregate_function(argument_type)>`

存放聚合中间状态。结果合并使用同一签名的 _MERGE，保留合并后的状态使用 _UNION。

### BITMAP

`BITMAP`

存放非负整数集合的位图状态。BITMAP_COUNT 求一个位图的基数，BITMAP_UNION_COUNT 对组内位图求并集再计数。

示例 `SELECT BITMAP_COUNT(TO_BITMAP(7))`

### HLL (HyperLogLog)

HLL HLL 不能作为 key 列使用，支持在 Aggregate 模型、Duplicate 模型和 Unique 模型的表中使用。在 Aggregate 模型表中使用时，建表时配合的聚合类型为 HLL_UNION。 用户不需要指定长度和默认值。长度根据数据的聚合程度系统内控制。 并且 HLL 列只能通过配套的 hll_union_agg、hll_raw_agg、hll_cardinality、hll_hash 进行查询或使用。

### QUANTILE_STATE

`QUANTILE_STATE`

存放分位数近似计算的中间状态。QUANTILE_UNION 合并状态，QUANTILE_PERCENT 提取指定分位数。

# other data types · BITMAP 至 HLL (HyperLogLog)

> 在 StarRocks 3.5 查询 other data types 的参数、写法或返回值时读。

### BITMAP

`BITMAP`

存放位图状态，使用 BITMAP_COUNT 读取基数，BITMAP_UNION_COUNT 聚合多个状态后计数。

示例 `SELECT BITMAP_COUNT(TO_BITMAP(7))`

### HLL (HyperLogLog)

HLL 保存近似去重状态。`HLL_HASH(value)` 将值转为 HLL，`HLL_UNION(hll)` 按组将多个状态合为一个，`HLL_CARDINALITY(hll)` 返回估计的不同值个数。

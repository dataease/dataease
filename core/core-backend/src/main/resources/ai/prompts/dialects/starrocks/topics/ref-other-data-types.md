# other data types · BITMAP 至 HLL (HyperLogLog)

> 在 StarRocks 3.5 查询 other data types 的参数、写法或返回值时读。

### BITMAP

`BITMAP`

存放位图状态，使用 BITMAP_COUNT 读取基数，BITMAP_UNION_COUNT 聚合多个状态后计数。

示例 `SELECT BITMAP_COUNT(TO_BITMAP(7))`

### HLL (HyperLogLog)

HyperLogLog 类型，用于近似去重。详细的使用方法请参考 使用 HyperLogLog 实现近似去重。

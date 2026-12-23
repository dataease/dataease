# StarRocks 3.5 的BITMAP_UNION_COUNT

> 对已有位图做精确去重、计算去重人数或区分 BITMAP_UNION_COUNT 与 HLL 估算时读。

`BITMAP_UNION_COUNT(user_bitmap)`

按组对已有 BITMAP 取并集，再返回不同位图元素的个数。整数 ID 采用一一对应的位图编码时，这个计数是精确的；若先哈希业务键，哈希冲突可能合并不同键。
整数 10、10、25 经 TO_BITMAP 转换后，BITMAP_UNION_COUNT 得 2。
HLL_UNION_AGG 的输入是 HLL 状态，返回估算基数。两种聚合都在原生 SQL 中使用。

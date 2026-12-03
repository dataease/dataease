# StarRocks 3.5 的BITMAP_UNION_COUNT

> 查询 BITMAP_UNION_COUNT 的用途、参数或结果差异时读。

`BITMAP_UNION_COUNT(user_bitmap)`

按组对已有 BITMAP 取并集再计数。求近似基数时使用对应的 HLL 聚合，避免把 HLL 状态或普通整数传作 BITMAP。

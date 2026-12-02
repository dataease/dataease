# Apache Doris 3.x 的BITMAP_UNION_COUNT

> 查询 BITMAP_UNION_COUNT 的用途、参数或结果差异时读。

`BITMAP_UNION_COUNT(user_bitmap)`

在每组内求 BITMAP 并集的基数，重复用户只计一次。普通整型列可用 COUNT(DISTINCT user_id)，BITMAP 状态列需使用位图函数。

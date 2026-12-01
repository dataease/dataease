# GaussDB HLL 聚合

> 估算独立访客数量，按组汇总已哈希的键时读。

### hll_add_agg

- `hll_add_agg(hll_hashval)` → hll。先把同一业务键用同一哈希算法编码，再按分组聚合。log2m 取 10–16。估计人数使用 `hll_cardinality(hll_add_agg(hll_hash_text(visitor_id)))`，其中 visitor_id 为 text。
- `hll_add_agg(hll_hashval, int32 log2m)` → hll。先把同一业务键用同一哈希算法编码，再按分组聚合。log2m 取 10–16。估计人数使用 `hll_cardinality(hll_add_agg(hll_hash_text(visitor_id)))`，其中 visitor_id 为 text。
- `hll_add_agg(hll_hashval, int32 log2m, int32 log2explicit)` → hll。先把同一业务键用同一哈希算法编码，再按分组聚合。log2m 取 10–16。估计人数使用 `hll_cardinality(hll_add_agg(hll_hash_text(visitor_id)))`，其中 visitor_id 为 text。
- `hll_add_agg(hll_hashval, int32 log2m, int32 log2explicit, int64 log2sparse)` → hll。先把同一业务键用同一哈希算法编码，再按分组聚合。log2m 取 10–16。估计人数使用 `hll_cardinality(hll_add_agg(hll_hash_text(visitor_id)))`，其中 visitor_id 为 text。
- `hll_add_agg(hll_hashval, int32 log2m, int32 log2explicit, int64 log2sparse, int32 duplicatecheck)` → hll。先把同一业务键用同一哈希算法编码，再按分组聚合。log2m 取 10–16。估计人数使用 `hll_cardinality(hll_add_agg(hll_hash_text(visitor_id)))`，其中 visitor_id 为 text。

### hll_union_agg

- `hll_union_agg(hll)` → hll。聚合已经构造的 HLL 列，再对结果取基数。例如 `hll_cardinality(hll_union_agg(day_hll))`。

[华为云 GaussDB 集中式 V2.0-8.x · 聚合函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2036.html)

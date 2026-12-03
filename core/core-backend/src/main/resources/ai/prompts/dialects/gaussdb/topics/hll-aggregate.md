# GaussDB HLL 聚合

> 估算独立访客、跨日合并去重人数，或区分精确计数与 HLL 估计时读。

有原始编号并需要准确人数时用 `COUNT(DISTINCT visitor_id)`，只计不同的非 NULL 值。需要可合并概要时才使用 HLL。
先核对目标库的 HLL 类型与函数，并约定键类型、哈希种子和精度参数。HLL 属于原生 SQL，计算字段助手不能把这些函数直接作为字段公式。

### hll_add_agg

`hll_add_agg(hll_hashval)` 按组汇成一个 hll。文本键例如 `hll_cardinality(hll_add_agg(hll_hash_text(visitor_id)))`。定义访客口径时应先明确空编号的处理，例如在构建概要的查询中使用 `WHERE visitor_id IS NOT NULL`。零行、含行而键全为 NULL、显式的 hll_empty() 是三种不同输入，按目标版本分别核对基数和 NULL。

集中式开发指南还列出四个带参数的重载。显式 log2m 为 10 至 16，传 -1 或 NULL 表示使用默认值。

- `hll_add_agg(hll_hashval, int32 log2m)`
- `hll_add_agg(hll_hashval, int32 log2m, int32 log2explicit)`
- `hll_add_agg(hll_hashval, int32 log2m, int32 log2explicit, int64 log2sparse)`
- 五参数重载

  ```sql
  hll_add_agg(hll_hashval, int32 log2m, int32 log2explicit,
              int64 log2sparse, int32 duplicatecheck)
  ```

### hll_union_agg

`hll_union_agg(hll)` 合并各组已经构造的概要，结果仍为 hll。
若甲日访客为 1、2，乙日访客为 2，应先用 `hll_union_agg(day_hll)` 合并，再用 `hll_cardinality` 估计跨日人数。
直接相加每天的人数会重复计算访客 2。小集合样本恰好得到 2，不能据此保证大集合的估值精确。

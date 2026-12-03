# GaussDB HLL 基数

> 按周或跨日估算近似去重人数、合并概要或初始化空 HLL 时读。

从原始编号求精确值，使用 PostgreSQL 写法 `COUNT(DISTINCT visitor_id)`。
只有明确需要估计值或可合并的 HLL 概要时才用本产品的 HLL 类型和函数。已有概要必须核对业务键、哈希种子和概要参数。

若已有按周汇总的概要 `week_hll`，可用 `hll_cardinality(week_hll)` 读取近似独立访客数。

### hll_add

- `hll_add(hll, hll_hashval)` → hll。

### hll_add_rev

- `hll_add_rev(hll_hashval, hll)` → hll。

### hll_cardinality

- `hll_cardinality(hll)` 估算集合的不同元素数。先合并多天的概要再估算，可避免把跨天访客重复相加。
  集中式 V2.0-8.x 的功能函数页标 int，聚合示例中出现小数，按目标版本核对结果类型并保留估计精度。

### hll_empty

- `hll_empty()` → hll。用选定的精度生成空概要，合并时保持各来源参数一致。
- `hll_empty(int32 log2m)` → hll。用选定的精度生成空概要，合并时保持各来源参数一致。
- `hll_empty(int32 log2m, int32 log2explicit)` → hll。用选定的精度生成空概要，合并时保持各来源参数一致。
- `hll_empty(int32 log2m, int32 log2explicit, int64 log2sparse)` → hll。用选定的精度生成空概要，合并时保持各来源参数一致。
- `hll_empty(int32 log2m, int32 log2explicit, int64 log2sparse, int32 duplicatecheck)` → hll。用选定的精度生成空概要，合并时保持各来源参数一致。

### hll_eq

- `hll_eq(hll, hll)` → bool。

### hll_ne

- `hll_ne(hll, hll)` → bool。

### hll_union

- `hll_union(hll, hll)` → hll。

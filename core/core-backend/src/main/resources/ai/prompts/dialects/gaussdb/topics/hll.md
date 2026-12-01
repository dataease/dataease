# GaussDB HLL 基数

> 计算近似去重值、合并分组概要、初始化 HLL时读。

若已有按周汇总的概要 `week_hll`，可用 `hll_cardinality(week_hll)` 读取近似独立访客数。

### hll_add

- `hll_add(hll, hll_hashval)` → hll。

### hll_add_rev

- `hll_add_rev(hll_hashval, hll)` → hll。

### hll_cardinality

- `hll_cardinality(hll)` → int。估算集合的不同元素数；合并多天的概要后再估算可避免把跨天访客重复相加。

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

[华为云 GaussDB 集中式 V2.0-8.x · 功能函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2035.html)

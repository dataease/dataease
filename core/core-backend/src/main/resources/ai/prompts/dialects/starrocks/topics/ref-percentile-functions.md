# percentile functions · percentile_approx_raw 至 percentile_union

> 在 StarRocks 3.5 按组求近似分位数、P95 或 P99，或从已存的 PERCENTILE 状态提取百分位数时读。

### percentile_approx_raw

`DOUBLE PERCENTILE_APPROX_RAW(state, p)`

从 PERCENTILE 状态读取近似分位数，p 为 0 至 1 的比例。
对于原始数值列，可直接用分组聚合 `PERCENTILE_APPROX(value, p)`。
需要精确结果时，按业务口径选择连续插值 PERCENTILE_CONT 或取样本值的 PERCENTILE_DISC。
计算字段需要该结果时，可先在数据集原生 SQL 中按目标粒度合并状态并计算分位数，再绑定结果列。

### percentile_empty

`PERCENTILE_EMPTY()`

构造空 PERCENTILE 状态。3.5.21 对空状态取 0.5 分位数得到 NaN，业务端应单独处理没有有效样本的组。

### percentile_hash

`PERCENTILE_HASH(x)`

将 `double` 类型数值构造成 `percentile` 类型数值。

示例 `select percentile_approx_raw(percentile_hash(234.234), 0.99)`

### percentile_union

`PERCENTILE_UNION(state)`

将一组 PERCENTILE 状态合并，结果仍可用于后续聚合。以下原生查询先为每个数值构造状态，再取该组的近似中位数，样本结果为 15。

~~~sql
SELECT PERCENTILE_APPROX_RAW(PERCENTILE_UNION(PERCENTILE_HASH(v)), 0.5)
FROM (SELECT 10 AS v UNION ALL SELECT 20) samples
~~~

# 分组、聚合过滤与有序集合

> 计算小计、总计、百分位、条件聚合、聚合排序或 GROUPING 掩码时读。

GROUP BY 形成分组，WHERE 在分组前过滤，HAVING 在分组后过滤。SELECT 中的非聚合列应属于分组键，或满足 PostgreSQL 可识别的函数依赖。ROLLUP(a,b) 产生 (a,b)、(a)、()。CUBE(a,b) 还产生 (b)。GROUPING SETS (...) 自行列举。GROUP BY DISTINCT 可去重重复的分组集合。GROUPING(a,b) 用位标志识别被汇总掉的列，最右参数占最低位。

```sql
SELECT region, grouping(region) AS total, sum(qty) FILTER (WHERE qty > 1) AS bulk
FROM (VALUES ('华东',2),('华东',1),('华南',4)) AS t(region,qty)
GROUP BY ROLLUP(region) ORDER BY total,region
```

地区小计为 2、4，总计为 6。count(*) 计行，count(x) 只计非空值。大多数普通聚合在零个输入时返回 NULL，count 为 0。需要有序聚合时用 `string_agg(x, ',' ORDER BY id)`。使用 DISTINCT 时，聚合内排序表达式须满足对应限制。`percentile_cont(0.5) WITHIN GROUP (ORDER BY x)` 可插值，percentile_disc 选真实输入值。普通聚合加 OVER 可成为窗口聚合。

PostgreSQL 17.12，2026-12-01 核对。[聚合表达式](https://www.postgresql.org/docs/17/sql-expressions.html) · [分组](https://www.postgresql.org/docs/17/queries-table-expressions.html)

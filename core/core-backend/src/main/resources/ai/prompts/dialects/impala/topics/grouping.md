# Impala 分组、小计与分组过滤

> 汇总明细、筛选分组、计算多级小计或区分汇总 NULL 与真实 NULL 时读。

`WHERE` 在分组前筛行，`GROUP BY` 定义结果粒度，`HAVING` 在聚合后筛分组。投影中的非聚合表达式应来自分组键。`COUNT(*)` 计行，`COUNT(x)` 只计非空。`SELECT region, SUM(amount) FROM orders WHERE amount > 0 GROUP BY region HAVING SUM(amount) >= 100`。

`GROUP BY ROLLUP(a,b)` 或 `GROUP BY a,b WITH ROLLUP` 产生 (a,b)、(a)、()。`CUBE(a,b)` 或 `a,b WITH CUBE` 还包含 (b)。`GROUP BY GROUPING SETS ((a,b),(a),())` 只指定需要的层级。使用 `GROUPING(key)` 区分聚合掉的键与真实的 NULL，`GROUPING_ID()` 返回当前分组集合的位掩码。传入分组键可限定掩码所对应的键与顺序。

```sql
SELECT region, GROUPING(region) AS subtotal, SUM(v) AS total
FROM (VALUES ('A' AS region, 10 AS v), ('B', 20)) AS t
GROUP BY ROLLUP(region)
ORDER BY subtotal, region
```

预期为 A / 0 / 10、B / 0 / 20、NULL / 1 / 30。

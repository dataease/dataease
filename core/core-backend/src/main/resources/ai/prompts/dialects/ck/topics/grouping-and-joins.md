# ClickHouse 分组、关联与结果粒度

> 左连接（LEFT JOIN）无匹配记 0、countIf 条件计数、多表关联、分组小计、CTE、集合运算或 HAVING 过滤时读。

适用的引擎表可用 PREWHERE 提前过滤。ANY JOIN 可限制匹配数，只有业务允许任选一个匹配项时才用。WITH 子句命名的子查询可能在引用处重复执行。GROUP BY、HAVING 和 LIMIT BY 的结果粒度各不同。

```sql
SELECT customer_id, sumIf(amount, paid=1) AS net FROM orders GROUP BY customer_id
```

## LEFT JOIN 后统计右表匹配行数

`join_use_nulls = 0` 时，未匹配的右表非 Nullable 列会填入类型默认值（如 0 或空字符串），`count(右表列)` 会把这行也计入。

无匹配记 0 时，先在右表按条件过滤，按关联键分组计算 `count() AS n`，再将汇总结果作为右表 r 做 LEFT JOIN，取 `coalesce(r.n, 0)`。

若计数条件能排除未匹配行的填充值，也可用 `LEFT ALL JOIN` 保留全部匹配行，按左表键分组后用 `countIf(条件)` 计数。

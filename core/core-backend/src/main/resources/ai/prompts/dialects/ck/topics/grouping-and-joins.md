# ClickHouse 分组、关联与结果粒度

> 多表关联、分组小计、CTE、集合运算或 HAVING 过滤时读。

适用的引擎表可用 PREWHERE 提前过滤。ANY JOIN 可限制匹配数，只有业务允许任选一个匹配项时才用。WITH 子句命名的子查询可能在引用处重复执行。GROUP BY、HAVING 和 LIMIT BY 的结果粒度各不同。

```sql
SELECT customer_id, sumIf(amount, paid=1) AS net FROM orders GROUP BY customer_id
```

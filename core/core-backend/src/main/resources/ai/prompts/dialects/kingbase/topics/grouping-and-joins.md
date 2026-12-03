# KingbaseES V8 分组、关联与结果粒度

> 多表关联、联表保留未匹配行、分组小计、复用 CTE、做集合运算或用 HAVING 过滤时读。

PostgreSQL 兼容模式可以使用 UNION ALL、INTERSECT、EXCEPT 组合兼容类型的结果集。LEFT JOIN 保留左表行；在 WHERE 中要求右表非空会改变结果。递归查询要给出终止条件与稳定的递归列类型。

```sql
WITH totals AS (SELECT customer_id, SUM(amount) AS total FROM orders GROUP BY customer_id) SELECT customer_id, total FROM totals WHERE total > 100
```

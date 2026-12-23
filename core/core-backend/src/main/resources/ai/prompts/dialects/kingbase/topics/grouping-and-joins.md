# KingbaseES V8 分组、关联与结果粒度

> 多表关联、联表保留未匹配行、分组小计、复用 CTE、做集合运算或用 HAVING 过滤时读。

以下给出 PostgreSQL 兼容语法下的查询。实际能力取决于 KingbaseES 版本和兼容模式。

{{shared:pg/joins}}

{{shared:pg/grouping}}

{{shared:pg/sets}}

{{shared:pg/recursive}}

用只读 CTE 命名中间结果。

```sql
WITH totals AS (SELECT customer_id, SUM(amount) AS total FROM orders GROUP BY customer_id) SELECT customer_id, total FROM totals WHERE total > 100
```

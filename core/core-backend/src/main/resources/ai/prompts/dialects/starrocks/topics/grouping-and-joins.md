# StarRocks 3.5 分组、关联与结果粒度

> 多表关联、分组小计、CTE、集合运算或 HAVING 过滤时读。

{{shared:mysql/sets}}

{{shared:mysql/left-join}}

ROLLUP、CUBE 与 GROUPING SETS 适用于多层小计。也可用 CTE 先按客户汇总，再筛选总额。

```sql
WITH totals AS (SELECT customer_id, SUM(amount) AS total FROM orders GROUP BY customer_id) SELECT customer_id, total FROM totals WHERE total > 100
```

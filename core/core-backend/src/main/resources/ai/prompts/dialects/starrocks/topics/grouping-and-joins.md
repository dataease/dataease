# StarRocks 3.5 分组、关联与结果粒度

> 多表关联、分组小计、CTE、集合运算或 HAVING 过滤时读。

UNION ALL 保留重复订单，UNION 去重。普通内连接只保留匹配行，LEFT JOIN 的右表谓词放在 ON 内可保留未成交客户。ROLLUP、CUBE 与 GROUPING SETS 适用于多层小计。

```sql
WITH totals AS (SELECT customer_id, SUM(amount) AS total FROM orders GROUP BY customer_id) SELECT customer_id, total FROM totals WHERE total > 100
```

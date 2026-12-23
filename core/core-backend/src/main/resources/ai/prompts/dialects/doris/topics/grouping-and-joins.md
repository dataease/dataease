# Apache Doris 3.x 分组、关联与结果粒度

> 多表关联、分组小计、CTE、集合运算或 HAVING 过滤时读。

UNION ALL 拼接同结构结果，UNION 去重。分组多个维度可用 GROUPING SETS 或 ROLLUP。每客户去重人数用 COUNT(DISTINCT user_id) 或按原列类型合并 BITMAP。JOIN 前先统一两边的数据粒度，防止对订单金额重复计数。

```sql
WITH totals AS (SELECT customer_id, SUM(amount) AS total FROM orders GROUP BY customer_id) SELECT c.customer_id, t.total FROM customers c LEFT JOIN totals t ON c.customer_id=t.customer_id
```

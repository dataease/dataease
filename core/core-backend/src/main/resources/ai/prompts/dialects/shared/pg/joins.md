INNER JOIN 只保留匹配行。LEFT / RIGHT / FULL [OUTER] JOIN 对未匹配的一侧补 NULL。CROSS JOIN 返回笛卡尔积，行数为两边行数之积。要保留没有当月订单的客户，把右表的日期条件放在 LEFT JOIN 的 ON 中。若在 WHERE 要求右表列非空，未匹配的客户会被滤掉。

```sql
WITH clients(id) AS (VALUES (1), (2)),
     orders(client_id, amount) AS (VALUES (1, 8), (1, 4))
SELECT c.id, COUNT(o.client_id) AS orders, COALESCE(SUM(o.amount), 0) AS total
FROM clients c LEFT JOIN orders o ON o.client_id = c.id
GROUP BY c.id ORDER BY c.id
```

输出 (1,2,12)、(2,0,0)。若改用 COUNT(*)，第二组保留的空匹配行也会计数。

INNER JOIN 只取匹配行。LEFT JOIN 保留左侧未匹配行，右侧列补 NULL。需要保留没有已付款订单的客户时，把右侧状态条件放在 ON 中。
放到 WHERE 会滤掉补空行。一个键若有多笔匹配，关联后会输出多行，求和前先核对粒度。

```sql
SELECT c.id, COUNT(o.id) AS paid_orders
FROM customers AS c LEFT JOIN orders AS o
  ON o.customer_id = c.id AND o.status = 'paid'
GROUP BY c.id HAVING COUNT(o.id) < 3
```

假设订单号非空，每个少于三笔已付款订单的客户返回一行，零笔时计 0。

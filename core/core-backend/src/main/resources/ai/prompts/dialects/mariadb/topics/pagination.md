# MariaDB 排序与分页

> 需要取第二页、按唯一键稳定排序、理解分页限制时读。

给定订单号 1、2、3、4，返回订单 3、4。order_id 必须构成唯一、稳定的顺序。

```sql
SELECT order_id, amount FROM orders
ORDER BY order_id LIMIT 2 OFFSET 2
```

SELECT 支持非递归和递归 WITH、UNION / INTERSECT / EXCEPT。递归列类型取决于锚点，增长的字符串要在锚点显式 CAST。

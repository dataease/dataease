# IBM Db2 LUW 11.5 排序与分页

> 需要取第二页、按唯一键稳定排序、理解分页限制时读。

给定订单号 1、2、3、4，返回订单 3、4。order_id 必须构成唯一、稳定的顺序。

```sql
SELECT order_id, amount FROM orders
ORDER BY order_id OFFSET 2 ROWS FETCH NEXT 2 ROWS ONLY
```

OFFSET 指定跳过行数，FETCH FIRST/NEXT n ROWS ONLY 限制返回数量。排序列包含空值时可显式指定 ASC/DESC 和 NULLS FIRST/LAST。多笔订单同一天时把不可重复的订单号放在最后。外层 ORDER BY 决定最后可见顺序。

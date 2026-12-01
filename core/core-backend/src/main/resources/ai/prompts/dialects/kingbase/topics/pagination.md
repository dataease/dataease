# KingbaseES V8 排序与分页

> 需要取第二页、按唯一键稳定排序、理解分页限制时读。

给定订单号 1、2、3、4，返回订单 3、4。order_id 必须构成唯一、稳定的顺序。

```sql
SELECT order_id, amount FROM orders
ORDER BY order_id LIMIT 2 OFFSET 2
```

采用 V8 PostgreSQL 兼容 SQL。非递归与递归 WITH、集合运算和窗口帧分别在分组与排序之后使用；Oracle 或 MySQL 模式的扩展函数按模式核对。

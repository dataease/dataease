# ClickHouse 排序与分页

> 需要取第二页、按唯一键稳定排序、理解分页限制时读。

给定订单号 1、2、3、4，返回订单 3、4。order_id 必须构成唯一、稳定的顺序。

```sql
SELECT order_id, amount FROM orders
ORDER BY order_id LIMIT 2 OFFSET 2
```

LIMIT n BY key 是每个键各取 n 行；全局第二页使用排序后的 LIMIT / OFFSET。聚合函数带 If 组合器时逐行判断条件。外连接的缺失值受 join_use_nulls 影响。

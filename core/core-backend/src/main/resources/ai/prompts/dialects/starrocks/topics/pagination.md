# StarRocks 3.5 排序与分页

> 需要取第二页、按唯一键稳定排序、理解分页限制时读。

给定订单号 1、2、3、4，返回订单 3、4。order_id 必须构成唯一、稳定的顺序。

```sql
SELECT order_id, amount FROM orders
ORDER BY order_id LIMIT 2 OFFSET 2
```

非递归 WITH、JOIN 与窗口可组合。ROW_NUMBER 对每个分区单独编号，指定唯一排序键。使用聚合模型时区分原始用户 ID、BITMAP 与 HLL 状态。

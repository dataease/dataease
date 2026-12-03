# Apache Doris 3.x 排序与分页

> 需要取第二页、按唯一键稳定排序、理解分页限制时读。

给定订单号 1、2、3、4，返回订单 3、4。order_id 必须构成唯一、稳定的顺序。

```sql
SELECT order_id, amount FROM orders
ORDER BY order_id LIMIT 2 OFFSET 2
```

CTE、JOIN、UNION ALL 和分析函数可组合。聚合模型表中的指标取决于字段的聚合类型；对已有 BITMAP 状态去重时合并集合后再计数。

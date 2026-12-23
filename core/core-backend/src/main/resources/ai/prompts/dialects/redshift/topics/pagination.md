# Amazon Redshift 排序与分页

> 需要取第二页、按唯一键稳定排序、理解分页限制时读。

给定订单号 1、2、3、4，返回订单 3、4。order_id 必须构成唯一、稳定的顺序。

```sql
SELECT order_id, amount FROM orders
ORDER BY order_id LIMIT 2 OFFSET 2
```

支持 WITH、UNION / INTERSECT / EXCEPT、窗口和 QUALIFY。累计窗口指定 ROWS 帧，并给并列键增加可重复的排序条件；已有分布键不能保证输出顺序。

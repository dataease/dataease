# Oracle Database 19c 排序与分页

> 需要取第二页、按唯一键稳定排序、理解分页限制时读。

给定订单号 1、2、3、4，返回订单 3、4。order_id 必须构成唯一、稳定的顺序。

```sql
SELECT order_id, amount FROM orders
ORDER BY order_id OFFSET 2 ROWS FETCH NEXT 2 ROWS ONLY
```

12c 起支持 OFFSET / FETCH。11g 需要先在内层排序，在外层按分析函数 ROW_NUMBER 过滤页码。MINUS 比较同结构结果集；CONNECT BY 用于层级遍历。

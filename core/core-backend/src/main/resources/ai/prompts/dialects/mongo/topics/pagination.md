# MongoDB Connector for BI 排序与分页

> 需要取第二页、按唯一键稳定排序、理解分页限制时读。

给定订单号 1、2、3、4，返回订单 3、4。order_id 必须构成唯一、稳定的顺序。

```sql
SELECT order_id, amount FROM orders
ORDER BY order_id LIMIT 2 OFFSET 2
```

此连接器经 MySQL 协议查询 mongosqld。查其映射的关系表，可用 WHERE、GROUP BY、HAVING、ORDER BY；连接、相关子查询以及下推范围取决于 BI Connector 版本。避免按原生 MongoDB 聚合管道或 MySQL 8 的窗口语法生成。

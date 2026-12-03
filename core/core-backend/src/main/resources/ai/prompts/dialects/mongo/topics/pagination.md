# MongoDB Connector for BI 排序与分页

> 按 mongosqld 映射行的唯一键用 LIMIT、OFFSET 取第二页，或核对数组展开后的分页粒度时读。

给定订单号 1、2、3、4，返回订单 3、4。order_id 必须构成唯一、稳定的顺序。

```sql
SELECT order_id, amount FROM orders
ORDER BY order_id LIMIT 2 OFFSET 2
```

`LIMIT n OFFSET k` 跳过 k 个映射行，最多返回 n 行。若一笔订单已展开多行，订单号可能重复。取订单页时先得到每笔订单一行的结果，取明细页时追加映射中能唯一定位明细的键。此连接器经 MySQL 协议查询 mongosqld，使用映射表上的 WHERE、GROUP BY、HAVING、ORDER BY。连接、相关子查询及下推取决于 BI Connector 的能力，版本未知时按已确认的映射和语法生成。2.2 清单未承诺 MySQL 8 窗口函数。此分页属于数据集 SQL。

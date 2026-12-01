# MongoDB Connector for BI 类型、字面量与空值

> 选择金额精度、转换数据类型、处理 NULL 或区分空字符串时读。

连接器把 BSON 映射为可查询的关系列。先查看该 SQL 连接暴露的表结构和实际列类型。NULL、缺失和数组展开由映射决定，不能从原始文档结构推断结果级别。需要数值时按已映射类型使用 CAST。

```sql
SELECT customer_id, COUNT(*) AS n, COUNT(amount) AS present FROM orders GROUP BY customer_id
```

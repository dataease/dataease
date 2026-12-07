# MongoDB Connector for BI 类型、字面量与空值

> 查看 BSON 关系映射，按嵌套字段或数组取值，或区分缺键、NULL 与空字符串时读。

mongosqld 把 BSON 映射为关系列。先查看连接器实际暴露的表、列和类型，按映射后的列读取嵌套字段，按数组映射后的行粒度统计。在关系列中看到 SQL NULL 时，仅凭该值无法还原原文档是缺键还是显式 null。mongosqld 2.14.28 拒绝 MySQL 的 `JSON_EXTRACT`。需要数值时按已映射类型使用 CAST，计算字段直接引用已暴露的字段。

```sql
SELECT customer_id, COUNT(*) AS n, COUNT(amount) AS present FROM orders GROUP BY customer_id
```

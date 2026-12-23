# MongoDB Connector for BI 分组、关联与结果粒度

> 按映射表联表、核对数组展开后的订单粒度、汇总金额或用 HAVING 筛组时读。

支持清单中的 JOIN、INNER JOIN、LEFT JOIN、RIGHT JOIN 与 USING 可组合映射表。先确认双方关联键的数据类型及唯一性。需要每组金额时直接 GROUP BY；当前选定的 BI Connector 2.2 支持清单未承诺 CTE、集合 EXCEPT 或窗口函数。

```sql
SELECT o.customer_id, SUM(o.amount) AS total FROM orders o GROUP BY o.customer_id HAVING SUM(o.amount) > 100
```

如果 orders 每笔订单一行，关联明细后同一笔订单可能出现多次，直接求和会重复累计订单金额。仅需每客户的订单金额时，在订单粒度先汇总。数据集 SQL 中处理关联和分组，计算字段基于已有数据集字段绑定和校验。

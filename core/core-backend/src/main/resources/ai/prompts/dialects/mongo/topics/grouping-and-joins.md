# MongoDB Connector for BI 分组、关联与结果粒度

> 多表关联、分组小计、CTE、集合运算或 HAVING 过滤时读。

支持清单中的 JOIN、INNER JOIN、LEFT JOIN、RIGHT JOIN 与 USING 可组合映射表。先确认双方关联键的数据类型及唯一性。需要每组金额时直接 GROUP BY；当前选定的 BI Connector 2.2 支持清单未承诺 CTE、集合 EXCEPT 或窗口函数。

```sql
SELECT o.customer_id, SUM(o.amount) AS total FROM orders o GROUP BY o.customer_id HAVING SUM(o.amount) > 100
```

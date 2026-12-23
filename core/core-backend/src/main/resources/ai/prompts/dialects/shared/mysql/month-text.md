在 SELECT 与 GROUP BY 同时使用年月表达式。下例对上述两个月返回文本 `2024-01`、`2025-01` 及各自的记录数。

```sql
SELECT {{month_bucket}} AS year_month_key, COUNT(*) AS n
FROM orders
GROUP BY {{month_bucket}}
```

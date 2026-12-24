按自然年月汇总时，在 SELECT 和 GROUP BY 使用同一个包含年份的月份表达式，避免合并不同年份的同一个月。

```sql
SELECT {{month_bucket}} AS month_bucket, SUM(amount) AS total
FROM table_name
GROUP BY {{month_bucket}}
```

# Impala 自然年月分组与月份数字

> 汇总自然年月、比较跨年一月、选月初或区分月份数字时读。

按自然月汇总，在 SELECT 和 GROUP BY 同时使用 `{{month_bucket}}`。DATE 输入返回 DATE。TIMESTAMP 输入返回 TIMESTAMP，时间部分归零。按月排序使用这个包含年份的结果。

```sql
SELECT TRUNC(d, 'MM') AS month_start, SUM(amount) AS total
FROM (VALUES (DATE '2024-01-15' AS d, 10 AS amount),
             (DATE '2025-01-02', 25)) AS sales
GROUP BY TRUNC(d, 'MM')
ORDER BY month_start
```

预期两行：2024-01-01 对应 10，2025-01-01 对应 25。`MONTH(date_column)` 只返回 1 至 12。单用月份数字分组，两年的一月将合并为 35。

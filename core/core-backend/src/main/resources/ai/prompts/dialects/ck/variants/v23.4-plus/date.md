# ClickHouse 23.4 起的年月和分钟格式

> 使用 formatDateTime 格式化分钟、输出月份名称、辨认 %M / %i 或按自然年月汇总时读。

使用 %i 表示两位分钟。默认设置下 %M 是完整的英文月份名。下例分别得到字符串 42 和 January。

```sql
SELECT formatDateTime(t, '%i', 'UTC') AS minute_text,
       formatDateTime(t, '%M', 'UTC') AS month_name
FROM (SELECT toDateTime('2025-01-02 09:42:00', 'UTC') AS t)
```

需要数字分钟可直接使用 `toMinute(date_column)`。按自然月分组时，在 SELECT 与 GROUP BY 同时使用 `{{month_bucket}}`。月份数字 `toMonth(date_column)` 单独使用会合并不同年份。

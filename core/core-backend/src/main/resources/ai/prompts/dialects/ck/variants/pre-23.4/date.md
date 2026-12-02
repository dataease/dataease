# ClickHouse 23.4 以前的年月和分钟格式

> 使用 formatDateTime 格式化分钟、辨认 %M 或按自然年月汇总时读。

在这个版本范围的默认设置下，%M 输出两位分钟。下例第一列是字符串 42，第二列是字符串 07。个位分钟已经带前导零。

```sql
SELECT formatDateTime(toDateTime('2025-01-02 09:42:00', 'UTC'), '%M', 'UTC') AS minute_42,
       formatDateTime(toDateTime('2025-01-02 09:07:00', 'UTC'), '%M', 'UTC') AS minute_07
```

需要稳定的数字分钟可直接使用 `toMinute(date_column)`。按自然月分组时，在 SELECT 与 GROUP BY 同时使用 `{{month_bucket}}`。提取月份数字用 `toMonth(date_column)`；仅按该数字汇总会合并不同年份。

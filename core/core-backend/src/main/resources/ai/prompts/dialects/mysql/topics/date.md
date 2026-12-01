# 自然年月与月份数字

> 分组自然年月、提取月份数字、转换秒或毫秒时间戳时读。

按自然年月汇总日期或日期时间列时，用 `{{month_bucket}}` 返回包含年份的月份文本，例如 2024-01、2025-01。按此值分组时，
不同年份的一月各自成组。

取月份数字时，用 `MONTH(date_column)`，返回 1 至 12。不同年份的一月都返回 1。

Unix 时间戳转换为日期时间时，秒用 `FROM_UNIXTIME(timestamp_column)`，
毫秒用 `FROM_UNIXTIME(timestamp_column / 1000)`。单位未知时先确认单位。

MySQL 8.0.46 · 2026-12-01。
[日期与时间函数](https://dev.mysql.com/doc/refman/8.0/en/date-and-time-functions.html)

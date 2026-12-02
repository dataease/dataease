# ClickHouse 自然年月与月份数字

> 按年月汇总、提取月份、用 formatDateTime 格式化分钟或区分 %M 在各版本的含义时读。

按自然月分组时，在 SELECT 与 GROUP BY 同时使用 `{{month_bucket}}`，返回月初日期值，精确返回类型受输入和设置影响。2024 年 1 月和 2025 年 1 月分为两组。

原生 SQL 的 `toMonth(date_column)` 对这两行均返回 1，取值范围 1 至 12。仅用该数字分组会合并不同年份。

版本未知时，可用 `SELECT toMinute(toDateTime('2025-01-02 09:42:00', 'UTC'))` 取得数字 42。formatDateTime 的 %M 在 23.4 以前默认表示分钟，23.4 起默认表示英文月份名；23.4 起格式化两位分钟使用 %i。

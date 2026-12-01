# GaussDB 日期时间函数（to_days 至 yearweek）

> 提取月份、日期间隔、交易时间或会话时区时读。

### to_days

- `to_days(datetime_expr)` → bigint。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。

### to_seconds

- `to_seconds(datetime_expr)` → bigint。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。

### transaction_timestamp

- `transaction_timestamp()` 关联设置 b_format_dev_version, b_format_version, sql_compatibility。

### trunc

- `trunc(timestamp)` → timestamp without time zone。
- `trunc(arg1, arg2)` → interval / timestamp with time zone / timestamp without time zone（依输入或兼容配置）。

### tz_offset

- `tz_offset('time_zone_name' | '(+/-)hh:mi' | SESSIONTIMEZONE | DBTIMEZONE)` → text。关联设置 a_format_dev_version, a_format_version。

### unix_timestamp

- `unix_timestamp([date])` → numeric。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。

### utc_date

- `utc_date()` → date。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。返回基于 UTC 的日期、时间或时间戳。

### utc_time

- `utc_time()` → time without time zone。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。返回基于 UTC 的日期、时间或时间戳。

### utc_timestamp

- `utc_timestamp()` → timestamp without time zone。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。返回基于 UTC 的日期、时间或时间戳。

### week

- `week(date[, mode])` → bigint。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。周年边界可能落在相邻日历年，明确周起点与周编号规则。

### weekday

- `weekday(datetime_expr)` → bigint。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。返回星期编号，周首及编号起点因函数不同而异。

### weekofyear

- `weekofyear(date)` → bigint。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。周年边界可能落在相邻日历年，明确周起点与周编号规则。

### year

- `year(datetime_expr)` → int。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。从日期或时间取对应分量，月份和季度均丢失年份。

### yearweek

- `yearweek(date[, mode])` → bigint。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。周年边界可能落在相邻日历年，明确周起点与周编号规则。

[华为云 GaussDB 集中式 V2.0-8.x · 时间/日期函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2016.html)

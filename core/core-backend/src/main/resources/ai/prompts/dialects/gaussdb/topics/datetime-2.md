# GaussDB 日期时间函数（day 至 now_b）

> 提取月份、日期间隔、交易时间或会话时区时读。

### day / dayofmonth

- `day(datetime_expr)/dayofmonth(datetime_expr)` → int。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。返回一个月中的日序。

### dayname

- `dayname(datetime_expr)` → text。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。

### dayofweek

- `dayofweek(datetime_expr)` → bigint。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。返回星期编号，周首及编号起点因函数不同而异。

### dayofyear

- `dayofyear(datetime_expr)` 适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。取一年内的日序。

### dbtimezone

- `dbtimezone` → text。读取数据库时区。手册要求 `a_format_version=10c` 且 `a_format_dev_version=s2`。

### extract

- `extract(unit FROM date)` 在 B 模式且 `b_format_version=5.7`、`b_format_dev_version=s1` 时返回 bigint；常规 `EXTRACT(field FROM source)` 返回 double precision。 例如 `EXTRACT(MONTH FROM TIMESTAMP '2025-02-24')` 得到 2。

### from_days

- `from_days(days)` → date。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。

### from_unixtime

- `from_unixtime(unix_timestamp[,format])` → text/datetime。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。

### get_format

- `get_format({DATE | TIME | DATETIME | TIMESTAMP}, {'EUR' | 'USA' | 'JIS' | 'ISO' | 'INTERNAL'})` → text。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。

### hour

- `hour(datetime_expr)` → bigint。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。从日期或时间取对应分量，月份和季度均丢失年份。

### isfinite

- `isfinite(date)` → Boolean。判断日期、时间戳或区间是否有限。
- `isfinite(timestamp)` → Boolean。判断日期、时间戳或区间是否有限。
- `isfinite(interval)` → Boolean。判断日期、时间戳或区间是否有限。

### justify_days

- `justify_days(interval)` → interval。规范化 interval 的天、时和月组成，保留结果为间隔值。

### justify_hours

- `justify_hours(interval)` → interval。规范化 interval 的天、时和月组成，保留结果为间隔值。

### justify_interval

- `justify_interval(interval)` → interval。规范化 interval 的天、时和月组成，保留结果为间隔值。

### last_day

- `last_day(d)` → timestamp。关联设置 b_format_dev_version, b_format_version, sql_compatibility。求日期所在月的最后一天。

### localtime

- `localtime` 关联设置 b_format_dev_version, b_format_version, sql_compatibility。
- `localtime([precision])` → timestamp without time zone。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。

### localtimestamp

- `localtimestamp` → timestamp。关联设置 a_format_date_timestamp, b_format_dev_version, b_format_version, sql_compatibility。
- `localtimestamp([precision])` → timestamp without time zone。关联设置 a_format_date_timestamp, a_format_dev_version, a_format_version, b_format_dev_version, b_format_version, sql_compatibility。

### makedate

- `makedate(year,dayofyear)` → date。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。

### maketime

- `maketime(hour, minute, second)` → time。适用条件涉及 B 5.7/s1。

### microsecond

- `microsecond(datetime_expr)` → bigint。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。从日期或时间取对应分量，月份和季度均丢失年份。

### minute

- `minute(datetime_expr)` → bigint。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。从日期或时间取对应分量，月份和季度均丢失年份。

### month

- `month(datetime_expr)` → int。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。从日期或时间取对应分量，月份和季度均丢失年份。

### monthname

- `monthname(datetime_expr)` → text。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。

### months_between

- `months_between(d1, d2)` → numeric。关联设置 a_format_dev_version, a_format_version。计算两日期相隔的月份，关注月末和不满一月的行为。

### new_time

- `new_time(date, timezone1, timezone2)` → timestamp。将来源时区的当地时间换算成目标时区的当地时间。
  要求 A 模式、`a_format_version=10c`、`a_format_dev_version=s2`。

### next_day

- `next_day(x,y)` → timestamp。关联设置 a_format_dev_version, a_format_version。

### now

- `now()` 关联设置 b_format_dev_version, b_format_version, sql_compatibility。
- `now(precision)` → timestamp without time zone。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。

### now_b

- `now_b(precision)` 适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。

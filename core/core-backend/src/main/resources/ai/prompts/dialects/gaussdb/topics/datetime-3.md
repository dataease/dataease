# GaussDB 日期时间函数（numtodsinterval 至 tintervalrel）

> 提取月份、日期间隔、交易时间或会话时区时读。

### numtodsinterval

- `numtodsinterval(num, interval_unit)` → interval。关联设置 a_format_dev_version, a_format_version。

### numtoyminterval

- `numtoyminterval(num, interval_unit)` → interval。关联设置 a_format_dev_version, a_format_version。

### period_add

- `period_add(period, month_number)` 适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。

### period_diff

- `period_diff(p1,p2)` 适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。

### pg_systimestamp

- `pg_systimestamp()` → timestamp with time zone。

### quarter

- `quarter(datetime_expr)` → bigint。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。从日期或时间取对应分量，月份和季度均丢失年份。

### round

- `round(arg1, arg2)` → timestamp without time zone。关联设置 a_format_dev_version, a_format_version。显式写出实参类型。日期重载按日期粒度处理；数值重载按精度处理。

### sec_to_time

- `sec_to_time(seconds)` → time without time zone。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。

### second

- `second(datetime_expr)` → bigint。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。从日期或时间取对应分量，月份和季度均丢失年份。

### sessiontimezone

- `sessiontimezone()` → text。关联设置 a_format_dev_version, a_format_version。读取数据库或当前会话的时区；报表跨时区前先核实作用域。

### smalldatetime_cmp

- `smalldatetime_cmp(smalldatetime, smalldatetime)` → integer。

### smalldatetime_eq

- `smalldatetime_eq(smalldatetime, smalldatetime)` → boolean。

### smalldatetime_ge

- `smalldatetime_ge(smalldatetime, smalldatetime)` → boolean。

### smalldatetime_gt

- `smalldatetime_gt(smalldatetime, smalldatetime)` → boolean。

### smalldatetime_hash

- `smalldatetime_hash(smalldatetime)` → integer。

### smalldatetime_larger

- `smalldatetime_larger(smalldatetime, smalldatetime)` → smalldatetime。

### smalldatetime_le

- `smalldatetime_le(smalldatetime, smalldatetime)` → boolean。

### smalldatetime_lt

- `smalldatetime_lt(smalldatetime, smalldatetime)` → boolean。

### smalldatetime_ne

- `smalldatetime_ne(smalldatetime, smalldatetime)` → boolean。

### smalldatetime_smaller

- `smalldatetime_smaller(smalldatetime, smalldatetime)` → smalldatetime。

### smalldatetime_to_abstime

- `smalldatetime_to_abstime(smalldatetime)` → abstime。

### smalldatetime_to_time

- `smalldatetime_to_time(smalldatetime)` → time without time zone。

### smalldatetime_to_timestamp

- `smalldatetime_to_timestamp(smalldatetime)` → timestamp without time zone。

### smalldatetime_to_timestamptz

- `smalldatetime_to_timestamptz(smalldatetime)` → timestamp with time zone。

### smalldatetime_to_varchar2

- `smalldatetime_to_varchar2(smalldatetime)` → character varying。关联设置 a_format_date_timestamp, b_format_dev_version, b_format_version, sql_compatibility。

### statement_timestamp

- `statement_timestamp()` → timestamp with time zone。

### str_to_date

- `str_to_date(str, format)` → text。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。

### subdate

- `subdate(expr, days)` 适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。从起始日期减去间隔。
- `subdate(expr,INTERVAL val unit)` 适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。从起始日期减去间隔。

### subtime

- `subtime(expr1,expr2)` 适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。

### sys_extract_utc

- `sys_extract_utc(timestamp| timestamptz)` → timestamp。关联设置 a_format_dev_version, a_format_version。

### sysdate

- `sysdate` → timestamp。
- `sysdate([precision])` → timestamp without time zone。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。

### systimestamp

- `systimestamp()` → timestamp with time zone。关联设置 sql_compatibility。
- `systimestamp(precision)` → timestamp with time zone。关联设置 sql_compatibility。

### time_format

- `time_format(time, format)` → text。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。用格式字符串把日期或时间转成文本，排序时保留原生时间值。

### time_to_sec

- `time_to_sec(datetime_expr)` → int。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。

### timediff

- `timediff(end_time, start_time)` → TIME WITHOUT TIMEZONE。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。

### timenow

- `timenow()` → abstime。

### timeofday

- `timeofday()` → text。

### timestamp_diff

- `timestamp_diff(text, timestamp, timestamp)` → bigint。

### timestampadd

- `timestampadd(unit,interval,datetime_expr)` → DATETIME、TEXT、TIME WITHOUT TIMEZONE。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。

### tinterval

- `tinterval(abstime, abstime)` → tinterval。

### tintervalend

- `tintervalend(tinterval)` → abstime。

### tintervalrel

- `tintervalrel(tinterval)` → reltime。

[华为云 GaussDB 集中式 V2.0-8.x · 时间/日期函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2016.html)

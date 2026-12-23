# 日期加减、日历间隔与时区换算

> 需要计算经过几个完整单位、估算月数、在闰日加减、跨时区显示时间或解释数值型持续时间时读。

d 为 DATE，ts 为 TIMESTAMP。Db2 中两个日期相减得到 YYYYMMDD 形式的十进制日期持续时间，例如跨月时不能把该值当作总天数。比较日历日期的日数使用 DAYS(end_date) - DAYS(start_date)。

### ADD_YEARS

`ADD_YEARS(ts, n)`。将起点移动 n 个年，负数向前；返回日期或时间戳。例如 `ADD_YEARS(ts,1)`。

### ADD_MONTHS

`ADD_MONTHS(ts, n)`。将起点移动 n 个月，负数向前；返回日期或时间戳。起始日为月末或新月份容纳不下该日时，取目标月末。例如 `ADD_MONTHS(ts,1)`。

### ADD_DAYS

`ADD_DAYS(ts, n)`。将起点移动 n 个天，负数向前；返回日期或时间戳。例如 `ADD_DAYS(ts,1)`。

### ADD_HOURS

`ADD_HOURS(ts, n)`。将起点移动 n 个小时，负数向前；返回时间戳。例如 `ADD_HOURS(ts,1)`。

### ADD_MINUTES

`ADD_MINUTES(ts, n)`。将起点移动 n 个分钟，负数向前；返回时间戳。例如 `ADD_MINUTES(ts,1)`。

### ADD_SECONDS

`ADD_SECONDS(ts, n)`。将起点移动 n 个秒，负数向前；返回时间戳，可加小数秒。例如 `ADD_SECONDS(ts,1)`。

### YEARS_BETWEEN

`YEARS_BETWEEN(end_ts, start_ts)`。返回两个时点之间完整的年数，交换两参数改变符号。例如 `YEARS_BETWEEN(end_ts,start_ts)`。

### WEEKS_BETWEEN

`WEEKS_BETWEEN(end_ts, start_ts)`。返回两个时点之间完整的周数，交换两参数改变符号。例如 `WEEKS_BETWEEN(end_ts,start_ts)`。

### DAYS_BETWEEN

`DAYS_BETWEEN(end_ts, start_ts)`。返回两个时点之间完整的天数，交换两参数改变符号。例如 `DAYS_BETWEEN(end_ts,start_ts)`。

### HOURS_BETWEEN

`HOURS_BETWEEN(end_ts, start_ts)`。返回两个时点之间完整的小时数，交换两参数改变符号。例如 `HOURS_BETWEEN(end_ts,start_ts)`。

### MINUTES_BETWEEN

`MINUTES_BETWEEN(end_ts, start_ts)`。返回两个时点之间完整的分钟数，交换两参数改变符号。例如 `MINUTES_BETWEEN(end_ts,start_ts)`。

### SECONDS_BETWEEN

`SECONDS_BETWEEN(end_ts, start_ts)`。返回两个时点之间完整的秒数，交换两参数改变符号。例如 `SECONDS_BETWEEN(end_ts,start_ts)`。

### DAYS

`DAYS(d)`。返回绝对日序号，两项相减得到日历日期差。例如 `DAYS(DATE('2024-03-01')) - DAYS(DATE('2024-02-28'))`。

### MONTHS_BETWEEN

`MONTHS_BETWEEN(end_ts, start_ts)`。估算月份差；同为月末或日期号相同时为整数，否则按 31 天折算小数。例如 `MONTHS_BETWEEN(DATE('2024-03-31'),DATE('2024-02-29'))`。

### YMD_BETWEEN

`YMD_BETWEEN(end_ts, start_ts)`。以十进制数字编码完整年、月和日之差。例如 `YMD_BETWEEN(end_ts,start_ts)`。

### AGE

`AGE(ts)`。当前时刻到 ts 的年、月、日差，以数字编码。例如 `AGE(start_ts)`。

### INTERVAL

`INTERVAL('duration')`。将常量解释为 DECIMAL 的日期、时间或时间戳持续时间。例如 `INTERVAL('4 years 2 months 3 days')`。

### TIMESTAMPDIFF

`TIMESTAMPDIFF(unit_code, CHAR(end_ts - start_ts))`。估算给定单位的数目，例如代码 16 表示天，假定一个月 30 天、一年 365 天，跨月天数应按具体需求取日历差。例如 `TIMESTAMPDIFF(8,CHAR(end_ts-start_ts))`。

### TIMEZONE

`TIMEZONE(ts, from_zone, to_zone)`。按源、目的时区换算，返回时间戳。例如 `TIMEZONE(ts,'UTC','America/New_York')`。

### FROM_UTC_TIMESTAMP

`FROM_UTC_TIMESTAMP(ts, zone)`。把 UTC 时点换成本地时区显示的 TIMESTAMP。例如 `FROM_UTC_TIMESTAMP(ts,'Asia/Shanghai')`。

### TO_UTC_TIMESTAMP

`TO_UTC_TIMESTAMP(ts, zone)`。把指定时区的本地时间转换成 UTC 的 TIMESTAMP。例如 `TO_UTC_TIMESTAMP(ts,'Asia/Shanghai')`。

### ROUND_TIMESTAMP

`ROUND_TIMESTAMP(ts [, fmt [, locale]])`。按模板就近舍入到指定日历单位。例如 `ROUND_TIMESTAMP(ts,'MONTH')`。

### TRUNC_TIMESTAMP

`TRUNC_TIMESTAMP(ts [, fmt [, locale]])`。按模板截去低于指定日历单位的部分。例如 `TRUNC_TIMESTAMP(ts,'MONTH')`。

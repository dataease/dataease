# date time functions · milliseconds_diff 至 timediff

> 在 StarRocks 3.5 查询 date time functions 的参数、写法或返回值时读。

### milliseconds_diff

`BIGINT milliseconds_diff(DATETIME expr1, DATETIME expr2)`

计算开始时间和结束时间相差多少毫秒 (milliseconds)。

示例 `select milliseconds_diff('2024-01-25 21:00:00.423','2024-01-25 21:00:00.123')`

### minute

`INT MINUTE(DATETIME|DATE date)`

获得日期中的分钟的信息，返回值范围为 0~59。

### minutes_add

`DATETIME minutes_add(DATETIME|DATE date, INT minutes)`

给指定的日期时间或日期增加指定的分钟数。

示例 `select minutes_add('2022-01-01 01:01:01', 2)`

### minutes_diff

`BIGINT minutes_diff(DATETIME expr1,DATETIME expr2)`

计算开始时间和结束时间相差多少分钟 (`expr1` − `expr2`)。

示例 `select minutes_diff('2010-11-30 23:59:59', '2010-11-30 20:58:59')`

### minutes_sub

`DATETIME minutes_sub(DATETIME|DATE date, INT minutes)`

从指定的日期时间或日期中减去指定的分钟数。

示例 `select minutes_sub('2022-01-01 01:03:01', 2)`

### month

`INT MONTH(DATETIME date)`

返回指定日期中的月份。

### monthname

`VARCHAR MONTHNAME(date)`

返回指定日期对应的月份。参数为 DATE 或 DATETIME 类型。

### months_add

`DATETIME months_add(DATETIME expr1, INT expr2)`

给日期添加指定的月数，精确到月。

示例 `select months_add('2019-08-01 13:21:03', 8)`

### months_diff

`BIGINT months_diff(DATETIME expr1,DATETIME expr2)`

计算开始时间和结束时间相差几个月（`expr1` - `expr2`），结果精确到月。

示例 `select months_diff('2010-11-30 23:59:59', '2010-1-1 23:59:59')`

### months_sub

`DATETIME months_sub(DATETIME expr1, INT expr2)`

从日期中减去指定的月数。

### next_day

`DATE next_day(DATETIME|DATE date_expr, VARCHAR dow)`

根据输入的日期值，返回它之后的那个星期几所对应的日期。比如 `next_day('2023-04-06', 'Monday')` 返回 '2023-04-06' 之后的那个星期一所对应的日期。

### now, current_timestamp, localtime, localtimestamp

`DATETIME NOW()`

`DATETIME NOW(INT p)`

获取当前的时间，以 DATETIME 类型返回。

### previous_day

`DATE previous_day(DATETIME|DATE date_expr, VARCHAR dow)`

根据输入的日期值，返回它之前的那个星期几所对应的日期。比如 `previous_day('2023-04-06', 'Monday')` 返回 '2023-04-06' 之前的那个星期一所对应的日期。

### quarter

`INT quarter(DATETIME|DATE date)`

返回给定的日期值对应的季度，范围 1~4。

示例 `SELECT QUARTER("2022-10-09 15:59:33")`

### quarters_add

`DATETIME quarters_add(DATETIME expr1, INT expr2)`

向日期添加指定的季度数。一个季度等于三个月。

示例 `select quarters_add('2019-08-01 13:21:03', 1)`

### quarters_sub

`DATETIME quarters_sub(DATETIME expr1, INT expr2)`

从日期中减去指定的季度数。一个季度等于三个月。

示例 `select quarters_sub('2022-02-28 15:04:05', 1)`

### second

`INT SECOND(DATETIME date)`

获得日期中的秒的信息，返回值范围 0~59。

### seconds_add

`DATETIME SECONDS_ADD(DATETIME expr1,INT expr2)`

向 `expr1` 添加指定的时间间隔，单位为秒。

示例 `select seconds_add('2010-11-30 23:50:50', 2)`

### seconds_diff

`BIGINT seconds_diff(DATETIME expr1,DATETIME expr2)`

计算开始时间和结束时间相差多少秒 (`expr1` − `expr2`)。

示例 `select seconds_diff('2010-11-30 23:59:59', '2010-11-30 20:59:59')`

### seconds_sub

`DATETIME seconds_sub(DATETIME|DATE date, INT seconds)`

给指定的日期时间或日期减去指定的秒数。

示例 `select seconds_sub('2022-01-01 01:01:01', 2)`

### str2date

`DATE str2date(VARCHAR str, VARCHAR format)`

按照 `format` 指定的格式将 `str` 转换为 DATE 类型的值。如果转换结果不对，返回 NULL。

示例 `select str2date('2010-11-30 23:59:59', '%Y-%m-%d %H:%i:%s')`

### str_to_date

`DATETIME STR_TO_DATE(VARCHAR str, VARCHAR format)`

按照 `format` 指定的格式将 `str` 转换为 DATETIME 类型的值。如果转换结果有误，则返回 NULL。该函数与 date_format 函数功能相反。

### str_to_jodatime

`DATETIME str_to_jodatime(VARCHAR str, VARCHAR format)`

将某一个 Joda 格式的字符串转换为指定的 Joda DateTime 格式（如 `yyyy-MM-dd HH:mm:ss`）的 DATETIME 值。

### time_format

`VARCHAR TIME_FORMAT(TIME time, VARCHAR format)`

按指定格式格式化 TIME 类型时间值。

示例 `SELECT TIME_FORMAT("19:30:10", "%h %i %s %p")`

### time_slice

`DATETIME time_slice(DATETIME dt, INTERVAL N type[, boundary])`

根据指定的时间粒度周期，将给定的时间转化为其所在的时间粒度周期的起始或结束时刻。

### time_to_sec

`BIGINT time_to_sec(TIME time)`

Converts a time value into the number of seconds. The formula used for the conversion is as follows: Returns a value of the BIGINT type. If the input is invalid, NULL is returned.

示例 `select time_to_sec('12:13:14')`

### timediff

`` TIME TIMEDIFF(DATETIME expr1, DATETIME expr2)` ``

返回两个 DATETIME 类型值之间的差值。

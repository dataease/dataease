# date time functions · add_months 至 microseconds_sub

> 在 StarRocks 3.5 查询 date time functions 的参数、写法或返回值时读。

### add_months

`ADD_MONTHS(date, months)`

按月移动日期；若目标月没有对应日号，则取该月最后一天。

示例 `SELECT ADD_MONTHS('2022-01-31', 1)`

### adddate,date_add

`ADDDATE(date, INTERVAL quantity unit)`

DATE_ADD 的同义写法，按单位增加日期或时间间隔，返回 DATETIME。

示例 `SELECT ADDDATE('2024-01-01', INTERVAL 1 DAY)`

### convert_tz

`DATETIME CONVERT_TZ(DATETIME|DATE dt, VARCHAR from_tz, VARCHAR to_tz)`

将给定的时间转化为另一个时区的时间。

### curdate,current_date

`DATE CURDATE()`

获取当前的日期，以 DATE 类型返回。

### current_timestamp

`DATETIME CURRENT_TIMESTAMP()`

`DATETIME CURRENT_TIMESTAMP(INT p)`

获取当前时间，以 DATETIME 类型返回。

### curtime,current_time

`TIME CURTIME()`

获取当前的时间，以 TIME 类型返回。

### date

`DATE date(DATETIME|DATE expr)`

从日期或时间日期表达式中截取日期部分。

示例 `SELECT DATE("2017-12-31 11:20:59")`

### date_add,adddate

`DATETIME DATE_ADD(DATETIME|DATE date,INTERVAL expr type)`

向日期添加指定的时间间隔。

### date_diff

`BIGINT DATE_DIFF(VARCHAR unit, DATETIME expr1, DATETIME expr2)`

根据指定的时间单位返回两个日期的差值。该函数按照 `unit` 指定的时间单位返回 `expr1 - expr2` 的差值。比如 `date_diff('second', '2010-11-30 23:59:59', '2010-11-30 20:58:59')` 以秒为单位返回这两个日期的差值。

### date_format

`VARCHAR DATE_FORMAT(DATETIME date, VARCHAR format)`

将日期类型按照 `format` 的类型转化为字符串。

### date_slice

`DATE date_slice(DATE dt, INTERVAL N type[, boundary])`

根据指定的时间粒度周期，将给定的时间转化到其所在的时间粒度周期的起始或结束时刻。

### date_sub,subdate

`DATETIME DATE_SUB(DATETIME|DATE date,INTERVAL expr type)`

从日期中减去指定的时间间隔。

### date_trunc

`DATETIME|DATE date_trunc(VARCHAR fmt, DATETIME|DATE datetime)`

根据指定的精度级别 `fmt`，将一个日期时间截断。

示例 `select date_trunc('microsecond', '2023-10-31 23:59:59.001002')`

### datediff

`INT DATEDIFF(DATETIME expr1,DATETIME expr2)`

计算两个日期的差值，结果精确到天。

### day

`INT DAY(DATETIME|DATE date)`

返回指定日期中的天信息。

### dayname

`VARCHAR DAYNAME(date)`

返回指定日期对应的星期名称。

### dayofmonth

`INT DAYOFMONTH(DATETIME date)`

获得日期中的天信息，返回值范围 1~31。

### dayofweek

`INT dayofweek(DATETIME date)`

返回指定日期的工作日索引值，即星期日为 1，星期一为 2，星期六为 7。

### dayofweek_iso

`DAYOFWEEK_ISO(date)`

返回 ISO 星期序号，周一为 1，周日为 7。

示例 `SELECT DAYOFWEEK_ISO('2023-01-01')`

### dayofyear

`INT DAYOFYEAR(DATETIME|DATE date)`

计算指定日期为对应年中的哪一天。

### days_add

`DATETIME days_add(DATETIME|DATE date, INT n)`

向日期时间或日期加上指定的天数。

示例 `select days_add('2023-10-31 23:59:59', 1)`

### days_diff

`BIGINT days_diff(DATETIME expr1,DATETIME expr2)`

Returns the day difference between two date expressions (expr1 − expr2), accurate to the day. Returns a BIGINT value.

示例 `select days_diff('2010-11-30 23:00:00', '2010-11-29 23:00:00')`

### days_sub

`DATETIME days_sub(DATETIME|DATE d, INT n)`

从给定日期或者日期时间中减去指定的天数，获得新的 DATETIME 结果。

示例 `SELECT DAYS_SUB('2022-12-20 12:00:00', 10)`

### from_days

`DATE FROM_DAYS(INT N)`

通过计算当前时间距离 `0000-01-01` 的天数计算出是哪一天。

### from_unixtime

`VARCHAR from_unixtime(BIGINT unix_timestamp[, VARCHAR string_format])`

将 UNIX 时间戳转化为对应的时间格式。返回的时间格式由 `string_format` 指定，默认为 `yyyy-MM-dd HH:mm:ss`，也支持 date_format 中的格式。

### hour

`INT HOUR(DATETIME|DATE date)`

获得指定日期中的小时信息。

### hours_add

`DATETIME hours_add(DATETIME|DATE date, INT hours)`

给指定的日期时间或日期增加指定的小时数。

示例 `select hours_add('2022-01-01 01:01:01', 2)`

### hours_diff

`BIGINT hours_diff(DATETIME expr1, DATETIME expr2)`

计算开始时间和结束时间相差多少个小时 (`expr1` − `expr2`)。

示例 `select hours_diff('2010-11-30 23:59:59', '2010-11-30 20:58:59')`

### hours_sub

`DATETIME hours_sub(DATETIME|DATE date, INT hours)`

从指定的日期时间中减少指定的小时数。

示例 `select hours_sub('2022-01-01 01:01:01', 1)`

### jodatime_format

`VARCHAR JODATIME_FORMAT(DATETIME | DATE date, VARCHAR format)`

将某一个日期转换成指定的 Joda DateTimeFormat 格式的字符串。

### last_day

`DATE last_day(DATETIME|DATE date_expr[, VARCHAR unit])`

根据指定的时间单位，返回输入的日期对应的最后一天。比如 `last_day('2023-05-10', 'month')` 返回 '2023-05-10' 所在月份的最后一天。

### makedate

`DATE makedate(INT year, INT dayOfYear)`

根据给定的年份和天数值，构造一个日期值。

示例 `select makedate(2023,0)`

### microseconds_add

`DATETIME microseconds_add(DATETIME expr1,INT expr2)`

向 `expr1` 添加指定的时间间隔，单位为微秒。

示例 `select microseconds_add('2010-11-30 23:50:50', 2)`

### microseconds_sub

`DATETIME microseconds_sub(DATETIME expr1,INT expr2)`

从 `expr1` 中减去指定的时间间隔，单位为微秒。

示例 `select microseconds_sub('2010-11-30 23:50:50', 2)`

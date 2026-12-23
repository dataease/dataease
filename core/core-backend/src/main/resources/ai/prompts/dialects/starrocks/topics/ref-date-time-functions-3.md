# date time functions · timestamp 至 yearweek

> 在 StarRocks 3.5 查询 date time functions 的参数、写法或返回值时读。

### timestamp

`DATETIME timestamp(DATETIME|DATE expr)`

将时间表达式 `expr` 转换为 DATETIME 值。

示例 `select timestamp("2019-05-27")`

### timestampadd

`DATETIME TIMESTAMPADD(unit, interval, DATETIME datetime_expr)`

将整数表达式间隔添加到日期或日期时间表达式 `datetime_expr` 中。

### timestampdiff

`BIGINT TIMESTAMPDIFF(unit,DATETIME datetime_expr1, DATETIME datetime_expr2)`

返回 `datetime_expr2` 和 `datetime_expr1` 的差值，其中 `datetime_expr1` 和`datetime_expr2` 是日期或日期时间表达式。

示例 `SELECT TIMESTAMPDIFF(MONTH,'2003-02-01','2003-05-01')`

### to_date

`DATE TO_DATE(DATETIME datetime)`

返回 DATETIME 类型值中的日期部分。

### to_days

`INT TO_DAYS(DATETIME date)`

返回指定日期距离 `0000-01-01` 的天数。

### to_iso8601

`VARCHAR TO_ISO8601(DATETIME | DATE date)`

将某一个日期转换为 ISO 8601 标准格式的字符串。

### to_tera_date

`DATE to_tera_date(VARCHAR str, VARCHAR format)`

根据指定的格式解析输入的时间日期字符串，并转换为日期。

示例 `select to_tera_date("1988/04/08","yyyy/mm/dd")`

### to_tera_timestamp

`DATETIME to_tera_timestamp(VARCHAR str, VARCHAR format)`

根据指定的格式解析输入的时间日期字符串，并转换为 DATETIME 类型的值。

示例 `select to_tera_timestamp("1988/04/08","yyyy/mm/dd")`

### unix_timestamp

`BIGINT UNIX_TIMESTAMP()`

`BIGINT UNIX_TIMESTAMP(DATETIME date)`

`BIGINT UNIX_TIMESTAMP(DATETIME date, STRING fmt)`

将 DATE 或 DATETIME 类型的值转化为 UNIX 时间戳。

### utc_time

`TIME UTC_TIME()`

Returns the current UTC time as a value in 'HH:MM:SS'.

### utc_timestamp

`DATETIME UTC_TIMESTAMP()`

返回当前 UTC 日期时间。

### week

`INT WEEK(DATETIME|DATE date, INT mode)`

计算指定日期属于一年中的第几周。该函数与 MySQL 中的 WEEK 函数语义相同。该函数从 2.3 版本开始支持。

示例 `SELECT WEEK('2007-01-01', 0)`

### week_iso

`INT WEEK_ISO(DATETIME date)`

根据 ISO 标准，计算某一个日期对应的是一年内的第几个周，并返回一个整数值，范围在 `1` 到 `53` 之间。

### weekofyear

`INT WEEKOFYEAR(DATETIME date)`

计算指定时间为一年中的第几周。

### weeks_add

`DATETIME weeks_add(DATETIME expr1, INT expr2)`

返回原始的日期加上指定周数后的日期。

示例 `select weeks_add('2022-12-20',2)`

### weeks_diff

`BIGINT weeks_diff(DATETIME expr1,DATETIME expr2)`

计算开始时间和结束时间相差几周（`expr1` - `expr2`），结果精确到周。

示例 `select weeks_diff('2010-11-30 23:59:59', '2010-1-1 23:59:59')`

### weeks_sub

`DATETIME weeks_sub(DATETIME expr1, INT expr2)`

返回原始的日期减去若干周后的日期。

示例 `select weeks_sub('2022-12-22',2)`

### year

`INT YEAR(DATETIME date)`

返回指定日期中的年份。

### years_add

`DATETIME YEARS_ADD(DATETIME expr1,INT expr2)`

向 `expr1` 添加指定的时间间隔，单位为年。

示例 `select years_add('2010-11-30 23:50:50', 2)`

### years_diff

`BIGINT years_diff(DATETIME expr1,DATETIME expr2)`

计算开始时间和结束时间相差几年 （`expr1` - `expr2`），结果精确到年。

示例 `select years_diff('2010-11-30 23:59:59', '2000-11-1 23:59:59')`

### years_sub

`DATETIME YEARS_SUB(DATETIME date, INT years)`

从指定日期时间或日期减去指定年数。

示例 `select years_sub("2022-12-20 15:50:21", 2)`

### yearweek

`INT YEARWEEK(DATETIME|DATE date[, INT mode])`

返回给定日期对应的年份和周数。该函数和 MySQL yearweek() 函数原理相同。

示例 `SELECT YEARWEEK('2007-01-01', 0)`

# date time functions · TIME_TO_SEC 至 YEARWEEK

> 在 Apache Doris 3.x 查询 date time functions 的参数、写法或返回值时读。

### TIME_TO_SEC

`TIME_TO_SEC(<time>)`

函数将输入的 `TIME` 或 `DATETIME` 类型的值转换为以秒为单位的总时间。如果输入为 `DATETIME` 类型，函数会自动提取时间部分（`HH:MM:SS`）。

示例 `SELECT TIME_TO_SEC('16:32:18'),TIME_TO_SEC('2025-01-01 16:32:18')`

### TIMEDIFF

`TIMEDIFF(<end_datetime>, <start_datetime>)`

`TIMEDIFF` 函数用于计算两个日期时间值之间的差值。该函数接受两个参数，并返回其差值，结果为 `TIME` 类型。

示例 `SELECT TIMEDIFF('2024-07-20 16:59:30','2024-07-11 16:35:21')`

### TIMESTAMP

`TIMESTAMP(string)`

`TIMESTAMP(date, time)`

The TIMESTAMP function has two uses: Returns a value of type DATETIME.

示例 `SELECT TIMESTAMP('2019-01-01 12:00:00')`

### TIMESTAMPADD

`TIMESTAMPADD(<unit>, <interval>, <datetime_expr>)`

`timestampadd` 函数用于将指定的时间单位（如年、月、日、小时、分钟、秒等）添加到一个日期上。这个函数通常用于日期和时间的计算。

示例 `SELECT TIMESTAMPADD(MINUTE,1,'2019-01-02')`

### TIMESTAMPDIFF

`TIMESTAMPDIFF(<unit>, <datetime_expr1>, <datetime_expr2>)`

`timestampdiff` 函数用于计算两个日期之间的差值，返回两个日期之间的时间间隔。可以计算两者之间的差异，以指定的时间单位（如秒、分钟、小时、天、月、年等）返回结果。

示例 `SELECT TIMESTAMPDIFF(MONTH,'2003-02-01','2003-05-01')`

### TO_DATE

`TO_DATE(<datetime_value>)`

日期转换函数，用于将日期时间（DATETIME）转换为日期类型（DATE），即去掉时间部分，仅保留日期（YYYY-MM-DD）

示例 `select to_date("2020-02-02 00:00:00")`

### TO_DAYS

`TO_DAYS(<datetime_or_date_value>)`

日期计算函数，它用于将日期转换为天数数值，即计算从公元 0 年 12 月 31 日（基准日期）到指定日期的总天数。

示例 `select to_days('2007-10-07')`

### TO_ISO8601 | Date Time Functions

`TO_ISO8601(<dt>)`

将日期时间值转换为 ISO8601 格式的字符串。

### TO_MONDAY

`DATE to_monday(DATETIME date)`

通常返回输入日期所在周的周一。手册对 1970-01-01 到 1970-01-04 另有边界，结果为 1970-01-01。

### UNIX_TIMESTAMP

`UNIX_TIMESTAMP([DATETIME date[, STRING fmt]])`

将 Date 或者 Datetime 类型转化为 unix 时间戳。

示例 `select unix_timestamp()`

### UTC_TIMESTAMP

`DATETIME UTC_TIMESTAMP()`

示例 `select utc_timestamp(),utc_timestamp() + 1`

### WEEK

`INT WEEK(DATE date[, INT mode])`

示例 `select week('2020-1-1')`

### WEEK_CEIL | Date Time Functions

`WEEK_CEIL(<datetime>)`

`WEEK_CEIL(<datetime>, <origin>)`

`WEEK_CEIL(<datetime>, <period>)`

`WEEK_CEIL(<datetime>, <period>, <origin>)`

将日期时间值向上舍入到最接近的指定周间隔。如果提供了起始时间（origin），则使用该时间作为计算间隔的参考点。

### WEEK_FLOOR | Date Time Functions

`WEEK_FLOOR(<datetime>)`

`WEEK_FLOOR(<datetime>, <origin>)`

`WEEK_FLOOR(<datetime>, <period>)`

`WEEK_FLOOR(<datetime>, <period>, <origin>)`

将日期时间值向下舍入到最接近的指定周间隔。如果提供了起始时间（origin），则使用该时间作为计算间隔的参考点。

### WEEKDAY

示例 `select weekday('2019-06-25')`

### WEEKOFYEAR

`INT WEEKOFYEAR (DATETIME DATE)`

示例 `select weekofyear('2008-02-20 00:00:00')`

### WEEKS_ADD

`WEEKS_ADD(<datetime_or_date_value>, <weeks_value>)`

函数用于在指定的日期或时间值上增加（或减少）一定数量的周

示例 `select weeks_add("2020-02-02 02:02:02", 1)`

### WEEKS_DIFF

`WEEKS_DIFF(<end_date>, <start_date>)`

用于计算两个日期或时间值之间相差的完整周数（以 7 天为单位）。

示例 `select weeks_diff('2020-12-25','2020-10-25')`

### WEEKS_SUB

`WEEKS_SUB(<date_value>, <week_period>)`

用于在指定的日期或时间值上减少一定数量的周（即减去 weeks * 7 天）。

示例 `select weeks_sub("2020-02-02 02:02:02", 1)`

### YEAR

`INT YEAR(DATETIME date)`

示例 `select year('1987-01-01')`

### YEAR_CEIL

`DATETIME YEAR_CEIL(DATETIME datetime)`

`DATETIME YEAR_CEIL(DATETIME datetime, DATETIME origin)`

`DATETIME YEAR_CEIL(DATETIME datetime, INT period)`

`DATETIME YEAR_CEIL(DATETIME datetime, INT period, DATETIME origin)`

示例 `select year_ceil("2023-07-13 22:28:18", 5)`

### YEAR_FLOOR

`YEAR_FLOOR(<date_value>, [<period> | <origin_date_value>])`

`YEAR_FLOOR(<date_value>, <period>, <origin_date_value>)`

用于将给定的日期向下取整到指定的年份间隔起点。它支持多个变体，可按不同方式 指定起始时间 (origin) 和周期 (period) 进行取整。

示例 `SELECT YEAR_FLOOR('2023-07-13 22:28:18')`

### YEARS_ADD

`YEARS_ADD(<date>, <years>)`

返回一个新的日期时间值，该值是在输入的日期时间上增加指定的年数。

示例 `SELECT YEARS_ADD('2020-01-31 02:02:02', 1)`

### YEARS_DIFF

`YEARS_DIFF(<enddate>, <startdate>)`

计算两个日期时间值之间相差的年数。

示例 `SELECT YEARS_DIFF('2020-12-25', '2019-10-25')`

### YEARS_SUB

`YEARS_SUB(<date>, <years>)`

返回一个新的日期时间值，该值是从输入的日期时间中减去指定的年数。

示例 `SELECT YEARS_SUB('2020-02-02 02:02:02', 1)`

### YEARWEEK

`INT YEARWEEK(DATE date[, INT mode])`

示例 `select yearweek('2021-1-1')`

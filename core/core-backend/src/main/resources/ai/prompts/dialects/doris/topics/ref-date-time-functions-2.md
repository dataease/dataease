# date time functions · HOUR_CEIL 至 MINUTES_SUB

> 在 Apache Doris 3.x 查询 date time functions 的参数、写法或返回值时读。

### HOUR_CEIL

`HOUR_CEIL(<datetime>)`

`HOUR_CEIL(<datetime>, <origin>)`

`HOUR_CEIL(<datetime>, <period>)`

`HOUR_CEIL(<datetime>, <period>, <origin>)`

将日期转化为指定的时间间隔周期的最近向上取整时刻。

示例 `select hour_ceil("2023-07-13 22:28:18", 5)`

### HOUR_FLOOR

`HOUR_FLOOR(<datetime>)`

`HOUR_FLOOR(<datetime>, <origin>)`

`HOUR_FLOOR(<datetime>, <period>)`

`HOUR_FLOOR(<datetime>, <period>, <origin>)`

将日期转化为指定的时间间隔周期的最近向下取整时刻。

示例 `select hour_floor("2023-07-13 22:28:18", 5)`

### HOURS_DIFF

`HOURS_DIFF(<end_date>, <start_date>)`

开始时间到结束时间相差几小时。

示例 `SELECT HOURS_DIFF('2020-12-25 22:00:00', '2020-12-25 21:00:00')`

### HOURS_SUB

`HOURS_SUB(<date>, <hours>)`

返回一个新的日期时间值，该值是从输入的日期时间中减去指定的小时数。

示例 `SELECT HOURS_SUB('2020-02-02 02:02:02', 1)`

### LAST_DAY

`LAST_DAY(<date>)`

Returns a value of type DATE representing the last day of the month for the given input date.

示例 `SELECT LAST_DAY('2000-02-03')`

### MAKEDATE

`MAKEDATE(<year>, <day_of_year>)`

根据指定的年份和一年中的天数（dayofyear）构建并返回一个日期。

示例 `SELECT MAKEDATE(2021, 1), MAKEDATE(2021, 100), MAKEDATE(2021, 400)`

### MICROSECOND

`MICROSECOND(<date>)`

从日期时间值中提取微秒部分的值。返回的范围是 0 到 999999。

示例 `SELECT MICROSECOND(CAST('1999-01-02 10:11:12.000123' AS DATETIMEV2(6))) AS microsecond`

### MICROSECOND_TIMESTAMP

`MICROSECOND_TIMESTAMP(<datetime>)`

函数将输入的 `DATETIME` 值转换为从 `1970-01-01 00:00:00 UTC` 开始的 Unix 时间戳（以微秒为单位）。

示例 `SELECT MICROSECOND_TIMESTAMP('2025-01-23 12:34:56.123456')`

### MICROSECONDS_ADD

`MICROSECONDS_ADD(<basetime>, <delta>)`

向日期时间值中添加指定的微秒数，返回一个新的日期时间值。

示例 `SELECT NOW(3) AS current_time, MICROSECONDS_ADD(NOW(3), 100000) AS after_add`

### MICROSECONDS_DIFF

`MICROSECONDS_DIFF(<enddate>, <startdate>)`

计算两个日期时间值之间的微秒差值。结果为 `<end_date>` 减去 `<start_date>` 的微秒数。

示例 `SELECT MICROSECONDS_DIFF('2020-12-25 21:00:00.623000', '2020-12-25 21:00:00.123000')`

### MICROSECONDS_SUB

`MICROSECONDS_SUB(<basetime>, <delta>)`

从日期时间值中减去指定的微秒数，返回一个新的日期时间值。

示例 `SELECT NOW(3) AS current_time, MICROSECONDS_SUB(NOW(3), 100000) AS after_sub`

### MILLISECOND_TIMESTAMP

`MILLISECOND_TIMESTAMP(<datetime>)`

函数将输入的 `DATETIME` 值转换为从 `1970-01-01 00:00:00 UTC` 开始的 Unix 时间戳（以毫秒为单位）。

示例 `SELECT MILLISECOND_TIMESTAMP('2025-01-23 12:34:56')`

### MILLISECONDS_ADD

`MILLISECONDS_ADD(<basetime>, <delta>)`

向日期时间值中添加指定的毫秒数，返回一个新的日期时间值。

示例 `SELECT MILLISECONDS_ADD('2023-09-08 16:02:08.435123', 1)`

### MILLISECONDS_DIFF

`MILLISECONDS_DIFF(<enddate>, <startdate>)`

计算两个日期时间值之间的毫秒差值。结果为 `<end_date>` 减去 `<start_date>` 的毫秒数。

示例 `SELECT MILLISECONDS_DIFF('2020-12-25 21:00:00.623000', '2020-12-25 21:00:00.123000')`

### MILLISECONDS_SUB

`MILLISECONDS_SUB(<basetime>, <delta>)`

从日期时间值中减去指定的毫秒数，返回一个新的日期时间值。

示例 `SELECT MILLISECONDS_SUB('2023-09-08 16:02:08.435123', 1)`

### MINUTE

`MINUTE(<datetime>)`

从日期时间值中提取分钟部分的值。返回值范围为 0 到 59。

示例 `SELECT MINUTE('2018-12-31 23:59:59')`

### MINUTE_CEIL

`MINUTE_CEIL(<datetime>)`

`MINUTE_CEIL(<datetime>, <origin>)`

`MINUTE_CEIL(<datetime>, <period>)`

`MINUTE_CEIL(<datetime>, <period>, <origin>)`

将日期时间向上取整到最近的指定分钟周期。如果指定了起始时间（origin），则以该时间为基准计算周期。

示例 `SELECT MINUTE_CEIL("2023-07-13 22:28:18", 5)`

### MINUTES_ADD

`MINUTES_ADD(<datetime>, <minutes>)`

向日期时间值中添加指定的分钟数，返回一个新的日期时间值。

示例 `SELECT MINUTES_ADD("2020-02-02", 1)`

### MINUTES_DIFF

`MINUTES_DIFF(<enddate>, <startdate>)`

计算两个日期时间值之间的分钟差值。结果为 `<end_date>` 减去 `<start_date>` 的分钟数。

示例 `SELECT MINUTES_DIFF('2020-12-25 22:00:00', '2020-12-25 21:00:00')`

### MINUTES_SUB

`MINUTES_SUB(<date>, <minutes>)`

从日期时间值中减去指定的分钟数，返回一个新的日期时间值。

示例 `SELECT MINUTES_SUB("2020-02-02 02:02:02", 1)`

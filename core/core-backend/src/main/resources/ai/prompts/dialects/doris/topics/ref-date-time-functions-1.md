# date time functions · CONVERT_TZ 至 HOURS_ADD

> 在 Apache Doris 3.x 查询 date time functions 的参数、写法或返回值时读。

### CONVERT_TZ

`CONVERT_TZ(<dt>, <from_tz>, <to_tz>)`

转换 datetime 值，从 from_tz 给定时区转到 to_tz 给定时区，并返回结果值。特殊情况： - 如果参数无效该函数返回 NULL。

示例 `select CONVERT_TZ('2019-08-01 13:21:03', 'Asia/Shanghai', 'America/Los_Angeles')`

### CURDATE,CURRENT_DATE

`CURDATE()`

获取当前的日期，以 DATE 类型返回。

### CURTIME,CURRENT_TIME

`CURTIME()`

Retrieves the current time and returns it as a TIME type. Returns the current time.

### DATE | Date Time Functions

`DATE(<datetime>)`

提取日期时间中的日期。

### DATE_CEIL

`DATE_CEIL(<datetime>, INTERVAL <period> <type>)`

`date_ceil` 将日期转化为指定的时间间隔周期的最近上取整时刻。

示例 `select date_ceil("2023-07-13 22:28:18",interval 5 second)`

### DATE_FLOOR

`DATE_FLOOR(<datetime>, INTERVAL <period> <type>)`

`date_floor` 将日期转化为指定的时间间隔周期的最近下取整时刻。

示例 `select date_floor("0001-01-01 00:00:16",interval 5 second)`

### DATE_FORMAT

`DATE_FORMAT(<date>, <format>)`

将日期类型按照 format 的类型转化为字符串。

示例 `select date_format('2009-10-04 22:23:00', '%W %M %Y')`

### DATE_TRUNC

`DATE_TRUNC(<datetime>, <time_unit>)`

`DATE_TRUNC(<time_unit>, <datetime>)`

将 datetime 按照指定的时间单位截断。

示例 `SELECT DATE_TRUNC('2025-04-28 12:12:12', 'year') AS truncated`

### DATEDIFF

`DATEDIFF(<expr1>, <expr2>)`

计算给定日期之间的差值。

示例 `select datediff(CAST('2007-12-31 23:59:59' AS DATETIME), CAST('2007-12-30' AS DATETIME))`

### DAY

`DAY(<dt>)`

获得日期中的天信息，返回值范围从 1-31。

示例 `select day('1987-01-31')`

### DAY_CEIL

`DAY_CEIL(<datetime>)`

`DAY_CEIL(<datetime>, <origin>)`

`DAY_CEIL(<datetime>, <period>)`

`DAY_CEIL(<datetime>, <period>, <origin>)`

将日期转化为指定的时间间隔周期的最近向上取整时刻。

示例 `select day_ceil("2023-07-13 22:28:18", 5)`

### DAY_FLOOR

`DAY_FLOOR(<datetime>)`

`DAY_FLOOR(<datetime>, <origin>)`

`DAY_FLOOR(<datetime>, <period>)`

`DAY_FLOOR(<datetime>, <period>, <origin>)`

将日期转化为指定的时间间隔周期的最近向下取整时刻。

示例 `select day_floor("2023-07-13 22:28:18", 5)`

### DAYNAME

`DAYNAME(<dt>)`

计算日期表达式对应的日期名字。

示例 `select dayname('2007-02-03 00:00:00')`

### DAYOFWEEK

`DAYOFWEEK(<dt>)`

返回日期的工作日索引值，即星期日为 1，星期一为 2，星期六为 7。

示例 `select dayofweek('2019-06-25')`

### DAYOFYEAR

`DAYOFYEAR(<dt>)`

获得日期中对应当年中的哪一天。

示例 `select dayofyear('2007-02-03 00:00:00')`

### DAYS_ADD

`DAYS_ADD(date, days)`

对日期增加指定的天数，结果保留适用的日期或日期时间类型。

### DAYS_SUB

`DAYS_SUB(date, days)`

对日期减去指定的天数，结果保留适用的日期或日期时间类型。

### EXTRACT

`EXTRACT(<unit> FROM <datetime>)`

`extract` 函数用于从日期或时间值中提取指定的部分，如年份、月份、日、小时、分钟、秒等。该函数常用于从日期时间字段中提取具体的时间组件进行计算、比较或展示。

### FROM_DAYS

`FROM_DAYS(<dt>)`

给定一个天数，返回一个 DATE。

示例 `select from_days(730669),from_days(5),from_days(59), from_days(60)`

### FROM_ISO8601_DATE | Date Time Functions

`from_iso8601_date(<dt>)`

将 ISO8601 格式的日期表达式转化为 date 类型的日期表达式。

### FROM_MICROSECOND

`FROM_MICROSECOND(<unix_timestamp>)`

函数将输入的 Unix 时间戳（以微秒为单位）转换为 `DATETIME` 类型的日期时间值。

示例 `SELECT FROM_MICROSECOND(1700000000000000)`

### FROM_MILLISECOND

`FROM_MILLISECOND(<millisecond>)`

函数将输入的 Unix 时间戳（以毫秒为单位）转换为 `DATETIME` 类型的日期时间值。

示例 `SELECT FROM_MILLISECOND(1700000000000)`

### FROM_SECOND

`FROM_SECOND(<unix_timestamp>)`

函数将输入的 Unix 时间戳（以秒为单位）转换为 `DATETIME` 类型的日期时间值。

示例 `SELECT FROM_SECOND(1700000000)`

### FROM_UNIXTIME

`FROM_UNIXTIME(<unix_timestamp>[, <string_format>])`

Converts a Unix timestamp to the corresponding TIME format. Special cases: Returns the date in the specified format.

示例 `select from_unixtime(1196440219)`

### HOUR

`HOUR(<dt>)`

获得日期时间中的小时的信息。

示例 `select hour('2018-12-31 23:59:59')`

### HOURS_ADD

`HOURS_ADD(<date>, <hours>)`

返回一个新的日期时间值，该值是在输入的日期时间上增加指定的小时数。

示例 `SELECT HOURS_ADD('2020-02-02 02:02:02', 1)`

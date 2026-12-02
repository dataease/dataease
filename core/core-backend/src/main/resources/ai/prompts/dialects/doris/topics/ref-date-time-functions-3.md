# date time functions · MINUTE_FLOOR 至 STR_TO_DATE

> 在 Apache Doris 3.x 查询 date time functions 的参数、写法或返回值时读。

### MINUTE_FLOOR

`MINUTE_FLOOR(<datetime>)`

`MINUTE_FLOOR(<datetime>, <origin>)`

`MINUTE_FLOOR(<datetime>, <period>)`

`MINUTE_FLOOR(<datetime>, <period>, <origin>)`

将日期时间向下取整到最近的指定分钟周期。如果指定了起始时间（origin），则以该时间为基准计算周期。

示例 `SELECT MINUTE_FLOOR("2023-07-13 22:28:18", 5)`

### MONTH

`MONTH(<date>)`

从日期时间值中提取月份值。返回值范围为 1 到 12，分别代表一年中的 12 个月。

示例 `SELECT MONTH('1987-01-01')`

### MONTH_CEIL

`MONTH_CEIL(<datetime>)`

`MONTH_CEIL(<datetime>, <origin>)`

`MONTH_CEIL(<datetime>, <period>)`

`MONTH_CEIL(<datetime>, <period>, <origin>)`

将日期时间值向上取整到最近的指定月份周期。如果指定了起始时间（origin），则以该时间为基准计算周期。

示例 `SELECT MONTH_CEIL("2023-07-13 22:28:18", 5)`

### MONTH_FLOOR

`MONTH_FLOOR(<datetime>)`

`MONTH_FLOOR(<datetime>, <origin>)`

`MONTH_FLOOR(<datetime>, <period>)`

`MONTH_FLOOR(<datetime>, <period>, <origin>)`

将日期时间值向下取整到最近的指定月份周期。如果指定了起始时间（origin），则以该时间为基准计算周期。

示例 `SELECT MONTH_FLOOR("2023-07-13 22:28:18", 5)`

### MONTHNAME

`MONTHNAME(<date>)`

返回日期对应的英文月份名称。返回值为完整的英文月份名称（January 到 December）。

示例 `SELECT MONTHNAME('2008-02-03 00:00:00')`

### MONTHS_ADD

`MONTHS_ADD(<datetime/date>, <nums>)`

MONTHS_ADD 函数用于对指定日期添加或减去指定的月份数，并返回计算后的新日期

示例 `select months_add("2020-01-31 02:02:02", 1),months_add("2020-01-31", 1),months_add("2020-01-31", -1)`

### MONTHS_BETWEEN

`MONTHS_BETWEEN(<enddate>, <startdate> [, <round_type>])`

`MONTHS_BETWEEN` 函数计算两个日期之间的月份数（浮点数）。它接收两个日期参数和一个可选的布尔参数。

示例 `select months_between('2020-12-26','2020-10-25'),months_between('2020-10-25 10:00:00','2020-12-26 11:00:00',false)`

### MONTHS_DIFF

`MONTHS_DIFF(<enddate>, <startdate>)`

`MONTHS_DIFF` 函数用于计算两个日期之间相差的月份数。该函数接受两个日期参数，返回第一个日期减去第二个日期后的相差月份数。

示例 `select months_diff('2020-12-25','2020-10-25'),months_diff('2020-10-25 10:00:00','2020-12-25 11:00:00')`

### MONTHS_SUB

`MONTHS_SUB(<datetime/date>, <nums>)`

MONTHS_SUB 函数用于对指定日期添加或减去指定的月份数，并返回计算后的新日期

示例 `select months_sub("2020-01-31 02:02:02", 1),months_sub("2020-01-31", 1),months_sub("2020-01-31", -1)`

### NEXT_DAY

`NEXT_DAY(<datetime/date>, <day_of_week>)`

NEXT_DAY 函数用于返回给定日期之后第一个匹配指定星期几的日期。

示例 `select next_day("2020-01-31 02:02:02", "MONDAY"),next_day("2020-01-31", "MONDAY")`

### NOW

`NOW([<precision>])`

函数用于获取当前系统时间，返回值为日期时间类型（`DATETIME`）。可以选择性地指定精度以调整返回值的小数秒部分的位数。

示例 `select NOW(), NOW(3), NOW(6)`

### QUARTER

`QUARTER(<datetime>)`

函数用于返回指定 日期所属的季度（1 到 4）。每个季度包含三个月： - 第 1 季度：1 月至 3 月 - 第 2 季度：4 月至 6 月 - 第 3 季度：7 月至 9 月 - 第 4 季度：10 月至 12 月

示例 `SELECT QUARTER('2025-01-16'),QUARTER('2025-01-16 01:11:10')`

### QUARTER_CEIL

`QUARTER_CEIL(<datetime>)`

`QUARTER_CEIL(<datetime>, <origin>)`

`QUARTER_CEIL(<datetime>, <period>)`

`QUARTER_CEIL(<datetime>, <period>, <origin>)`

将日期时间值向上取整到最近的指定季度周期的下个周期起点。如果指定了起始时间（origin），则以该时间为基准计算周期。

示例 `SELECT QUARTER_CEIL("2023-07-13 22:28:18", 5), QUARTER_CEIL("2023-07-13 22:28:18", 4)`

### QUARTER_FLOOR

`QUARTER_FLOOR(<datetime>)`

`QUARTER_FLOOR(<datetime>, <origin>)`

`QUARTER_FLOOR(<datetime>, <period>)`

`QUARTER_FLOOR(<datetime>, <period>, <origin>)`

将日期时间值向下取整到最近的指定季度周期起点。如果指定了起始时间（origin），则以该时间为基准计算周期。

示例 `SELECT QUARTER_FLOOR("2023-07-13 22:28:18", 5), QUARTER_FLOOR("2023-07-13 22:28:18", 4)`

### QUARTERS_ADD

`QUARTERS_ADD(<date/datetime>, <quarters>)`

函数用于在指定的日期或日期时间值基础上，增加或减少指定的季度数，并返回计算后的日期值。

示例 `select quarters_add("2020-01-31 02:02:02", 1)`

### QUARTERS_DIFF

`QUARTERS_DIFF(<enddate>, <startdate>)`

`QUARTERS_DIFF` 函数用于计算两个日期之间相差的季度数。该函数接受两个日期参数，返回第一个日期减去第二个日期后的相差季度数。相差季度数等价于相差月份数除以 3（向 0 取整）。

示例 `select QUARTERS_DIFF('2021-03-25', '2020-10-25'), QUARTERS_DIFF('2020-10-25 10:00:00', '2022-12-25 11:00:00')`

### QUARTERS_SUB

`QUARTERS_SUB(<date/datetime>, <quarters>)`

函数用于在指定的日期或日期时间值基础上，增加或减少指定的季度数，并返回计算后的日期值。

示例 `select quarters_sub("2020-01-31 02:02:02", 1)`

### SEC_TO_TIME

`SEC_TO_TIME(<seconds>)`

`SEC_TO_TIME` 函数将一个以秒为单位的值转换为 `TIME` 类型，返回格式为 `HH:MM:SS`。输入的秒数表示从一天的起点时间（`00:00:00`）开始计算的时间。

示例 `SELECT SEC_TO_TIME(59738)`

### SECOND

`SECOND(<datetime>)`

函数用于返回指定日期时间值中的秒数部分。秒数的范围是 0 到 59。

示例 `select second('2018-12-31 23:59:59')`

### SECOND_CEIL

`SECOND_CEIL(<datetime>[, <period>][, <origin_datetime>])`

函数用于将输入的日期时间值向上对齐到指定的秒周期边界，并返回对齐后的日期时间值。

示例 `SELECT SECOND_CEIL('2025-01-23 12:34:56')`

### SECOND_FLOOR

`SECOND_FLOOR(<datetime>[, <period>][, <origin_datetime>])`

函数用于将输入的日期时间值向下对齐到指定的秒周期边界，并返回对齐后的日期时间值。

示例 `SELECT SECOND_FLOOR('2025-01-23 12:34:56')`

### SECONDS_ADD

`SECONDS_ADD(<datetime>, <seconds>)`

函数用于在指定的日期时间值上增加或减少指定的秒数，并返回计算后的日期时间值

示例 `SELECT SECONDS_ADD('2025-01-23 12:34:56', 30),SECONDS_ADD('2025-01-23 12:34:56', -30)`

### SECONDS_DIFF

`SECONDS_DIFF(<end_datetime>, <start_datetime>)`

函数用于计算两个日期时间值之间的时间差，以秒为单位返回差值。

示例 `SELECT SECONDS_DIFF('2025-01-23 12:35:56', '2025-01-23 12:34:56')`

### SECONDS_SUB

`SECONDS_SUB(<datetime>, <seconds>)`

函数用于在指定的日期时间值上减少或增加指定的秒数，并返回计算后的日期时间值

示例 `SELECT SECONDS_SUB('2025-01-23 12:34:56', 30),SECONDS_SUB('2025-01-23 12:34:56', -30)`

### STR_TO_DATE

`STR_TO_DATE(<datetime_str>, <format>)`

函数将输入的日期时间字符串根据指定的格式转换为 `DATETIME` 类型的值。

示例 `SELECT STR_TO_DATE('2025-01-23 12:34:56', '%Y-%m-%d %H:%i:%s'),STR_TO_DATE('2025-01-23 12:34:56', 'yyyy-MM-dd HH:mm:ss')`

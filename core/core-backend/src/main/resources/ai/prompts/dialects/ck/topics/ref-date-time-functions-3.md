# date-time-functions · subtractInterval 至 toLastDayOfMonth

> 在 ClickHouse 查 date-time-functions 的参数、写法或返回结果时读。

### subtractInterval

`subtractInterval(interval_1, interval_2)`

适用于 22.11.0 起。返回由区间组成的元组 Tuple(T)

示例 `SELECT subtractInterval(INTERVAL 1 DAY, INTERVAL 1 MONTH)`

### subtractMicroseconds

`subtractMicroseconds(datetime, num)`

适用于 22.6.0 起。返回 datetime 减去 num 微秒后的结果，类型为 DateTime64

示例 `SELECT dateSub('1998-06-16'::DateTime, INTERVAL 10 microsecond)`

### subtractMilliseconds

`subtractMilliseconds(datetime, num)`

返回 datetime 减去 num 毫秒后的值，类型为 DateTime64

示例 `SELECT dateSub('1998-06-16'::DateTime, INTERVAL 10 millisecond)`

### subtractMinutes

`subtractMinutes(datetime, num)`

适用于 1.1.0 起。返回 datetime 减去 num 分钟后的值，类型为 DateTime 或 DateTime64(3)

示例 `SELECT dateSub('1998-06-16'::Date, INTERVAL 10 minute)`

### subtractMonths

`subtractMonths(datetime, num)`

适用于 1.1.0 起。返回 datetime 减去 num 个月后的结果，类型为 Date 或 Date32 或 DateTime 或 DateTime64。

示例 `SELECT dateSub('1998-06-16'::Date, INTERVAL 10 month)`

### subtractNanoseconds

`subtractNanoseconds(datetime, num)`

适用于 20.1.0 起。返回 datetime 减去 num 纳秒后的结果，类型为 DateTime64

示例 `SELECT dateSub('1998-06-16'::DateTime, INTERVAL 10 nanosecond)`

### subtractQuarters

`subtractQuarters(datetime, num)`

返回 datetime 减去 num 个季度后的结果。类型为 Date、Date32、DateTime、DateTime64

示例 `SELECT dateSub('1998-06-16'::Date, INTERVAL 10 quarter)`

### subtractSeconds

`subtractSeconds(datetime, num)`

适用于 1.1.0 起。返回 datetime 减去 num 秒后的结果，类型为 DateTime 或 DateTime64(3)

示例 `SELECT dateSub('1998-06-16'::Date, INTERVAL 10 second)`

### subtractTupleOfIntervals

`subtractTupleOfIntervals(datetime, intervals)`

适用于 22.11.0 起。返回减去 intervals 后的 date 值。Date 或 Date32 或 DateTime 或 DateTime64

### subtractWeeks

`subtractWeeks(datetime, num)`

适用于 1.1.0 起。返回 datetime 减去 num 周后的结果，类型为 Date 或 Date32 或 DateTime 或 DateTime64

示例 `SELECT dateSub('1998-06-16'::Date, INTERVAL 10 week)`

### subtractYears

`subtractYears(datetime, num)`

适用于 1.1.0 起。返回 datetime 减去 num 年后的值，类型为 Date 或 Date32 或 DateTime 或 DateTime64

示例 `SELECT dateSub('1998-06-16'::Date, INTERVAL 10 year)`

### timeDiff

`timeDiff(startdate, enddate)`

适用于 23.4.0 起。返回 enddate 和 startdate 之间以秒为单位的差值。Int64

示例 `SELECT timeDiff(toDateTime('2018-01-01 22:00:00'), toDateTime('2018-01-02 23:00:00')) AS res`

### timeSlot

`timeSlot(time[, time_zone])`

适用于 1.1.0 起。返回舍入到半小时区间起始时刻的时间。DateTime

示例 `SELECT timeSlot(toDateTime('2000-01-02 03:04:05', 'UTC'))`

### timeSlots

`timeSlots(StartTime, Duration[, Size])`

示例 `SELECT timeSlots(toDateTime('2012-01-01 12:20:00'), toUInt32(600))`

### timestamp

`timestamp(expr[, expr_time])`

返回 expr 的转换结果，或在其上加上时间后的 expr，类型为 DateTime64(6)

示例 `SELECT timestamp('2023-12-31') AS ts`

### timezone

`timezone()`

别名 timeZone。返回规范时区名称，类型为 String

示例 `SELECT timezone()`

### timezoneOf

`timezoneOf(datetime)`

别名 timeZoneOf。返回 datetime 的时区名称，类型为 String

示例 `SELECT timezoneOf(now())`

### timezoneOffset

`timezoneOffset(datetime)`

别名 timeZoneOffset。返回相对于 UTC 的偏移量，单位为秒，类型为 Int32

### toDayOfMonth

`toDayOfMonth(datetime)`

适用于 1.1.0 起。别名 DAY, DAYOFMONTH。返回给定日期/时间对应的“日” (月份中的天数) ，类型为 UInt8

示例 `SELECT toDayOfMonth(toDateTime('2023-04-21 10:20:30'))`

### toDayOfWeek

`toDayOfWeek(datetime[, mode[, timezone]])`

适用于 1.1.0 起。别名 DAYOFWEEK。返回给定 Date 或 DateTime 所对应的星期几，返回类型为 UInt8。

### toDayOfYear

`toDayOfYear(datetime)`

别名 DAYOFYEAR。返回给定 Date 或 DateTime 在一年中的第几天，类型为 UInt16

示例 `SELECT toDayOfYear(toDateTime('2023-04-21 10:20:30'))`

### toDaysInMonth

`toDaysInMonth(datetime)`

适用于 26.3.0 起。返回给定日期/时间所在月份的天数。UInt8

示例 `SELECT toDaysInMonth(toDate('2023-02-01')), toDaysInMonth(toDate('2024-02-01')), toDaysInMonth(toDate('2023-01-01'))`

### toDaysSinceYearZero

`toDaysSinceYearZero(date[, time_zone])`

适用于 23.9.0 起。别名 TO_DAYS。返回自日期 0000-01-01 起经过的天数。UInt32

示例 `SELECT toDaysSinceYearZero(toDate('2023-09-08'))`

### toHour

`toHour(datetime)`

别名 HOUR。返回 datetime 的小时 (0-23) 。UInt8

示例 `SELECT toHour(toDateTime('2023-04-21 10:20:30'))`

### toISOWeek

`toISOWeek(datetime[, timezone])`

适用于 20.1.0 起。根据 ISO 8601 标准返回 ISO 周编号。返回 1 到 53 之间的数字。UInt8

示例 `SELECT toDate('2016-12-27') AS date, toISOWeek(date) AS isoWeek`

### toISOYear

`toISOYear(datetime)`

适用于 18.4.0 起。返回将输入值转换得到的 ISO 年编号。UInt16

### toLastDayOfMonth

`toLastDayOfMonth(value)`

别名 LAST_DAY。返回给定日期或日期时间值所在月份最后一天的日期。Date

示例 `SELECT toLastDayOfMonth(toDateTime('2023-04-21 10:20:30'))`

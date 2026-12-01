# date-time-functions · UTCTimestamp 至 changeSecond

> 在 ClickHouse 查 date-time-functions 的参数、写法或返回结果时读。

### UTCTimestamp

`UTCTimestamp()`

适用于 22.11.0 起。别名 UTC_timestamp。返回在解析查询时的当前日期和时间。DateTime

示例 `SELECT UTCTimestamp()`

### YYYYMMDDToDate

`YYYYMMDDToDate(YYYYMMDD)`

适用于 23.9.0 起。从提供的参数构造并返回一个 Date 值 Date

示例 `SELECT YYYYMMDDToDate(20230911)`

### YYYYMMDDToDate32

`YYYYMMDDToDate32(YYYYMMDD)`

适用于 23.9.0 起。根据提供的参数返回一个 Date32 类型的值 Date32

示例 `SELECT YYYYMMDDToDate32(20000507)`

### YYYYMMDDhhmmssToDateTime

`YYYYMMDDhhmmssToDateTime(YYYYMMDDhhmmss[, timezone])`

适用于 23.9.0 起。根据提供的参数返回一个 DateTime 类型的值 DateTime

示例 `SELECT YYYYMMDDToDateTime(20230911131415)`

### YYYYMMDDhhmmssToDateTime64

根据提供的参数返回一个 DateTime64 值。DateTime64

示例 `SELECT YYYYMMDDhhmmssToDateTime64(20230911131415, 3, 'Asia/Istanbul')`

### addDate

`addDate(datetime, interval)`

返回在 datetime 上加上 interval 后得到的日期或日期时间值。Date 或 Date32 或 DateTime 或 DateTime64

示例 `SELECT addDate(toDate('2018-01-01'), INTERVAL 3 YEAR)`

### addDays

`addDays(datetime, num)`

适用于 1.1.0 起。返回 datetime 加上 num 天后的结果。Date 或 Date32 或 DateTime 或 DateTime64

示例 `SELECT dateAdd('1998-06-16'::Date, INTERVAL 10 day)`

### addHours

`addHours(datetime, num)`

返回 datetime 加上 num 小时，类型为 DateTime 或 DateTime64(3)

示例 `SELECT dateAdd('1998-06-16'::Date, INTERVAL 10 hour)`

### addInterval

`addInterval(interval_1, interval_2)`

适用于 22.11.0 起。返回时间间隔元组 Tuple(Interval)

示例 `SELECT addInterval(INTERVAL 1 DAY, INTERVAL 1 MONTH)`

### addMicroseconds

`addMicroseconds(datetime, num)`

适用于 22.6.0 起。返回一个 DateTime64 值，等于 date_time 加上 num 微秒。

示例 `SELECT dateAdd('1998-06-16'::DateTime, INTERVAL 10 microsecond)`

### addMilliseconds

`addMilliseconds(datetime, num)`

适用于 22.6.0 起。返回 datetime 加上 num 毫秒后的值，类型为 DateTime64

示例 `SELECT dateAdd('1998-06-16'::DateTime, INTERVAL 10 millisecond)`

### addMinutes

`addMinutes(datetime, num)`

适用于 1.1.0 起。返回在 datetime 的基础上加上 num 分钟后的结果，类型为 DateTime 或 DateTime64(3)

示例 `SELECT dateAdd('1998-06-16'::Date, INTERVAL 10 minute)`

### addMonths

`addMonths(datetime, num)`

适用于 1.1.0 起。返回在 datetime 基础上加上 num 个月后的结果。类型为 Date 或 Date32 或 DateTime 或 DateTime64

示例 `SELECT dateAdd('1998-06-16'::Date, INTERVAL 10 month)`

### addNanoseconds

`addNanoseconds(datetime, num)`

返回 datetime 加上 num 纳秒后的结果，类型为 DateTime64

示例 `SELECT dateAdd('1998-06-16'::DateTime, INTERVAL 1000 nanosecond)`

### addQuarters

`addQuarters(datetime, num)`

返回在 datetime 基础上加上 num 个季度后的值，类型为 Date、Date32、DateTime 或 DateTime64

示例 `SELECT dateAdd('1998-06-16'::Date, INTERVAL 10 quarter)`

### addSeconds

`addSeconds(datetime, num)`

适用于 1.1.0 起。返回 datetime 加上 num 秒后的结果，类型为 DateTime 或 DateTime64(3)

示例 `SELECT dateAdd('1998-06-16'::Date, INTERVAL 10 second)`

### addTupleOfIntervals

`addTupleOfIntervals(datetime, intervals)`

适用于 22.11.0 起。返回在 date 上加上 intervals 后的值，其类型为 Date 或 Date32 或 DateTime 或 DateTime64

示例 `SELECT addTupleOfIntervals(date, (INTERVAL 1 DAY, INTERVAL 1 MONTH, INTERVAL 1 YEAR))`

### addWeeks

`addWeeks(datetime, num)`

适用于 1.1.0 起。返回在 datetime 上加上 num 周后的结果，类型为 Date 或 Date32 或 DateTime 或 DateTime64

示例 `SELECT dateAdd('1998-06-16'::Date, INTERVAL 10 week)`

### addYears

`addYears(datetime, num)`

返回在 datetime 的基础上增加 num 年后的结果。Date 或 Date32 或 DateTime 或 DateTime64

示例 `SELECT dateAdd('1998-06-16'::Date, INTERVAL 10 year)`

### age

`age('unit', startdate, enddate[, timezone])`

适用于 23.1.0 起。返回 enddate 与 startdate 之间的差值，单位为 unit。Int32

示例 `SELECT age('hour', toDateTime('2018-01-01 22:30:00'), toDateTime('2018-01-02 23:00:00'))`

### changeDay

`changeDay(date_or_datetime, value)`

适用于 24.7.0 起。返回一个与 date_or_datetime 类型相同、但日字段已被修改的值。Date 或 Date32 或 DateTime 或 DateTime64

示例 `SELECT changeDay('2024-01-31'::DateTime, 15)`

### changeHour

`changeHour(date_or_datetime, value)`

适用于 24.7.0 起。返回与 date_or_datetime 类型相同的值，但其中的小时部分已被修改。DateTime 或 DateTime64

示例 `SELECT changeHour('2024-01-01 12:00:00'::DateTime, 5)`

### changeMinute

`changeMinute(date_or_datetime, value)`

适用于 24.7.0 起。返回与 date_or_datetime 类型相同、但其分钟部分已被修改的值。DateTime 或 DateTime64

示例 `SELECT changeMinute('2024-01-01 12:30:00'::DateTime, 45)`

### changeMonth

`changeMonth(date_or_datetime, value)`

适用于 24.7.0 起。返回与 date_or_datetime 类型相同但秒组件已修改的值。Date 或 Date32 或 DateTime 或 DateTime64

示例 `SELECT changeMonth('2024-01-01'::DateTime, 12)`

### changeSecond

`changeSecond(date_or_datetime, value)`

适用于 24.7.0 起。返回与 date_or_datetime 类型相同但秒数部分已被修改的值。DateTime 或 DateTime64

示例 `SELECT changeSecond('2024-01-01 12:30:45'::DateTime, 15)`

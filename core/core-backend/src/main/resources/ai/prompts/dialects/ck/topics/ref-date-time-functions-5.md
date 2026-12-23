# date-time-functions · toStartOfMicrosecond 至 yesterday

> 在 ClickHouse 查 date-time-functions 的参数、写法或返回结果时读。

### toStartOfMicrosecond

`toStartOfMicrosecond(datetime[, timezone])`

包含亚微秒部分的输入值 DateTime64

示例 `SELECT toStartOfMicrosecond(dt64)`

### toStartOfMillisecond

`toStartOfMillisecond(datetime[, timezone])`

适用于 22.6.0 起。保留子毫秒部分的输入值。DateTime64

示例 `SELECT toStartOfMillisecond(dt64)`

### toStartOfMinute

`toStartOfMinute(datetime)`

适用于 1.1.0 起。返回向下舍入到该分钟起始时刻的日期时间值。DateTime 或 DateTime64

### toStartOfMonth

`toStartOfMonth(value)`

适用于 1.1.0 起。返回给定日期或日期时间值所在月份的第一天。Date

示例 `SELECT toStartOfMonth(toDateTime('2023-04-21 10:20:30'))`

### toStartOfNanosecond

`toStartOfNanosecond(datetime[, timezone])`

适用于 22.6.0 起。输入值，精确到纳秒。DateTime64

示例 `SELECT toStartOfNanosecond(dt64)`

### toStartOfQuarter

`toStartOfQuarter(value)`

返回指定日期或日期时间所在季度的第一天。Date

示例 `SELECT toStartOfQuarter(toDateTime('2023-04-21 10:20:30'))`

### toStartOfSecond

`toStartOfSecond(datetime[, timezone])`

适用于 20.5.0 起。返回去除子秒部分的输入值。DateTime64

示例 `SELECT toStartOfSecond(dt64)`

### toStartOfTenMinutes

`toStartOfTenMinutes(datetime)`

适用于 20.1.0 起。返回将日期时间值四舍五入到最近 10 分钟区间起始时刻的结果。DateTime 或 DateTime64

### toStartOfWeek

`toStartOfWeek(datetime[, mode[, timezone]])`

适用于 20.1.0 起。根据 mode 的取值，返回给定日期当日或之前、最接近的星期日或星期一对应的日期。Date 或 Date32

示例 `SELECT toStartOfWeek(toDateTime('2023-04-21 10:20:30')), /* a Friday */`

### toStartOfYear

`toStartOfYear(value)`

返回给定日期/时间所在年份第一天的 Date 值。

示例 `SELECT toStartOfYear(toDateTime('2023-04-21 10:20:30'))`

### toTimeWithFixedDate

`toTimeWithFixedDate(date[, timezone])`

适用于 1.1.0 起。返回日期或日期时间的时间部分，以相对于某个固定时间点 (当前选为 1970-01-02) 的偏移量表示。DateTime

示例 `SELECT toTimeWithFixedDate('2025-06-15 12:00:00'::DateTime) - toTimeWithFixedDate('2024-05-10 11:00:00'::DateTime) AS result, toTypeName(result)`

### toTimezone

`toTimezone(datetime, timezone)`

适用于 1.1.0 起。别名 toTimeZone。返回与输入相同的时间戳，但时区为指定的 DateTime 或 DateTime64

### toUTCTimestamp

`toUTCTimestamp(datetime, time_zone)`

适用于 23.8.0 起。别名 to_utc_timestamp。返回 UTC 时区的日期或日期时间值。DateTime 或 DateTime64

示例 `SELECT toUTCTimestamp(toDateTime('2023-03-16'), 'Asia/Shanghai')`

### toUnixTimestamp

`toUnixTimestamp(date[, timezone])`

适用于 1.1.0 起。返回 Unix 时间戳。UInt32

### toWeek

`toWeek(datetime[, mode[, time_zone]])`

适用于 20.1.0 起。别名 week。根据指定的模式返回周数。UInt32

示例 `SELECT toDate('2016-12-27') AS date, toWeek(date) AS week0, toWeek(date,1) AS week1, toWeek(date,9) AS week9`

### toYYYYMM

`toYYYYMM(datetime[, timezone])`

适用于 1.1.0 起。返回一个包含年份和月份的 UInt32 数值，计算方式为 YYYY * 100 + MM。UInt32

示例 `SELECT toYYYYMM(now(), 'US/Eastern')`

### toYYYYMMDD

`toYYYYMMDD(datetime[, timezone])`

适用于 1.1.0 起。返回一个包含年、月和日的 UInt32 整数 (YYYY * 10000 + MM * 100 + DD) 。UInt32

示例 `SELECT toYYYYMMDD(now(), 'US/Eastern')`

### toYYYYMMDDhhmmss

`toYYYYMMDDhhmmss(datetime[, timezone])`

适用于 1.1.0 起。返回一个 UInt64 类型的数值，包含年、月、日、时、分和秒 (YYYY * 10000000000 + MM * 100000000 + DD * 1000000 + hh * 10000 + mm * 100 + ss)。UInt64

示例 `SELECT toYYYYMMDDhhmmss(now(), 'US/Eastern')`

### toYear

`toYear(datetime)`

别名 YEAR。返回给定 Date 或 DateTime 的年份，类型为 UInt16

示例 `SELECT toYear(toDateTime('2023-04-21 10:20:30'))`

### toYearNumSinceEpoch

`toYearNumSinceEpoch(date)`

适用于 25.3.0 起。正整数

示例 `SELECT toYearNumSinceEpoch(toDate('2024-10-01'))`

### toYearWeek

`toYearWeek(datetime[, mode[, timezone]])`

适用于 20.1.0 起。别名 yearweek。返回将年份和周编号组合在一起的整数值。UInt32

示例 `SELECT toDate('2016-12-27') AS date, toYearWeek(date) AS yearWeek0, toYearWeek(date,1) AS yearWeek1, toYearWeek(date,9) AS yearWeek9, toYearWeek(toDate('2022-01-01')) AS prev_yearWeek`

### today

`today()`

适用于 1.1.0 起。别名 curdate, current_date。返回当前日期，类型为 Date

示例 `SELECT today() AS today, curdate() AS curdate, current_date() AS current_date FORMAT Pretty`

### yesterday

`yesterday()`

适用于 1.1.0 起。返回昨天的日期。Date

示例 `SELECT yesterday()`

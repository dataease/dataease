# date-time-functions · toLastDayOfWeek 至 toStartOfInterval

> 在 ClickHouse 查 date-time-functions 的参数、写法或返回结果时读。

### toLastDayOfWeek

`toLastDayOfWeek(datetime[, mode[, timezone]])`

根据 mode，返回给定日期当日或之后、距离其最近的星期六或星期日，对应的日期类型为 Date 或 Date32

示例 `SELECT toLastDayOfWeek(toDateTime('2023-04-21 10:20:30')), /* a Friday */`

### toMillisecond

`toMillisecond(datetime)`

适用于 24.2.0 起。别名 MILLISECOND。返回 datetime 在一分钟中的毫秒 (0 - 59) 。UInt16

示例 `SELECT toMillisecond(toDateTime64('2023-04-21 10:20:30.456', 3))`

### toMinute

`toMinute(datetime)`

别名 MINUTE。返回 datetime 所在小时的分钟数 (0 - 59)。UInt8

示例 `SELECT toMinute(toDateTime('2023-04-21 10:20:30'))`

### toModifiedJulianDay

`toModifiedJulianDay(date)`

适用于 21.1.0 起。返回修正儒略日 (Modified Julian Day) 数值。Int32

示例 `SELECT toModifiedJulianDay('2020-01-01')`

### toModifiedJulianDayOrNull

`toModifiedJulianDayOrNull(date)`

对于有效的 date，返回修正儒略日 (Modified Julian Day) 编号，否则返回 null。Nullable(Int32)

示例 `SELECT toModifiedJulianDayOrNull('2020-01-01')`

### toMonday

`toMonday(value)`

返回给定日期或日期时间所在周的星期一对应的日期。Date

示例 `SELECT toMonday(toDateTime('2023-04-21 10:20:30')), -- A Friday`

### toMonth

`toMonth(datetime)`

别名 MONTH。返回给定日期/时间对应的月份，类型为 UInt8

示例 `SELECT toMonth(toDateTime('2023-04-21 10:20:30'))`

### toMonthNumSinceEpoch

`toMonthNumSinceEpoch(date)`

适用于 25.3.0 起。正整数

示例 `SELECT toMonthNumSinceEpoch(toDate('2024-10-01'))`

### toQuarter

`toQuarter(datetime)`

适用于 1.1.0 起。别名 QUARTER。返回给定日期/时间在一年中的季度，类型为 UInt8

示例 `SELECT toQuarter(toDateTime('2023-04-21 10:20:30'))`

### toRelativeDayNum

`toRelativeDayNum(date)`

适用于 1.1.0 起。返回自过去某个固定参考时间点起计算的天数。UInt32

示例 `SELECT toRelativeDayNum(toDate('2023-04-01')) - toRelativeDayNum(toDate('2023-01-01'))`

### toRelativeHourNum

`toRelativeHourNum(date)`

适用于 1.1.0 起。返回自过去某个固定参考时间点以来的小时数。UInt32

示例 `SELECT toRelativeHourNum(toDateTime('2023-01-01 12:00:00')) - toRelativeHourNum(toDateTime('2023-01-01 00:00:00')) AS hours_difference`

### toRelativeMinuteNum

`toRelativeMinuteNum(date)`

适用于 1.1.0 起。返回距离某个固定过去参考点的分钟编号。UInt32

示例 `SELECT toRelativeMinuteNum(toDateTime('2023-01-01 00:30:00')) - toRelativeMinuteNum(toDateTime('2023-01-01 00:00:00')) AS minutes_difference`

### toRelativeMonthNum

`toRelativeMonthNum(date)`

适用于 1.1.0 起。返回自某个固定历史参考点以来的月份数。UInt32

示例 `SELECT toRelativeMonthNum(toDate('2023-04-01')) - toRelativeMonthNum(toDate('2023-01-01')) AS months_difference`

### toRelativeQuarterNum

`toRelativeQuarterNum(date)`

适用于 1.1.0 起。返回自过去某个固定参考点起计算的季度编号。UInt32

示例 `SELECT toRelativeQuarterNum(toDate('2023-04-01')) - toRelativeQuarterNum(toDate('2023-01-01')) AS quarters_difference`

### toRelativeSecondNum

`toRelativeSecondNum(date)`

适用于 1.1.0 起。返回自某个固定的过去时间参考点起经过的秒数。UInt32

示例 `SELECT toRelativeSecondNum(toDateTime('2023-01-01 00:01:00')) - toRelativeSecondNum(toDateTime('2023-01-01 00:00:00')) AS seconds_difference`

### toRelativeWeekNum

`toRelativeWeekNum(date)`

适用于 1.1.0 起。返回从某个固定的过去参考点开始计算的周数。UInt32

示例 `SELECT toRelativeWeekNum(toDate('2023-01-08')) - toRelativeWeekNum(toDate('2023-01-01')) AS weeks_difference`

### toRelativeYearNum

`toRelativeYearNum(date)`

适用于 1.1.0 起。返回距某个固定历史参考点的年份数。UInt16

示例 `SELECT toRelativeYearNum('2010-10-01'::DateTime) - toRelativeYearNum('2000-01-01'::DateTime)`

### toSecond

`toSecond(datetime)`

别名 SECOND。返回 datetime 所在分钟内的秒数 (0 - 59) 。UInt8

示例 `SELECT toSecond(toDateTime('2023-04-21 10:20:30'))`

### toStartOfDay

`toStartOfDay(datetime)`

适用于 1.1.0 起。返回向下取整到当天起始时刻的日期时间值。DateTime 或 DateTime64

示例 `SELECT toStartOfDay(toDateTime('2023-04-21 10:20:30'))`

### toStartOfFifteenMinutes

`toStartOfFifteenMinutes(datetime)`

适用于 1.1.0 起。返回将日期时间值四舍五入到最近的 15 分钟区间起点后的 DateTime 或 DateTime64

### toStartOfFiveMinutes

`toStartOfFiveMinutes(datetime)`

适用于 22.6.0 起。别名 toStartOfFiveMinute。返回将时间取整到最近的 5 分钟区间起始时刻后的日期时间值。DateTime 或 DateTime64

### toStartOfHour

`toStartOfHour(datetime)`

返回向下取整到所在小时起始时刻的日期时间。DateTime 或 DateTime64

示例 `SELECT toStartOfHour(toDateTime('2023-04-21 10:20:30'))`

### toStartOfISOYear

`toStartOfISOYear(value)`

适用于 1.1.0 起。返回给定日期或日期时间值所在 ISO 年的第一天。Date

示例 `SELECT toStartOfISOYear(toDateTime('2023-04-21 10:20:30'))`

### toStartOfInterval

`toStartOfInterval(value, INTERVAL x unit[, time_zone]) toStartOfInterval(value, INTERVAL x unit[, origin[, time_zone]])`

适用于 20.1.0 起。别名 time_bucket, date_bin。返回包含输入值的时间间隔的起始时间点。DateTime

示例 `SELECT toStartOfInterval(toDateTime('2023-01-15 14:30:00'), INTERVAL 1 MONTH)`

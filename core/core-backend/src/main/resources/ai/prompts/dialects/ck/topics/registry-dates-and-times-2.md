# 注册表 Dates and Times · TIMESTAMP_DIFF 至 yearweek

> 在 ClickHouse 26.11 查 注册表 Dates and Times 的参数、写法或返回结果时读。

### TIMESTAMP_DIFF

`TIMESTAMP_DIFF(unit, startdate, enddate[, timezone])`

等价名称 dateDiff。起始版本 23.4.0。参数类型 enddate Date / Date32 / DateTime / DateTime64；timezone String。返回 Int64。

示例 `SELECT dateDiff('hour', toDateTime('2018-01-01 22:00:00'), toDateTime('2018-01-02 23:00:00')) AS res`

### TO_DAYS

`TO_DAYS(date[, time_zone])`

等价名称 toDaysSinceYearZero。起始版本 23.9.0。参数类型 date Date / Date32 / DateTime / DateTime64；time_zone String。返回 UInt32。

示例 `SELECT toDaysSinceYearZero(toDate('2023-09-08'))`

### UTC_timestamp

`UTC_timestamp()`

等价名称 UTCTimestamp。起始版本 22.11.0。返回 DateTime。

示例 `SELECT UTCTimestamp()`

### WEEK_OF_YEAR

`WEEK_OF_YEAR(datetime[, timezone])`

等价名称 toISOWeek。起始版本 20.1.0。参数类型 datetime Date / DateTime / Date32 / DateTime64；timezone String。返回 UInt8。

示例 `SELECT toDate('2016-12-27') AS date, toISOWeek(date) AS isoWeek`

### YEAR

`YEAR(datetime)`

等价名称 toYear。起始版本 1.1.0。参数类型 datetime Date / Date32 / DateTime / DateTime64。返回 UInt16。

示例 `SELECT toYear(toDateTime('2023-04-21 10:20:30'))`

### YEAR_OF_WEEK

`YEAR_OF_WEEK(datetime)`

等价名称 toISOYear。起始版本 18.4.0。参数类型 datetime Date / Date32 / DateTime / DateTime64。返回 UInt16。

示例 `SELECT YEAR_OF_WEEK(toDate('2025-01-04'))`

### curdate

`curdate()`

等价名称 today。起始版本 1.1.0。返回 Date。

示例 `SELECT today() AS today, curdate() AS curdate, current_date() AS current_date FORMAT Pretty`

### current_date

`current_date()`

等价名称 today。起始版本 1.1.0。返回 Date。

示例 `SELECT today() AS today, curdate() AS curdate, current_date() AS current_date FORMAT Pretty`

### current_timestamp

`current_timestamp([timezone])`

等价名称 now。起始版本 1.1.0。参数类型 timezone String。返回 DateTime。

示例 `SELECT now()`

### current_timezone

`current_timezone()`

等价名称 timezone。起始版本 21.4.0。返回 String。

示例 `SELECT timezone()`

### date_bin

`date_bin(value, INTERVAL x unit[, time_zone]) toStartOfInterval(value, INTERVAL x unit[, origin[, time_zone]])`

等价名称 toStartOfInterval。起始版本 20.1.0。参数类型 value Date / Date32 / DateTime / DateTime64。返回 Date, Date32, DateTime, DateTime64。

示例 `SELECT toStartOfInterval(toDateTime('2023-01-15 14:30:00'), INTERVAL 1 MONTH)`

### date_diff

`date_diff(unit, startdate, enddate[, timezone])`

等价名称 dateDiff。起始版本 23.4.0。参数类型 enddate Date / Date32 / DateTime / DateTime64；timezone String。返回 Int64。

示例 `SELECT dateDiff('hour', toDateTime('2018-01-01 22:00:00'), toDateTime('2018-01-02 23:00:00')) AS res`

### from_utc_timestamp

`from_utc_timestamp(datetime, time_zone)`

等价名称 fromUTCTimestamp。起始版本 22.1.0。参数类型 datetime DateTime / DateTime64；time_zone String。返回 DateTime, DateTime64。

### localtime

`localtime()`

起始版本 26.7.0。返回 Time。

示例 `SELECT LOCALTIME`

### localtimestamp

`localtimestamp([timezone])`

等价名称 now。起始版本 1.1.0。参数类型 timezone String。返回 DateTime。

示例 `SELECT now()`

### time_bucket

`time_bucket(value, INTERVAL x unit[, time_zone]) toStartOfInterval(value, INTERVAL x unit[, origin[, time_zone]])`

等价名称 toStartOfInterval。起始版本 20.1.0。参数类型 value Date / Date32 / DateTime / DateTime64。返回 Date, Date32, DateTime, DateTime64。

示例 `SELECT toStartOfInterval(toDateTime('2023-01-15 14:30:00'), INTERVAL 1 MONTH)`

### timestampDiff

`timestampDiff(unit, startdate, enddate[, timezone])`

等价名称 dateDiff。起始版本 23.4.0。参数类型 enddate Date / Date32 / DateTime / DateTime64；timezone String。返回 Int64。

示例 `SELECT dateDiff('hour', toDateTime('2018-01-01 22:00:00'), toDateTime('2018-01-02 23:00:00')) AS res`

### timestamp_diff

`timestamp_diff(unit, startdate, enddate[, timezone])`

等价名称 dateDiff。起始版本 23.4.0。参数类型 enddate Date / Date32 / DateTime / DateTime64；timezone String。返回 Int64。

示例 `SELECT dateDiff('hour', toDateTime('2018-01-01 22:00:00'), toDateTime('2018-01-02 23:00:00')) AS res`

### toMicrosecond

`toMicrosecond(datetime)`

起始版本 25.7.0。参数类型 datetime DateTime64。返回 UInt32。

示例 `SELECT toMicrosecond(toDateTime64('2023-04-21 10:20:30.456789', 6))`

### toNanosecond

`toNanosecond(datetime)`

起始版本 25.7.0。参数类型 datetime DateTime64。返回 UInt32。

示例 `SELECT toNanosecond(toDateTime64('2023-04-21 10:20:30.123456789', 9))`

### toStartOfFiveMinute

`toStartOfFiveMinute(datetime)`

等价名称 toStartOfFiveMinutes。起始版本 22.6.0。参数类型 datetime DateTime / DateTime64。返回 DateTime, DateTime64。

示例 `SELECT toStartOfFiveMinute(toDateTime('2025-01-04 12:34:00'))`

### to_utc_timestamp

`to_utc_timestamp(datetime, time_zone)`

等价名称 toUTCTimestamp。起始版本 23.8.0。参数类型 datetime DateTime / DateTime64；time_zone String。返回 DateTime, DateTime64。

### week

`week(datetime[, mode[, time_zone]])`

等价名称 toWeek。起始版本 20.1.0。参数类型 datetime Date / DateTime；mode String。返回 UInt32。

示例 `SELECT toDate('2016-12-27') AS date, toWeek(date) AS week0, toWeek(date,1) AS week1, toWeek(date,9) AS week9`

### yearweek

`yearweek(datetime[, mode[, timezone]])`

等价名称 toYearWeek。起始版本 20.1.0。参数类型 datetime Date / DateTime；mode String。返回 UInt32。

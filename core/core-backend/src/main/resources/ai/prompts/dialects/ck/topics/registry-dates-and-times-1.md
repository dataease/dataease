# 注册表 Dates and Times · DATE_DIFF 至 SECOND

> 在 ClickHouse 26.11 查 注册表 Dates and Times 的参数、写法或返回结果时读。

### DATE_DIFF

`DATE_DIFF(unit, startdate, enddate[, timezone])`

等价名称 dateDiff。起始版本 23.4.0。参数类型 enddate Date / Date32 / DateTime / DateTime64；timezone String。返回 Int64。

示例 `SELECT dateDiff('hour', toDateTime('2018-01-01 22:00:00'), toDateTime('2018-01-02 23:00:00')) AS res`

### DATE_FORMAT

`DATE_FORMAT(datetime, format[, timezone])`

等价名称 formatDateTime。起始版本 1.1.0。参数类型 datetime Date / Date32 / DateTime / DateTime64；format String；timezone String。返回 String。

示例 `SELECT formatDateTime(toDate('2010-01-04'), '%g')`

### DATE_TRUNC

`DATE_TRUNC(unit, datetime[, timezone])`

等价名称 dateTrunc。起始版本 20.8.0。参数类型 datetime Date / Date32 / DateTime / DateTime64；timezone String。返回 Date32, Date, DateTime64, DateTime, DateTime64。

示例 `SELECT now(), dateTrunc('hour', now())`

### DAY

`DAY(datetime)`

等价名称 toDayOfMonth。起始版本 1.1.0。参数类型 datetime Date / Date32 / DateTime / DateTime64。返回 UInt8。

示例 `SELECT toDayOfMonth(toDateTime('2023-04-21 10:20:30'))`

### DAYOFMONTH

`DAYOFMONTH(datetime)`

等价名称 toDayOfMonth。起始版本 1.1.0。参数类型 datetime Date / Date32 / DateTime / DateTime64。返回 UInt8。

示例 `SELECT toDayOfMonth(toDateTime('2023-04-21 10:20:30'))`

### DAYOFWEEK

`DAYOFWEEK(datetime[, mode[, timezone]])`

等价名称 toDayOfWeek。起始版本 1.1.0。参数类型 datetime Date / Date32 / DateTime / DateTime64；mode UInt8；timezone String。返回 UInt8。

示例 `SELECT DAYOFWEEK(toDate('2025-01-04'))`

### DAYOFYEAR

`DAYOFYEAR(datetime)`

等价名称 toDayOfYear。起始版本 18.4.0。参数类型 datetime Date / Date32 / DateTime / DateTime64。返回 UInt16。

示例 `SELECT toDayOfYear(toDateTime('2023-04-21 10:20:30'))`

### DAY_OF_MONTH

`DAY_OF_MONTH(datetime)`

等价名称 toDayOfMonth。起始版本 1.1.0。参数类型 datetime Date / Date32 / DateTime / DateTime64。返回 UInt8。

示例 `SELECT toDayOfMonth(toDateTime('2023-04-21 10:20:30'))`

### DAY_OF_WEEK

`DAY_OF_WEEK(datetime[, mode[, timezone]])`

等价名称 toDayOfWeek。起始版本 1.1.0。参数类型 datetime Date / Date32 / DateTime / DateTime64；mode UInt8；timezone String。返回 UInt8。

示例 `SELECT DAY_OF_WEEK(toDate('2025-01-04'))`

### DAY_OF_YEAR

`DAY_OF_YEAR(datetime)`

等价名称 toDayOfYear。起始版本 18.4.0。参数类型 datetime Date / Date32 / DateTime / DateTime64。返回 UInt16。

示例 `SELECT toDayOfYear(toDateTime('2023-04-21 10:20:30'))`

### FORMAT_DATETIME

`FORMAT_DATETIME(datetime, format[, timezone])`

等价名称 formatDateTimeInJodaSyntax。起始版本 20.1.0。参数类型 datetime DateTime / Date / Date32 / DateTime64；format String；timezone String。返回 String。

示例 `SELECT formatDateTimeInJodaSyntax(toDateTime('2010-01-04 12:34:56'), 'yyyy-MM-dd HH:mm:ss')`

### FROM_DAYS

`FROM_DAYS(days)`

等价名称 fromDaysSinceYearZero。起始版本 23.11.0。参数类型 days UInt32。返回 Date。

示例 `SELECT FROM_DAYS(739620)`

### FROM_UNIXTIME

`FROM_UNIXTIME(timestamp) fromUnixTimestamp(timestamp[, format[, timezone]])`

等价名称 fromUnixTimestamp。起始版本 20.8.0。参数类型 timestamp (U)Int* / Date / Date32 / DateTime / DateTime64；format String；timezone String。返回 DateTime, String。

示例 `SELECT fromUnixTimestamp(423543535)`

### HOUR

`HOUR(datetime)`

等价名称 toHour。起始版本 1.1.0。参数类型 datetime DateTime / DateTime64。返回 UInt8。

示例 `SELECT toHour(toDateTime('2023-04-21 10:20:30'))`

### LAST_DAY

`LAST_DAY(value)`

等价名称 toLastDayOfMonth。起始版本 1.1.0。参数类型 value Date / Date32 / DateTime / DateTime64。返回 Date。

示例 `SELECT toLastDayOfMonth(toDateTime('2023-04-21 10:20:30'))`

### LAST_DAY_OF_MONTH

`LAST_DAY_OF_MONTH(value)`

等价名称 toLastDayOfMonth。起始版本 1.1.0。参数类型 value Date / Date32 / DateTime / DateTime64。返回 Date。

示例 `SELECT toLastDayOfMonth(toDateTime('2023-04-21 10:20:30'))`

### MICROSECOND

`MICROSECOND(datetime)`

等价名称 toMicrosecond。起始版本 25.7.0。参数类型 datetime DateTime64。返回 UInt32。

示例 `SELECT toMicrosecond(toDateTime64('2023-04-21 10:20:30.456789', 6))`

### MILLISECOND

`MILLISECOND(datetime)`

等价名称 toMillisecond。起始版本 24.2.0。参数类型 datetime DateTime / DateTime64。返回 UInt16。

示例 `SELECT toMillisecond(toDateTime64('2023-04-21 10:20:30.456', 3))`

### MINUTE

`MINUTE(datetime)`

等价名称 toMinute。起始版本 1.1.0。参数类型 datetime DateTime / DateTime64。返回 UInt8。

示例 `SELECT toMinute(toDateTime('2023-04-21 10:20:30'))`

### MONTH

`MONTH(datetime)`

等价名称 toMonth。起始版本 1.1.0。参数类型 datetime Date / Date32 / DateTime / DateTime64。返回 UInt8。

示例 `SELECT toMonth(toDateTime('2023-04-21 10:20:30'))`

### NANOSECOND

`NANOSECOND(datetime)`

等价名称 toNanosecond。起始版本 25.7.0。参数类型 datetime DateTime64。返回 UInt32。

示例 `SELECT toNanosecond(toDateTime64('2023-04-21 10:20:30.123456789', 9))`

### QUARTER

`QUARTER(datetime)`

等价名称 toQuarter。起始版本 1.1.0。参数类型 datetime Date / Date32 / DateTime / DateTime64。返回 UInt8。

示例 `SELECT toQuarter(toDateTime('2023-04-21 10:20:30'))`

### SECOND

`SECOND(datetime)`

等价名称 toSecond。起始版本 1.1.0。参数类型 datetime DateTime / DateTime64。返回 UInt8。

示例 `SELECT toSecond(toDateTime('2023-04-21 10:20:30'))`

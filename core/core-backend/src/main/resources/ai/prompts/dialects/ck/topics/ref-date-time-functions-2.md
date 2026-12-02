# date-time-functions · changeYear 至 subtractHours

> 在 ClickHouse 查 date-time-functions 的参数、写法或返回结果时读。

### changeYear

`changeYear(date_or_datetime, value)`

适用于 24.7.0 起。返回与 date_or_datetime 类型相同但年份部分已被修改的值。Date 或 Date32 或 DateTime 或 DateTime64

示例 `SELECT changeYear('2024-01-01'::DateTime, 2023)`

### dateDiff

`dateDiff(unit, startdate, enddate[, timezone])`

适用于 23.4.0 起。别名 timestampDiff, TIMESTAMP_DIFF, DATE_DIFF, date_diff, timestamp_diff。返回以 unit 为单位表示的 enddate 与 startdate 之间的差值。Int64

示例 `SELECT dateDiff('hour', toDateTime('2018-01-01 22:00:00'), toDateTime('2018-01-02 23:00:00')) AS res`

### dateName

`dateName(date_part, date[, timezone])`

返回日期的指定部分。String

### dateTrunc

`dateTrunc(unit, datetime[, timezone])`

别名 DATE_TRUNC。返回被截断后的日期和时间值。

示例 `SELECT now(), dateTrunc('hour', now())`

### formatDateTime

`formatDateTime(datetime, format[, timezone])`

%M 在 23.4 前默认表示分钟，23.4 起默认表示英文月份名。日期专题 date 提供当前连接对应的分钟表达式与示例。

适用于 1.1.0 起。别名 DATE_FORMAT。根据指定的格式返回日期和时间值。String

示例 `SELECT formatDateTime(toDate('2010-01-04'), '%g')`

### formatDateTimeInJodaSyntax

`formatDateTimeInJodaSyntax(datetime, format[, timezone])`

适用于 20.1.0 起。根据指定格式返回日期和时间值。String

示例 `SELECT formatDateTimeInJodaSyntax(toDateTime('2010-01-04 12:34:56'), 'yyyy-MM-dd HH:mm:ss')`

### fromDaysSinceYearZero

`fromDaysSinceYearZero(days)`

适用于 23.11.0 起。别名 FROM_DAYS。返回与自公元 0 年以来经过的天数相对应的日期。Date

### fromDaysSinceYearZero32

`fromDaysSinceYearZero32(days)`

适用于 23.11.0 起。返回与自公元 0 年起经过的该天数对应的日期。Date32

### fromModifiedJulianDay

`fromModifiedJulianDay(day)`

适用于 21.1.0 起。以文本形式返回日期。String

示例 `SELECT fromModifiedJulianDay(58849)`

### fromModifiedJulianDayOrNull

`fromModifiedJulianDayOrNull(day)`

对于有效的 day 参数，返回文本形式的日期，否则返回 null。Nullable(String)

示例 `SELECT fromModifiedJulianDayOrNull(58849)`

### fromUTCTimestamp

`fromUTCTimestamp(datetime, time_zone)`

别名 from_utc_timestamp。返回指定时区下的 DateTime/DateTime64 值。DateTime 或 DateTime64

示例 `SELECT fromUTCTimestamp(toDateTime64('2023-03-16 10:00:00', 3), 'Asia/Shanghai')`

### fromUnixTimestamp

`fromUnixTimestamp(timestamp) fromUnixTimestamp(timestamp[, format[, timezone]])`

适用于 20.8.0 起。别名 FROM_UNIXTIME。使用一个参数调用时，返回该时间戳对应的 DateTime；使用两个或三个参数调用时，返回 String。DateTime 或 String

示例 `SELECT fromUnixTimestamp(423543535)`

### fromUnixTimestampInJodaSyntax

`fromUnixTimestampInJodaSyntax(timestamp) fromUnixTimestampInJodaSyntax(timestamp, format[, timezone])`

适用于 23.1.0 起。使用一个参数调用时返回日期时间值，使用两个或三个参数调用时返回字符串。&#125; DateTime 或 String

示例 `SELECT fromUnixTimestampInJodaSyntax(1234334543, 'yyyy-MM-dd HH:mm:ss', 'UTC') AS DateTime`

### makeDate

`makeDate(year, month, day) makeDate(year, day_of_year)`

适用于 22.6.0 起。返回由给定参数构造的 Date 值 Date

示例 `SELECT makeDate(2023, 2, 28) AS date`

### makeDate32

`makeDate32(year, month, day) makeDate32(year, day_of_year)`

返回由给定参数构造的 Date32 值。参见 Date32

示例 `SELECT makeDate(2023, 2, 28) AS date`

### makeDateTime

`makeDateTime(year, month, day, hour, minute, second[, timezone])`

适用于 22.6.0 起。返回由给定参数构造的 DateTime 值。

示例 `SELECT makeDateTime(2023, 2, 28, 17, 12, 33) AS DateTime`

### makeDateTime64

`makeDateTime64(year, month, day, hour, minute, second[, fraction[, precision[, timezone]]])`

适用于 22.6.0 起。返回由给定参数构造的 DateTime64 类型的值。DateTime64

示例 `SELECT makeDateTime64(2023, 5, 15, 10, 30, 45, 779, 5)`

### monthName

`monthName(datetime)`

适用于 22.1.0 起。返回月份名称。String

示例 `SELECT monthName(date_value)`

### now

`now([timezone])`

别名 current_timestamp。返回当前日期和时间。DateTime

示例 `SELECT now()`

### now64

`now64([scale[, timezone]])`

适用于 20.1.0 起。返回具有亚秒级精度的当前日期和时间。DateTime64

示例 `SELECT now64(), now64(9, 'Asia/Istanbul')`

### nowInBlock

`nowInBlock([timezone])`

返回在处理每个数据块时的当前日期和时间。DateTime

### nowInBlock64

`nowInBlock64([scale[, timezone]])`

适用于 25.8.0 起。返回在处理每个数据块时的当前日期和时间，具有子秒级精度。DateTime64

### serverTimezone

`serverTimezone()`

别名 serverTimeZone。返回服务器的时区，类型为String。

示例 `SELECT serverTimeZone()`

### subDate

`subDate(datetime, interval)`

适用于 23.9.0 起。返回通过从 datetime 中减去 interval 得到的日期或日期时间值。Date 或 Date32 或 DateTime 或 DateTime64

示例 `SELECT subDate(toDate('2018-01-01'), INTERVAL 3 YEAR)`

### subtractDays

`subtractDays(datetime, num)`

适用于 1.1.0 起。返回 datetime 减去 num 天后的结果。类型为 Date 或 Date32 或 DateTime 或 DateTime64

示例 `SELECT dateSub('1998-06-16'::Date, INTERVAL 10 day)`

### subtractHours

`subtractHours(datetime, num)`

返回 datetime 减去 num 小时后的值，类型为 DateTime 或 DateTime64(3)。

示例 `SELECT dateSub('1998-06-16'::Date, INTERVAL 10 hour)`

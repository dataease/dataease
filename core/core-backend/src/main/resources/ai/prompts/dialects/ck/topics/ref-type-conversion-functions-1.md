# type-conversion-functions · CAST 至 parseDateTime64InJodaSyntaxOrNul

> 在 ClickHouse 查 type-conversion-functions 的参数、写法或返回结果时读。

### CAST

`CAST(x, T) or CAST(x AS T) or x::T`

返回转换为目标数据类型后的值。Any

示例 `SELECT CAST(42, 'String')`

### DATE

`DATE(expr)`

适用于 21.2.0 起。返回一个 Date 类型的值。Date

示例 `SELECT DATE('2023-01-01')`

### accurateCast

`accurateCast(x, T)`

适用于 1.1.0 起。返回转换为目标数据类型后的值。Any

示例 `SELECT accurateCast(42, 'UInt16')`

### accurateCastOrDefault

`accurateCastOrDefault(x, T[, default_value])`

返回转换为目标数据类型的值；若无法转换，则返回默认值。Any

示例 `SELECT accurateCastOrDefault(42, 'String')`

### accurateCastOrNull

`accurateCastOrNull(x, T)`

适用于 1.1.0 起。返回转换为目标数据类型的值；如果无法转换则返回 NULL。Any

示例 `SELECT accurateCastOrNull(42, 'String')`

### formatRow

`formatRow(format, x, y, ...)`

格式化后的字符串（对于文本格式，通常以换行符结尾）。String

示例 `SELECT formatRow('CSV', number, 'good')`

### formatRowNoNewline

`formatRowNoNewline(format, x, y, ...)`

适用于 20.7.0 起。返回一个移除换行符后的格式化字符串。String

示例 `SELECT formatRowNoNewline('CSV', number, 'good')`

### fromUnixTimestamp64Micro

`fromUnixTimestamp64Micro(value[, timezone])`

适用于 20.5.0 起。返回一个具有微秒精度的 DateTime64 值。DateTime64(6)

示例 `SELECT fromUnixTimestamp64Micro(1640995200123456)`

### fromUnixTimestamp64Milli

`fromUnixTimestamp64Milli(value[, timezone])`

具有毫秒精度的 DateTime64 值。DateTime64(3)

示例 `SELECT fromUnixTimestamp64Milli(1640995200123)`

### fromUnixTimestamp64Nano

`fromUnixTimestamp64Nano(value[, timezone])`

返回一个具有纳秒精度的 DateTime64 值。DateTime64(9)

示例 `SELECT fromUnixTimestamp64Nano(1640995200123456789)`

### fromUnixTimestamp64Second

`fromUnixTimestamp64Second(value[, timezone])`

返回一个具有秒级精度的 DateTime64 值。DateTime64(0)

示例 `SELECT fromUnixTimestamp64Second(1640995200)`

### parseDateTime

`parseDateTime(time_string, format[, timezone])`

别名 TO_UNIXTIME。返回一个 DateTime 值，该值根据 MySQL 风格的格式字符串从输入字符串解析得到。DateTime

示例 `SELECT parseDateTime('2025-01-04+23:00:00', '%Y-%m-%d+%H:%i:%s')`

### parseDateTime32BestEffort

`parseDateTime32BestEffort(time_string[, time_zone])`

适用于 20.9.0 起。返回将 time_string 解析后的 DateTime 值。DateTime

示例 `SELECT parseDateTime32BestEffort('23/10/2025 12:12:57')`

### parseDateTime32BestEffortOrNull

`parseDateTime32BestEffortOrNull(time_string[, time_zone])`

返回从字符串解析得到的 DateTime 对象，如果解析失败则返回 NULL。DateTime

### parseDateTime32BestEffortOrZero

`parseDateTime32BestEffortOrZero(time_string[, time_zone])`

适用于 20.9.0 起。返回从字符串解析得到的 DateTime 对象；如果解析失败，则返回零日期值（1970-01-01 00:00:00）。DateTime

### parseDateTime64

`parseDateTime64(time_string, format[, timezone])`

适用于 24.11.0 起。返回根据 MySQL 风格的格式字符串从输入字符串解析得到的 DateTime64 值。DateTime64

示例 `SELECT parseDateTime64('2025-01-04 23:00:00.123', '%Y-%m-%d %H:%i:%s.%f')`

### parseDateTime64BestEffort

`parseDateTime64BestEffort(time_string[, precision[, time_zone]])`

适用于 20.1.0 起。返回将 time_string 转换为 DateTime64 数据类型的结果。DateTime64

示例 `SELECT parseDateTime64BestEffort('2025-01-01') AS a, toTypeName(a) AS t`

### parseDateTime64BestEffortOrNull

`parseDateTime64BestEffortOrNull(time_string[, precision[, time_zone]])`

返回将 time_string 转换为 DateTime64 的结果，如果无法解析输入，则返回 NULL。DateTime64 或 NULL

### parseDateTime64BestEffortOrZero

`parseDateTime64BestEffortOrZero(time_string[, precision[, time_zone]])`

适用于 20.1.0 起。返回将 time_string 转换得到的 DateTime64，如果输入无法解析，则返回零日期/日期时间值（1970-01-01 00:00:00.000）。DateTime64

### parseDateTime64BestEffortUS

`parseDateTime64BestEffortUS(time_string [, precision [, time_zone]])`

适用于 22.8.0 起。返回将 time_string 按照美国日期格式偏好处理歧义情况后转换得到的 DateTime64 值。DateTime64

### parseDateTime64BestEffortUSOrNull

`parseDateTime64BestEffortUSOrNull(time_string[, precision[, time_zone]])`

适用于 22.8.0 起。返回在优先采用美国日期格式的前提下，将 time_string 转换为 DateTime64 的结果，如果输入无法解析则返回 NULL。DateTime64 或 NULL

### parseDateTime64BestEffortUSOrZero

`parseDateTime64BestEffortUSOrZero(time_string [, precision [, time_zone]])`

适用于 22.8.0 起。返回按美国日期时间格式惯例将 time_string 转换得到的 DateTime64，如果输入无法解析，则返回零日期/日期时间（1970-01-01 00:00:00.000）。DateTime64

### parseDateTime64InJodaSyntax

`parseDateTime64InJodaSyntax(time_string, format[, timezone])`

适用于 24.10.0 起。返回根据 Joda 风格格式字符串从输入字符串解析得到的 DateTime64。DateTime64

示例 `SELECT parseDateTime64InJodaSyntax('2025-01-04 23:00:00.123', 'yyyy-MM-dd HH:mm:ss.SSS')`

### parseDateTime64InJodaSyntaxOrNull

`parseDateTime64InJodaSyntaxOrNull(time_string, format[, timezone])`

返回从输入字符串解析得到的 DateTime64，如果解析失败则返回 NULL。Nullable(DateTime64)

示例 `SELECT parseDateTime64InJodaSyntaxOrNull('2025-01-04 23:00:00.123', 'yyyy-MM-dd HH:mm:ss.SSS')`

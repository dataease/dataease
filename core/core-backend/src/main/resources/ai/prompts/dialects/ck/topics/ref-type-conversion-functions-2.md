# type-conversion-functions · parseDateTime64InJodaSyntaxOrZer 至 reinterpretAsInt32

> 在 ClickHouse 查 type-conversion-functions 的参数、写法或返回结果时读。

### parseDateTime64InJodaSyntaxOrZero

`parseDateTime64InJodaSyntaxOrZero(time_string, format[, timezone])`

适用于 24.10.0 起。返回从输入字符串解析得到的 DateTime64；如果解析失败，则返回零值的 DateTime64。DateTime64

示例 `SELECT parseDateTime64InJodaSyntaxOrZero('2025-01-04 23:00:00.123', 'yyyy-MM-dd HH:mm:ss.SSS')`

### parseDateTime64OrNull

`parseDateTime64OrNull(time_string, format[, timezone])`

适用于 24.11.0 起。返回根据输入字符串解析得到的 DateTime64，如果解析失败则返回 NULL。Nullable(DateTime64)

示例 `SELECT parseDateTime64OrNull('2025-01-04 23:00:00.123', '%Y-%m-%d %H:%i:%s.%f')`

### parseDateTime64OrZero

`parseDateTime64OrZero(time_string, format[, timezone])`

适用于 24.11.0 起。返回从输入字符串解析得到的 DateTime64；如果解析失败，则返回全为零的 DateTime64 值。DateTime64

示例 `SELECT parseDateTime64OrZero('2025-01-04 23:00:00.123', '%Y-%m-%d %H:%i:%s.%f')`

### parseDateTimeBestEffort

`parseDateTimeBestEffort(time_string[, time_zone])`

适用于 1.1.0 起。返回由 time_string 解析得到的 DateTime 值。DateTime

示例 `SELECT parseDateTimeBestEffort('23/10/2025 12:12:57') AS parseDateTimeBestEffort`

### parseDateTimeBestEffortOrNull

`parseDateTimeBestEffortOrNull(time_string[, time_zone])`

适用于 1.1.0 起。将 time_string 转换为 DateTime 类型；如果输入无法解析，则返回 NULL。DateTime 或 NULL

### parseDateTimeBestEffortOrZero

`parseDateTimeBestEffortOrZero(time_string[, time_zone])`

适用于 1.1.0 起。将 time_string 作为 DateTime 返回；如果输入无法解析，则返回零日期/日期时间值（1970-01-01 或 1970-01-01 00:00:00）。DateTime

### parseDateTimeBestEffortUS

`parseDateTimeBestEffortUS(time_string[, time_zone])`

适用于 1.1.0 起。将 time_string 转换为 DateTime 类型，对于存在歧义的情况，按美国日期格式习惯进行解析。DateTime

### parseDateTimeBestEffortUSOrNull

`parseDateTimeBestEffortUSOrNull(time_string[, time_zone])`

按美国格式优先的规则将 time_string 解析并返回为 DateTime 类型；如果输入无法解析，则返回 NULL。DateTime 或 NULL

### parseDateTimeBestEffortUSOrZero

`parseDateTimeBestEffortUSOrZero(time_string[, time_zone])`

适用于 1.1.0 起。将 time_string 按照美国格式偏好解析并返回为 DateTime；如果输入无法解析，则返回零值日期/日期时间（1970-01-01 或 1970-01-01 00:00:00）。DateTime

### parseDateTimeInJodaSyntax

`parseDateTimeInJodaSyntax(time_string, format[, timezone])`

适用于 23.3.0 起。返回一个根据 Joda 风格格式字符串从输入字符串解析得到的 DateTime 值。DateTime

示例 `SELECT parseDateTimeInJodaSyntax('2025-01-04 23:00:00', 'yyyy-MM-dd HH:mm:ss')`

### parseDateTimeInJodaSyntaxOrNull

`parseDateTimeInJodaSyntaxOrNull(time_string, format[, timezone])`

返回从输入字符串解析得到的 DateTime，如果解析失败则返回 NULL。Nullable(DateTime)

示例 `SELECT parseDateTimeInJodaSyntaxOrNull('2025-01-04 23:00:00', 'yyyy-MM-dd HH:mm:ss')`

### parseDateTimeInJodaSyntaxOrZero

`parseDateTimeInJodaSyntaxOrZero(time_string, format[, timezone])`

适用于 23.3.0 起。返回从输入字符串解析得到的 DateTime，如果解析失败则返回全零的 DateTime 值。DateTime

示例 `SELECT parseDateTimeInJodaSyntaxOrZero('2025-01-04 23:00:00', 'yyyy-MM-dd HH:mm:ss')`

### parseDateTimeOrNull

`parseDateTimeOrNull(time_string, format[, timezone])`

别名 str_to_date。返回从输入字符串解析得到的 DateTime，如果解析失败则返回 NULL。Nullable(DateTime)

示例 `SELECT parseDateTimeOrNull('2025-01-04+23:00:00', '%Y-%m-%d+%H:%i:%s')`

### parseDateTimeOrZero

`parseDateTimeOrZero(time_string, format[, timezone])`

适用于 23.3.0 起。返回从输入字符串解析得到的 DateTime，如果解析失败则返回全零的 DateTime 值。DateTime

示例 `SELECT parseDateTimeOrZero('2025-01-04+23:00:00', '%Y-%m-%d+%H:%i:%s')`

### reinterpret

`reinterpret(x, type)`

目标类型的值。Any

示例 `SELECT reinterpret(x'3108b4403108d4403108b4403108d440', 'Array(Float32)') AS string_to_array_of_Float32`

### reinterpretAsDate

`reinterpretAsDate(x)`

日期。Date

示例 `SELECT reinterpretAsDate(65), reinterpretAsDate('A')`

### reinterpretAsDateTime

`reinterpretAsDateTime(x)`

适用于 1.1.0 起。日期和时间。DateTime

示例 `SELECT reinterpretAsDateTime(65), reinterpretAsDateTime('A')`

### reinterpretAsFixedString

`reinterpretAsFixedString(x)`

包含表示 x 的字节的定长字符串值。FixedString

### reinterpretAsFloat32

`reinterpretAsFloat32(x)`

适用于 1.1.0 起。返回将 x 重新解释后的值。Float32

示例 `SELECT reinterpretAsUInt32(toFloat32(0.2)) AS x, reinterpretAsFloat32(x)`

### reinterpretAsFloat64

`reinterpretAsFloat64(x)`

适用于 1.1.0 起。返回按 Float64 重新解释后的值 x。Float64

示例 `SELECT reinterpretAsUInt64(toFloat64(0.2)) AS x, reinterpretAsFloat64(x)`

### reinterpretAsInt128

`reinterpretAsInt128(x)`

适用于 1.1.0 起。返回按 Int128 类型重解释后的值 x。Int128

### reinterpretAsInt16

`reinterpretAsInt16(x)`

适用于 1.1.0 起。返回按 Int16 类型重新解释后的 x 值。Int16

### reinterpretAsInt256

`reinterpretAsInt256(x)`

适用于 1.1.0 起。返回将 x 重新解释后的值。Int256

### reinterpretAsInt32

`reinterpretAsInt32(x)`

返回按 Int32 重新解释后的值 x。Int32

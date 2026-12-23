# type-conversion-functions · toInt128OrDefault 至 toIntervalWeek

> 在 ClickHouse 查 type-conversion-functions 的参数、写法或返回结果时读。

### toInt128OrDefault

`toInt128OrDefault(expr[, default])`

适用于 21.11.0 起。如果解析成功，则返回 Int128 类型的值；否则，如果提供了默认值则返回该默认值，未提供默认值时返回 0。Int128

示例 `SELECT toInt128OrDefault('-128', CAST('-1', 'Int128'))`

### toInt128OrNull

`toInt128OrNull(x)`

适用于 20.8.0 起。返回 Int128 类型的值，如果转换失败则返回 NULL。Int128 或 NULL

### toInt128OrZero

`toInt128OrZero(x)`

适用于 20.8.0 起。返回转换后的输入值；如果转换失败，则返回 0。Int128

示例 `SELECT toInt128OrZero('123')`

### toInt16

`toInt16(expr)`

返回一个 16 位整数值。Int16

### toInt16OrDefault

`toInt16OrDefault(expr[, default])`

适用于 21.11.0 起。解析成功时返回 Int16 类型的值；否则，如果传入了默认值，则返回默认值；如果未传入默认值，则返回 0。Int16

示例 `SELECT toInt16OrDefault('-16', CAST('-1', 'Int16'))`

### toInt16OrNull

`toInt16OrNull(x)`

适用于 1.1.0 起。返回 Int16 类型的值；如果转换失败，则返回 NULL。Int16 或 NULL

### toInt16OrZero

`toInt16OrZero(x)`

适用于 1.1.0 起。返回 Int16 类型的值，如果转换失败，则返回 0。Int16

### toInt256

`toInt256(expr)`

适用于 1.1.0 起。返回 256 位整数值。Int256

### toInt256OrDefault

`toInt256OrDefault(expr[, default])`

适用于 21.11.0 起。如果转换成功，则返回 Int256 类型的值；否则在传入默认值时返回该默认值，未传入默认值时返回 0。Int256

示例 `SELECT toInt256OrDefault('-256', CAST('-1', 'Int256'))`

### toInt256OrNull

`toInt256OrNull(x)`

适用于 20.8.0 起。返回 Int256 类型的值，如果转换失败则返回 NULL。Int256 或 NULL

### toInt256OrZero

`toInt256OrZero(x)`

适用于 20.8.0 起。返回转换后的值；如果转换失败，则返回 0。Int256

示例 `SELECT toInt256OrZero('123')`

### toInt32

`toInt32(expr)`

适用于 1.1.0 起。返回一个 32 位整数值。Int32

### toInt32OrDefault

`toInt32OrDefault(expr[, default])`

适用于 21.11.0 起。解析成功时返回 Int32 类型的值；否则在传入默认值时返回该默认值，未传入时返回 0。Int32

示例 `SELECT toInt32OrDefault('-32', CAST('-1', 'Int32'))`

### toInt32OrNull

`toInt32OrNull(x)`

适用于 1.1.0 起。返回 Int32 类型的值，若转换失败则返回 NULL。Int32 或 NULL

### toInt32OrZero

`toInt32OrZero(x)`

适用于 1.1.0 起。返回 Int32 类型的值；如果转换失败，则返回 0。Int32

### toInt64

`toInt64(expr)`

返回一个 64 位整数值。Int64

### toInt64OrDefault

`toInt64OrDefault(expr[, default])`

如果转换成功，则返回 Int64 类型的值；否则，如果提供了默认值，则返回该默认值；如果未提供，则返回 0。Int64

示例 `SELECT toInt64OrDefault('-64', CAST('-1', 'Int64'))`

### toInt64OrNull

`toInt64OrNull(x)`

适用于 1.1.0 起。返回 Int64 类型的值，如果转换失败则返回 NULL。Int64 或 NULL

### toInt64OrZero

`toInt64OrZero(x)`

返回转换后的值；如果转换失败，则返回 0。Int64

示例 `SELECT toInt64OrZero('123')`

### toInt8

`toInt8(expr)`

适用于 1.1.0 起。返回一个 8 位整数值。Int8

### toInt8OrDefault

`toInt8OrDefault(expr[, default])`

适用于 21.11.0 起。如果转换成功，则返回 Int8 类型的值；否则在传入默认值时返回该默认值，未传入默认值时返回 0。Int8

示例 `SELECT toInt8OrDefault('-8', CAST('-1', 'Int8'))`

### toInt8OrNull

`toInt8OrNull(x)`

适用于 1.1.0 起。返回 Int8 类型的值；如果转换失败，则返回 NULL。Int8 或 NULL

### toInt8OrZero

`toInt8OrZero(x)`

适用于 1.1.0 起。返回 Int8 类型的值，如果转换失败则返回 0。Int8

### toInterval

`toInterval(value, unit)`

适用于 25.4.0 起。

示例 `SELECT toDate('2025-01-01') + toInterval(number, 'day') AS dates`

### toIntervalDay

`toIntervalDay(n)`

返回一个长度为 n 天的区间值。Interval

示例 `SELECT date + interval_to_days AS result`

### toIntervalHour

`toIntervalHour(n)`

返回一个持续 n 小时的时间间隔。Interval

示例 `SELECT date + interval_to_hours AS result`

### toIntervalMicrosecond

`toIntervalMicrosecond(n)`

返回一个表示 n 微秒的区间。Interval

示例 `SELECT date + interval_to_microseconds AS result`

### toIntervalMillisecond

`toIntervalMillisecond(n)`

返回一个包含 n 毫秒的时间间隔。Interval

示例 `SELECT date + interval_to_milliseconds AS result`

### toIntervalMinute

`toIntervalMinute(n)`

适用于 1.1.0 起。返回一个长度为 n 分钟的时间间隔。Interval

示例 `SELECT date + interval_to_minutes AS result`

### toIntervalMonth

`toIntervalMonth(n)`

返回一个长度为 n 个月的区间。Interval

示例 `SELECT date + interval_to_month AS result`

### toIntervalNanosecond

`toIntervalNanosecond(n)`

返回一个时长为 n 纳秒的时间间隔。Interval

示例 `SELECT date + interval_to_nanoseconds AS result`

### toIntervalQuarter

`toIntervalQuarter(n)`

适用于 1.1.0 起。返回一个 n 个季度的时间间隔。Interval

示例 `SELECT date + interval_to_quarter AS result`

### toIntervalSecond

`toIntervalSecond(n)`

返回一个持续 n 秒的时间间隔（Interval 类型）。Interval

示例 `SELECT date + interval_to_seconds AS result`

### toIntervalWeek

`toIntervalWeek(n)`

返回一个 n 周的时间间隔。Interval

示例 `SELECT date + interval_to_week AS result`

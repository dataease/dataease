# type-conversion-functions · toIntervalYear 至 toUInt8OrZero

> 在 ClickHouse 查 type-conversion-functions 的参数、写法或返回结果时读。

### toIntervalYear

`toIntervalYear(n)`

适用于 1.1.0 起。返回一个长度为 n 年的时间间隔。Interval

示例 `SELECT date + interval_to_year AS result`

### toLowCardinality

`toLowCardinality(expr)`

适用于 18.12.0 起。返回将输入值转换为 LowCardinality 数据类型后的结果值。LowCardinality

示例 `SELECT toLowCardinality('1')`

### toString

`toString(value[, timezone])`

适用于 1.1.0 起。返回输入值的字符串表示形式。String

### toStringCutToZero

`toStringCutToZero(s)`

适用于 1.1.0 起。返回一个 String，其内容为第一个空字节之前的字符。String

### toTime

`toTime(x)`

适用于 1.1.0 起。返回转换后的值。Time

示例 `SELECT toTime('14:30:25')`

### toTime64

`toTime64(x)`

返回转换后的输入值，精度为微秒。Time64(6)

示例 `SELECT toTime64('14:30:25.123456')`

### toTime64OrNull

`toTime64OrNull(x)`

成功时返回 Time64 类型的值，否则返回 NULL。Time64 或 NULL

示例 `SELECT toTime64OrNull('12:30:45.123'), toTime64OrNull('invalid')`

### toTime64OrZero

`toTime64OrZero(x)`

适用于 25.6.0 起。成功时返回一个 Time64 值，否则返回 00:00:00.000。Time64

示例 `SELECT toTime64OrZero('12:30:45.123'), toTime64OrZero('invalid')`

### toTimeOrNull

`toTimeOrNull(x)`

适用于 1.1.0 起。转换成功时返回一个 Time 值，否则返回 NULL。Time 或 NULL

示例 `SELECT toTimeOrNull('12:30:45'), toTimeOrNull('invalid')`

### toTimeOrZero

`toTimeOrZero(x)`

适用于 1.1.0 起。如果转换成功，则返回一个 Time 类型的值，否则返回 00:00:00。Time

示例 `SELECT toTimeOrZero('12:30:45'), toTimeOrZero('invalid')`

### toUInt128

`toUInt128(expr)`

适用于 1.1.0 起。返回一个 128 位无符号整数值。UInt128

### toUInt128OrDefault

`toUInt128OrDefault(expr[, default])`

适用于 21.11.0 起。转换成功时返回 UInt128 类型的值；否则，如果传入了默认值则返回该默认值，未传入则返回 0。UInt128

示例 `SELECT toUInt128OrDefault('128', CAST('0', 'UInt128'))`

### toUInt128OrNull

`toUInt128OrNull(x)`

适用于 21.6.0 起。返回 UInt128 类型的值，如果转换失败则返回 NULL。UInt128 或 NULL

### toUInt128OrZero

`toUInt128OrZero(x)`

适用于 1.1.0 起。返回 UInt128 类型的值，如果转换失败则返回 0。UInt128

### toUInt16

`toUInt16(expr)`

返回一个 16 位无符号整数值。UInt16

### toUInt16OrDefault

`toUInt16OrDefault(expr[, default])`

适用于 21.11.0 起。如果转换成功，则返回 UInt16 类型的值；否则，如果传入了默认值则返回该默认值，未传入则返回 0。UInt16

示例 `SELECT toUInt16OrDefault('16', CAST('0', 'UInt16'))`

### toUInt16OrNull

`toUInt16OrNull(x)`

适用于 1.1.0 起。返回 UInt16 类型的值，如果转换失败则返回 NULL。UInt16 或 NULL

### toUInt16OrZero

`toUInt16OrZero(x)`

适用于 1.1.0 起。返回 UInt16 类型的值，如果转换不成功则返回 0。UInt16

### toUInt256

`toUInt256(expr)`

返回一个 256 位无符号整数值。UInt256

### toUInt256OrDefault

`toUInt256OrDefault(expr[, default])`

适用于 21.11.0 起。如果转换成功，则返回 UInt256 类型的值；否则，如果传入了默认值，则返回默认值，否则返回 0。UInt256

示例 `SELECT toUInt256OrDefault('-256', CAST('0', 'UInt256'))`

### toUInt256OrNull

`toUInt256OrNull(x)`

适用于 20.8.0 起。返回 UInt256 类型的值，如果转换失败则返回 NULL。UInt256 或 NULL

### toUInt256OrZero

`toUInt256OrZero(x)`

适用于 20.8.0 起。返回 UInt256 类型的值，如果转换失败则返回 0。UInt256

### toUInt32

`toUInt32(expr)`

返回一个 32 位无符号整数值。UInt32

### toUInt32OrDefault

`toUInt32OrDefault(expr[, default])`

适用于 21.11.0 起。如果解析成功，则返回 UInt32 类型的值；否则，如果传入了默认值则返回该默认值，如果未传入则返回 0。UInt32

示例 `SELECT toUInt32OrDefault('32', CAST('0', 'UInt32'))`

### toUInt32OrNull

`toUInt32OrNull(x)`

适用于 1.1.0 起。返回 UInt32 类型的值，如果转换不成功则返回 NULL。UInt32 或 NULL

### toUInt32OrZero

`toUInt32OrZero(x)`

适用于 1.1.0 起。返回 UInt32 类型的值，如果转换失败则返回 0。UInt32

### toUInt64

`toUInt64(expr)`

适用于 1.1.0 起。返回一个 64 位无符号整数值。UInt64

### toUInt64OrDefault

`toUInt64OrDefault(expr[, default])`

如果转换成功，返回 UInt64 类型的值；否则，如果传入了默认值则返回该默认值，否则返回 0。UInt64

示例 `SELECT toUInt64OrDefault('64', CAST('0', 'UInt64'))`

### toUInt64OrNull

`toUInt64OrNull(x)`

适用于 1.1.0 起。返回 UInt64 类型的值，如果转换失败则返回 NULL。UInt64 或 NULL

### toUInt64OrZero

`toUInt64OrZero(x)`

适用于 1.1.0 起。返回 UInt64 类型的值，如果转换失败则返回 0。UInt64

### toUInt8

`toUInt8(expr)`

适用于 1.1.0 起。返回一个 8 位无符号整数值。UInt8

### toUInt8OrDefault

`toUInt8OrDefault(expr[, default])`

适用于 21.11.0 起。如果转换成功，返回类型为 UInt8 的值；否则，如果传入了默认值则返回该默认值，如果未传入则返回 0。UInt8

示例 `SELECT toUInt8OrDefault('8', CAST('0', 'UInt8'))`

### toUInt8OrNull

`toUInt8OrNull(x)`

返回 UInt8 类型的值，如果转换失败则返回 NULL。UInt8 或 NULL

### toUInt8OrZero

`toUInt8OrZero(x)`

适用于 1.1.0 起。返回 UInt8 类型的值，如果转换失败则返回 0。UInt8

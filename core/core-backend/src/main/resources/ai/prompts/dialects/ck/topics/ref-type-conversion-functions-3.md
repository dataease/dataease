# type-conversion-functions · reinterpretAsInt64 至 toDateTimeOrNull

> 在 ClickHouse 查 type-conversion-functions 的参数、写法或返回结果时读。

### reinterpretAsInt64

`reinterpretAsInt64(x)`

返回按 Int64 类型重新解释后的值 x，类型为 Int64。

### reinterpretAsInt8

`reinterpretAsInt8(x)`

适用于 1.1.0 起。返回将 x 重解释后的值。Int8

### reinterpretAsString

`reinterpretAsString(x)`

适用于 1.1.0 起。由表示 x 的字节组成的字符串。String

### reinterpretAsUInt128

`reinterpretAsUInt128(x)`

适用于 1.1.0 起。返回按 UInt128 重新解释后的值 x。UInt128

### reinterpretAsUInt16

`reinterpretAsUInt16(x)`

适用于 1.1.0 起。返回重新解释后的 x 值。UInt16

### reinterpretAsUInt256

`reinterpretAsUInt256(x)`

适用于 1.1.0 起。返回将 x 重新解释后的值。UInt256

### reinterpretAsUInt32

`reinterpretAsUInt32(x)`

适用于 1.1.0 起。返回对 x 重新解释后的值。UInt32

### reinterpretAsUInt64

`reinterpretAsUInt64(x)`

适用于 1.1.0 起。返回按上述方式重新解释后的 x 值。UInt64

### reinterpretAsUInt8

`reinterpretAsUInt8(x)`

返回重新解释后的值 x，类型为 UInt8。

### reinterpretAsUUID

`reinterpretAsUUID(fixed_string)`

适用于 1.1.0 起。UUID 类型的值。UUID

示例 `SELECT reinterpretAsUUID(reverse(unhex('000102030405060708090a0b0c0d0e0f')))`

### toBFloat16

`toBFloat16(expr)`

返回一个 16 位 brain floating point（BFloat16）值。BFloat16

### toBFloat16OrNull

`toBFloat16OrNull(x)`

适用于 1.1.0 起。返回一个 16 位 BFloat16 浮点值，否则返回 NULL。BFloat16 或 NULL

示例 `SELECT toBFloat16OrNull('0x5E'), -- unsupported arguments`

### toBFloat16OrZero

`toBFloat16OrZero(x)`

适用于 1.1.0 起。返回 16 位 brain-float 浮点值，否则返回 0。BFloat16

示例 `SELECT toBFloat16OrZero('0x5E'), -- unsupported arguments`

### toBool

`toBool(expr)`

根据参数求值结果返回 true 或 false。Bool

### toDate

`toDate(x)`

返回转换后的值。Date

示例 `SELECT toDate('2025-04-15')`

### toDate32

`toDate32(expr)`

返回日历日期。Date32

示例 `SELECT toDate32('2025-01-01') AS value, toTypeName(value)`

### toDate32OrDefault

`toDate32OrDefault(expr[, default])`

适用于 21.11.0 起。如果转换成功，则返回类型为 Date32 的值；否则，如果传入了默认值则返回该默认值，如果未传入则返回 1900-01-01。Date32

示例 `SELECT toDate32OrDefault('1930-01-01', toDate32('2020-01-01'))`

### toDate32OrNull

`toDate32OrNull(x)`

成功时返回一个 Date32 类型的值，否则返回 NULL。Date32 或 NULL

示例 `SELECT toDate32OrNull('2025-01-01'), toDate32OrNull('invalid')`

### toDate32OrZero

`toDate32OrZero(x)`

成功时返回一个 Date32 值，否则返回 Date32 的下界值 (1900-01-01)。Date32

示例 `SELECT toDate32OrZero('2025-01-01'), toDate32OrZero('')`

### toDateOrDefault

`toDateOrDefault(expr[, default])`

适用于 21.11.0 起。解析成功时返回 Date 类型的值；否则，如果提供了默认值则返回该默认值，如果未提供则返回 1970-01-01。Date

示例 `SELECT toDateOrDefault('2022-12-30')`

### toDateOrNull

`toDateOrNull(x)`

转换成功时返回一个 Date 值，否则返回 NULL。Date 或 NULL

示例 `SELECT toDateOrNull('2025-12-30'), toDateOrNull('invalid')`

### toDateOrZero

`toDateOrZero(x)`

适用于 1.1.0 起。成功时返回 Date 类型的值，否则返回 Date 类型的下界（1970-01-01）。Date

示例 `SELECT toDateOrZero('2025-12-30'), toDateOrZero('')`

### toDateTime

`toDateTime(expr[, time_zone])`

适用于 1.1.0 起。返回一个 DateTime 类型的值。

示例 `SELECT toDateTime('2025-01-01 00:00:00'), toDateTime(1735689600, 'UTC')`

### toDateTime32

`toDateTime32(x[, timezone])`

适用于 20.9.0 起。返回转换后的输入值。DateTime

示例 `SELECT toDateTime64('2025-01-01 00:00:00.000', 3) AS value, toTypeName(value)`

### toDateTime64

`toDateTime64(expr, scale[, timezone])`

返回带有子秒级精度的日历日期和时间。DateTime64

示例 `SELECT toDateTime64('2025-01-01 00:00:00.000', 3) AS value, toTypeName(value)`

### toDateTime64OrDefault

`toDateTime64OrDefault(expr, scale[, timezone, default])`

成功时返回 DateTime64 类型的值，否则如果提供了默认值则返回该默认值；如果未提供则返回 1970-01-01 00:00:00.000。DateTime64

示例 `SELECT toDateTime64OrDefault('1976-10-18 00:00:00.30', 3)`

### toDateTime64OrNull

`toDateTime64OrNull(x)`

适用于 20.1.0 起。转换成功时返回一个 DateTime64 值，否则返回 NULL。DateTime64 或 NULL

示例 `SELECT toDateTime64OrNull('2025-12-30 13:44:17.123'), toDateTime64OrNull('invalid')`

### toDateTime64OrZero

`toDateTime64OrZero(x)`

成功时返回一个 DateTime64 值，否则返回 DateTime64 的下界值（1970-01-01 00:00:00.000）。DateTime64

示例 `SELECT toDateTime64OrZero('2025-12-30 13:44:17.123'), toDateTime64OrZero('invalid')`

### toDateTimeOrDefault

`toDateTimeOrDefault(expr[, timezone, default])`

适用于 21.11.0 起。解析成功时返回 DateTime 类型的值；否则，如果提供了默认值则返回该默认值，如果未提供则返回 1970-01-01 00:00:00。DateTime

示例 `SELECT toDateTimeOrDefault('2022-12-30 13:44:17')`

### toDateTimeOrNull

`toDateTimeOrNull(x)`

适用于 1.1.0 起。转换成功时返回一个 DateTime 值，否则返回 NULL。DateTime 或 NULL

示例 `SELECT toDateTimeOrNull('2025-12-30 13:44:17'), toDateTimeOrNull('invalid')`

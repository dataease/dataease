# type-conversion-functions · toDateTimeOrZero 至 toInt128

> 在 ClickHouse 查 type-conversion-functions 的参数、写法或返回结果时读。

### toDateTimeOrZero

`toDateTimeOrZero(x)`

适用于 1.1.0 起。成功时返回一个 DateTime 值，否则返回 DateTime 的下界（1970-01-01 00:00:00）。DateTime

示例 `SELECT toDateTimeOrZero('2025-12-30 13:44:17'), toDateTimeOrZero('invalid')`

### toDecimal128

`toDecimal128(expr, S)`

适用于 18.12.0 起。返回类型为 Decimal(38, S) 的值。Decimal128(S)

### toDecimal128OrDefault

`toDecimal128OrDefault(expr, S[, default])`

适用于 21.11.0 起。解析成功时返回类型为 Decimal(38, S) 的值，否则返回传入的默认值（如未传入则返回 0）。Decimal128(S)

示例 `SELECT toDecimal128OrDefault(toString(1/42), 18)`

### toDecimal128OrNull

`toDecimal128OrNull(expr, S)`

适用于 20.1.0 起。成功时返回一个 Decimal(38, S) 值，否则返回 NULL。Decimal128(S) 或 NULL

示例 `SELECT toDecimal128OrNull('42.7', 2), toDecimal128OrNull('invalid', 2)`

### toDecimal128OrZero

`toDecimal128OrZero(expr, S)`

适用于 20.1.0 起。成功时返回 Decimal(38, S) 类型的值，否则返回 0。Decimal128(S)

示例 `SELECT toDecimal128OrZero('42.7', 2), toDecimal128OrZero('invalid', 2)`

### toDecimal256

`toDecimal256(expr, S)`

适用于 20.8.0 起。返回 Decimal(76, S) 类型的值。Decimal256(S)

### toDecimal256OrDefault

`toDecimal256OrDefault(expr, S[, default])`

适用于 21.11.0 起。如果解析成功，返回类型为 Decimal(76, S) 的值；否则，如果传入了默认值则返回该默认值，未传入则返回 0。Decimal256(S)

示例 `SELECT toDecimal256OrDefault(toString(1/42), 76)`

### toDecimal256OrNull

`toDecimal256OrNull(expr, S)`

适用于 20.8.0 起。转换成功时返回一个 Decimal(76, S) 值，否则返回 NULL。Decimal256(S) 或 NULL

示例 `SELECT toDecimal256OrNull('42.7', 2), toDecimal256OrNull('invalid', 2)`

### toDecimal256OrZero

`toDecimal256OrZero(expr, S)`

适用于 20.8.0 起。成功时返回一个 Decimal(76, S) 值，否则返回 0。Decimal256(S)

示例 `SELECT toDecimal256OrZero('42.7', 2), toDecimal256OrZero('invalid', 2)`

### toDecimal32

`toDecimal32(expr, S)`

适用于 18.12.0 起。返回 Decimal(9, S) 类型的值。Decimal32(S)

### toDecimal32OrDefault

`toDecimal32OrDefault(expr, S[, default])`

适用于 21.11.0 起。转换成功时返回类型为 Decimal(9, S) 的值；否则，如果传入了默认值则返回该默认值，未传入时返回 0。Decimal32(S)

示例 `SELECT toDecimal32OrDefault(toString(0.0001), 5)`

### toDecimal32OrNull

`toDecimal32OrNull(expr, S)`

转换成功时返回 Decimal(9, S) 值，否则返回 NULL。Decimal32(S) 或 NULL

示例 `SELECT toDecimal32OrNull('42.7', 2), toDecimal32OrNull('invalid', 2)`

### toDecimal32OrZero

`toDecimal32OrZero(expr, S)`

适用于 20.1.0 起。成功时返回 Decimal(9, S) 值，否则返回 0。Decimal32(S)

示例 `SELECT toDecimal32OrZero('42.7', 2), toDecimal32OrZero('invalid', 2)`

### toDecimal64

`toDecimal64(expr, S)`

适用于 18.12.0 起。返回一个 Decimal 值。Decimal(18, S)

### toDecimal64OrDefault

`toDecimal64OrDefault(expr, S[, default])`

适用于 21.11.0 起。解析成功时返回类型为 Decimal(18, S) 的值；否则，如果传入了默认值则返回该默认值，否则返回 0。Decimal64(S)

示例 `SELECT toDecimal64OrDefault(toString(0.0001), 18)`

### toDecimal64OrNull

`toDecimal64OrNull(expr, S)`

适用于 20.1.0 起。成功时返回一个 Decimal(18, S) 值，否则返回 NULL。Decimal64(S) 或 NULL

示例 `SELECT toDecimal64OrNull('42.7', 2), toDecimal64OrNull('invalid', 2)`

### toDecimal64OrZero

`toDecimal64OrZero(expr, S)`

适用于 20.1.0 起。成功时返回一个 Decimal(18, S) 值，否则返回 0。Decimal64(S)

示例 `SELECT toDecimal64OrZero('42.7', 2), toDecimal64OrZero('invalid', 2)`

### toDecimalString

`toDecimalString(number, scale)`

适用于 23.3.0 起。返回该数字的字符串表示形式，小数位数与指定值完全一致。String

示例 `SELECT toDecimalString(2.1456, 2)`

### toFixedString

`toFixedString(s, N)`

返回一个长度为 N 的 FixedString。FixedString(N)

示例 `SELECT toFixedString('foo', 8) AS s`

### toFloat32

`toFloat32(expr)`

适用于 1.1.0 起。返回一个 32 位浮点数值。Float32

### toFloat32OrDefault

`toFloat32OrDefault(expr[, default])`

适用于 21.11.0 起。如果转换成功，返回 Float32 类型的值；否则，如果传入了默认值则返回该默认值，未传入默认值时返回 0。Float32

示例 `SELECT toFloat32OrDefault('8', CAST('0', 'Float32'))`

### toFloat32OrNull

`toFloat32OrNull(x)`

适用于 1.1.0 起。转换成功时返回 32 位浮点数值，否则返回 NULL。Float32 或 NULL

### toFloat32OrZero

`toFloat32OrZero(x)`

适用于 1.1.0 起。转换成功时返回 32 位浮点数值，否则返回 0。Float32

### toFloat64

`toFloat64(expr)`

适用于 1.1.0 起。返回一个 64 位浮点数。Float64

### toFloat64OrDefault

`toFloat64OrDefault(expr[, default])`

适用于 21.11.0 起。转换成功时返回 Float64 类型的值；否则，如果传入了默认值则返回该默认值，如果未传入默认值则返回 0。Float64

示例 `SELECT toFloat64OrDefault('8', CAST('0', 'Float64'))`

### toFloat64OrNull

`toFloat64OrNull(x)`

适用于 1.1.0 起。如果转换成功，则返回 64 位浮点数值，否则返回 NULL。Float64 或 NULL

### toFloat64OrZero

`toFloat64OrZero(x)`

成功时返回一个 64 位浮点数值，否则返回 0。Float64

### toInt128

`toInt128(expr)`

适用于 1.1.0 起。返回一个 128 位整数值。Int128

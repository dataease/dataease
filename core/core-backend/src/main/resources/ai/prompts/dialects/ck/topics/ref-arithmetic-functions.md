# arithmetic-functions · abs 至 positiveModuloOrNull

> 在 ClickHouse 查 arithmetic-functions 的参数、写法或返回结果时读。

### abs

`abs(x)`

适用于 1.1.0 起。x 的绝对值

示例 `SELECT abs(-0.5)`

### avg2

`avg2(x1, x2])`

返回所提供参数的平均值，并提升为最大兼容类型。

示例 `SELECT avg2(toUInt8(3), 1.0) AS result, toTypeName(result) AS type`

### byteSwap

`byteSwap(x)`

适用于 23.10.0 起。返回字节顺序反转后的 x。(U)Int*

示例 `SELECT byteSwap(3351772109)`

### divide

`divide(x, y)`

x 除以 y 的商

示例 `SELECT divide(25,5) AS quotient, toTypeName(quotient)`

### divideDecimal

`divideDecimal(x, y[, result_scale])`

适用于 22.12.0 起。在指定刻度下执行除法运算的结果。Decimal256

示例 `SELECT toDecimal64(-12, 1) / toDecimal32(2.1, 1)`

### divideOrNull

`divideOrNull(x, y)`

适用于 25.5.0 起。x 除以 y 的商，或 NULL。

示例 `SELECT divideOrNull(25, 0)`

### gcd

`gcd(x, y)`

适用于 1.1.0 起。x 和 y 的最大公约数。

示例 `SELECT gcd(12, 18)`

### ifNotFinite

`ifNotFinite(x,y)`

* 当 x 为有限值时，返回 x。

示例 `SELECT 1/0 AS infimum, ifNotFinite(infimum,42)`

### intDiv

`intDiv(x, y)`

适用于 1.1.0 起。x 和 y 的整数除法结果

示例 `SELECT intDiv(toFloat64(1), 0.001) AS res, toTypeName(res)`

### intDivOrNull

`intDivOrNull(x, y)`

适用于 25.5.0 起。x 除以 y 的整数除法结果，或 NULL。

示例 `SELECT intDivOrNull(1, 0)`

### intDivOrZero

`intDivOrZero(a, b)`

对 a 和 b 进行整数除法的结果，或零。

示例 `SELECT intDivOrZero(1, 0)`

### isFinite

`isFinite(x)`

适用于 1.1.0 起。如果 x 不是无穷大且不是 NaN，则返回 1，否则返回 0。

示例 `SELECT isFinite(inf)`

### isInfinite

`isInfinite(x)`

适用于 1.1.0 起。如果 x 为无穷大则返回 1，否则返回 0 (包括 NaN 情况) 。

### isNaN

`isNaN(x)`

适用于 1.1.0 起。若为 NaN 返回 1，否则返回 0

示例 `SELECT isNaN(NaN)`

### lcm

`lcm(x, y)`

适用于 1.1.0 起。返回 x 和 y 的最小公倍数。(U)Int*

示例 `SELECT lcm(6, 8)`

### max2

`max2(x, y)`

返回 x 和 y 中较大的值。Float64

示例 `SELECT max2(-1, 2)`

### midpoint

`midpoint(x1[, x2, ...])`

适用于 25.11.0 起。返回所提供参数的平均值，结果会提升为兼容的最大类型。

示例 `SELECT midpoint(1, toUInt8(3), 0.5) AS result, toTypeName(result) AS type`

### min2

`min2(x, y)`

适用于 21.11.0 起。返回 x 和 y 中较小的一个值。Float64

示例 `SELECT min2(-1, 2)`

### minus

`minus(x, y)`

适用于 1.1.0 起。x 减 y

示例 `SELECT minus(10, 5)`

### modulo

`modulo(a, b)`

适用于 1.1.0 起。别名 mod。a % b 的余数

示例 `SELECT modulo(5, 2)`

### moduloLegacy

`moduloLegacy(a, b)`

适用于 1.1.0 起。返回除法余数。(U)Int* 或 Float*

示例 `SELECT moduloLegacy(10, 3)`

### moduloOrNull

`moduloOrNull(x, y)`

适用于 25.5.0 起。别名 modOrNull。返回 x 除以 y 的余数，当除数为零时返回 null 值。

示例 `SELECT moduloOrNull(5, 0)`

### moduloOrZero

`moduloOrZero(a, b)`

适用于 20.3.0 起。返回 a % b 的余数，当除数为 0 时返回 0。

示例 `SELECT moduloOrZero(5, 0)`

### multiply

`multiply(x, y)`

返回 x 和 y 的乘积。

示例 `SELECT multiply(5,5)`

### multiplyDecimal

`multiplyDecimal(a, b[, result_scale])`

适用于 22.12.0 起。按指定小数精度进行乘法运算的结果。类型：Decimal256

示例 `SELECT multiplyDecimal(toDecimal256(-12, 0), toDecimal32(-2.1, 1), 1)`

### negate

`negate(x)`

返回 -x (即 x 的相反数)

示例 `SELECT negate(10)`

### plus

`plus(x, y)`

适用于 1.1.0 起。返回 x 和 y 的和。

示例 `SELECT plus(5,5)`

### positiveModulo

`positiveModulo(x, y)`

别名 positive_modulo, pmod。返回 x 与不大于 x 且可被 y 整除的最近的整数之间的差值。

示例 `SELECT positiveModulo(-1, 10)`

### positiveModuloOrNull

`positiveModuloOrNull(x, y)`

适用于 25.5.0 起。别名 positive_modulo_or_null, pmodOrNull。返回 x 与不大于 x 且能被 y 整除的最近整数之间的差值；当除数为零时返回 null。

示例 `SELECT positiveModuloOrNull(5, 0)`

# math-functions · acos 至 widthBucket

> 在 ClickHouse 查 math-functions 的参数、写法或返回结果时读。

### acos

`acos(x)`

返回 x 的反双曲余弦值，类型为 Float*

示例 `SELECT acos(0.5)`

### acosh

`acosh(x)`

返回以弧度表示的角度。取值范围：0 ≤ acosh(x) < +∞。Float64

示例 `SELECT acosh(1)`

### asin

`asin(x)`

返回给定参数 x 的反正弦值 Float64

示例 `SELECT asin(1.0) = pi() / 2, sin(asin(1)), asin(sin(1))`

### asinh

`asinh(x)`

返回以弧度表示的角度值。取值范围：-∞ < asinh(x) < +∞。Float64

示例 `SELECT asinh(0)`

### atan

`atan(x)`

返回 x 的反正切值。Float*

示例 `SELECT atan(1)`

### atan2

`atan2(y, x)`

适用于 20.12.0 起。返回弧度制角度 θ，满足 -π < θ ≤ π，类型为 Float64

示例 `SELECT atan2(1, 1)`

### atanh

`atanh(x)`

适用于 20.12.0 起。返回以弧度表示的角度。取值范围：-∞ &lt; atanh(x) &lt; +∞，类型为 Float64

示例 `SELECT atanh(0)`

### cbrt

`cbrt(x)`

返回 x 的立方根。Float*

示例 `SELECT cbrt(8)`

### cos

`cos(x)`

返回 x 的双曲余弦值。Float*

示例 `SELECT cos(0)`

### cosh

`cosh(x)`

返回的值位于区间：1 ≤ cosh(x) < +∞ Float64

示例 `SELECT cosh(0)`

### degrees

`degrees(x)`

返回 x 对应的角度值 (以度为单位) 。Float64

示例 `SELECT degrees(3.141592653589793)`

### e

`e()`

适用于 1.1.0 起。以 Float64 类型返回欧拉常数

示例 `SELECT e()`

### erf

`erf(x)`

适用于 1.1.0 起。返回误差函数值，类型为 Float*

示例 `SELECT erf(3 / sqrt(2))`

### erfc

`erfc(x)`

适用于 1.1.0 起。返回互补误差函数的值 Float*

示例 `SELECT erfc(0)`

### exp

`exp(x)`

返回 e^x，类型为 Float*

示例 `SELECT round(exp(-1), 4)`

### exp10

`exp10(x)`

适用于 1.1.0 起。返回 10^x，类型为 Float*

示例 `SELECT exp10(2)`

### exp2

`exp2(x)`

适用于 1.1.0 起。返回 2^x，类型为 Float*

示例 `SELECT exp2(3)`

### factorial

`factorial(n)`

适用于 22.11.0 起。返回输入值的阶乘，类型为 UInt64。对于输入为 0 或任意负值时，返回 1。UInt64

### hypot

`hypot(x, y)`

适用于 20.12.0 起。返回直角三角形的斜边长度。Float64

示例 `SELECT hypot(1, 1)`

### intExp10

`intExp10(x)`

适用于 1.1.0 起。返回 10^x 的值。UInt64

示例 `SELECT intExp10(2)`

### intExp2

`intExp2(x)`

返回 2^x 的结果。UInt64

示例 `SELECT intExp2(3)`

### isPrime

`isPrime(n)`

适用于 26.5.0 起。如果 n 是质数，则返回 1；否则返回 0。UInt8

示例 `SELECT isPrime(17)`

### isProbablePrime

`isProbablePrime(n[, rounds])`

适用于 26.5.0 起。如果 n 可能为质数，则返回 1；如果 n 确定为合数，则返回 0。UInt8

示例 `SELECT isProbablePrime(17)`

### lgamma

`lgamma(x)`

返回 x 的伽马函数的对数值。Float*

示例 `SELECT lgamma(5)`

### log

`log(x)`

别名 ln。返回 x 的自然对数。Float*

示例 `SELECT log(10)`

### log10

`log10(x)`

适用于 1.1.0 起。返回 x 的十进制对数。Float*

示例 `SELECT log10(100)`

### log1p

`log1p(x)`

返回值的范围：-∞ &lt; log1p(x) &lt; +∞ Float64

示例 `SELECT log1p(0)`

### log2

`log2(x)`

返回 x 的二进制对数。Float*

示例 `SELECT log2(8)`

### pi

`pi()`

适用于 1.1.0 起。返回常数 π，类型为 Float64

示例 `SELECT pi()`

### pow

`pow(x, y)`

适用于 1.1.0 起。别名 power。返回 x^y，类型为 Float64

示例 `SELECT pow(2, 3)`

### proportionsZTest

`proportionsZTest(successes_x, successes_y, trials_x, trials_y, conf_level, pool_type)`

适用于 22.3.0 起。返回一个包含以下内容的 tuple：z_stat (Z 统计量) 、p_val (P 值) 、ci_low (置信区间下限) 、ci_high (置信区间上限) 。Tuple(Float64, Float64, Float64, Float64)

示例 `SELECT proportionsZTest(10, 11, 100, 101, 0.95, 'unpooled')`

### radians

`radians(x)`

返回以弧度为单位的值 Float64

示例 `SELECT radians(180)`

### sigmoid

`sigmoid(x)`

适用于 20.1.0 起。返回输入值的 sigmoid 函数值，范围为 (0, 1)。Float64

示例 `SELECT sigmoid(0)`

### sign

`sign(x)`

当 x < 0 时返回 -1，当 x = 0 时返回 0，当 x > 0 时返回 1。返回类型为 Int8

示例 `SELECT sign(0)`

### sin

`sin(x)`

返回 x 的正弦值。

示例 `SELECT sin(1.23)`

### sinh

`sinh(x)`

返回值的取值范围：-∞ &lt; sinh(x) &lt; +∞ Float64

示例 `SELECT sinh(0)`

### sqrt

`sqrt(x)`

返回 x 的平方根 Float*

示例 `SELECT sqrt(16)`

### tan

`tan(x)`

返回 x 的双曲正切值。Float*

示例 `SELECT tan(0)`

### tanh

`tanh(x)`

返回值范围：-1 &lt; tanh(x) &lt; 1，类型为 Float*

示例 `SELECT tanh(0)`

### tgamma

`tgamma(x)`

返回伽马函数的值 Float*

示例 `SELECT tgamma(5)`

### widthBucket

`widthBucket(operand, low, high, count)`

适用于 23.3.0 起。别名 width_bucket。返回桶编号，类型为整数。若 operand &lt; low，返回 0；若 operand &gt;= high，返回 count+1。UInt8/16/32/64

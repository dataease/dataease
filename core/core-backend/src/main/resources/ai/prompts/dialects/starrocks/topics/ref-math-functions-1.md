# math functions · abs 至 rand, random

> 在 StarRocks 3.5 查询 math functions 的参数、写法或返回值时读。

### abs

`ABS(x)`

返回 `x` 的绝对值。如果输入值为 NULL，则返回 NULL。

示例 `select abs(-1)`

### acos

`DOUBLE acos(DOUBLE arg)`

返回 `x` 的反余弦值（单位为弧度）。`x` 为 DOUBLE 类型的数值。

### asin

`DOUBLE asin(DOUBLE arg)`

返回 `x` 的反正弦值（单位为弧度）。`x` 为 DOUBLE 类型的数值。

### atan

`DOUBLE atan(DOUBLE arg)`

返回 `x` 的反正切值（单位为弧度），`x` 为 DOUBLE 类型的数值。

### atan2

`ATAN2(x,y)`

通过使用两个参数的符号确定象限，计算 x/y 的反正切的主值，返回值在 [-π, π] 范围内。

示例 `select atan2(-0.8,2)`

### bin

`bin(arg)`

将参数`x`转成二进制。

示例 `select bin(3)`

### cbrt

`DOUBLE cbrt(DOUBLE arg)`

计算参数的立方根。

示例 `select cbrt(8)`

### ceil, dceil

`ceil(arg)`

返回大于或等于 `x` 的最小整数。

### ceiling

`ceiling(arg)`

返回大于或等于 `x` 的最小整数。

示例 `select ceiling(3.14)`

### conv

`CONV(x,y,z)`

对输入的参数 `x` 进行进制转换。

示例 `select conv(8,10,2)`

### cos

`DOUBLE cos(DOUBLE arg)`

求参数 `x` 的余弦值。

### cosh

`DOUBLE cosh(DOUBLE arg)`

计算输入数值的双曲余弦值。

### cosine_similarity

`cosine_similarity(a, b)`

计算两个向量的余弦夹角来评估向量之间的相似度。

### cosine_similarity_norm

`cosine_similarity_norm(a, b)`

计算两个归一化向量的余弦夹角来评估向量之间的相似度。该函数假设向量已经做过归一化。如果您需要在计算前对向量做归一化处理，可以使用 cosine_similarity 函数。

### cot

`COT(x)`

求参数 `x` 的余切值，`x` 是弧度。如果输入值为 `0` 或者 `NULL`，则返回 `NULL`。

示例 `select cot(3.1415926/2)`

### degrees

`DEGREES(x)`

将参数 `x` 转成角度，`x` 是弧度。

示例 `select degrees(3.1415926535898)`

### divide

`divide(x, y)`

除法函数，返回 `x` 除以 `y` 的结果，如果 `y` 为 0，则返回null。

### e

`E()`

返回自然对数函数的底数。

示例 `select e()`

### exp,dexp

`EXP(x)`

返回 e 的 `x` 次幂，也被称为自然指数函数。

### floor, dfloor

`FLOOR(x)`

返回不大于 `x` 的最大整数值。

### fmod

`fmod(dividend,devisor)`

取模函数，返回两个数相除之后的浮点余数。

示例 `select fmod(3.14,3.14)`

### greatest

`GREATEST(expr1,...)`

返回多个输入参数中的最大值。

示例 `select greatest(3)`

### least

`LEAST(expr1,...)`

返回多个输入参数中的最小值。

示例 `select least(3)`

### ln, dlog1, log

`ln(arg)`

`log(arg)`

`dlog1(arg)`

返回参数 `x` 的自然对数，以 e 为底数。

### log

`log([base,] arg)`

返回以 `base` 为底数的 `x` 的对数。如果未指定 `base`，则该函数等同于 ln()。

示例 `select log(2,8)`

### log10, dlog10

`log10(arg)`

返回以 10 为底数的 `x` 的对数。

### log2

`log2(arg)`

返回以 2 为底数的 `x` 的对数。

示例 `select log2(8)`

### mod

`mod(dividend, divisor)`

取模函数，返回两个数相除之后的余数。

示例 `select mod(3.14,3.14)`

### multiply

`multiply(arg1, arg2)`

计算参数 `arg1` 与 `arg2` 的乘积。

### negative

`negative(arg)`

对参数 `x` 取其负数作为结果输出。

示例 `select negative(3)`

### pi

`pi()`

返回圆周率。

示例 `select pi()`

### pmod

`pmod(dividend, divisor)`

取模函数，返回两个数相除之后的正余数。

示例 `select pmod(3.14,3.14)`

### positive

`POSITIVE(x)`

返回表达式 `x` 的结果。

示例 `select positive(3)`

### pow, power, dpow, fpow

`POW(x,y);POWER(x,y)`

返回参数 `x` 的 `y` 次方。

### radians

`RADIANS(degrees)`

将角度转换为弧度。

示例 `SELECT RADIANS(90)`

### rand, random

`RAND(x)`

返回一个 0 (包含) 到 1（不包含）之间的随机浮点数。

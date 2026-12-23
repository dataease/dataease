# Impala 数学、对数与舍入

> 在 Apache Impala 4.5.0 计算绝对值、三角函数、幂、进制、舍入或取整时读。

## ABS

绝对值。整数重载可提升结果类型以容纳负数绝对值。

`(BIGINT)` / `(INT)` → `BIGINT`。`(DOUBLE)` → `DOUBLE`。`(FLOAT)` → `FLOAT`。`(SMALLINT)` → `INT`。`(TINYINT)` → `SMALLINT`。`(DECIMAL)` → `DECIMAL`

示例 `ABS(-3)`

## UDF_ABS

示例 UDF 形式的双精度绝对值。

`(DOUBLE)` → `DOUBLE`

示例 `UDF_ABS(-3.0)`

## PI / UDF_PI

圆周率。

`()` → `DOUBLE`

示例 `PI()`

## E

自然对数的底。

`()` → `DOUBLE`

示例 `E()`

## SIGN

返回符号（-1、0 或 1）。

`(DOUBLE)` → `DOUBLE`

示例 `SIGN(-3)`

## SIN

弧度的正弦。

`(DOUBLE)` → `DOUBLE`

示例 `SIN(0.5)`

## COS

弧度的余弦。

`(DOUBLE)` → `DOUBLE`

示例 `COS(0.5)`

## TAN

弧度的正切。

`(DOUBLE)` → `DOUBLE`

示例 `TAN(0.5)`

## COT

弧度的余切。

`(DOUBLE)` → `DOUBLE`

示例 `COT(0.5)`

## ASIN

反正弦，结果以弧度计。

`(DOUBLE)` → `DOUBLE`

示例 `ASIN(0.5)`

## ACOS

反余弦，结果以弧度计。

`(DOUBLE)` → `DOUBLE`

示例 `ACOS(0.5)`

## ATAN

反正切，结果以弧度计。

`(DOUBLE)` → `DOUBLE`

示例 `ATAN(0.5)`

## ATAN2

由纵、横分量计算带象限的弧度角。

`(DOUBLE, DOUBLE)` → `DOUBLE`

示例 `ATAN2(1, -1)`

## SINH

双曲正弦。

`(DOUBLE)` → `DOUBLE`

示例 `SINH(0.5)`

## COSH

双曲余弦。

`(DOUBLE)` → `DOUBLE`

示例 `COSH(0.5)`

## TANH

双曲正切。

`(DOUBLE)` → `DOUBLE`

示例 `TANH(0.5)`

## DEGREES

弧度转换为角度。

`(DOUBLE)` → `DOUBLE`

示例 `DEGREES(PI())`

## RADIANS

角度转换为弧度。

`(DOUBLE)` → `DOUBLE`

示例 `RADIANS(180)`

## CEIL / CEILING / DCEIL

向正无穷取整。注意各别名支持的输入类型。

CEIL、CEILING `(DOUBLE)` → `DOUBLE`。`(DECIMAL)` → `DECIMAL`

DCEIL `(DOUBLE)` → `DOUBLE`

示例 `CEIL(1.7)`

## FLOOR / DFLOOR

向负无穷取整。

`(DOUBLE)` → `DOUBLE`。`(DECIMAL)` → `DECIMAL`

示例 `FLOOR(-1.7)`

## ROUND / DROUND

四舍五入，可指定保留的小数位数。

`(DOUBLE)` / `(DOUBLE, BIGINT)` → `DOUBLE`。`(DECIMAL)` / `(DECIMAL, TINYINT)` / `(DECIMAL, SMALLINT)` / `(DECIMAL, INT)` / `(DECIMAL, BIGINT)` → `DECIMAL`

示例 `ROUND(1.256, 2)`

## TRUNC / TRUNCATE / DTRUNC

数值向零截断。日期 TRUNC 的时间参数在前，例如 TRUNC(DATE '2025-01-31','MM')，结果为同类型的月初。

TRUNC `(TIMESTAMP, STRING)` → `TIMESTAMP`。`(DATE, STRING)` → `DATE`。`(DOUBLE)` → `DOUBLE`。`(DECIMAL)` / `(DECIMAL, TINYINT)` / `(DECIMAL, SMALLINT)` / `(DECIMAL, INT)` / `(DECIMAL, BIGINT)` → `DECIMAL`

TRUNCATE、DTRUNC `(DOUBLE)` → `DOUBLE`。`(DECIMAL)` / `(DECIMAL, TINYINT)` / `(DECIMAL, SMALLINT)` / `(DECIMAL, INT)` / `(DECIMAL, BIGINT)` → `DECIMAL`

示例 `TRUNC(1.256, 2)`

## EXP / DEXP

计算 e 的幂。

`(DOUBLE)` → `DOUBLE`

示例 `EXP(1)`

## LN / DLOG1

自然对数。

`(DOUBLE)` → `DOUBLE`

示例 `LN(2)`

## LOG10 / DLOG10

以 10 为底的对数。

`(DOUBLE)` → `DOUBLE`

示例 `LOG10(100)`

## LOG2

以 2 为底的对数。

`(DOUBLE)` → `DOUBLE`

示例 `LOG2(8)`

## LOG

首参指定对数底，第二参是待计算的值。

`(DOUBLE, DOUBLE)` → `DOUBLE`

示例 `LOG(2, 8)`

## POW / POWER / DPOW / FPOW

第一个参数的第二个参数次幂。

`(DOUBLE, DOUBLE)` → `DOUBLE`

示例 `POW(2, 3)`

## SQRT / DSQRT

平方根。

`(DOUBLE)` → `DOUBLE`

示例 `SQRT(9)`

## RAND / RANDOM

生成 [0,1) 的伪随机值。可给定整数种子。

`()` / `(BIGINT)` → `DOUBLE`

示例 `RAND(42)`

## FACTORIAL

整数阶乘，BIGINT 可表示到 20!。

`(TINYINT)` / `(SMALLINT)` / `(INT)` / `(BIGINT)` → `BIGINT`

示例 `FACTORIAL(5)`

## BIN

整数的二进制字符串。

`(BIGINT)` → `STRING`

示例 `BIN(10)`

## HEX

生成十六进制文本。字符串输入按字节编码。

`(BIGINT)` / `(STRING)` → `STRING`

示例 `HEX(15)`

## UNHEX

把十六进制文本解码为原始字节串。

`(STRING)` → `STRING`

示例 `UNHEX('4142')`

## CONV

从第二参数的进制转为第三参数的进制，结果为文本。

`(BIGINT, TINYINT, TINYINT)` / `(STRING, TINYINT, TINYINT)` → `STRING`

示例 `CONV('ff', 16, 10)`

## PMOD

按正除数取非负余数。

`(BIGINT, BIGINT)` → `BIGINT`。`(DOUBLE, DOUBLE)` → `DOUBLE`

示例 `PMOD(-7, 3)`

## FMOD

浮点余数。

`(FLOAT, FLOAT)` → `FLOAT`。`(DOUBLE, DOUBLE)` → `DOUBLE`

示例 `FMOD(-7.5, 3)`

## MOD

除法的余数，数值类型按重载匹配。

`(TINYINT, TINYINT)` → `TINYINT`。`(SMALLINT, SMALLINT)` → `SMALLINT`。`(INT, INT)` → `INT`。`(BIGINT, BIGINT)` → `BIGINT`。`(FLOAT, FLOAT)` → `FLOAT`。`(DOUBLE, DOUBLE)` → `DOUBLE`。`(DECIMAL, DECIMAL)` → `DECIMAL`

示例 `MOD(7, 3)`

## POSITIVE

保留原值，包括负数。

`(TINYINT)` → `TINYINT`。`(SMALLINT)` → `SMALLINT`。`(INT)` → `INT`。`(BIGINT)` → `BIGINT`。`(FLOAT)` → `FLOAT`。`(DOUBLE)` → `DOUBLE`。`(DECIMAL)` → `DECIMAL`

示例 `POSITIVE(-5)`

## NEGATIVE

取相反数。

`(TINYINT)` → `TINYINT`。`(SMALLINT)` → `SMALLINT`。`(INT)` → `INT`。`(BIGINT)` → `BIGINT`。`(FLOAT)` → `FLOAT`。`(DOUBLE)` → `DOUBLE`。`(DECIMAL)` → `DECIMAL`

示例 `NEGATIVE(5)`

## QUOTIENT

取整数商。

`(BIGINT, BIGINT)` / `(DOUBLE, DOUBLE)` → `BIGINT`

示例 `QUOTIENT(7, 3)`

## LEAST

逐行取参数中的最小值，任一实参为 NULL 时返回 NULL。

`(TINYINT, ...)` → `TINYINT`。`(SMALLINT, ...)` → `SMALLINT`。`(INT, ...)` → `INT`。`(BIGINT, ...)` → `BIGINT`。`(FLOAT, ...)` → `FLOAT`。`(DOUBLE, ...)` → `DOUBLE`。`(TIMESTAMP, ...)` → `TIMESTAMP`。`(STRING, ...)` → `STRING`。`(DECIMAL, ...)` → `DECIMAL`。`(DATE, ...)` → `DATE`

示例 `LEAST(1, 4, 2)`

## GREATEST

逐行取参数中的最大值，任一实参为 NULL 时返回 NULL。

`(TINYINT, ...)` → `TINYINT`。`(SMALLINT, ...)` → `SMALLINT`。`(INT, ...)` → `INT`。`(BIGINT, ...)` → `BIGINT`。`(FLOAT, ...)` → `FLOAT`。`(DOUBLE, ...)` → `DOUBLE`。`(TIMESTAMP, ...)` → `TIMESTAMP`。`(STRING, ...)` → `STRING`。`(DECIMAL, ...)` → `DECIMAL`。`(DATE, ...)` → `DATE`

示例 `GREATEST(1, 4, 2)`

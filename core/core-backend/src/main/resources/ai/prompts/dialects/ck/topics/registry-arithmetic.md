# 注册表 Arithmetic · divideExact 至 sqr

> 在 ClickHouse 26.11 查 注册表 Arithmetic 的参数、写法或返回结果时读。

### divideExact

`divideExact(x, y)`

起始版本 26.10.0。

示例 `SELECT divideExact(toUInt64(5), toUInt8(2)) AS quotient, toTypeName(quotient)`

### is_finite

`is_finite(x)`

等价名称 isFinite。起始版本 1.1.0。参数类型 x Float* / BFloat16。

示例 `SELECT isFinite(inf)`

### is_infinite

`is_infinite(x)`

等价名称 isInfinite。起始版本 1.1.0。参数类型 x Float* / BFloat16。

示例 `SELECT isInfinite(inf), isInfinite(NaN), isInfinite(10)`

### is_nan

`is_nan(x)`

等价名称 isNaN。起始版本 1.1.0。参数类型 x Float* / BFloat16。

示例 `SELECT isNaN(NaN)`

### kqlBin

`kqlBin(value, roundTo)`

起始版本 26.8.0。

示例 `SELECT kqlBin(4.5, 1)`

### kqlBinAt

`kqlBinAt(value, binSize, fixedPoint)`

起始版本 26.8.0。

示例 `SELECT kqlBinAt(6.5, 2.5, -0.5)`

### kqlDateTimeBinAt

`kqlDateTimeBinAt(value, binSize, fixedPoint)`

起始版本 26.8.0。

### kqlDivide

`kqlDivide(x, y)`

起始版本 26.8.0。

示例 `SELECT kqlDivide(7, 2)`

### kqlMultiply

`kqlMultiply(x, y)`

起始版本 26.8.0。

示例 `SELECT kqlMultiply(2, toIntervalNanosecond(3600000000000))`

### kqlRangeCount

`kqlRangeCount(from, to, step)`

起始版本 26.8.0。

示例 `SELECT kqlRangeCount(1, 7, 2)`

### mod

`mod(a, b)`

等价名称 modulo。起始版本 1.1.0。

示例 `SELECT modulo(5, 2)`

### modOrNull

`modOrNull(x, y)`

等价名称 moduloOrNull。起始版本 25.5.0。参数类型 x (U)Int* / Float*；y (U)Int* / Float*。

示例 `SELECT moduloOrNull(5, 0)`

### pmod

`pmod(x, y)`

等价名称 positiveModulo。起始版本 22.11.0。参数类型 x (U)Int* / Float* / Decimal；y (U)Int* / Float* / Decimal。

示例 `SELECT positiveModulo(-1, 10)`

### pmodOrNull

`pmodOrNull(x, y)`

等价名称 positiveModuloOrNull。起始版本 25.5.0。参数类型 x (U)Int* / Float32/64 / (U)Int* / Float32/64。

示例 `SELECT positiveModuloOrNull(5, 0)`

### positive_modulo

`positive_modulo(x, y)`

等价名称 positiveModulo。起始版本 22.11.0。参数类型 x (U)Int* / Float* / Decimal；y (U)Int* / Float* / Decimal。

示例 `SELECT positiveModulo(-1, 10)`

### positive_modulo_or_null

`positive_modulo_or_null(x, y)`

等价名称 positiveModuloOrNull。起始版本 25.5.0。参数类型 x (U)Int* / Float32/64 / (U)Int* / Float32/64。

示例 `SELECT positiveModuloOrNull(5, 0)`

### sqr

`sqr(x)`

起始版本 26.7.0。参数类型 x (U)Int* / Float* / Decimal。

示例 `SELECT sqr(5)`

# random-functions · fuzzBits 至 randomStringUTF8

> 在 ClickHouse 查 random-functions 的参数、写法或返回结果时读。

### fuzzBits

`fuzzBits(s, p)`

适用于 20.5.0 起。返回一个经过模糊处理的字符串，其类型与 s 相同。String 或 FixedString

示例 `SELECT fuzzBits(materialize('abacaba'), 0.1)`

### rand

`rand([x])`

别名 rand32。返回一个 UInt32 类型的随机数。UInt32

示例 `SELECT rand()`

### rand64

`rand64([x])`

适用于 1.1.0 起。返回一个服从均匀分布的随机 UInt64 整数。UInt64

示例 `SELECT rand64()`

### randBernoulli

`randBernoulli(probability[, x])`

适用于 22.10.0 起。返回从指定伯努利分布中生成的随机 Float64 数值。UInt64

示例 `SELECT randBernoulli(.75) FROM numbers(5)`

### randBinomial

`randBinomial(experiments, probability[, x])`

返回一个从指定二项分布中生成的随机 Float64 数值。UInt64

示例 `SELECT randBinomial(100, .75) FROM numbers(5)`

### randCanonical

`randCanonical([x])`

返回一个随机的 Float64 浮点数。Float64

示例 `SELECT randCanonical()`

### randChiSquared

`randChiSquared(degree_of_freedom[, x])`

适用于 22.10.0 起。返回从指定卡方分布中抽取的随机 Float64 数值。Float64

示例 `SELECT randChiSquared(10) FROM numbers(5)`

### randConstant

`randConstant([x])`

适用于 1.1.0 起。返回一个类型为 UInt32 的列，在每一行中都包含相同的随机值。UInt32

示例 `SELECT randConstant() AS random_value`

### randExponential

`randExponential(lambda[, x])`

返回一个从指定指数分布中抽取的随机 Float64 数值。Float64

示例 `SELECT randExponential(1/10) FROM numbers(5)`

### randFisherF

`randFisherF(d1, d2[, x])`

适用于 22.10.0 起。返回一个从指定 F 分布中抽取的随机 Float64 数值。Float64

示例 `SELECT randFisherF(10, 3) FROM numbers(5)`

### randLogNormal

`randLogNormal(mean, stddev[, x])`

适用于 22.10.0 起。返回一个从指定对数正态分布中抽取的随机 Float64 数值。Float64

示例 `SELECT randLogNormal(100, 5) FROM numbers(5)`

### randNegativeBinomial

`randNegativeBinomial(experiments, probability[, x])`

返回一个从指定负二项分布中抽取的随机 Float64 数值 UInt64

示例 `SELECT randNegativeBinomial(100, .75) FROM numbers(5)`

### randNormal

`randNormal(mean, stddev[, x])`

适用于 22.10.0 起。返回一个从指定正态分布中抽取的随机 Float64 数值。Float64

示例 `SELECT randNormal(10, 2) FROM numbers(5)`

### randPoisson

`randPoisson(n[, x])`

适用于 22.10.0 起。返回一个从指定泊松分布中生成的随机 Float64 数值。UInt64

示例 `SELECT randPoisson(10) FROM numbers(5)`

### randStudentT

`randStudentT(degree_of_freedom[, x])`

适用于 22.10.0 起。返回从指定的 Student&#39;s t 分布中抽取的随机 Float64 数值。Float64

示例 `SELECT randStudentT(10) FROM numbers(5)`

### randUniform

`randUniform(min, max[, x])`

返回一个在由 min 和 max 形成的区间上均匀分布的随机数。Float64

示例 `SELECT randUniform(5.5, 10) FROM numbers(5)`

### randomFixedString

`randomFixedString(length)`

返回一个用随机字节填充的字符串。FixedString

示例 `SELECT randomFixedString(13) AS rnd, toTypeName(rnd)`

### randomPrintableASCII

`randomPrintableASCII(length[, x])`

返回一个由随机可打印 ASCII 字符组成的字符串。String

### randomString

`randomString(length[, x])`

适用于 20.5.0 起。返回一个由随机字节填充的字符串。String

示例 `SELECT randomString(5) AS str FROM numbers(2)`

### randomStringUTF8

`randomStringUTF8(length)`

适用于 20.5.0 起。返回一个由随机 UTF-8 码点组成的字符串。String

示例 `SELECT randomStringUTF8(13)`

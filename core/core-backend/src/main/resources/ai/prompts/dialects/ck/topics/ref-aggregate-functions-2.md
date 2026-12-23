# aggregate-functions · covarSampStable 至 groupBitXor

> 在 ClickHouse 查 aggregate-functions 的参数、写法或返回结果时读。

### covarSampStable

`covarSampStable(x, y)`

适用于 1.1.0 起。返回 x 和 y 之间的样本协方差。当 n <= 1 时，返回 inf。Float64

示例 `SELECT covarSampStable(x_value, y_value)`

### cramersV

`cramersV(column1, column2)`

适用于 22.1.0 起。返回一个介于 0 (对应列取值之间没有任何关联) 到 1 (完全相关) 之间的值。Float64

示例 `SELECT cramersV(a, b)`

### cramersVBiasCorrected

`cramersVBiasCorrected(column1, column2)`

返回一个介于 0 到 1 之间的值，0 对应列值之间没有关联，1 对应完全关联。Float64

### deltaSum

`deltaSum(x1[, x2, ...])`

返回输入值的累积算术差值。(U)Int* 或 Float*

示例 `SELECT deltaSum(arrayJoin([1, 2, 3]))`

### deltaSumTimestamp

`deltaSumTimestamp(value, timestamp)`

适用于 21.6.0 起。返回按照 timestamp 参数排序后，相邻值之间差值的累积结果。(U)Int* 或 Float* 或 Date 或 DateTime

示例 `SELECT deltaSumTimestamp(value, timestamp)`

### distinctDynamicTypes

`distinctDynamicTypes(dynamic)`

适用于 24.9.0 起。返回排序后的数据类型名称列表。Array(String)

示例 `SELECT distinctDynamicTypes(d) FROM test_dynamic`

### distinctJSONPaths

`distinctJSONPaths(json)`

适用于 24.9.0 起。返回已排序的路径列表。Array(String)

示例 `SELECT distinctJSONPaths(json) FROM test_json`

### distinctJSONPathsAndTypes

`distinctJSONPathsAndTypes(json)`

适用于 24.9.0 起。返回排序后的路径及其类型映射。Map(String, Array(String))

示例 `SELECT distinctJSONPathsAndTypes(json) FROM test_json`

### entropy

`entropy(val)`

适用于 20.1.0 起。返回香农熵值。Float64

示例 `SELECT entropy(vals), entropy(strings) FROM entropy`

### estimateCompressionRatio

`estimateCompressionRatio([codec, block_size_bytes])(column)`

适用于 25.4.0 起。返回指定列的压缩比估算值。Float64

示例 `SELECT estimateCompressionRatio(number) AS estimate FROM compression_estimate_example`

### exponentialMovingAverage

`exponentialMovingAverage(x)(value, timeunit)`

适用于 21.11.0 起。在最新时刻返回基于过去 x 个时间单位内数值计算的指数平滑移动平均值。Float64

示例 `SELECT exponentialMovingAverage(5)(temperature, timestamp)`

### exponentialTimeDecayedAvg

`exponentialTimeDecayedAvg(x)(v, t)`

适用于 21.12.0 起。返回在时间点索引 t 处的指数平滑加权移动平均值。Float64

### exponentialTimeDecayedCount

`exponentialTimeDecayedCount(x)(t)`

适用于 21.12.0 起。返回给定时间点的累积指数衰减值。Float64

### exponentialTimeDecayedMax

`exponentialTimeDecayedMax(x)(value, timeunit)`

适用于 21.12.0 起。返回在 t 和 t-1 时刻的指数平滑加权移动平均值中的最大值。Float64

### exponentialTimeDecayedSum

`exponentialTimeDecayedSum(x)(v, t)`

适用于 21.12.0 起。返回在给定时间点的指数平滑移动平均值之和。Float64

### flameGraph

`flameGraph(traces[, size[, ptr]])`

适用于 23.8.0 起。返回一个字符串数组，用于配合 flamegraph.pl 实用工具使用。Array(String)

示例 `SELECT SearchPhrase, COUNT(DISTINCT UserID) AS u FROM hits WHERE SearchPhrase <> '' GROUP BY SearchPhrase ORDER BY u DESC LIMIT 10`

### groupArray

`groupArray(x) groupArray(max_size)(x)`

别名 array_agg。返回一个由参数值组成的数组。Array

示例 `SELECT id, groupArray(10)(name) FROM default.ck GROUP BY id`

### groupArrayInsertAt

`groupArrayInsertAt(default_x, size)([x, pos])`

返回包含已插入值的数组。Array

示例 `SELECT groupArrayInsertAt(toString(number), number * 2) FROM numbers(5)`

### groupArrayIntersect

`groupArrayIntersect(x)`

适用于 24.2.0 起。返回一个包含所有数组共有元素的数组。Array

示例 `SELECT groupArrayIntersect(a) AS intersection FROM numbers`

### groupArrayLast

`groupArrayLast(max_size)(x)`

适用于 23.1.0 起。返回一个包含该参数最后若干个值的数组。Array(T)

示例 `SELECT groupArrayLast(2)(number+1) numbers FROM numbers(10)`

### groupArrayMovingAvg

`groupArrayMovingAvg(numbers_for_summing) groupArrayMovingAvg(window_size)(numbers_for_summing)`

适用于 20.1.0 起。返回一个大小与输入数据相同的数组。对于非 Decimal 输入，数组包含 Float64 值。对于 Decimal 输入，数组包含小数位精度与输入相同的 Decimal 值。Array

### groupArrayMovingSum

`groupArrayMovingSum(numbers_for_summing) groupArrayMovingSum(window_size)(numbers_for_summing)`

适用于 20.1.0 起。返回与输入数据的大小和类型相同的数组。Array

### groupArraySample

`groupArraySample(max_size[, seed])(x)`

由随机选取的 x 参数组成的数组。Array(T)

示例 `SELECT groupArraySample(3)(color) as newcolors FROM default.colors`

### groupArraySorted

`groupArraySorted(N)(column)`

适用于 24.2.0 起。返回由前 N 个元素组成且按升序排列的数组。Array

示例 `SELECT groupArraySorted(10)(number) FROM numbers(100)`

### groupBitAnd

`groupBitAnd(expr)`

别名 BIT_AND。返回 (U)Int* 类型的值。(U)Int*

示例 `SELECT groupBitAnd(num) FROM t`

### groupBitOr

`groupBitOr(expr)`

适用于 1.1.0 起。别名 BIT_OR。返回 (U)Int* 类型的值。(U)Int*

示例 `SELECT groupBitOr(num) FROM t`

### groupBitXor

`groupBitXor(expr)`

适用于 1.1.0 起。别名 BIT_XOR。返回 (U)Int* 类型的值。(U)Int*

示例 `SELECT groupBitXor(num) FROM t`

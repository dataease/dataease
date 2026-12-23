# aggregate-functions · groupBitmap 至 quantileBFloat16

> 在 ClickHouse 查 aggregate-functions 的参数、写法或返回结果时读。

### groupBitmap

`groupBitmap(expr) groupBitmapState(expr)`

适用于 20.1.0 起。返回 UInt64 类型的计数值，或在使用 -State 时返回一个 bitmap 对象。UInt64

示例 `SELECT groupBitmap(UserID) AS num FROM t`

### groupBitmapAnd

`groupBitmapAnd(expr) groupBitmapAndState(expr)`

适用于 20.1.0 起。返回 UInt64 类型的计数；在使用 -State 时返回位图对象。UInt64

示例 `SELECT groupBitmapAnd(z) FROM bitmap_column_expr_test2 WHERE like(tag_id, 'tag%')`

### groupBitmapOr

`groupBitmapOr(expr) groupBitmapOrState(expr)`

适用于 20.1.0 起。返回 UInt64 类型的计数值；当使用 -State 后缀时，返回 bitmap 对象。UInt64

示例 `SELECT groupBitmapOr(z) FROM bitmap_column_expr_test2 WHERE like(tag_id, 'tag%')`

### groupBitmapXor

`groupBitmapXor(expr) groupBitmapXorState(expr)`

适用于 20.1.0 起。返回 UInt64 类型的计数值，如果使用后缀 -State，则返回位图对象。UInt64

示例 `SELECT groupBitmapXor(z) FROM bitmap_column_expr_test2 WHERE like(tag_id, 'tag%')`

### groupConcat

`groupConcat[(delimiter [, limit])](expression)`

适用于 24.8.0 起。别名 group_concat, string_agg。返回一个字符串，由列或表达式的值拼接而成。如果分组没有元素或只有 null 元素，并且函数未指定仅 null 值的处理方式，则结果为 Nullable 类型的字符串，其值为 null。String

示例 `SELECT groupConcat(Name) FROM Employees`

### groupUniqArray

`groupUniqArray(x) groupUniqArray(max_size)(x)`

适用于 1.1.0 起。返回一个由唯一值组成的数组。Array

示例 `SELECT groupUniqArray(x) FROM t`

### histogram

* 由以下格式的元组构成的数组：

示例 `SELECT histogram(5)(number + 1)`

### intervalLengthSum

`intervalLengthSum(start, end)`

适用于 21.7.0 起。返回所有区间 (数轴上的线段) 并集的总长度。根据参数类型不同，返回值可能为 UInt64 或 Float64。

示例 `SELECT id, intervalLengthSum(start, end), toTypeName(intervalLengthSum(start, end)) FROM fl_interval GROUP BY id ORDER BY id`

### kolmogorovSmirnovTest

`kolmogorovSmirnovTest([alternative, computation_method])(sample_data, sample_index)`

返回一个包含两个元素的元组：计算得到的统计量和计算得到的 p-value。Tuple(Float64, Float64)

示例 `SELECT kolmogorovSmirnovTest('less', 'exact')(value, num)`

### kurtPop

`kurtPop(expr)`

适用于 20.1.0 起。返回给定分布的峰度值。Float64

示例 `SELECT kurtPop(x) FROM test_data`

### kurtSamp

`kurtSamp(expr)`

适用于 20.1.0 起。返回给定分布的峰度。如果 n <= 1 (其中 n 为样本大小) ，则函数返回 nan。Float64

示例 `SELECT kurtSamp(x) FROM test_data`

### largestTriangleThreeBuckets

`largestTriangleThreeBuckets(n)(x, y)`

别名 lttb。返回一个由包含两个元素的元组组成的数组。Array(Tuple(Float64, Float64))

示例 `SELECT largestTriangleThreeBuckets(4)(x, y) FROM largestTriangleThreeBuckets_test`

### mannWhitneyUTest

`mannWhitneyUTest[(alternative[, continuity_correction])](sample_data, sample_index)`

适用于 21.1.0 起。返回一个包含两个元素的元组：计算得到的 U 统计量和计算得到的 p 值。Tuple(Float64, Float64)

示例 `SELECT mannWhitneyUTest('greater')(sample_data, sample_index) FROM mww_ttest`

### max

`max(column)`

适用于 1.1.0 起。组内的最大值，类型与输入相同。Any

示例 `SELECT max(salary) FROM employees`

### maxIntersections

`maxIntersections(start_column, end_column)`

适用于 20.1.0 起。返回区间相交的最大数量。UInt64

示例 `SELECT maxIntersections(start, end) FROM my_events`

### maxIntersectionsPosition

`maxIntersectionsPosition(start_column, end_column)`

适用于 1.1.0 起。返回使相交区间数量最大的起始位置。Any

示例 `SELECT maxIntersectionsPosition(start, end) FROM my_events`

### maxMappedArrays

`maxMappedArrays(key, value) maxMappedArrays(Tuple(key, value))`

适用于 20.5.0 起。返回一个包含两个数组的元组：按排序顺序排列的键，以及为对应键计算得到的值。Tuple(Array(T), Array(T))

示例 `SELECT maxMappedArrays(a, b)`

### meanZTest

`meanZTest(population_variance_x, population_variance_y, confidence_level)(sample_data, sample_index)`

适用于 22.2.0 起。返回一个包含四个元素的 Tuple：计算得到的 z 统计值、计算得到的 p 值、计算得到的置信区间下界、计算得到的置信区间上界。Tuple(Float64, Float64, Float64, Float64)

示例 `SELECT meanZTest(0.7, 0.45, 0.95)(sample_data, sample_index) FROM mean_ztest`

### median

示例 `SELECT medianDeterministic(val, 1) FROM t`

### min

`min(column)`

适用于 1.1.0 起。返回分组内的最小值，类型与输入相同。Any

示例 `SELECT min(salary) FROM employees`

### minMappedArrays

`minMappedArrays(key, value) minMappedArrays(Tuple(key, value))`

适用于 20.5.0 起。返回一个由两个数组组成的元组：按排序后顺序排列的键，以及为对应键计算得到的值。Tuple(Array(T), Array(T))

示例 `SELECT minMappedArrays(a, b)`

### quantile

`quantile(level)(expr)`

适用于 1.1.0 起。别名 median。指定级别的近似分位数。Float64 或 Date 或 DateTime

示例 `SELECT quantile(val) FROM t`

### quantileBFloat16

`quantileBFloat16[(level)](expr)`

适用于 21.7.0 起。别名 medianBFloat16。指定级别的近似分位数。Float64

示例 `SELECT quantileBFloat16(0.75)(a), quantileBFloat16(0.75)(b) FROM example_table`

# aggregate-functions · quantileDD 至 rankCorr

> 在 ClickHouse 查 aggregate-functions 的参数、写法或返回结果时读。

### quantileDD

`quantileDD(relative_accuracy, [level])(expr)`

别名 medianDD。指定级别的近似分位数。Float64

示例 `SELECT quantileDD(0.01, 0.75)(a), quantileDD(0.01, 0.75)(b) FROM example_table`

### quantileDeterministic

`quantileDeterministic(level)(expr, determinator)`

适用于 1.1.0 起。别名 medianDeterministic。返回指定水平的近似分位数。Float64 或 Date 或 DateTime

示例 `SELECT quantileDeterministic(val, 1) FROM t`

### quantileExact

`quantileExact(level)(expr)`

适用于 1.1.0 起。别名 medianExact。指定分位水平的分位数值。对于数值数据类型，输出格式与输入格式相同。(U)Int* 或 Float* 或 Decimal* 或 Date 或 DateTime

示例 `SELECT quantileExact(number) FROM numbers(10)`

### quantileExactExclusive

`quantileExactExclusive(level)(expr)`

适用于 20.1.0 起。返回指定 level 的分位数值。Float64

示例 `SELECT quantileExactExclusive(0.25)(number) FROM numbers(5)`

### quantileExactHigh

`quantileExactHigh(level)(expr)`

适用于 20.8.0 起。别名 medianExactHigh。返回指定水平的分位数。Float64 或 Date 或 DateTime

示例 `SELECT quantileExactHigh(number) FROM numbers(10)`

### quantileExactInclusive

`quantileExactInclusive(level)(expr)`

适用于 20.1.0 起。返回指定级别的分位数值。Float64

示例 `SELECT quantileExactInclusive(0.25)(number) FROM numbers(5)`

### quantileExactLow

适用于 20.8.0 起。别名 medianExactLow。返回指定水平的分位数值。Float64 或 Date 或 DateTime

示例 `SELECT quantileExactLow(number) FROM numbers(10)`

### quantileExactWeighted

`quantileExactWeighted(level)(expr, weight)`

适用于 1.1.0 起。别名 medianExactWeighted。给定水平的分位数值。Float64 或 Date 或 DateTime

示例 `SELECT quantileExactWeighted(n, val) FROM t`

### quantileExactWeightedInterpolated

`quantileExactWeightedInterpolated(level)(expr, weight)`

别名 medianExactWeightedInterpolated。指定级别的分位数。Float64 或 Date 或 DateTime

示例 `SELECT quantileExactWeightedInterpolated(n, val) FROM t`

### quantileGK

`quantileGK(accuracy, level)(expr)`

适用于 23.4.0 起。别名 medianGK。返回指定级别和精度的分位数。Float64 或 Date 或 DateTime

示例 `SELECT quantileGK(1, 0.25)(number + 1) FROM numbers(1000)`

### quantileInterpolatedWeighted

`quantileInterpolatedWeighted(level)(expr, weight)`

适用于 23.1.0 起。别名 medianInterpolatedWeighted。指定水平的分位数。Float64 或 Date 或 DateTime

示例 `SELECT quantileInterpolatedWeighted(n, val) FROM t`

### quantilePrometheusHistogram

`quantilePrometheusHistogram(level)(bucket_upper_bound, cumulative_bucket_value)`

适用于 25.10.0 起。返回指定级别的分位数。Float64

示例 `SELECT quantilePrometheusHistogram(bucket_upper_bound, cumulative_bucket_value)`

### quantileTDigest

`quantileTDigest(level)(expr)`

别名 medianTDigest。指定 level 的近似分位数。Float64 或 Date 或 DateTime

示例 `SELECT quantileTDigest(number) FROM numbers(10)`

### quantileTDigestWeighted

`quantileTDigestWeighted(level)(expr, weight)`

适用于 20.1.0 起。别名 medianTDigestWeighted。指定 level 的近似分位数。Float64 或 Date 或 DateTime

示例 `SELECT quantileTDigestWeighted(number, 1) FROM numbers(10)`

### quantileTiming

`quantileTiming(level)(expr)`

适用于 1.1.0 起。别名 medianTiming。指定水平的分位数。如果没有向函数传入任何值 (在使用 quantileTimingIf 时) ，则返回 NaN。这样做是为了将这些情况与结果为零的情况区分开来。Float32

示例 `SELECT quantileTiming(response_time) FROM t`

### quantileTimingWeighted

`quantileTimingWeighted(level)(expr, weight)`

适用于 1.1.0 起。别名 medianTimingWeighted。指定水平的分位数。Float32

示例 `SELECT quantileTimingWeighted(response_time, weight) FROM t`

### quantiles

`quantiles(level1, level2, ...)(expr)`

适用于 1.1.0 起。由指定级别的近似分位数组成的数组，顺序与这些级别的指定顺序一致。Array(Float64) 或 Array(Date) 或 Array(DateTime)

示例 `SELECT quantiles(0.25, 0.5, 0.75, 0.9)(val) FROM t`

### quantilesExactExclusive

`quantilesExactExclusive(level1, level2, ...)(expr)`

适用于 20.1.0 起。一个数组，包含按指定水平计算得到的分位数，顺序与指定的水平顺序相同。Array(Float64)

示例 `SELECT quantilesExactExclusive(0.25, 0.5, 0.75, 0.9, 0.95, 0.99, 0.999)(number) FROM num`

### quantilesExactInclusive

`quantilesExactInclusive(level1, level2, ...)(expr)`

适用于 20.1.0 起。按指定级别返回对应分位数的数组，顺序与给定级别的顺序相同。Array(Float64)

示例 `SELECT quantilesExactInclusive(0.25, 0.5, 0.75, 0.9, 0.95, 0.99, 0.999)(number) FROM num`

### quantilesGK

`quantilesGK(accuracy, level1, level2, ...)(expr)`

适用于 23.4.0 起。按指定顺序返回这些级别对应的分位数组成的数组。Array(Float64) 或 Array(Date) 或 Array(DateTime)

示例 `SELECT quantilesGK(1, 0.25, 0.5, 0.75)(number + 1) FROM numbers(1000)`

### quantilesTimingWeighted

`quantilesTimingWeighted(level1, level2, ...)(expr, weight)`

按指定 level 的顺序返回对应分位数构成的数组。Array(Float32)

示例 `SELECT quantilesTimingWeighted(0.5, 0.99)(response_time, weight) FROM t`

### rankCorr

`rankCorr(x, y)`

适用于 20.9.0 起。返回 x 和 y 的秩之间的秩相关系数。取值范围为 -1 到 +1。Float64

示例 `SELECT rankCorr(number, number) FROM numbers(100)`

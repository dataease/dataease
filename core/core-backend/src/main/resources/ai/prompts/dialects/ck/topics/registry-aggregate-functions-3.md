# 注册表 Aggregate Functions · quantileBFloat16Weighted 至 quantilesTiming

> 在 ClickHouse 26.11 查 注册表 Aggregate Functions 的参数、写法或返回结果时读。

### quantileBFloat16Weighted

`quantileBFloat16Weighted(level)(expr, weight)`

起始版本 21.10.0。参数类型 expr (U)Int* / Float* / Date / DateTime；weight UInt*。返回 Float64, Date, DateTime。

示例 `SELECT quantileBFloat16Weighted(0.75)(a, w), quantileBFloat16Weighted(0.75)(b, w) FROM example_table`

### quantilesBFloat16

`quantilesBFloat16(level1, level2, ...)(expr)`

起始版本 21.7.0。参数类型 expr (U)Int* / Float* / Date / DateTime。返回 Array(Float64), Array(Date), Array(DateTime)。

示例 `SELECT quantilesBFloat16(0.25, 0.5, 0.75)(number) FROM numbers(10)`

### quantilesBFloat16Weighted

`quantilesBFloat16Weighted(level1, level2, ...)(expr, weight)`

起始版本 21.10.0。参数类型 expr (U)Int* / Float* / Date / DateTime；weight UInt*。返回 Array(Float64), Array(Date), Array(DateTime)。

示例 `SELECT quantilesBFloat16Weighted(0.25, 0.5, 0.75)(number, 1) FROM numbers(10)`

### quantilesDD

`quantilesDD(relative_accuracy, level1, level2, ...)(expr)`

起始版本 24.1.0。参数类型 expr (U)Int* / Float* / Date / DateTime。返回 Array(Float64), Array(Date), Array(DateTime)。

示例 `SELECT quantilesDD(0.01, 0.25, 0.5, 0.75)(number) FROM numbers(10)`

### quantilesDeterministic

`quantilesDeterministic(level1, level2, ...)(expr, determinator)`

起始版本 1.1.0。参数类型 expr (U)Int* / Int128 / UInt128 / Int256 / UInt256 / Float* / Date / DateTime；determinator UInt*。返回 Array(Float64), Array(Date), Array(DateTime)。

示例 `SELECT quantilesDeterministic(0.25, 0.5, 0.75)(number, number) FROM numbers(10)`

### quantilesExact

`quantilesExact(level1, level2, ...)(expr)`

起始版本 1.1.0。参数类型 expr (U)Int* / Int128 / UInt128 / Int256 / UInt256 / Float* / Decimal* / Date / DateTime / DateTime64。返回 Array((U)Int*), Array(Int128), Array(UInt128), Array(Int256), Array(UInt256), Array(Float*), Array(Decimal*), Array(Date), Array(DateTime), Array(DateTime64)。

示例 `SELECT quantilesExact(0.25, 0.5, 0.75)(number) FROM numbers(10)`

### quantilesExactHigh

`quantilesExactHigh(level1, level2, ...)(expr)`

起始版本 20.8.0。参数类型 expr (U)Int* / Float* / Decimal* / Date / DateTime / DateTime64。返回 Array((U)Int*), Array(Float*), Array(Decimal*), Array(Date), Array(DateTime), Array(DateTime64)。

示例 `SELECT quantilesExactHigh(0.25, 0.5, 0.75)(number) FROM numbers(10)`

### quantilesExactLow

`quantilesExactLow(level1, level2, ...)(expr)`

起始版本 20.8.0。参数类型 expr (U)Int* / Float* / Decimal* / Date / DateTime / DateTime64。返回 Array((U)Int*), Array(Float*), Array(Decimal*), Array(Date), Array(DateTime), Array(DateTime64)。

示例 `SELECT quantilesExactLow(0.25, 0.5, 0.75)(number) FROM numbers(10)`

### quantilesExactWeighted

`quantilesExactWeighted(level1, level2, ...)(expr, weight)`

起始版本 1.1.0。参数类型 expr (U)Int* / Int128 / UInt128 / Int256 / UInt256 / Float* / Decimal* / Date / DateTime / DateTime64；weight UInt*。返回 Array((U)Int*), Array(Int128), Array(UInt128), Array(Int256), Array(UInt256), Array(Float*), Array(Decimal*), Array(Date), Array(DateTime), Array(DateTime64)。

示例 `SELECT quantilesExactWeighted(0.25, 0.5, 0.75)(number, 1) FROM numbers(10)`

### quantilesExactWeightedInterpolated

`quantilesExactWeightedInterpolated(level1, level2, ...)(expr, weight)`

起始版本 24.10.0。参数类型 expr (U)Int* / Int128 / UInt128 / Int256 / UInt256 / Float* / Decimal* / Date / DateTime / DateTime64；weight UInt*。返回 Array(Float64), Array(Decimal*), Array(Date), Array(DateTime), Array(DateTime64)。

示例 `SELECT quantilesExactWeightedInterpolated(0.25, 0.5, 0.75)(number, 1) FROM numbers(10)`

### quantilesInterpolatedWeighted

`quantilesInterpolatedWeighted(level1, level2, ...)(expr, weight)`

起始版本 23.1.0。参数类型 expr (U)Int* / Int128 / UInt128 / Int256 / UInt256 / Float* / Decimal* / Date / DateTime / DateTime64；weight UInt*。返回 Array((U)Int*), Array(Int128), Array(UInt128), Array(Int256), Array(UInt256), Array(Float*), Array(Decimal*), Array(Date), Array(DateTime), Array(DateTime64)。

示例 `SELECT quantilesInterpolatedWeighted(0.25, 0.5, 0.75)(number, 1) FROM numbers(10)`

### quantilesPrometheusHistogram

`quantilesPrometheusHistogram(level1, level2, ...)(bucket_upper_bound, cumulative_bucket_value)`

起始版本 25.10.0。参数类型 bucket_upper_bound Float*；cumulative_bucket_value UInt* / Float*。返回 Array(Float32), Array(Float64)。

示例 `SELECT quantilesPrometheusHistogram(0.25, 0.5, 0.75)(bucket_upper_bound, cumulative_bucket_value)`

### quantilesTDigest

`quantilesTDigest(level1, level2, ...)(expr)`

起始版本 1.1.0。参数类型 expr (U)Int* / Float* / Date / DateTime。返回 Array(Float32), Array(Date), Array(DateTime)。

示例 `SELECT quantilesTDigest(0.25, 0.5, 0.75)(number) FROM numbers(100)`

### quantilesTDigestWeighted

`quantilesTDigestWeighted(level1, level2, ...)(expr, weight)`

起始版本 20.1.0。参数类型 expr (U)Int* / Float* / Date / DateTime；weight UInt*。返回 Array(Float32), Array(Date), Array(DateTime)。

示例 `SELECT quantilesTDigestWeighted(0.25, 0.5, 0.75)(number, 1) FROM numbers(100)`

### quantilesTiming

`quantilesTiming(level1, level2, ...)(expr)`

起始版本 1.1.0。参数类型 expr (U)Int* / Float* / Date / DateTime。返回 Array(Float32)。

示例 `SELECT quantilesTiming(0.25, 0.5, 0.75)(response_time) FROM t`

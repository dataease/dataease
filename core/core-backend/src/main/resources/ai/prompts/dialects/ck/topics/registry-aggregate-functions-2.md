# 注册表 Aggregate Functions · medianBFloat16 至 percent_rank

> 在 ClickHouse 26.11 查 注册表 Aggregate Functions 的参数、写法或返回结果时读。

### medianBFloat16

`quantileBFloat16[(level)](expr)`

等价名称 quantileBFloat16。起始版本 21.7.0。参数类型 expr (U)Int* / Float* / Date / DateTime。返回 Float64, Date, DateTime。

示例 `SELECT quantileBFloat16(0.75)(a), quantileBFloat16(0.75)(b) FROM example_table`

### medianBFloat16Weighted

`medianBFloat16Weighted(level)(expr, weight)`

等价名称 quantileBFloat16Weighted。起始版本 21.10.0。参数类型 expr (U)Int* / Float* / Date / DateTime；weight UInt*。返回 Float64, Date, DateTime。

示例 `SELECT quantileBFloat16Weighted(0.75)(a, w), quantileBFloat16Weighted(0.75)(b, w) FROM example_table`

### medianDD

`medianDD(relative_accuracy, [level])(expr)`

等价名称 quantileDD。起始版本 24.1.0。参数类型 expr (U)Int* / Float* / Date / DateTime。返回 Float64, Date, DateTime。

示例 `SELECT quantileDD(0.01, 0.75)(a), quantileDD(0.01, 0.75)(b) FROM example_table`

### medianDeterministic

`medianDeterministic(level)(expr, determinator)`

等价名称 quantileDeterministic。起始版本 1.1.0。参数类型 expr (U)Int* / Int128 / UInt128 / Int256 / UInt256 / Float* / Date / DateTime；determinator UInt*。返回 Float64, Date, DateTime。

示例 `SELECT quantileDeterministic(val, 1) FROM t`

### medianExact

`medianExact(level)(expr)`

等价名称 quantileExact。起始版本 1.1.0。参数类型 expr (U)Int* / Int128 / UInt128 / Int256 / UInt256 / Float* / Decimal* / Date / DateTime / DateTime64。返回 (U)Int*, Int128, UInt128, Int256, UInt256, Float*, Decimal*, Date, DateTime, DateTime64。

示例 `SELECT quantileExact(number) FROM numbers(10)`

### medianExactHigh

`medianExactHigh(level)(expr)`

等价名称 quantileExactHigh。起始版本 20.8.0。参数类型 expr (U)Int* / Float* / Decimal* / Date / DateTime / DateTime64。返回 (U)Int*, Float*, Decimal*, Date, DateTime, DateTime64。

示例 `SELECT quantileExactHigh(number) FROM numbers(10)`

### medianExactLow

`medianExactLow(level)(expr)`

等价名称 quantileExactLow。起始版本 20.8.0。参数类型 expr (U)Int* / Float* / Decimal* / Date / DateTime / DateTime64。返回 (U)Int*, Float*, Decimal*, Date, DateTime, DateTime64。

示例 `SELECT quantileExactLow(number) FROM numbers(10)`

### medianExactWeighted

`medianExactWeighted(level)(expr, weight)`

等价名称 quantileExactWeighted。起始版本 1.1.0。参数类型 expr (U)Int* / Int128 / UInt128 / Int256 / UInt256 / Float* / Decimal* / Date / DateTime / DateTime64；weight UInt*。返回 (U)Int*, Int128, UInt128, Int256, UInt256, Float*, Decimal*, Date, DateTime, DateTime64。

示例 `SELECT quantileExactWeighted(n, val) FROM t`

### medianExactWeightedInterpolated

`medianExactWeightedInterpolated(level)(expr, weight)`

等价名称 quantileExactWeightedInterpolated。起始版本 24.10.0。参数类型 expr (U)Int* / Int128 / UInt128 / Int256 / UInt256 / Float* / Decimal* / Date / DateTime / DateTime64；weight UInt*。返回 Float64, Decimal*, Date, DateTime, DateTime64。

示例 `SELECT quantileExactWeightedInterpolated(n, val) FROM t`

### medianGK

`medianGK(accuracy, level)(expr)`

等价名称 quantileGK。起始版本 23.4.0。参数类型 expr (U)Int* / Int128 / UInt128 / Int256 / UInt256 / Float* / Decimal* / Date / DateTime / DateTime64。返回 (U)Int*, Int128, UInt128, Int256, UInt256, Float*, Decimal*, Date, DateTime, DateTime64。

示例 `SELECT quantileGK(1, 0.25)(number + 1) FROM numbers(1000)`

### medianInterpolatedWeighted

`medianInterpolatedWeighted(level)(expr, weight)`

等价名称 quantileInterpolatedWeighted。起始版本 23.1.0。参数类型 expr (U)Int* / Int128 / UInt128 / Int256 / UInt256 / Float* / Decimal* / Date / DateTime / DateTime64；weight UInt*。返回 (U)Int*, Int128, UInt128, Int256, UInt256, Float*, Decimal*, Date, DateTime, DateTime64。

示例 `SELECT quantileInterpolatedWeighted(n, val) FROM t`

### medianTDigest

`medianTDigest(level)(expr)`

等价名称 quantileTDigest。起始版本 1.1.0。参数类型 expr (U)Int* / Float* / Date / DateTime。返回 Float32, Date, DateTime。

示例 `SELECT quantileTDigest(number) FROM numbers(10)`

### medianTDigestWeighted

`medianTDigestWeighted(level)(expr, weight)`

等价名称 quantileTDigestWeighted。起始版本 20.1.0。参数类型 expr (U)Int* / Float* / Date / DateTime；weight UInt*。返回 Float32, Date, DateTime。

示例 `SELECT quantileTDigestWeighted(number, 1) FROM numbers(10)`

### medianTiming

`medianTiming(level)(expr)`

等价名称 quantileTiming。起始版本 1.1.0。参数类型 expr (U)Int* / Float* / Date / DateTime。返回 Float32。

示例 `SELECT quantileTiming(response_time) FROM t`

### medianTimingWeighted

`medianTimingWeighted(level)(expr, weight)`

等价名称 quantileTimingWeighted。起始版本 1.1.0。参数类型 expr (U)Int* / Float* / Date / DateTime；weight UInt*。返回 Float32。

示例 `SELECT quantileTimingWeighted(response_time, weight) FROM t`

### mergedJSONPatch

`mergedJSONPatch(json, sort_key)`

起始版本 26.8.0。参数类型 json JSON。返回 JSON。

### min_by

`min_by(arg, val)`

等价名称 argMin。起始版本 1.1.0。参数类型 arg const String；val (U)Int8/16/32/64 / Float* / Date / DateTime / Tuple。

示例 `SELECT *`

### percent_rank

等价名称 percentRank。

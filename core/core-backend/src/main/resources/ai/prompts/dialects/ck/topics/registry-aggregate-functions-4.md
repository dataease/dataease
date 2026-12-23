# 注册表 Aggregate Functions · regrAvgX 至 timeSeriesFirstToGrid

> 在 ClickHouse 26.11 查 注册表 Aggregate Functions 的参数、写法或返回结果时读。

### regrAvgX

`regrAvgX(y, x)`

等价名称 regr_avgx。起始版本 26.9.0。参数类型 y (U)Int* / Float*；x (U)Int* / Float*。返回 Float64。

示例 `SELECT regr_avgx(y, x)`

### regrAvgY

`regrAvgY(y, x)`

等价名称 regr_avgy。起始版本 26.9.0。参数类型 y (U)Int* / Float*；x (U)Int* / Float*。返回 Float64。

示例 `SELECT regr_avgy(y, x)`

### regrCount

`regrCount(y, x)`

等价名称 regr_count。起始版本 26.9.0。参数类型 y (U)Int* / Float*；x (U)Int* / Float*。返回 UInt64。

示例 `SELECT regr_count(y, x)`

### regrIntercept

`regrIntercept(y, x)`

等价名称 regr_intercept。起始版本 26.9.0。参数类型 y (U)Int* / Float*；x (U)Int* / Float*。返回 Float64。

示例 `SELECT regr_intercept(y, x)`

### regrR2

`regrR2(y, x)`

等价名称 regr_r2。起始版本 26.9.0。参数类型 y (U)Int* / Float*；x (U)Int* / Float*。返回 Float64。

示例 `SELECT regr_r2(y, x)`

### regrSXX

`regrSXX(y, x)`

等价名称 regr_sxx。起始版本 26.9.0。参数类型 y (U)Int* / Float*；x (U)Int* / Float*。返回 Float64。

示例 `SELECT regr_sxx(y, x)`

### regrSXY

`regrSXY(y, x)`

等价名称 regr_sxy。起始版本 26.9.0。参数类型 y (U)Int* / Float*；x (U)Int* / Float*。返回 Float64。

示例 `SELECT regr_sxy(y, x)`

### regrSYY

`regrSYY(y, x)`

等价名称 regr_syy。起始版本 26.9.0。参数类型 y (U)Int* / Float*；x (U)Int* / Float*。返回 Float64。

示例 `SELECT regr_syy(y, x)`

### regrSlope

`regrSlope(y, x)`

等价名称 regr_slope。起始版本 26.9.0。参数类型 y (U)Int* / Float*；x (U)Int* / Float*。返回 Float64。

示例 `SELECT regr_slope(y, x)`

### regr_avgx

`regr_avgx(y, x)`

起始版本 26.9.0。参数类型 y (U)Int* / Float*；x (U)Int* / Float*。返回 Float64。

示例 `SELECT regr_avgx(y, x)`

### regr_avgy

`regr_avgy(y, x)`

起始版本 26.9.0。参数类型 y (U)Int* / Float*；x (U)Int* / Float*。返回 Float64。

示例 `SELECT regr_avgy(y, x)`

### regr_count

`regr_count(y, x)`

起始版本 26.9.0。参数类型 y (U)Int* / Float*；x (U)Int* / Float*。返回 UInt64。

示例 `SELECT regr_count(y, x)`

### regr_intercept

`regr_intercept(y, x)`

起始版本 26.9.0。参数类型 y (U)Int* / Float*；x (U)Int* / Float*。返回 Float64。

示例 `SELECT regr_intercept(y, x)`

### regr_r2

`regr_r2(y, x)`

起始版本 26.9.0。参数类型 y (U)Int* / Float*；x (U)Int* / Float*。返回 Float64。

示例 `SELECT regr_r2(y, x)`

### regr_slope

`regr_slope(y, x)`

起始版本 26.9.0。参数类型 y (U)Int* / Float*；x (U)Int* / Float*。返回 Float64。

示例 `SELECT regr_slope(y, x)`

### regr_sxx

`regr_sxx(y, x)`

起始版本 26.9.0。参数类型 y (U)Int* / Float*；x (U)Int* / Float*。返回 Float64。

示例 `SELECT regr_sxx(y, x)`

### regr_sxy

`regr_sxy(y, x)`

起始版本 26.9.0。参数类型 y (U)Int* / Float*；x (U)Int* / Float*。返回 Float64。

示例 `SELECT regr_sxy(y, x)`

### regr_syy

`regr_syy(y, x)`

起始版本 26.9.0。参数类型 y (U)Int* / Float*；x (U)Int* / Float*。返回 Float64。

示例 `SELECT regr_syy(y, x)`

### string_agg

`groupConcat[(delimiter [, limit])](expression)`

等价名称 groupConcat。起始版本 24.8.0。参数类型 expression String；delimiter String。返回 String。

示例 `SELECT groupConcat(Name) FROM Employees`

### timeSeriesAvgToGrid

`timeSeriesAvgToGrid(start_timestamp, end_timestamp, grid_step, staleness)(timestamp, value) timeSeriesAvgToGrid(start_timestamp, end_timestamp, grid_step, staleness)(samples)`

起始版本 26.9.0。参数类型 timestamp UInt32 / DateTime / DateTime64 / Array(UInt32) / Array(DateTime) / Array(DateTime64)；value Float* / Array(Float*)；samples Array(Tuple(T1, T2))。返回 Array(Nullable(Float64))。

示例 `SELECT timeSeriesAvgToGrid(start_ts, end_ts, step_seconds, window_seconds)(timestamp, value)`

### timeSeriesBottomKMasks

`timeSeriesBottomKMasks(k, key, values)`

起始版本 26.8.0。参数类型 k UInt* / Array(UInt*)；key UInt64；values Array(Nullable(Float32)) / Array(Nullable(Float64)) / Array(Float32) / Array(Float64)。返回 Array(Tuple(key UInt64, steps_mask Array(UInt8)))。

示例 `SELECT timeSeriesBottomKMasks(2, s.1, s.2)`

### timeSeriesCountToGrid

`timeSeriesCountToGrid(start_timestamp, end_timestamp, grid_step, staleness)(timestamp, value) timeSeriesCountToGrid(start_timestamp, end_timestamp, grid_step, staleness)(samples)`

起始版本 26.9.0。参数类型 timestamp UInt32 / DateTime / DateTime64 / Array(UInt32) / Array(DateTime) / Array(DateTime64)；value Float* / Array(Float*)；samples Array(Tuple(T1, T2))。返回 Array(Nullable(UInt64))。

示例 `SELECT timeSeriesCountToGrid(start_ts, end_ts, step_seconds, window_seconds)(timestamp, value)`

### timeSeriesFirstToGrid

`timeSeriesFirstToGrid(start_timestamp, end_timestamp, grid_step, staleness_window)(timestamp, value) timeSeriesFirstToGrid(start_timestamp, end_timestamp, grid_step, staleness_window)(samples)`

起始版本 26.10.0。参数类型 timestamp UInt32 / DateTime / DateTime64 / Array(UInt32) / Array(DateTime) / Array(DateTime64)；value Float* / Array(Float*)；samples Array(Tuple(T1, T2))。返回 Array(Nullable(Float*))。

示例 `SELECT timeSeriesFirstToGrid(start_ts, end_ts, step_seconds, window_seconds)(timestamp, value)`

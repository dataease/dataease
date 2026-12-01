# 注册表 Aggregate Functions · timeSeriesIncreaseToGrid 至 timeSeriesStddevToGrid

> 在 ClickHouse 26.11 查 注册表 Aggregate Functions 的参数、写法或返回结果时读。

### timeSeriesIncreaseToGrid

`timeSeriesIncreaseToGrid(start_timestamp, end_timestamp, grid_step, staleness)(timestamp, value) timeSeriesIncreaseToGrid(start_timestamp, end_timestamp, grid_step, staleness)(samples)`

起始版本 26.8.0。参数类型 timestamp UInt32 / DateTime / DateTime64 / Array(UInt32) / Array(DateTime) / Array(DateTime64)；value Float* / Array(Float*)；samples Array(Tuple(T1, T2))。返回 Array(Nullable(Float64))。

示例 `SELECT timeSeriesIncreaseToGrid(start_ts, end_ts, step_seconds, window_seconds)(timestamp, value)`

### timeSeriesLastToGrid

`timeSeriesLastToGrid(start_timestamp, end_timestamp, grid_step, staleness_window)(timestamp, value) timeSeriesLastToGrid(start_timestamp, end_timestamp, grid_step, staleness_window)(samples)`

起始版本 25.6.0。参数类型 timestamp UInt32 / DateTime / DateTime64 / Array(UInt32) / Array(DateTime) / Array(DateTime64)；value Float* / Array(Float*)；samples Array(Tuple(T1, T2))。返回 Array(Nullable(Float*))。

示例 `SELECT timeSeriesLastToGrid(start_ts, end_ts, step_seconds, window_seconds)(timestamp, value)`

### timeSeriesLimitKMasks

`timeSeriesLimitKMasks(k, key, sampling_key, values)`

起始版本 26.8.0。参数类型 k UInt* / Array(UInt*)；key UInt64；sampling_key UInt64；values Array(Nullable(Float32)) / Array(Nullable(Float64)) / Array(Float32) / Array(Float64)。返回 Array(Tuple(key UInt64, steps_mask Array(UInt8)))。

示例 `SELECT timeSeriesLimitKMasks(2, s.1, s.3, s.2)`

### timeSeriesLinearRegressionToGrid

`timeSeriesLinearRegressionToGrid(start_timestamp, end_timestamp, grid_step, staleness)(timestamp, value) timeSeriesLinearRegressionToGrid(start_timestamp, end_timestamp, grid_step, staleness)(samples)`

起始版本 26.9.0。参数类型 timestamp UInt32 / DateTime / DateTime64 / Array(UInt32) / Array(DateTime) / Array(DateTime64)；value Float* / Array(Float*)；samples Array(Tuple(T1, T2))。返回 Array(Tuple(intercept Nullable(Float64), slope Nullable(Float64)))。

### timeSeriesMadToGrid

`timeSeriesMadToGrid(start_timestamp, end_timestamp, grid_step, staleness)(timestamp, value) timeSeriesMadToGrid(start_timestamp, end_timestamp, grid_step, staleness)(samples)`

起始版本 26.10.0。参数类型 timestamp UInt32 / DateTime / DateTime64 / Array(UInt32) / Array(DateTime) / Array(DateTime64)；value Float* / Array(Float*)；samples Array(Tuple(T1, T2))。返回 Array(Nullable(Float64))。

示例 `SELECT timeSeriesMadToGrid(start_ts, end_ts, step_seconds, window_seconds)(timestamp, value)`

### timeSeriesMaxToGrid

`timeSeriesMaxToGrid(start_timestamp, end_timestamp, grid_step, staleness)(timestamp, value) timeSeriesMaxToGrid(start_timestamp, end_timestamp, grid_step, staleness)(samples)`

起始版本 26.9.0。参数类型 timestamp UInt32 / DateTime / DateTime64 / Array(UInt32) / Array(DateTime) / Array(DateTime64)；value Float* / Array(Float*)；samples Array(Tuple(T1, T2))。返回 Array(Nullable(Float*))。

示例 `SELECT timeSeriesMaxToGrid(start_ts, end_ts, step_seconds, window_seconds)(timestamp, value)`

### timeSeriesMinToGrid

`timeSeriesMinToGrid(start_timestamp, end_timestamp, grid_step, staleness)(timestamp, value) timeSeriesMinToGrid(start_timestamp, end_timestamp, grid_step, staleness)(samples)`

起始版本 26.9.0。参数类型 timestamp UInt32 / DateTime / DateTime64 / Array(UInt32) / Array(DateTime) / Array(DateTime64)；value Float* / Array(Float*)；samples Array(Tuple(T1, T2))。返回 Array(Nullable(Float*))。

示例 `SELECT timeSeriesMinToGrid(start_ts, end_ts, step_seconds, window_seconds)(timestamp, value)`

### timeSeriesPresentToGrid

`timeSeriesPresentToGrid(start_timestamp, end_timestamp, grid_step, staleness)(timestamp, value) timeSeriesPresentToGrid(start_timestamp, end_timestamp, grid_step, staleness)(samples)`

起始版本 26.9.0。参数类型 timestamp UInt32 / DateTime / DateTime64 / Array(UInt32) / Array(DateTime) / Array(DateTime64)；value Float* / Array(Float*)；samples Array(Tuple(T1, T2))。返回 Array(Nullable(UInt8))。

### timeSeriesQuantileToGrid

`timeSeriesQuantileToGrid(start_timestamp, end_timestamp, grid_step, staleness)(timestamp, value, phi) timeSeriesQuantileToGrid(start_timestamp, end_timestamp, grid_step, staleness)(samples, phi)`

起始版本 26.9.0。参数类型 timestamp UInt32 / DateTime / DateTime64 / Array(UInt32) / Array(DateTime) / Array(DateTime64)；value Float* / Array(Float*)；samples Array(Tuple(T1, T2))；phi Float* / UInt8/16/32/64 / Int8/16/32/64 / Array(Float*) / Array(UInt8/16/32/64) / Array(Int8/16/32/64)。返回 Array(Nullable(Float64))。

### timeSeriesStddevToGrid

`timeSeriesStddevToGrid(start_timestamp, end_timestamp, grid_step, staleness)(timestamp, value) timeSeriesStddevToGrid(start_timestamp, end_timestamp, grid_step, staleness)(samples)`

起始版本 26.10.0。参数类型 timestamp UInt32 / DateTime / DateTime64 / Array(UInt32) / Array(DateTime) / Array(DateTime64)；value Float* / Array(Float*)；samples Array(Tuple(T1, T2))。返回 Array(Nullable(Float64))。

示例 `SELECT timeSeriesStddevToGrid(start_ts, end_ts, step_seconds, window_seconds)(timestamp, value)`

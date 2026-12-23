# 注册表 Aggregate Functions · timeSeriesStdvarToGrid 至 timeSeriesTopKMasks

> 在 ClickHouse 26.11 查 注册表 Aggregate Functions 的参数、写法或返回结果时读。

### timeSeriesStdvarToGrid

`timeSeriesStdvarToGrid(start_timestamp, end_timestamp, grid_step, staleness)(timestamp, value) timeSeriesStdvarToGrid(start_timestamp, end_timestamp, grid_step, staleness)(samples)`

起始版本 26.10.0。参数类型 timestamp UInt32 / DateTime / DateTime64 / Array(UInt32) / Array(DateTime) / Array(DateTime64)；value Float* / Array(Float*)；samples Array(Tuple(T1, T2))。返回 Array(Nullable(Float64))。

示例 `SELECT timeSeriesStdvarToGrid(start_ts, end_ts, step_seconds, window_seconds)(timestamp, value)`

### timeSeriesSumToGrid

`timeSeriesSumToGrid(start_timestamp, end_timestamp, grid_step, staleness)(timestamp, value) timeSeriesSumToGrid(start_timestamp, end_timestamp, grid_step, staleness)(samples)`

起始版本 26.9.0。参数类型 timestamp UInt32 / DateTime / DateTime64 / Array(UInt32) / Array(DateTime) / Array(DateTime64)；value Float* / Array(Float*)；samples Array(Tuple(T1, T2))。返回 Array(Nullable(Float64))。

示例 `SELECT timeSeriesSumToGrid(start_ts, end_ts, step_seconds, window_seconds)(timestamp, value)`

### timeSeriesTimestampOfFirstToGrid

`timeSeriesTimestampOfFirstToGrid(start_timestamp, end_timestamp, grid_step, staleness_window)(timestamp, value) timeSeriesTimestampOfFirstToGrid(start_timestamp, end_timestamp, grid_step, staleness_window)(samples)`

起始版本 26.10.0。参数类型 timestamp UInt32 / DateTime / DateTime64 / Array(UInt32) / Array(DateTime) / Array(DateTime64)；value Float* / Array(Float*)；samples Array(Tuple(T1, T2))。返回 Array(Nullable(UInt32)), Array(Nullable(DateTime)), Array(Nullable(DateTime64))。

示例 `SELECT timeSeriesTimestampOfFirstToGrid(start_ts, end_ts, step_seconds, window_seconds)(timestamp, value)`

### timeSeriesTimestampOfLastToGrid

`timeSeriesTimestampOfLastToGrid(start_timestamp, end_timestamp, grid_step, staleness_window)(timestamp, value) timeSeriesTimestampOfLastToGrid(start_timestamp, end_timestamp, grid_step, staleness_window)(samples)`

起始版本 26.10.0。参数类型 timestamp UInt32 / DateTime / DateTime64 / Array(UInt32) / Array(DateTime) / Array(DateTime64)；value Float* / Array(Float*)；samples Array(Tuple(T1, T2))。返回 Array(Nullable(UInt32)), Array(Nullable(DateTime)), Array(Nullable(DateTime64))。

示例 `SELECT timeSeriesTimestampOfLastToGrid(start_ts, end_ts, step_seconds, window_seconds)(timestamp, value)`

### timeSeriesTimestampOfMaxToGrid

`timeSeriesTimestampOfMaxToGrid(start_timestamp, end_timestamp, grid_step, staleness)(timestamp, value) timeSeriesTimestampOfMaxToGrid(start_timestamp, end_timestamp, grid_step, staleness)(samples)`

起始版本 26.9.0。参数类型 timestamp UInt32 / DateTime / DateTime64 / Array(UInt32) / Array(DateTime) / Array(DateTime64)；value Float* / Array(Float*)；samples Array(Tuple(T1, T2))。返回 Array(Nullable(UInt32)), Array(Nullable(DateTime)), Array(Nullable(DateTime64))。

示例 `SELECT timeSeriesTimestampOfMaxToGrid(start_ts, end_ts, step_seconds, window_seconds)(timestamp, value)`

### timeSeriesTimestampOfMinToGrid

`timeSeriesTimestampOfMinToGrid(start_timestamp, end_timestamp, grid_step, staleness)(timestamp, value) timeSeriesTimestampOfMinToGrid(start_timestamp, end_timestamp, grid_step, staleness)(samples)`

起始版本 26.9.0。参数类型 timestamp UInt32 / DateTime / DateTime64 / Array(UInt32) / Array(DateTime) / Array(DateTime64)；value Float* / Array(Float*)；samples Array(Tuple(T1, T2))。返回 Array(Nullable(UInt32)), Array(Nullable(DateTime)), Array(Nullable(DateTime64))。

示例 `SELECT timeSeriesTimestampOfMinToGrid(start_ts, end_ts, step_seconds, window_seconds)(timestamp, value)`

### timeSeriesTopKMasks

`timeSeriesTopKMasks(k, key, values)`

起始版本 26.8.0。参数类型 k UInt* / Array(UInt*)；key UInt64；values Array(Nullable(Float32)) / Array(Nullable(Float64)) / Array(Float32) / Array(Float64)。返回 Array(Tuple(key UInt64, steps_mask Array(UInt8)))。

示例 `SELECT timeSeriesTopKMasks(2, s.1, s.2)`

# aggregate-functions · sumMappedArrays 至 timeSeriesResampleToGridWithStal

> 在 ClickHouse 查 aggregate-functions 的参数、写法或返回结果时读。

### sumMappedArrays

`sumMappedArrays(key, value1 [, value2, ...]) sumMappedArrays(Tuple(key, value1 [, value2, ...]))`

适用于 1.1.0 起。返回一个由数组组成的 tuple：第一个数组包含排序后的键，后续数组包含对应键的求和值。Tuple

示例 `SELECT sumMappedArrays(browser_metrics.browser, browser_metrics.impressions, browser_metrics.clicks) AS result`

### sumWithOverflow

`sumWithOverflow(num)`

适用于 1.1.0 起。这些值的总和。(U)Int* 或 Float* 或 Decimal*

### theilsU

`theilsU(column1, column2)`

适用于 22.1.0 起。返回介于 0 和 1 之间的数值。Float64

示例 `SELECT theilsU(a, b)`

### timeSeriesChangesToGrid

`timeSeriesChangesToGrid(start_timestamp, end_timestamp, grid_step, staleness)(timestamp, value)`

适用于 25.6.0 起。在指定网格上的 changes 值，类型为 Array(Nullable(Float64))。返回数组中每个元素对应一个时间网格点。如果在对应时间窗口内没有样本可用于计算某个网格点的 changes 值，则该元素为 NULL。

示例 `SELECT timeSeriesChangesToGrid(start_ts, end_ts, step_seconds, window_seconds)(timestamp, value)`

### timeSeriesDeltaToGrid

`timeSeriesDeltaToGrid(start_timestamp, end_timestamp, grid_step, staleness)(timestamp, value)`

适用于 25.6.0 起。返回在指定网格上的 delta 值。返回的数组在每个时间网格点包含一个值。如果在窗口内没有足够的样本来计算某个网格点的 delta 值，则该值为 NULL。Array(Nullable(Float64))

示例 `SELECT timeSeriesDeltaToGrid(start_ts, end_ts, step_seconds, window_seconds)(timestamp, value)`

### timeSeriesDerivToGrid

`timeSeriesDerivToGrid(start_timestamp, end_timestamp, grid_step, staleness)(timestamp, value)`

在指定网格上的 deriv 值，类型为 Array(Nullable(Float64))。返回数组对每个时间网格点包含一个值。如果在窗口中没有足够的样本来计算某个特定网格点的导数值，则该位置的值为 NULL。

示例 `SELECT timeSeriesDerivToGrid(start_ts, end_ts, step_seconds, window_seconds)(timestamp, value)`

### timeSeriesGroupArray

`timeSeriesGroupArray(timestamp, value)`

适用于 25.8.0 起。返回一个按时间戳升序排序的元组数组 (timestamp, value)。如果同一时间戳有多个值，则函数会取其中的最大值。Array(Tuple(T1, T2))

示例 `SELECT timeSeriesGroupArray(timestamp, value)`

### timeSeriesInstantDeltaToGrid

`timeSeriesInstantDeltaToGrid(start_timestamp, end_timestamp, grid_step, staleness)(timestamp, value)`

适用于 25.6.0 起。返回指定网格上的 idelta 值。返回的数组中，每个时间网格点对应一个值。如果在窗口内没有足够的样本来计算某个网格点的瞬时增量值，则该值为 NULL。Array(Nullable(Float64))

示例 `SELECT timeSeriesInstantDeltaToGrid(start_ts, end_ts, step_seconds, window_seconds)(timestamp, value)`

### timeSeriesInstantRateToGrid

`timeSeriesInstantRateToGrid(start_timestamp, end_timestamp, grid_step, staleness)(timestamp, value)`

适用于 25.6.0 起。返回指定网格上的 irate 值。返回的数组中每个时间网格点对应一个值。如果在窗口内没有足够的样本为某个网格点计算瞬时速率值，则该值为 NULL。Array(Nullable(Float64))

示例 `SELECT timeSeriesInstantRateToGrid(start_ts, end_ts, step_seconds, window_seconds)(timestamp, value)`

### timeSeriesLastTwoSamples

`timeSeriesLastTwoSamples(timestamp, value)`

返回一对长度在 0 到 2 之间且等长的数组。第一个数组包含采样后时间序列的时间戳，第二个数组包含时间序列对应的数值。Tuple(Array(DateTime), Array(Float64))

示例 `SELECT *`

### timeSeriesPredictLinearToGrid

`timeSeriesPredictLinearToGrid(start_timestamp, end_timestamp, grid_step, staleness, predict_offset)(timestamp, value)`

指定网格上的 predict_linear 值，类型为 Array(Nullable(Float64))。返回的数组包含每个时间网格点的一个值。如果在窗口内没有足够的样本来计算某个网格点的速率值，则该值为 NULL。

示例 `SELECT timeSeriesPredictLinearToGrid(start_ts, end_ts, step_seconds, window_seconds, predict_offset)(timestamp, value)`

### timeSeriesRateToGrid

`timeSeriesRateToGrid(start_timestamp, end_timestamp, grid_step, staleness)(timestamp, value)`

适用于 25.6.0 起。返回在指定网格上的 rate 值。返回的数组对每个时间网格点包含一个值。如果在窗口内没有足够的样本来计算某个网格点的 rate 值，则该值为 NULL。Array(Nullable(Float64))

示例 `SELECT timeSeriesRateToGrid(start_ts, end_ts, step_seconds, window_seconds)(timestamp, value)`

### timeSeriesResampleToGridWithStaleness

`timeSeriesResampleToGridWithStaleness(start_timestamp, end_timestamp, grid_step, staleness_window)(timestamp, value)`

适用于 25.6.0 起。别名 timeSeriesLastToGrid。返回重新采样到指定网格的时间序列值。返回的数组中，每个时间网格点对应一个值。如果某个网格点没有样本，则该值为 NULL。Array(Nullable(Float64))

示例 `SELECT timeSeriesResampleToGridWithStaleness(start_ts, end_ts, step_seconds, window_seconds)(timestamp, value)`

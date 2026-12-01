# aggregate-functions · timeSeriesResetsToGrid 至 windowFunnel

> 在 ClickHouse 查 aggregate-functions 的参数、写法或返回结果时读。

### timeSeriesResetsToGrid

`timeSeriesResetsToGrid(start_timestamp, end_timestamp, grid_step, staleness)(timestamp, value)`

适用于 25.6.0 起。指定网格上的 resets 值，类型为 Array(Nullable(Float64))。返回的数组中，每一个时间网格点对应一个值。如果在某个网格点对应的窗口内没有样本可用于计算该点的 resets 值，则该值为 NULL。

示例 `SELECT timeSeriesResetsToGrid(start_ts, end_ts, step_seconds, window_seconds)(timestamp, value)`

### topK

`topK(N)(column) topK(N, load_factor)(column) topK(N, load_factor, 'counts')(column)`

适用于 1.1.0 起。返回一个包含近似最频繁值的数组，按近似频率的降序排序。Array

示例 `SELECT topK(3)(AirlineID) AS res`

### topKWeighted

`topKWeighted(N)(column, weight) topKWeighted(N, load_factor)(column, weight) topKWeighted(N, load_factor, 'counts')(column, weight)`

适用于 1.1.0 起。返回一个数组，其中包含其权重近似总和最大的值。Array

示例 `SELECT topKWeighted(2)(value, weight) FROM values('value String, weight UInt8', ('a',3), ('b',1))`

### uniq

`uniq(x[, ...])`

适用于 1.1.0 起。返回一个 UInt64 类型的数字，表示不同值的近似数量。UInt64

示例 `SELECT uniq(category) as unique_categories`

### uniqCombined

`uniqCombined(HLL_precision)(x[, ...]) uniqCombined(x[, ...])`

适用于 1.1.0 起。返回一个 UInt64 类型的数值，表示不同参数值的近似个数。UInt64

示例 `SELECT uniqCombined(number) FROM numbers(1e6)`

### uniqCombined64

`uniqCombined64(HLL_precision)(x[, ...]) uniqCombined64(x[, ...])`

适用于 20.1.0 起。返回一个 UInt64 类型的数字，表示参数取值的近似去重计数。UInt64

示例 `SELECT uniqCombined64(number) FROM numbers(1e10)`

### uniqExact

`uniqExact(x[, ...])`

适用于 1.1.0 起。返回不同参数取值的精确计数，返回类型为 UInt64。UInt64

示例 `SELECT uniqExact(category) as exact_unique_categories`

### uniqHLL12

`uniqHLL12(x[, ...])`

适用于 1.1.0 起。返回一个 UInt64 类型的数值，表示不同参数值的近似数量。UInt64

示例 `SELECT uniqHLL12(category) AS hll_unique_categories`

### uniqTheta

`uniqTheta(x[, ...])`

适用于 21.6.0 起。返回一个 UInt64 类型的数值，表示不同参数值的近似个数。

示例 `SELECT uniqTheta(category) as theta_unique_categories`

### uniqUpTo(N)(x)

示例 `SELECT SearchPhrase`

### varPop

`varPop(x)`

适用于 1.1.0 起。别名 VAR_POP。Returns the population variance of x. Float64

示例 `SELECT varPop(x) AS var_pop`

### varPopStable

`varPopStable(x)`

适用于 1.1.0 起。返回 x 的总体方差。Float64

示例 `SELECT varPopStable(x) AS var_pop_stable`

### varSamp

`varSamp(x)`

适用于 1.1.0 起。别名 VAR_SAMP。Returns the sample variance of the input data set x. Float64

示例 `SELECT round(varSamp(x),3) AS var_samp FROM test_data`

### varSampStable

`varSampStable(x)`

适用于 1.1.0 起。返回输入数据集的样本方差。Float64

示例 `SELECT round(varSampStable(x),3) AS var_samp_stable FROM test_data`

### welchTTest

`welchTTest([confidence_level])(sample_data, sample_index)`

适用于 21.1.0 起。

示例 `SELECT welchTTest(sample_data, sample_index) FROM welch_ttest`

### windowFunnel

`windowFunnel(window, [mode, [mode, ... ]])(timestamp, cond1, cond2, ..., condN)`

在滑动时间窗口内，事件链中连续满足条件的最大数量。

# aggregate-functions · retention 至 sumMapWithOverflow

> 在 ClickHouse 查 aggregate-functions 的参数、写法或返回结果时读。

### retention

`retention(cond1, cond2, ..., cond32);`

由 1 或 0 组成的数组。

示例 `SELECT * FROM retention_test`

### sequenceCount

`sequenceCount(pattern)(timestamp, cond1, cond2, ...)`

* 匹配到的、互不重叠的事件链数量。

示例 `SELECT sequenceCount('(?1).*(?2)')(time, number = 1, number = 2) FROM t`

### sequenceMatch

`sequenceMatch(pattern)(timestamp, cond1, cond2, ...)`

* 如果匹配到模式，返回 1。

示例 `SELECT sequenceMatch('(?1)(?2)')(time, number = 1, number = 2) FROM t`

### sequenceMatchEvents

`sequenceMatchEvents(pattern)(timestamp, cond1, cond2, ...)`

* 由事件链中与条件参数 (?N) 匹配的时间戳构成的数组。数组中元素的位置与该条件参数在模式中的位置一一对应。

示例 `SELECT sequenceMatchEvents('(?1).*(?2).*(?1)(?3)')(time, number = 1, number = 2, number = 4) FROM t`

### sequenceNextNode

`sequenceNextNode(direction, base)(timestamp, event_column, base_condition, event1, event2, event3, ...)`

* event_column[next_index] — 当模式匹配且存在下一个值时返回。

示例 `SELECT id, sequenceNextNode('forward', 'head')(dt, page, page = 'A', page = 'A', page = 'B') as next_flow FROM test_flow GROUP BY id`

### simpleLinearRegression

`simpleLinearRegression(x, y)`

返回结果直线 y = k*x + b 的常数 (k, b)。Tuple(Float64, Float64)

示例 `SELECT arrayReduce('simpleLinearRegression', [0, 1, 2, 3], [0, 1, 2, 3])`

### singleValueOrNull

`singleValueOrNull(x)`

适用于 21.9.0 起。如果 x 中只有一个唯一的非 NULL 值，则返回该唯一值；如果不存在任何非 NULL 值，或者存在至少两个不同的非 NULL 值，则返回 NULL。返回类型为 Any 或 NULL

示例 `SELECT singleValueOrNull(x) FROM test`

### skewPop

`skewPop(expr)`

返回给定分布的偏度。Float64

示例 `SELECT skewPop(number) FROM numbers(100)`

### skewSamp

`skewSamp(expr)`

适用于 20.1.0 起。返回给定分布的偏度。如果 n <= 1 (n 是样本大小) ，则函数返回 nan。Float64

示例 `SELECT skewSamp(number) FROM numbers(100)`

### sparkbar

`sparkbar(buckets[, min_x, max_x])(x, y)`

适用于 21.11.0 起。别名 sparkBar。返回频率直方图。String

示例 `SELECT sparkbar(9)(event_date, cnt) FROM (SELECT sum(value) AS cnt, event_date FROM spark_bar_data GROUP BY event_date)`

### stddevPop

`stddevPop(x)`

适用于 1.1.0 起。别名 STD, STDDEV_POP。返回 x 的总体方差的平方根。Float64

示例 `SELECT stddevPop(population) AS stddev FROM test_data`

### stddevPopStable

`stddevPopStable(x)`

返回 x 的方差的平方根。Float64

示例 `SELECT stddevPopStable(population) AS stddev`

### stddevSamp

`stddevSamp(x)`

适用于 1.1.0 起。别名 STDDEV_SAMP, STDDEV。返回 x 的样本方差的平方根值。Float64

示例 `SELECT stddevSamp(population)`

### stddevSampStable

`stddevSampStable(x)`

适用于 1.1.0 起。返回 x 的样本方差的平方根值。Float64

示例 `SELECT stddevSampStable(population)`

### stochasticLinearRegression

`stochasticLinearRegression([learning_rate, l2_regularization_coef, mini_batch_size, method])(target, x1, x2, ...)`

适用于 20.1.0 起。返回训练好的线性回归模型权重。前面的值对应模型参数，最后一个值为偏置 (bias) 。使用 evalMLMethod 进行预测。Array(Float64)

示例 `SELECT stochasticLinearRegression(0.01)(target, x1, x2) FROM train_data`

### stochasticLogisticRegression

`stochasticLogisticRegression([learning_rate, l2_regularization_coef, mini_batch_size, method])(target, x1, x2, ...)`

适用于 20.1.0 起。返回训练后的逻辑回归模型权重。使用 evalMLMethod 进行预测,该函数返回对象标签为 1 的概率。Array(Float64)

示例 `SELECT evalMLMethod(model, x1, x2)`

### studentTTest

`studentTTest([confidence_level])(sample_data, sample_index)`

适用于 21.1.0 起。

示例 `SELECT studentTTest(sample_data, sample_index) FROM student_ttest`

### studentTTestOneSample

`studentTTestOneSample([confidence_level])(sample_data, population_mean)`

适用于 25.10.0 起。

示例 `SELECT studentTTestOneSample()(value, 20.0) FROM t`

### sum

`sum(num)`

返回这些值的总和，类型为 (U)Int*、Float* 或 Decimal*。

示例 `SELECT sum(salary) FROM employees`

### sumCount

`sumCount(x)`

适用于 21.6.0 起。返回一个元组 (sum, count)，其中 sum 是数值的总和，count 是值不为 NULL 的行数。Tuple

示例 `SELECT sumCount(x) FROM s_table`

### sumKahan

`sumKahan(x)`

适用于 1.1.0 起。返回数值之和。(U)Int* 或 Float* 或 Decimal

示例 `SELECT sum(0.1), sumKahan(0.1) FROM numbers(10)`

### sumMapFiltered

* 返回一个包含两个数组的元组 (tuple) ：按排序顺序的键，以及对应键的求和值。

示例 `SELECT sumMapFiltered([1, 4, 8])(statusMap.status, statusMap.requests) FROM sum_map`

### sumMapFilteredWithOverflow

* 返回由两个数组组成的元组：按排序顺序排列的键，以及对应键的累加值。

示例 `SELECT sumMapFilteredWithOverflow([1, 4, 8])(statusMap.status, statusMap.requests) as summap_overflow, toTypeName(summap_overflow) FROM sum_map`

### sumMapWithOverflow

`sumMapWithOverflow(key, value) sumMapWithOverflow(Tuple(key, value))`

适用于 20.1.0 起。返回包含两个数组的元组：按排序后顺序排列的键，以及对应键的值之和。Tuple(Array, Array)

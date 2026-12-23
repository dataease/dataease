# aggregate-functions · analysisOfVariance 至 covarSampMatrix

> 在 ClickHouse 查 aggregate-functions 的参数、写法或返回结果时读。

### analysisOfVariance

`analysisOfVariance(val, group_no)`

适用于 22.10.0 起。别名 anova。返回一个元组，包含 F 统计量和 p 值。Tuple(Float64, Float64)

示例 `SELECT analysisOfVariance(number, number % 2) FROM numbers(1048575)`

### any

`any(column)[ RESPECT NULLS]`

适用于 1.1.0 起。别名 any_value, first_value。返回遇到的第一个值。

示例 `SELECT any(city), anyRespectNulls(city) FROM tab`

### anyHeavy

`anyHeavy(column)`

适用于 1.1.0 起。返回一个出现频率较高的值。结果是非确定性的。Any

示例 `SELECT anyHeavy(AirlineID) AS res`

### anyLast

`anyLast(column) [RESPECT NULLS]`

适用于 1.1.0 起。别名 last_value。返回最后遇到的值。Any

示例 `SELECT anyLast(city), anyLastRespectNulls(city) FROM tab`

### approx_top_k

`approx_top_k(N[, reserved])(column)`

别名 approx_top_count。返回一个数组，其中包含近似的最高频值及其计数，并按近似频率的降序排序。Array

示例 `SELECT approx_top_k(2)(k)`

### approx_top_sum

`approx_top_sum(N[, reserved])(column, weight)`

适用于 1.1.0 起。返回一个数组，包含近似的最频繁值及其计数，并按近似频率的降序排序。Array

示例 `SELECT approx_top_sum(2)(k, w)`

### argAndMax

`argAndMax(arg, val)`

适用于 1.1.0 起。返回一个元组，该元组包含与最大 val 值对应的 arg 值以及最大 val 值。Tuple

示例 `SELECT argAndMax(user, salary) FROM salary`

### argAndMin

`argAndMin(arg, val)`

适用于 1.1.0 起。返回一个 tuple，其中包含与最小 val 值对应的 arg 值，以及该最小的 val 值。Tuple

示例 `SELECT argAndMin(user, salary) FROM salary`

### argMax

`argMax(arg, val)`

适用于 1.1.0 起。返回与最大 val 值对应的 arg 值。类型与 arg 类型相同。

示例 `SELECT argMax(user, salary) FROM salary`

### argMin

`argMin(arg, val)`

适用于 1.1.0 起。返回与最小 val 值相对应的 arg 值。类型与 arg 的类型一致。

示例 `SELECT argMin(user, salary) FROM salary`

### avg

`avg(x)`

返回算术平均值；当输入参数 x 为空时，返回 NaN。返回类型为 Float64

示例 `SELECT avg(x) FROM VALUES('x Int8', 0, 1, 2, 3, 4, 5)`

### avgWeighted

`avgWeighted(x, weight)`

如果所有权重都等于 0 或提供的权重参数为空，则返回 NaN；否则返回加权平均值。Float64

示例 `SELECT avgWeighted(x, w)`

### boundingRatio

`boundingRatio(x, y)`

返回最左侧点和最右侧点之间连线的斜率；当数据为空时，返回 NaN。Float64

示例 `SELECT boundingRatio(number, number * 1.5)`

### categoricalInformationValue

`categoricalInformationValue(category1[, category2, ...,]tag)`

适用于 20.1.0 起。返回一个 Float64 类型的数组，表示每种唯一类别组合的信息值。每个值表示该类别组合对目标变量的预测能力。Array(Float64)

示例 `SELECT categoricalInformationValue(Age < 15, IsMobile)`

### combinators

`<aggFunction>SimpleState(x)`

返回 SimpleAggregateFunction(...) 类型的聚合函数值。

### combinators

`<aggFunction>OrDefault(x)`

如果没有任何可聚合的数据，则返回聚合函数返回类型的默认值。

示例 `SELECT avg(number), avgOrDefault(number) FROM numbers(0)`

### combinators

`<aggFunction>OrNull(x)`

* 聚合函数的结果，转换为 Nullable 数据类型。

示例 `SELECT sumOrNull(number), toTypeName(sumOrNull(number)) FROM numbers(10) WHERE number > 10`

### contingency

`contingency(column1, column2)`

适用于 22.1.0 起。返回一个介于 0 和 1 之间的值。结果越大，两列之间的关联越紧密。Float64

### corr

`corr(x, y)`

适用于 1.1.0 起。Returns the Pearson correlation coefficient. Float64

示例 `SELECT corr(x_value, y_value)`

### corrMatrix

`corrMatrix(x1[, x2, ...])`

适用于 23.2.0 起。返回相关矩阵。Array(Array(Float64))

示例 `SELECT arrayMap(x -> round(x, 3), arrayJoin(corrMatrix(a, b, c, d))) AS corrMatrix`

### corrStable

`corrStable(x, y)`

适用于 1.1.0 起。Returns the Pearson correlation coefficient. Float64

示例 `SELECT corrStable(x_value, y_value)`

### count

`count([expr])`

适用于 1.1.0 起。如果在无参数的情况下调用函数，则返回行数；否则返回传入表达式结果为非 null 值的次数。UInt64

示例 `SELECT count() FROM t`

### covarPop

`covarPop(x, y)`

适用于 1.1.0 起。别名 COVAR_POP。Returns the population covariance between x and y. Float64

示例 `SELECT covarPop(x_value, y_value)`

### covarPopMatrix

`covarPopMatrix(x1[, x2, ...])`

返回总体协方差矩阵。Array(Array(Float64))

示例 `SELECT arrayMap(x -> round(x, 3), arrayJoin(covarPopMatrix(a, b, c, d))) AS covarPopMatrix`

### covarPopStable

`covarPopStable(x, y)`

适用于 1.1.0 起。返回 x 与 y 的总体协方差。Float64

示例 `SELECT covarPopStable(x_value, y_value)`

### covarSamp

`covarSamp(x, y)`

适用于 1.1.0 起。别名 COVAR_SAMP。返回 x 与 y 之间的样本协方差。当 n <= 1 时返回 nan。Float64

示例 `SELECT covarSamp(x_value, y_value)`

### covarSampMatrix

`covarSampMatrix(x1[, x2, ...])`

适用于 23.2.0 起。返回样本协方差矩阵。Array(Array(Float64))

示例 `SELECT arrayMap(x -> round(x, 3), arrayJoin(covarSampMatrix(a, b, c, d))) AS covarSampMatrix`

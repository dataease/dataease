# 注册表 Aggregate Functions · BIT_AND 至 max_by

> 在 ClickHouse 26.11 查 注册表 Aggregate Functions 的参数、写法或返回结果时读。

### BIT_AND

`BIT_AND(expr)`

等价名称 groupBitAnd。起始版本 1.1.0。参数类型 expr (U)Int*。返回 (U)Int*。

示例 `SELECT groupBitAnd(num) FROM t`

### BIT_OR

`BIT_OR(expr)`

等价名称 groupBitOr。起始版本 1.1.0。参数类型 expr (U)Int*。返回 (U)Int*。

示例 `SELECT groupBitOr(num) FROM t`

### BIT_XOR

`BIT_XOR(expr)`

等价名称 groupBitXor。起始版本 1.1.0。参数类型 expr (U)Int*。返回 (U)Int*。

示例 `SELECT groupBitXor(num) FROM t`

### COVAR_POP

`COVAR_POP(x, y)`

等价名称 covarPop。起始版本 1.1.0。参数类型 x (U)Int* / Float* / Decimal；y (U)Int* / Float* / Decimal。返回 Float64。

示例 `SELECT covarPop(x_value, y_value)`

### COVAR_SAMP

`COVAR_SAMP(x, y)`

等价名称 covarSamp。起始版本 1.1.0。参数类型 x (U)Int* / Float* / Decimal；y (U)Int* / Float* / Decimal。返回 Float64。

示例 `SELECT covarSamp(x_value, y_value)`

### STD

`STD(x)`

等价名称 stddevPop。起始版本 1.1.0。参数类型 x (U)Int* / Float* / Decimal*。返回 Float64。

示例 `SELECT stddevPop(population) AS stddev FROM test_data`

### STDDEV

`STDDEV(x)`

等价名称 stddevSamp。起始版本 1.1.0。参数类型 x (U)Int* / Float* / Decimal*。返回 Float64。

示例 `SELECT STDDEV(number) FROM numbers(4)`

### STDDEV_POP

`STDDEV_POP(x)`

等价名称 stddevPop。起始版本 1.1.0。参数类型 x (U)Int* / Float* / Decimal*。返回 Float64。

示例 `SELECT stddevPop(population) AS stddev FROM test_data`

### STDDEV_SAMP

`STDDEV_SAMP(x)`

等价名称 stddevSamp。起始版本 1.1.0。参数类型 x (U)Int* / Float* / Decimal*。返回 Float64。

示例 `SELECT STDDEV_SAMP(number) FROM numbers(4)`

### VAR_POP

`VAR_POP(x)`

等价名称 varPop。起始版本 1.1.0。参数类型 x (U)Int* / Float* / Decimal*。返回 Float64。

示例 `SELECT VAR_POP(number) FROM numbers(4)`

### VAR_SAMP

`VAR_SAMP(x)`

等价名称 varSamp。起始版本 1.1.0。参数类型 x (U)Int* / Float* / Decimal*。返回 Float64。

示例 `SELECT round(varSamp(x),3) AS var_samp FROM test_data`

### anova

`anova(val, group_no)`

等价名称 analysisOfVariance。起始版本 22.10.0。参数类型 val (U)Int* / Float* / Decimal；group_no (U)Int* / Float* / Decimal。返回 Tuple(Float64, Float64)。

示例 `SELECT analysisOfVariance(number, number % 2) FROM numbers(1048575)`

### anyLastRespectNulls

等价名称 anyLast_respect_nulls。

### anyRespectNulls

等价名称 any_respect_nulls。

### anyValueRespectNulls

等价名称 any_respect_nulls。

### any_value

`any_value(column)[ RESPECT NULLS]`

等价名称 any。起始版本 1.1.0。参数类型 column Any。返回 Any。

示例 `SELECT any(city), anyRespectNulls(city) FROM tab`

### any_value_respect_nulls

等价名称 any_respect_nulls。

### approx_top_count

`approx_top_count(N[, reserved])(column)`

等价名称 approx_top_k。起始版本 1.1.0。参数类型 column String。返回 Array。

示例 `SELECT approx_top_k(2)(k)`

### arbitrary

`arbitrary(column)[ RESPECT NULLS]`

等价名称 any。起始版本 1.1.0。参数类型 column Any。返回 Any。

示例 `SELECT any(city), anyRespectNulls(city) FROM tab`

### array_agg

`array_agg(x) groupArray(max_size)(x)`

等价名称 groupArray。起始版本 1.1.0。参数类型 x Any。返回 Array。

示例 `SELECT id, groupArray(10)(name) FROM ck GROUP BY id ORDER BY id`

### bitwise_and_agg

`bitwise_and_agg(expr)`

等价名称 groupBitAnd。起始版本 1.1.0。参数类型 expr (U)Int*。返回 (U)Int*。

示例 `SELECT groupBitAnd(num) FROM t`

### bitwise_or_agg

`bitwise_or_agg(expr)`

等价名称 groupBitOr。起始版本 1.1.0。参数类型 expr (U)Int*。返回 (U)Int*。

示例 `SELECT groupBitOr(num) FROM t`

### bitwise_xor_agg

`bitwise_xor_agg(expr)`

等价名称 groupBitXor。起始版本 1.1.0。参数类型 expr (U)Int*。返回 (U)Int*。

示例 `SELECT groupBitXor(num) FROM t`

### bool_and

`bool_and(column)`

等价名称 min。起始版本 1.1.0。参数类型 column Any。返回 Any。

示例 `SELECT min(salary) FROM employees`

### bool_or

`bool_or(column)`

等价名称 max。起始版本 1.1.0。参数类型 column Any。返回 Any。

示例 `SELECT max(salary) FROM employees`

### firstValueRespectNulls

等价名称 any_respect_nulls。

### first_value_respect_nulls

等价名称 any_respect_nulls。

### gini

`gini(expr)`

起始版本 26.8.0。参数类型 expr (U)Int* / Float* / Decimal。返回 Float64。

示例 `SELECT gini(x) FROM (SELECT 100 AS x FROM numbers(10))`

### groupFormat

`groupFormat(format)(x, y, ...)`

参数类型 x, y, ... Any。返回 String。

示例 `SELECT groupFormat('JSONEachRow')(number, toString(number))`

### group_concat

`groupConcat[(delimiter [, limit])](expression)`

等价名称 groupConcat。起始版本 24.8.0。参数类型 expression String；delimiter String。返回 String。

示例 `SELECT groupConcat(Name) FROM Employees`

### lastValueRespectNulls

等价名称 anyLast_respect_nulls。

### last_value_respect_nulls

等价名称 anyLast_respect_nulls。

### lttb

`lttb(n)(x, y)`

等价名称 largestTriangleThreeBuckets。起始版本 23.10.0。参数类型 x (U)Int* / Float* / Decimal / Date / Date32 / DateTime / DateTime64；y (U)Int* / Float* / Decimal / Date / Date32 / DateTime / DateTime64。返回 Array(Tuple(Float64, Float64))。

示例 `SELECT largestTriangleThreeBuckets(4)(x, y) FROM largestTriangleThreeBuckets_test`

### max_by

`max_by(arg, val)`

等价名称 argMax。起始版本 1.1.0。参数类型 arg const String；val (U)Int8/16/32/64 / Float* / Date / DateTime / Tuple。

示例 `SELECT *`

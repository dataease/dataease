# 聚合与有序集合 · regr_avgy 至 var_pop

> 查线性预测、斜率、截距、非空配对数、标准差、总和或按序拼接时读。

线性回归的参数依次为观测值 y 和自变量 x。两列都是数值且均非 NULL 的行才参与拟合。
对 (x,y) 为 (1,3)、(2,5)、(3,NULL)、(NULL,11) 的数据，REGR_COUNT(y,x) 为 2，斜率为 2，截距为 1。
用截距加斜率乘以 4 估计 x=4 时的 y，得到 9。没有有效对时配对数为 0，所有有效 x 相同时斜率为 NULL。
REGR 系列用于原生 SQL，计算字段助手的公式不支持这些函数。

常规聚合在每组计算一次。FILTER 决定参与行，聚合内 ORDER BY 决定输入顺序。WITHIN GROUP 包含排序表达式。聚合可用的列与整组行有关。

## regr_avgy

对 X、Y 都非空的样本求 X 均值、Y 均值或样本数。参数顺序 Y、X。

- `regr_avgy(Y double precision, X double precision) → double precision`

目录重载（参数 → 返回）

- `regr_avgy(float8, float8) → float8`

例如 `SELECT regr_avgy(v,v+1) FROM (VALUES (10),(20)) AS t(v)`。该样例得到 `15`。

## regr_count

对 X、Y 都非空的样本求 X 均值、Y 均值或样本数。参数顺序 Y、X。

- `regr_count(Y double precision, X double precision) → bigint`

目录重载（参数 → 返回）

- `regr_count(float8, float8) → bigint`

例如 `SELECT regr_count(v,v+1) FROM (VALUES (10),(20)) AS t(v)`。该样例得到 `2`。

## regr_intercept

regr_slope / regr_intercept / regr_r2，最小二乘拟合 Y 对 X 的直线，分别取斜率、截距或决定系数。

- `regr_intercept(Y double precision, X double precision) → double precision`

目录重载（参数 → 返回）

- `regr_intercept(float8, float8) → float8`

例如 `SELECT regr_intercept(v,v+1) FROM (VALUES (10),(20)) AS t(v)`。该样例得到 `-1`。

## regr_r2

regr_slope / regr_intercept / regr_r2，最小二乘拟合 Y 对 X 的直线，分别取斜率、截距或决定系数。

- `regr_r2(Y double precision, X double precision) → double precision`

目录重载（参数 → 返回）

- `regr_r2(float8, float8) → float8`

例如 `SELECT regr_r2(v,v+1) FROM (VALUES (10),(20)) AS t(v)`。该样例得到 `1`。

## regr_slope

regr_slope / regr_intercept / regr_r2，最小二乘拟合 Y 对 X 的直线，分别取斜率、截距或决定系数。

- `regr_slope(Y double precision, X double precision) → double precision`

目录重载（参数 → 返回）

- `regr_slope(float8, float8) → float8`

例如 `SELECT regr_slope(v,v+1) FROM (VALUES (10),(20)) AS t(v)`。该样例得到 `1`。

## regr_sxx

取以均值为中心的 X 平方和、XY 乘积和或 Y 平方和。

- `regr_sxx(Y double precision, X double precision) → double precision`

目录重载（参数 → 返回）

- `regr_sxx(float8, float8) → float8`

例如 `SELECT regr_sxx(v,v+1) FROM (VALUES (10),(20)) AS t(v)`。该样例得到 `50`。

## regr_sxy

取以均值为中心的 X 平方和、XY 乘积和或 Y 平方和。

- `regr_sxy(Y double precision, X double precision) → double precision`

目录重载（参数 → 返回）

- `regr_sxy(float8, float8) → float8`

例如 `SELECT regr_sxy(v,v+1) FROM (VALUES (10),(20)) AS t(v)`。该样例得到 `50`。

## regr_syy

取以均值为中心的 X 平方和、XY 乘积和或 Y 平方和。

- `regr_syy(Y double precision, X double precision) → double precision`

目录重载（参数 → 返回）

- `regr_syy(float8, float8) → float8`

例如 `SELECT regr_syy(v,v+1) FROM (VALUES (10),(20)) AS t(v)`。该样例得到 `50`。

## stddev

标准差。stddev 是样本版本别名，_pop 按总体分母计算。

- `stddev(numeric_type) double precision for real or double precision, otherwise numeric`

目录重载（参数 → 返回）

- `stddev(bigint) → numeric`
- `stddev(float8) → float8`
- `stddev(integer) → numeric`
- `stddev(numeric) → numeric`
- `stddev(real) → float8`
- `stddev(smallint) → numeric`

例如 `SELECT stddev(v) FROM (VALUES (10),(20)) AS t(v)`。该样例得到 `7.0710678118654752`。

## stddev_pop

标准差。stddev 是样本版本别名，_pop 按总体分母计算。

- `stddev_pop(numeric_type) double precision for real or double precision, otherwise numeric`

目录重载（参数 → 返回）

- `stddev_pop(bigint) → numeric`
- `stddev_pop(float8) → float8`
- `stddev_pop(integer) → numeric`
- `stddev_pop(numeric) → numeric`
- `stddev_pop(real) → float8`
- `stddev_pop(smallint) → numeric`

例如 `SELECT stddev_pop(v) FROM (VALUES (10),(20)) AS t(v)`。该样例得到 `5.0000000000000000`。

## stddev_samp

标准差。stddev 是样本版本别名，_pop 按总体分母计算。

- `stddev_samp(numeric_type) double precision for real or double precision, otherwise numeric`

目录重载（参数 → 返回）

- `stddev_samp(bigint) → numeric`
- `stddev_samp(float8) → float8`
- `stddev_samp(integer) → numeric`
- `stddev_samp(numeric) → numeric`
- `stddev_samp(real) → float8`
- `stddev_samp(smallint) → numeric`

例如 `SELECT stddev_samp(v) FROM (VALUES (10),(20)) AS t(v)`。该样例得到 `7.0710678118654752`。

## string_agg

把非空输入按分隔符连接，聚合内 ORDER BY 决定顺序。

- `string_agg(value text, delimiter text) → text`
- `string_agg(value bytea, delimiter bytea ORDER BY input_sort_columns) → bytea`

目录重载（参数 → 返回）

- `string_agg(value bytea, delimiter bytea) → bytea`
- `string_agg(value text, delimiter text) → text`

例如 `SELECT string_agg(v::text,',' ORDER BY v) FROM (VALUES (10),(20)) AS t(v)`。该样例得到 `10,20`。

## sum

avg / sum，分别求非空输入的平均值、总和。整数 sum/avg 可提升类型。

- `sum(smallint) → bigint`
- `sum(integer) → bigint`
- `sum(bigint) → numeric`
- `sum(numeric) → numeric`
- `sum(real) → real`
- `sum(double precision) → double precision`
- `sum(interval) → interval`
- `sum(money) → money`

目录重载（参数 → 返回）

- `sum(bigint) → numeric`
- `sum(float8) → float8`
- `sum(integer) → bigint`
- `sum(interval) → interval`
- `sum(money) → money`
- `sum(numeric) → numeric`
- `sum(real) → real`
- `sum(smallint) → bigint`

例如 `SELECT sum(v) FROM (VALUES (10),(20)) AS t(v)`。该样例得到 `30`。

## var_pop

方差。variance 是样本版本别名。样本版本至少需要两条非空观测。

- `var_pop(numeric_type) double precision for real or double precision, otherwise numeric`

目录重载（参数 → 返回）

- `var_pop(bigint) → numeric`
- `var_pop(float8) → float8`
- `var_pop(integer) → numeric`
- `var_pop(numeric) → numeric`
- `var_pop(real) → float8`
- `var_pop(smallint) → numeric`

例如 `SELECT var_pop(v) FROM (VALUES (10),(20)) AS t(v)`。该样例得到 `25.0000000000000000`。

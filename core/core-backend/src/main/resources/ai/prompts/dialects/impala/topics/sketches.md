# Impala DataSketches 去重与分位数

> 在 Apache Impala 4.5.0 按组生成、合并、读取 HLL、CPC、Theta 或 KLL 草图时读。

## DS_HLL_SKETCH

汇总为序列化的 HLL 基数草图，可在不同批次合并。STRING 可含二进制字节。

`(TINYINT)` / `(INT)` / `(BIGINT)` / `(FLOAT)` / `(DOUBLE)` / `(STRING)` → `STRING`

示例 `DS_HLL_SKETCH(user_id)`

## DS_CPC_SKETCH

汇总为 CPC 压缩基数草图。

`(TINYINT)` / `(INT)` / `(BIGINT)` / `(FLOAT)` / `(DOUBLE)` / `(STRING)` → `STRING`

示例 `DS_CPC_SKETCH(user_id)`

## DS_THETA_SKETCH

汇总为 Theta 去重草图，可进一步做集合运算。

`(TINYINT)` / `(INT)` / `(BIGINT)` / `(FLOAT)` / `(DOUBLE)` / `(STRING)` → `STRING`

示例 `DS_THETA_SKETCH(user_id)`

## DS_HLL_SKETCH_AND_ESTIMATE / DS_CPC_SKETCH_AND_ESTIMATE / DS_THETA_SKETCH_AND_ESTIMATE

在本组创建对应家族的草图，直接返回估计基数。

`(TINYINT)` / `(INT)` / `(BIGINT)` / `(FLOAT)` / `(DOUBLE)` / `(STRING)` → `BIGINT`

示例 `DS_HLL_SKETCH_AND_ESTIMATE(user_id)`

## DS_KLL_SKETCH

汇总 FLOAT 样本为 KLL 分位数草图。

`(FLOAT)` → `STRING`

示例 `DS_KLL_SKETCH(CAST(amount AS FLOAT))`

## DS_HLL_UNION / DS_CPC_UNION / DS_THETA_UNION / DS_KLL_UNION

将组内同家族的序列化草图合并成一个新草图。

`(STRING)` → `STRING`

示例 `DS_HLL_UNION(sketch_col)`

## DS_THETA_INTERSECT

对分组内 Theta 草图取交集。

`(STRING)` → `STRING`

示例 `DS_THETA_INTERSECT(sketch_col)`

## DS_HLL_ESTIMATE / DS_CPC_ESTIMATE / DS_THETA_ESTIMATE

从一个对应家族的草图估计基数，输出数值。

`(STRING)` → `BIGINT`

示例 `DS_HLL_ESTIMATE(sketch_col)`

## DS_HLL_ESTIMATE_BOUNDS_AS_STRING

以文本给出 HLL 估计值及置信界，可指定标准差倍数。

`(STRING)` / `(STRING, INT)` → `STRING`

示例 `DS_HLL_ESTIMATE_BOUNDS_AS_STRING(sketch_col, 2)`

## DS_HLL_UNION_F / DS_CPC_UNION_F / DS_THETA_UNION_F

逐行合并两个同家族的草图，返回序列化草图。

`(STRING, STRING)` → `STRING`

示例 `DS_HLL_UNION_F(sketch_a, sketch_b)`

## DS_THETA_INTERSECT_F

逐行求两个 Theta 草图的交集。

`(STRING, STRING)` → `STRING`

示例 `DS_THETA_INTERSECT_F(sketch_a, sketch_b)`

## DS_THETA_EXCLUDE

估计集合差 A 减 B，结果仍是 Theta 草图。

`(STRING, STRING)` → `STRING`

示例 `DS_THETA_EXCLUDE(sketch_a, sketch_b)`

## DS_HLL_STRINGIFY / DS_CPC_STRINGIFY / DS_KLL_STRINGIFY

返回对应家族草图的文本摘要。

`(STRING)` → `STRING`

示例 `DS_HLL_STRINGIFY(sketch_col)`

## DS_KLL_QUANTILE

给定累计概率（0 至 1）返回估计分位数。

`(STRING, DOUBLE)` → `FLOAT`

示例 `DS_KLL_QUANTILE(sketch_col, 0.5)`

## DS_KLL_N

返回纳入 KLL 草图的样本数。

`(STRING)` → `BIGINT`

示例 `DS_KLL_N(sketch_col)`

## DS_KLL_RANK

估计给定值在总体中的相对秩。

`(STRING, FLOAT)` → `DOUBLE`

示例 `DS_KLL_RANK(sketch_col, CAST(10 AS FLOAT))`

## DS_KLL_QUANTILES_AS_STRING

按输入概率顺序返回多个估计分位数的文本。

`(STRING, DOUBLE, ...)` → `STRING`

示例 `DS_KLL_QUANTILES_AS_STRING(sketch_col, 0.25, 0.75)`

## DS_KLL_PMF_AS_STRING

按递增切点返回各区间估计概率的文本。

`(STRING, FLOAT, ...)` → `STRING`

示例 `DS_KLL_PMF_AS_STRING(sketch_col, CAST(10 AS FLOAT), CAST(20 AS FLOAT))`

## DS_KLL_CDF_AS_STRING

按递增切点返回各区间累积概率的文本。

`(STRING, FLOAT, ...)` → `STRING`

示例 `DS_KLL_CDF_AS_STRING(sketch_col, CAST(10 AS FLOAT), CAST(20 AS FLOAT))`

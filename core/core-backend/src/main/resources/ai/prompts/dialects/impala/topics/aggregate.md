# Impala 分组汇总与近似统计

> 在 Apache Impala 4.5.0 分组计数、求和、算平均值、估计中位数或基数时读。

## COUNT

COUNT(*) 计行。COUNT(x) 计非 NULL 值。COUNT(DISTINCT a,b) 按均非空的列组合去重，空组得到 0。

`(*)` / `(BOOLEAN)` / `(TINYINT)` / `(SMALLINT)` / `(INT)` / `(BIGINT)` / `(FLOAT)` / `(DOUBLE)` / `(STRING)` / `(TIMESTAMP)` / `(DECIMAL)` / `(DATE)` / `(BINARY)` → `BIGINT`

示例 `COUNT(*)`

## SUM

累加非空数值，无可加输入时为 NULL。可加 DISTINCT 或 OVER。

`(BIGINT)` → `BIGINT`。`(DOUBLE)` → `DOUBLE`。`(DECIMAL)` → `DECIMAL`

示例 `SUM(amount)`

## SUM_INIT_ZERO

整数求和，空组按 0 初始化。

`(BIGINT)` → `BIGINT`

示例 `SUM_INIT_ZERO(CAST(amount AS BIGINT))`

## AVG

非空输入的平均值。整数返回 DOUBLE，时间戳可求时间中心。

`(BIGINT)` / `(DOUBLE)` → `DOUBLE`。`(DECIMAL)` → `DECIMAL`。`(TIMESTAMP)` → `TIMESTAMP`

示例 `AVG(amount)`

## MIN

最小非空值。

`(BOOLEAN)` → `BOOLEAN`。`(TINYINT)` → `TINYINT`。`(SMALLINT)` → `SMALLINT`。`(INT)` → `INT`。`(BIGINT)` → `BIGINT`。`(FLOAT)` → `FLOAT`。`(DOUBLE)` → `DOUBLE`。`(STRING)` → `STRING`。`(TIMESTAMP)` → `TIMESTAMP`。`(DECIMAL)` → `DECIMAL`。`(DATE)` → `DATE`。`(BINARY)` → `BINARY`

示例 `MIN(amount)`

## MAX

最大非空值。

`(BOOLEAN)` → `BOOLEAN`。`(TINYINT)` → `TINYINT`。`(SMALLINT)` → `SMALLINT`。`(INT)` → `INT`。`(BIGINT)` → `BIGINT`。`(FLOAT)` → `FLOAT`。`(DOUBLE)` → `DOUBLE`。`(STRING)` → `STRING`。`(TIMESTAMP)` → `TIMESTAMP`。`(DECIMAL)` → `DECIMAL`。`(DATE)` → `DATE`。`(BINARY)` → `BINARY`

示例 `MAX(amount)`

## APPX_MEDIAN

基于采样返回近似中位数，返回一个输入类型的值。

`(BOOLEAN)` → `BOOLEAN`。`(TINYINT)` → `TINYINT`。`(SMALLINT)` → `SMALLINT`。`(INT)` → `INT`。`(BIGINT)` → `BIGINT`。`(FLOAT)` → `FLOAT`。`(DOUBLE)` → `DOUBLE`。`(STRING)` → `STRING`。`(TIMESTAMP)` → `TIMESTAMP`。`(DECIMAL)` → `DECIMAL`。`(DATE)` → `DATE`

示例 `APPX_MEDIAN(amount)`

## SAMPLE

对组内输入作蓄水池采样，将样本以逗号分隔的文本返回，顺序不稳定。

`(BOOLEAN)` / `(TINYINT)` / `(SMALLINT)` / `(INT)` / `(BIGINT)` / `(FLOAT)` / `(DOUBLE)` / `(STRING)` / `(TIMESTAMP)` / `(DECIMAL)` / `(DATE)` → `STRING`

示例 `SAMPLE(amount)`

## HISTOGRAM

对蓄水池样本排序，输出近似等频分桶的边界文本。

`(BOOLEAN)` / `(TINYINT)` / `(SMALLINT)` / `(INT)` / `(BIGINT)` / `(FLOAT)` / `(DOUBLE)` / `(STRING)` / `(TIMESTAMP)` / `(DECIMAL)` / `(DATE)` → `STRING`

示例 `HISTOGRAM(amount)`

## NDV

统计非空值的近似基数。可选常量 scale 取 1 至 10，提高精度也增加内存。

`(BOOLEAN, INT)` / `(TINYINT, INT)` / `(SMALLINT, INT)` / `(INT, INT)` / `(BIGINT, INT)` / `(FLOAT, INT)` / `(DOUBLE, INT)` / `(STRING, INT)` / `(TIMESTAMP, INT)` / `(DECIMAL, INT)` / `(DATE, INT)` / `(BOOLEAN)` / `(TINYINT)` / `(SMALLINT)` / `(INT)` / `(BIGINT)` / `(FLOAT)` / `(DOUBLE)` / `(STRING)` / `(TIMESTAMP)` / `(DECIMAL)` / `(DATE)` / `(BOOLEAN, INT scale)` / `(TINYINT, INT scale)` / `(SMALLINT, INT scale)` / `(INT, INT scale)` / `(BIGINT, INT scale)` / `(FLOAT, INT scale)` / `(DOUBLE, INT scale)` / `(STRING, INT scale)` / `(TIMESTAMP, INT scale)` / `(DECIMAL, INT scale)` / `(DATE, INT scale)` → `BIGINT`

示例 `NDV(user_id, 4)`

## SAMPLED_NDV

根据已抽取样本及实际采样比例估计原始总体的不同值数。仅在输入确实来自该比例的抽样时解释结果。

`(BOOLEAN, DOUBLE)` / `(TINYINT, DOUBLE)` / `(SMALLINT, DOUBLE)` / `(INT, DOUBLE)` / `(BIGINT, DOUBLE)` / `(FLOAT, DOUBLE)` / `(DOUBLE, DOUBLE)` / `(STRING, DOUBLE)` / `(TIMESTAMP, DOUBLE)` / `(DECIMAL, DOUBLE)` / `(DATE, DOUBLE)` → `BIGINT`

示例 `SAMPLED_NDV(user_id, 0.1)`

## NDV_NO_FINALIZE

返回用于传递 NDV 中间状态的字节串，最终基数使用 NDV。

`(BOOLEAN)` / `(TINYINT)` / `(SMALLINT)` / `(INT)` / `(BIGINT)` / `(FLOAT)` / `(DOUBLE)` / `(STRING)` / `(TIMESTAMP)` / `(DECIMAL)` / `(DATE)` → `STRING`

示例 `NDV_NO_FINALIZE(user_id)`

## DISTINCTPC / DISTINCTPCSA

概率计数估算非空不同值个数，PCSA 使用随机平均。返回估计整数。

`(BOOLEAN)` / `(TINYINT)` / `(SMALLINT)` / `(INT)` / `(BIGINT)` / `(FLOAT)` / `(DOUBLE)` / `(STRING)` / `(TIMESTAMP)` / `(DECIMAL)` / `(DATE)` → `BIGINT`

示例 `DISTINCTPC(user_id)`

## AGGIF

取条件为真的行值。用于只有一个候选值的分组。有多个候选值时不可依赖其顺序。

`(BOOLEAN, BOOLEAN)` → `BOOLEAN`。`(BOOLEAN, TINYINT)` → `TINYINT`。`(BOOLEAN, SMALLINT)` → `SMALLINT`。`(BOOLEAN, INT)` → `INT`。`(BOOLEAN, BIGINT)` → `BIGINT`。`(BOOLEAN, FLOAT)` → `FLOAT`。`(BOOLEAN, DOUBLE)` → `DOUBLE`。`(BOOLEAN, STRING)` → `STRING`。`(BOOLEAN, TIMESTAMP)` → `TIMESTAMP`。`(BOOLEAN, DECIMAL)` → `DECIMAL`。`(BOOLEAN, DATE)` → `DATE`

示例 `AGGIF(flag IS TRUE, amount)`

## GROUP_CONCAT

连接组内非空字符串，默认分隔符是逗号和空格。可指定 DISTINCT。分布式聚合中的拼接顺序不稳定。

`(STRING)` / `(STRING, STRING)` → `STRING`

示例 `GROUP_CONCAT(name, ' / ')`

## GROUPING_ID

与 GROUPING SETS、ROLLUP 或 CUBE 配合，根据被省略的分组表达式返回位掩码。

`()` / `(group_key [, group_key ...])` → `BIGINT`

示例 `GROUPING_ID()`

## GROUPING

判断本级小计是否省略对应分组表达式（1 省略、0 参与），可区别真实 NULL。

`(BOOLEAN)` / `(TINYINT)` / `(SMALLINT)` / `(INT)` / `(BIGINT)` / `(FLOAT)` / `(DOUBLE)` / `(STRING)` / `(TIMESTAMP)` / `(DECIMAL)` / `(DATE)` / `(BINARY)` → `TINYINT`

示例 `GROUPING(region)`

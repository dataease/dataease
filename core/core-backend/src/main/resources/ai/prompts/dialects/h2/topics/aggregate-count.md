# 分组统计与位聚合 · COUNT 至 ANY_VALUE

> 计数、比较样本与总体方差或标准差时读。COUNT、STDDEV_POP、STDDEV_SAMP、VAR_POP、VAR_SAMP、ANY_VALUE。

聚合在当前组内计算。FILTER (WHERE 条件) 先限制参与行，OVER 可按分区或窗口帧计算。

## COUNT

`COUNT( { * | { [ DISTINCT|ALL ] expression } } ) [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

统计非空值数，COUNT(*) 统计输入行数。

示例 `SELECT COUNT(x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `BIGINT`，`3`。

## STDDEV_POP

`STDDEV_POP( [ DISTINCT|ALL ] numeric ) [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

计算总体标准差，分母是样本数。 兼容写法有 STDDEVP(value)。

示例 `SELECT STDDEV_POP(x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `DOUBLE PRECISION`，`0.816496580927726`。

## STDDEV_SAMP

`STDDEV_SAMP( [ DISTINCT|ALL ] numeric ) [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

计算样本标准差，少于两个有效值返回 NULL。 兼容写法有 STDDEV(value)。

示例 `SELECT STDDEV_SAMP(x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `DOUBLE PRECISION`，`1.0`。

## VAR_POP

`VAR_POP( [ DISTINCT|ALL ] numeric ) [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

总体方差使用 n 作分母。 兼容写法有 VARP(value)。

示例 `SELECT VAR_POP(x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `DOUBLE PRECISION`，`0.6666666666666666`。

## VAR_SAMP

`VAR_SAMP( [ DISTINCT|ALL ] numeric ) [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

样本方差使用 n−1 作分母。 兼容写法有 VAR(value)、VARIANCE(value)。

示例 `SELECT VAR_SAMP(x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `DOUBLE PRECISION`，`1.0`。

## ANY_VALUE

`ANY_VALUE( [ DISTINCT|ALL ] value ) [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

任选一个非空组员，不保证取值顺序。

示例 `SELECT ANY_VALUE(x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `INTEGER`，本组任一非空值。

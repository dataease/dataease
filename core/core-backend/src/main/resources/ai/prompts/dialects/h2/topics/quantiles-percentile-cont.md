# 分位数与众数 · PERCENTILE_CONT 至 MODE

> 计算中位数、众数、连续或离散分位数时读。PERCENTILE_CONT、PERCENTILE_DISC、MEDIAN、MODE。

聚合在当前组内计算。FILTER (WHERE 条件) 先限制参与行，OVER 可按分区或窗口帧计算。

## PERCENTILE_CONT

`PERCENTILE_CONT(numeric) WITHIN GROUP (ORDER BY sortSpecification) [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

分位数参数在 0 至 1 之间，在两相邻观测值间插值。

示例 `SELECT PERCENTILE_CONT(0.25) WITHIN GROUP (ORDER BY x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `NUMERIC`，`1.50`。

## PERCENTILE_DISC

`PERCENTILE_DISC(numeric) WITHIN GROUP (ORDER BY sortSpecification) [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

分位数参数在 0 至 1 之间，按离散累计位置选择实际观测值。

示例 `SELECT PERCENTILE_DISC(0.25) WITHIN GROUP (ORDER BY x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `INTEGER`，`1`。

## MEDIAN

`MEDIAN( [ DISTINCT|ALL ] value ) [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

返回中位数。偶数个数值时对中间两值取均值。

示例 `SELECT MEDIAN(x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `NUMERIC`，`2`。

## MODE

`{ MODE() WITHIN GROUP (ORDER BY sortSpecification) } | { MODE( value [ ORDER BY sortSpecification ] ) } [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

求出现次数最多的值，按排序解决频率相同的并列。 兼容写法有 STATS_MODE(value)。

示例 `SELECT MODE() WITHIN GROUP (ORDER BY x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `INTEGER`，本例并列，取组内排序首值。

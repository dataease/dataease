# 窗口排名与偏移（MATCH_NUMBER 至 RANK）

> 排序编号、访问相邻行、计算累积分布或使用匹配模式；MATCH_NUMBER、NEXT、NTH_VALUE、NTILE、PERCENTILE_CONT、PERCENTILE_DISC、PERCENT_RANK、PREV、RANK时读。

DataEase Calcite 1.35.40-de，JAVA 词法，fun=all，2026-12-01 核对。
[Apache Calcite 1.35.0 SQL 参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions)

## MATCH_NUMBER

返回分区内的匹配编号（BIGINT）。

形式：`MATCH_NUMBER()`。

例 `MATCH_NUMBER()`，需在 MATCH_RECOGNIZE 支持该导航的子句内使用。本地实验性模式计划未返回结果。

## NEXT

在行模式 DEFINE 条件中向后读取指定偏移行，结果沿用输入列类型。

形式：`NEXT(ANY, NUMERIC)`。

例 `NEXT(A.x, 1)`，需在 MATCH_RECOGNIZE 支持该导航的子句内使用。本地实验性模式计划未返回结果。

## NTH_VALUE

取第 n 行的值；n 从 1 开始，范围受当前窗口帧约束。

形式：`NTH_VALUE(value, nth) OVER window`。

实测 `SELECT NTH_VALUE(x,2) OVER (ORDER BY x ROWS BETWEEN UNBOUNDED PRECEDING
AND UNBOUNDED FOLLOWING) FROM (VALUES(3),(2)) AS t(x)` → `3 / 3`（INTEGER）。

## NTILE

将排好序的分区尽量平均分入指定桶数，返回从 1 开始的桶号。

形式：`NTILE(value) OVER window`。

实测 `SELECT NTILE(2) OVER (ORDER BY x) FROM (VALUES (1)) AS t(x)` → `1`（BIGINT）。

## PERCENTILE_CONT

按排序值连续插值求给定分位数。

形式：`PERCENTILE_CONT(fraction) WITHIN GROUP (ORDER BY orderItem)`；
`PERCENTILE_CONT(value, fraction [RESPECT NULLS | IGNORE NULLS] ) OVER
windowSpec`。

已校验 `SELECT PERCENTILE_CONT(0.5) WITHIN GROUP (ORDER BY x) FROM
(VALUES(1),(3)) AS t(x)` 的类型为 `INTEGER`。当前本地常量计划未能执行；用于实际源时需核对适配器能力。

## PERCENTILE_DISC

按累计分布从实际排序值中取给定分位数。

形式：
`PERCENTILE_DISC(fraction) WITHIN GROUP (ORDER BY orderItem [, orderItem]*)`；
`PERCENTILE_DISC(value, fraction [RESPECT NULLS | IGNORE NULLS] ) OVER
windowSpec`。

已校验 `SELECT PERCENTILE_DISC(0.5) WITHIN GROUP (ORDER BY x) FROM
(VALUES(1),(3)) AS t(x)` 的类型为 `INTEGER`。当前本地常量计划未能执行；用于实际源时需核对适配器能力。

## PERCENT_RANK

结果为 DOUBLE，表示 (rank−1)/(分区行数−1) 的相对名次。

形式：`PERCENT_RANK()`。

已校验 `SELECT PERCENT_RANK() OVER (ORDER BY x) FROM (VALUES(1),(3)) AS t(x)`
的类型为 `DOUBLE`。当前本地常量计划未能执行；用于实际源时需核对适配器能力。

## PREV

在行模式 DEFINE 条件中向前读取指定偏移行，结果沿用输入列类型。

形式：`PREV(ANY, NUMERIC)`。

例 `PREV(A.x, 1)`，需在 MATCH_RECOGNIZE 支持该导航的子句内使用。本地实验性模式计划未返回结果。

## RANK

相同排序值并列，下一组名次计入并列行数。

形式：`RANK() OVER window`。

实测 `SELECT RANK() OVER (ORDER BY x) FROM (VALUES (1)) AS t(x)` → `1`（BIGINT）。

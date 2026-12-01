# 窗口排名与偏移（CLASSIFIER 至 LEAD）

> 排序编号、访问相邻行、计算累积分布或使用匹配模式；CLASSIFIER、CUME_DIST、DENSE_RANK、FIRST、FIRST_VALUE、LAG、LAST、LAST_VALUE、LEAD时读。

DataEase Calcite 1.35.40-de，JAVA 词法，fun=all，2026-12-01 核对。
[Apache Calcite 1.35.0 SQL 参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions)

## CLASSIFIER

返回匹配当前行的模式变量名（VARCHAR）。

形式：`CLASSIFIER()`。

例 `CLASSIFIER()`，需在 MATCH_RECOGNIZE 支持该导航的子句内使用。本地实验性模式计划未返回结果。

## CUME_DIST

返回截至当前同位组的累计行数占分区行数的比例（DOUBLE）。

形式：`CUME_DIST()`。

已校验 `SELECT CUME_DIST() OVER (ORDER BY x) FROM (VALUES(1),(3)) AS t(x)` 的类型为
`DOUBLE`。当前本地常量计划未能执行；用于实际源时需核对适配器能力。

## DENSE_RANK

相同排序值取同一排名，下一组排名连续。

形式：`DENSE_RANK() OVER window`。

实测 `SELECT DENSE_RANK() OVER (ORDER BY x) FROM (VALUES (1)) AS t(x)` → `1`（
BIGINT）。

## FIRST

在行模式的当前匹配中取首项。

形式：`FIRST(ANY, NUMERIC)`。

例 `FIRST(A.x)`，需在 MATCH_RECOGNIZE 支持该导航的子句内使用。本地实验性模式计划未返回结果。

## FIRST_VALUE

取当前窗口帧第一行的表达式值，结果保留输入类型。

形式：`FIRST_VALUE(value) OVER window`。

实测 `SELECT FIRST_VALUE(2) OVER (ORDER BY x) FROM (VALUES (1)) AS t(x)` → `2`（
INTEGER）。

## LAG

按照窗口排序向前读取第 offset 行的值，默认偏移为 1，超出分区时返回给定默认值或 NULL。

形式：`LAG(value, offset, default) OVER window`。

实测 `SELECT LAG(x,1,0) OVER(ORDER BY x) FROM (VALUES(2),(5)) AS t(x)` → `0 / 2`
（INTEGER）。

## LAST

在行模式的当前匹配中取末项。

形式：`LAST(ANY, NUMERIC)`。

例 `LAST(A.x)`，需在 MATCH_RECOGNIZE 支持该导航的子句内使用。本地实验性模式计划未返回结果。

## LAST_VALUE

取当前窗口帧最后一行的表达式值。要找整个分区末值，将帧终点设为 UNBOUNDED FOLLOWING。

形式：`LAST_VALUE(value) OVER window`。

实测 `SELECT LAST_VALUE(2) OVER (ORDER BY x) FROM (VALUES (1)) AS t(x)` → `2`（
INTEGER）。

## LEAD

按照窗口排序向后读取第 offset 行的值，默认偏移为 1，超出分区时返回给定默认值或 NULL。

形式：`LEAD(value, offset, default) OVER window`。

实测 `SELECT LEAD(x,1,0) OVER(ORDER BY x) FROM (VALUES(2),(5)) AS t(x)` →
`5 / 0`（INTEGER）。

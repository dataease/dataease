# 分组聚合与统计（AGGREGATE 至 BIT_AND）

> 汇总度量、计算分位数或统计组内样本；AGGREGATE、ANY_VALUE、APPROX_COUNT_DISTINCT、ARG_MAX、ARG_MIN、ARRAY_AGG、ARRAY_CONCAT_AGG、AVG、BIT_AND时读。

DataEase Calcite 1.35.40-de，JAVA 词法，fun=all，2026-12-01 核对。
[Apache Calcite 1.35.0 SQL 参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions)

## AGGREGATE

参数是声明为 MEASURE 的度量，返回该度量在当前分组上下文中的值。普通数值列用 SUM、AVG 等聚合。

形式：`AGGREGATE(m)`。

例 `AGGREGATE(revenue_measure)` 依赖已定义的度量。普通 INTEGER 列样本没有度量元数据。

## ANY_VALUE

从组中选一个值；不要依赖其取自特定行。

形式：`ANY_VALUE( [ALL | DISTINCT] value)`。

实测 `ANY_VALUE(2)` → `2`（INTEGER）。

## APPROX_COUNT_DISTINCT

允许近似求不同值数量；返回 BIGINT，当前引擎可以采用精确实现。

形式：`APPROX_COUNT_DISTINCT(value [, value]*)`。

实测 `SELECT APPROX_COUNT_DISTINCT(x) FROM (VALUES(1),(3)) AS t(x)` → `2`（BIGINT）。

## ARG_MAX

返回排序表达式最大值所在行的第一个参数，最大键有并列时不依赖取自哪一行。

形式：`ARG_MAX(value, comp)`。

实测 `ARG_MAX(2, 2)` → `2`（INTEGER）。

## ARG_MIN

返回排序表达式最小值所在行的第一个参数，最小键有并列时不依赖取自哪一行。

形式：`ARG_MIN(value, comp)`。

实测 `ARG_MIN(2, 2)` → `2`（INTEGER）。

## ARRAY_AGG

收集组值为数组。语法支持 ORDER BY 时显式排序，避免依赖输入顺序。

形式：`ARRAY_AGG( [ALL | DISTINCT] value [RESPECT NULLS | IGNORE NULLS] [ORDER
BY orderItem [, orderItem]*] )`。

实测 `ARRAY_AGG(2)` → `[2]`（INTEGER ARRAY）。

## ARRAY_CONCAT_AGG

把组内的数组连接成一个数组，返回原元素类型的数组。

形式：`ARRAY_CONCAT_AGG( [ALL | DISTINCT] value [ORDER BY orderItem [,
orderItem]*] )`。

实测 `ARRAY_CONCAT_AGG(ARRAY[2,3])` → `[2, 3]`（INTEGER ARRAY）。

## AVG

非空数值的平均数。

形式：`AVG( [ALL | DISTINCT] numeric)`；`AVG(numeric) OVER window`。

实测 `SELECT AVG(x) FROM (VALUES (CAST(1 AS DOUBLE),CAST(3 AS
DOUBLE)),(3E0,5E0)) AS t(x,y)` → `2.0`（DOUBLE）。

实测 `AVG(2)` → `2`（INTEGER）。

## BIT_AND

按位与聚合所有非空输入。接受整数或二进制，返回同类结果；没有非空输入时返回 NULL。

形式：`BIT_AND( [ALL | DISTINCT] value)`。

实测 `BIT_AND(2)` → `2`（INTEGER）。

实测 `BIT_AND(X'0102')` → `0102`（BINARY）。

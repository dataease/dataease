# 分组聚合与统计（BIT_OR 至 COVAR_SAMP）

> 汇总度量、计算分位数或统计组内样本；BIT_OR、BIT_XOR、BOOL_AND、BOOL_OR、COLLECT、COUNT、COUNTIF、COVAR_POP、COVAR_SAMP时读。

DataEase Calcite 1.35.40-de，JAVA 词法，fun=all，2026-12-01 核对。
[Apache Calcite 1.35.0 SQL 参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions)

## BIT_OR

按位或聚合所有非空输入。接受整数或二进制，返回同类结果；没有非空输入时返回 NULL。

形式：`BIT_OR( [ALL | DISTINCT] value)`。

实测 `BIT_OR(2)` → `2`（INTEGER）。

实测 `BIT_OR(X'0102')` → `0102`（BINARY）。

## BIT_XOR

按位异或聚合所有非空输入。接受整数或二进制，返回同类结果；没有非空输入时返回 NULL。

形式：`BIT_XOR( [ALL | DISTINCT] value)`。

实测 `BIT_XOR(2)` → `2`（INTEGER）。

实测 `BIT_XOR(X'0102')` → `0102`（BINARY）。

## BOOL_AND

聚合布尔值，检查有效输入是否全部为真。

形式：`BOOL_AND(condition)`。

实测 `BOOL_AND(TRUE)` → `true`（BOOLEAN）。

## BOOL_OR

聚合布尔值，检查有效输入是否至少一个为真。

形式：`BOOL_OR(condition)`。

实测 `BOOL_OR(TRUE)` → `true`（BOOLEAN）。

## COLLECT

将行值收集为多重集，保留重复。

形式：`COLLECT( [ALL | DISTINCT] value)`。

实测 `COLLECT(2)` → `[2]`（INTEGER MULTISET）。

## COUNT

COUNT(*) 计行数，COUNT(x) 只计非空值，COUNT(DISTINCT x) 去重。空输入返回 0。

形式：`COUNT(*)`；`COUNT( [ALL | DISTINCT] value [, value]*)`；
`COUNT(value [, value]*) OVER window`；`COUNT(*) OVER window`。

实测 `SELECT COUNT(DISTINCT x) OVER(ORDER BY x) FROM (VALUES(1),(2)) AS t(x)`
按已排序的行累计去重计数，结果 1、2（BIGINT）；相同写法在上游手册的未实现列表中。

## COUNTIF

统计条件为 TRUE 的行数。

形式：`COUNTIF(condition)`。

实测 `COUNTIF(TRUE)` → `1`（BIGINT）。

## COVAR_POP

对两列都非空的观测对求总体协方差，以有效观测数为分母。

形式：`COVAR_POP(numeric1, numeric2)`。

实测 `SELECT COVAR_POP(x,y) FROM (VALUES (CAST(1 AS DOUBLE),CAST(3 AS
DOUBLE)),(3E0,5E0)) AS t(x,y)` → `1.0`（DOUBLE）。

实测 `COVAR_POP(2, 2)` → `0`（INTEGER）。

## COVAR_SAMP

对两列都非空的观测对求样本协方差，以有效观测数减一为分母。

形式：`COVAR_SAMP(numeric1, numeric2)`。

实测 `SELECT COVAR_SAMP(x,y) FROM (VALUES (CAST(1 AS DOUBLE),CAST(3 AS
DOUBLE)),(3E0,5E0)) AS t(x,y)` → `2.0`（DOUBLE）。

实测 `COVAR_SAMP(2, 2)` → `NULL`（INTEGER）。

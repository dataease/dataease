# 分组聚合与统计（LOGICAL_OR 至 REGR_SYY）

> 汇总度量、计算分位数或统计组内样本；LOGICAL_OR、MAX、MAX_BY、MIN、MIN_BY、MODE、REGR_COUNT、REGR_SXX、REGR_SYY时读。

DataEase Calcite 1.35.40-de，JAVA 词法，fun=all，2026-12-01 核对。
[Apache Calcite 1.35.0 SQL 参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions)

## LOGICAL_OR

聚合布尔值，检查有效输入是否至少一个为真。

形式：`LOGICAL_OR(condition)`。

实测 `LOGICAL_OR(TRUE)` → `true`（BOOLEAN）。

## MAX

返回组内最大非空值，保留比较值类型。空组返回 NULL。

形式：`MAX( [ALL | DISTINCT] value)`；`MAX(value) OVER window`。

实测 `MAX(2)` → `2`（INTEGER）。

## MAX_BY

返回排序表达式最大值所在行的第一个参数，最大键有并列时不依赖取自哪一行。

形式：`MAX_BY(value, comp)`。

实测 `MAX_BY(2, 2)` → `2`（INTEGER）。

## MIN

返回组内最小非空值，保留比较值类型。空组返回 NULL。

形式：`MIN( [ALL | DISTINCT] value)`；`MIN(value) OVER window`。

实测 `MIN(2)` → `2`（INTEGER）。

## MIN_BY

返回排序表达式最小值所在行的第一个参数，最小键有并列时不依赖取自哪一行。

形式：`MIN_BY(value, comp)`。

实测 `MIN_BY(2, 2)` → `2`（INTEGER）。

## MODE

组内出现频率最高的值。

形式：`MODE(value)`。

实测 `MODE(2)` → `2`（INTEGER）。

## REGR_COUNT

两个回归输入均非 NULL 的观测对数量。

形式：`REGR_COUNT(numeric1, numeric2)`。

实测 `REGR_COUNT(2, 2)` → `1`（BIGINT）。

## REGR_SXX

按有效观测对计算自变量相对于均值的离差平方和。

形式：`REGR_SXX(numeric1, numeric2)`。

实测 `SELECT REGR_SXX(x,y) FROM (VALUES (CAST(1 AS DOUBLE),CAST(3 AS
DOUBLE)),(3E0,5E0)) AS t(x,y)` → `2.0`（DOUBLE）。

实测 `REGR_SXX(2, 2)` → `0`（INTEGER）。

## REGR_SYY

按有效观测对计算因变量相对于均值的离差平方和。

形式：`REGR_SYY(numeric1, numeric2)`。

实测 `SELECT REGR_SYY(x,y) FROM (VALUES (CAST(1 AS DOUBLE),CAST(3 AS
DOUBLE)),(3E0,5E0)) AS t(x,y)` → `2.0`（DOUBLE）。

实测 `REGR_SYY(2, 2)` → `0`（INTEGER）。

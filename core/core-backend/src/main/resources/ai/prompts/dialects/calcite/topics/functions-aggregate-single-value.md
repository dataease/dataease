# 分组聚合与统计（SINGLE_VALUE 至 VAR_POP）

> 汇总度量、计算分位数或统计组内样本；SINGLE_VALUE、SOME、STDDEV、STDDEV_POP、STDDEV_SAMP、STRING_AGG、SUM、VARIANCE、VAR_POP时读。

DataEase Calcite 1.35.40-de，JAVA 词法，fun=all，2026-12-01 核对。
[Apache Calcite 1.35.0 SQL 参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions)

## SINGLE_VALUE

用于标量子查询内部的单行约束；组内至少两行就可能失败，即使值相等。生成用户查询时优先直接写标量子查询。

形式：`SINGLE_VALUE(ANY)`。

实测 `SINGLE_VALUE(2)` → `2`（INTEGER）。

## SOME

聚合布尔值，检查有效输入是否至少一个为真。

形式：`SOME(condition)`。

实测 `SOME(TRUE)` → `true`（BOOLEAN）。

## STDDEV

样本标准差，只有一个有效观测时结果为 NULL。

形式：`STDDEV( [ALL | DISTINCT] numeric)`。

实测 `SELECT STDDEV(x) FROM (VALUES (CAST(1 AS DOUBLE),CAST(3 AS
DOUBLE)),(3E0,5E0)) AS t(x,y)` → `1.4142135623730951`（DOUBLE）。

实测 `STDDEV(2)` → `NULL`（INTEGER）。

## STDDEV_POP

总体标准差。

形式：`STDDEV_POP( [ALL | DISTINCT] numeric)`。

实测 `SELECT STDDEV_POP(x) FROM (VALUES (CAST(1 AS DOUBLE),CAST(3 AS
DOUBLE)),(3E0,5E0)) AS t(x,y)` → `1.0`（DOUBLE）。

实测 `STDDEV_POP(2)` → `0`（INTEGER）。

## STDDEV_SAMP

样本标准差，只有一个有效观测时结果为 NULL。

形式：`STDDEV_SAMP( [ALL | DISTINCT] numeric)`。

实测 `SELECT STDDEV_SAMP(x) FROM (VALUES (CAST(1 AS DOUBLE),CAST(3 AS
DOUBLE)),(3E0,5E0)) AS t(x,y)` → `1.4142135623730951`（DOUBLE）。

实测 `STDDEV_SAMP(2)` → `NULL`（INTEGER）。

## STRING_AGG

按分隔符拼接非空组值，使用调用形式支持的组内顺序。

形式：`STRING_AGG( [ALL | DISTINCT] value [, separator] [ORDER BY orderItem [,
orderItem]*] )`。

实测 `STRING_AGG('abc')` → `abc`（CHAR）。

## SUM

累加组内非空数值，空组的结果为 NULL。

形式：`SUM( [ALL | DISTINCT] numeric)`；`SUM(numeric) OVER window`。

实测 `SUM(2)` → `2`（INTEGER）。

## VARIANCE

样本方差，分母是有效行数减一。

形式：`VARIANCE(NUMERIC)`。

实测 `SELECT VARIANCE(x) FROM (VALUES (CAST(1 AS DOUBLE),CAST(3 AS
DOUBLE)),(3E0,5E0)) AS t(x,y)` → `2.0`（DOUBLE）。

实测 `VARIANCE(2)` → `NULL`（INTEGER）。

## VAR_POP

总体方差，分母是有效行数。

形式：`VAR_POP( [ALL | DISTINCT] value)`。

实测 `SELECT VAR_POP(x) FROM (VALUES (CAST(1 AS DOUBLE),CAST(3 AS
DOUBLE)),(3E0,5E0)) AS t(x,y)` → `1.0`（DOUBLE）。

实测 `VAR_POP(2)` → `0`（INTEGER）。

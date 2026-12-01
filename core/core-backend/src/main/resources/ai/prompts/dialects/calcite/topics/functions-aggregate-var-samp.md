# 分组聚合与统计（VAR_SAMP 至 VAR_SAMP）

> 汇总度量、计算分位数或统计组内样本，或查询 VAR_SAMP 时读。

DataEase Calcite 1.35.40-de，JAVA 词法，fun=all，2026-12-01 核对。
[Apache Calcite 1.35.0 SQL 参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions)

## VAR_SAMP

样本方差，分母是有效行数减一。

形式：`VAR_SAMP( [ALL | DISTINCT] numeric)`。

实测 `SELECT VAR_SAMP(x) FROM (VALUES (CAST(1 AS DOUBLE),CAST(3 AS
DOUBLE)),(3E0,5E0)) AS t(x,y)` → `2.0`（DOUBLE）。

实测 `VAR_SAMP(2)` → `NULL`（INTEGER）。

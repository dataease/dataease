# 窗口排名与偏移（ROW_NUMBER 至 ROW_NUMBER）

> 排序编号、访问相邻行、计算累积分布或使用匹配模式，或查询 ROW_NUMBER 时读。

DataEase Calcite 1.35.40-de，JAVA 词法，fun=all，2026-12-01 核对。
[Apache Calcite 1.35.0 SQL 参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions)

## ROW_NUMBER

按分区内排序从 1 开始逐行编号，需稳定结果时用唯一键打破平局。

形式：`ROW_NUMBER() OVER window`。

实测 `SELECT ROW_NUMBER() OVER (ORDER BY x) FROM (VALUES (1)) AS t(x)` → `1`（
BIGINT）。

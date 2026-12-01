# 分组聚合与统计（EVERY 至 LOGICAL_AND）

> 汇总度量、计算分位数或统计组内样本；EVERY、FUSION、GROUPING、GROUPING_ID、GROUP_CONCAT、GROUP_ID、INTERSECTION、LISTAGG、LOGICAL_AND时读。

DataEase Calcite 1.35.40-de，JAVA 词法，fun=all，2026-12-01 核对。
[Apache Calcite 1.35.0 SQL 参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions)

## EVERY

聚合布尔值，检查有效输入是否全部为真。

形式：`EVERY(condition)`。

实测 `EVERY(TRUE)` → `true`（BOOLEAN）。

## FUSION

合并组内多重集，保留元素的重复次数，返回多重集。

形式：`FUSION(multiset)`。

实测 `FUSION(MULTISET[2,3])` → `[2, 3]`（INTEGER MULTISET）。

## GROUPING

分组集中每个参数占一个位，1 表示本行对相应维度进行了汇总。

形式：`GROUPING(expression [, expression]*)`。

实测 `SELECT GROUPING(x) FROM (VALUES(1),(3)) AS t(x) GROUP BY ROLLUP(x)` →
`1 / 0 / 0`（BIGINT）。

## GROUPING_ID

GROUPING 的别名，返回表示汇总维度的整数位图。

形式：`GROUPING_ID(expression [, expression]*)`。

实测 `SELECT GROUPING_ID(x) FROM (VALUES(1),(3)) AS t(x) GROUP BY ROLLUP(x)` →
`1 / 0 / 0`（BIGINT）。

## GROUP_CONCAT

按分隔符拼接非空组值，使用调用形式支持的组内顺序。

形式：`GROUP_CONCAT( [ALL | DISTINCT] value [, value]* [ORDER BY orderItem [,
orderItem]*] [SEPARATOR separator] )`。

实测 `SELECT GROUP_CONCAT(x ORDER BY x SEPARATOR ',') FROM (VALUES('b'),('a'))
AS t(x)` → `a,b`（CHAR）。

## GROUP_ID

区分重复分组集生成的组。

形式：`GROUP_ID()`。

实测 `SELECT GROUP_ID() FROM (VALUES(1),(3)) AS t(x) GROUP BY ROLLUP(x)` →
`0 / 0 / 0`（BIGINT）。

## INTERSECTION

取组内非空多重集共有的元素，返回多重集。

形式：`INTERSECTION(multiset)`。

实测 `INTERSECTION(MULTISET[2,3])` → `[2, 3]`（INTEGER MULTISET）。

## LISTAGG

按分隔符拼接非空组值，使用调用形式支持的组内顺序。

形式：`LISTAGG( [ALL | DISTINCT] value [, separator])`。

实测 `LISTAGG('abc')` → `abc`（CHAR）。

## LOGICAL_AND

聚合布尔值，检查有效输入是否全部为真。

形式：`LOGICAL_AND(condition)`。

实测 `LOGICAL_AND(TRUE)` → `true`（BOOLEAN）。

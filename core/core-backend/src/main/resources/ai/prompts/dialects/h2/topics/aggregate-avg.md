# 分组统计与位聚合 · AVG 至 ANY

> 求平均、最大最小值、总计或组内布尔汇总时读。AVG、MAX、MIN、SUM、EVERY、ANY。

聚合在当前组内计算。FILTER (WHERE 条件) 先限制参与行，OVER 可按分区或窗口帧计算。

## AVG

`AVG ( [ DISTINCT|ALL ] { numeric | interval } ) [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

计算非空样本均值。

示例 `SELECT AVG(x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `DOUBLE PRECISION`，`2.0`。

## MAX

`MAX(value) [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

取得最大非空值。

示例 `SELECT MAX(x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `INTEGER`，`3`。

## MIN

`MIN(value) [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

取得最小非空值。

示例 `SELECT MIN(x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `INTEGER`，`1`。

## SUM

`SUM( [ DISTINCT|ALL ] { numeric | interval | { boolean } } ) [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

求非空值合计。

示例 `SELECT SUM(x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `BIGINT`，`6`。

## EVERY

`{EVERY| {BOOL_AND}}(boolean) [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

所有非空布尔值都成立时返回真。

示例 `SELECT EVERY(x>1) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `BOOLEAN`，`FALSE`。

## ANY

`{ANY|SOME| {BOOL_OR}}(boolean) [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

至少一个非空布尔值成立时返回真。

示例 `SELECT ANY(x>1) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `BOOLEAN`，`TRUE`。

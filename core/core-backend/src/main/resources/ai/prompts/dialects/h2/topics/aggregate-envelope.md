# 分组统计与位聚合 · ENVELOPE 至 STRING_AGG

> 计算空间包围盒、直方图或排序后的字符串聚合时读。ENVELOPE、HISTOGRAM、GROUP_CONCAT、STRING_AGG。

聚合在当前组内计算。FILTER (WHERE 条件) 先限制参与行，OVER 可按分区或窗口帧计算。

## ENVELOPE

`ENVELOPE( value ) [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

汇总非空几何值的轴对齐外接框，空组返回 NULL。

示例 `SELECT ENVELOPE(g) FROM (VALUES (GEOMETRY 'POINT (1 5)'), (GEOMETRY 'POINT (3 2)')) t(g)`。本例返回 `GEOMETRY`，`POLYGON ((1 2, 1 5, 3 5, 3 2, 1 2))`。

## HISTOGRAM

`HISTOGRAM([DISTINCT] value)`

按值统计频次，返回由值与计数构成的行数组。

示例 `SELECT HISTOGRAM(x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `ROW("VALUE" INTEGER, "COUNT" BIGINT) ARRAY`，`[ROW (1, 1), ROW (2, 1), ROW (3, 1)]`。

## GROUP_CONCAT

`GROUP_CONCAT([DISTINCT] value [ORDER BY sort] [SEPARATOR text])`

LISTAGG 的 MySQL 参数顺序，分隔符位于 SEPARATOR 后。

示例 `SELECT GROUP_CONCAT(x ORDER BY x DESC SEPARATOR '/') FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `CHARACTER VARYING`，`3/2/1`。

## STRING_AGG

`STRING_AGG([DISTINCT] value, separator [ORDER BY sort])`

LISTAGG 的另一兼容写法，分隔符是第二个参数。

示例 `SELECT STRING_AGG(CAST(x AS VARCHAR), '/' ORDER BY x DESC) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `CHARACTER VARYING`，`3/2/1`。

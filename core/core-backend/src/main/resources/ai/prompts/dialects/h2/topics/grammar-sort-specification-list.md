# 查询表达式与运算符 · Sort specification list 至 Window name or specification

> 需要查询表达式与运算符的签名、输入条件或返回值时读。Sort specification list、Summand、Table Expression、Within group specification、Wildcard expression、Window name or specification。

## Sort specification list

`sortSpecification [,...]`

多列排序逐项比较，后续列仅打破前面各项的并列。

示例 `SELECT x,y FROM (VALUES (1,4),(1,5)) t(x,y) ORDER BY x,y DESC`。本例返回 `INTEGER, INTEGER`，`1, 5 / 1, 4`。

## Summand

`factor [ { { + | - } factor } [...] ]`

加减的优先级低于乘除，时间与区间的加减按各自类型处理。

示例 `7 + 2 * 3 - 1`。本例返回 `INTEGER`，`12`。

## Table Expression

`table | (query) | table_function [AS alias [(cols)]] [USE INDEX (names)] [INNER|LEFT|RIGHT|CROSS|NATURAL JOIN source [ON condition | USING (cols)]]`

支持表、子查询及数组行源。INNER JOIN 匹配成对行，LEFT/RIGHT OUTER JOIN 保留指定侧，CROSS JOIN 形成笛卡尔积。NATURAL JOIN 使用全部同名列。

示例 `SELECT a.x,b.y FROM (VALUES (1),(2)) a(x) LEFT JOIN (VALUES (2)) b(y) ON a.x=b.y ORDER BY a.x`。本例返回 `INTEGER, INTEGER`，`1, NULL / 2, 2`。

## Within group specification

`WITHIN GROUP (ORDER BY sortSpecificationList)`

指定有序聚合消费组员的顺序。与最终结果 ORDER BY 各自独立。

示例 `SELECT LISTAGG(x,'-') WITHIN GROUP (ORDER BY x DESC) FROM (VALUES ('A'),('B')) t(x)`。本例返回 `CHARACTER VARYING`，`B-A`。

## Wildcard expression

`[[schemaName.]tableAlias.]* [EXCEPT ([[schemaName.]tableAlias.]columnName, [,...])]`

星号展开选定源的列，EXCEPT 可以按名称排除列。

示例 `SELECT t.* EXCEPT (b) FROM (VALUES (4,8)) t(a,b)`。本例返回 `INTEGER`，`4`。

## Window name or specification

`windowName | windowSpecification`

多个窗口表达式可复用已命名的分区、排序或帧。

示例 `SELECT x,ROW_NUMBER() OVER w FROM (VALUES (3),(4)) t(x) WINDOW w AS (ORDER BY x)`。本例返回 `INTEGER, BIGINT`，`3, 1 / 4, 2`。

# 查询表达式与运算符 · Window specification 至 Time zone

> 需要查询表达式与运算符的签名、输入条件或返回值时读。Window specification、Window frame、Window frame preceding、Window frame bound、Term、Time zone。

## Window specification

`([existingWindowName] [PARTITION BY expression [,...]] [ORDER BY sortSpecificationList] [windowFrame])`

PARTITION BY 定义分区，ORDER BY 定义窗口内顺序，帧选择参与当前计算的行。

示例 `SELECT x,SUM(x) OVER (ORDER BY x ROWS UNBOUNDED PRECEDING) FROM (VALUES (3),(4)) t(x) ORDER BY x`。本例返回 `INTEGER, BIGINT`，`3, 3 / 4, 7`。

## Window frame

`ROWS|RANGE|GROUPS {windowFramePreceding|BETWEEN windowFrameBound AND windowFrameBound} [EXCLUDE {CURRENT ROW|GROUP|TIES|NO OTHERS}]`

ROWS 按行数，RANGE 按排序值范围，GROUPS 按同排序值组计。EXCLUDE 可移除当前行、同值组或并列行。

示例 `SELECT x,SUM(x) OVER (ORDER BY x GROUPS BETWEEN 1 PRECEDING AND CURRENT ROW) FROM (VALUES (2),(2),(3)) t(x) ORDER BY x`。本例返回 `INTEGER, BIGINT`，`2, 4 / 2, 4 / 3, 7`。

## Window frame preceding

`UNBOUNDED PRECEDING|value PRECEDING|CURRENT ROW`

单端 PRECEDING 帧从给定前界延伸到当前行。

示例 `SELECT x,SUM(x) OVER (ORDER BY x ROWS 1 PRECEDING) FROM (VALUES (2),(3),(5)) t(x) ORDER BY x`。本例返回 `INTEGER, BIGINT`，`2, 2 / 3, 5 / 5, 8`。

## Window frame bound

`UNBOUNDED PRECEDING|value PRECEDING|CURRENT ROW |value FOLLOWING|UNBOUNDED FOLLOWING`

BETWEEN 的边界可取当前行、前后偏移或分区的一端。

示例 `SELECT x,SUM(x) OVER (ORDER BY x ROWS BETWEEN CURRENT ROW AND 1 FOLLOWING) FROM (VALUES (2),(3),(5)) t(x) ORDER BY x`。本例返回 `INTEGER, BIGINT`，`2, 5 / 3, 8 / 5, 5`。

## Term

`value | column | ?[n] | approved_function(args) | +/-term | (expression) | array[index] | (row).field | (query) | CASE ... END | CAST(...) [AT TIME ZONE zone | interval qualifier]`

表达式的原子包括字面量、列、函数、括号和标量子查询，标量子查询至多返回一行一列。

示例 `SELECT (SELECT 4) + (-2)`。本例返回 `INTEGER`，`2`。

## Time zone

`AT { TIME ZONE { intervalHourToMinute | intervalHourToSecond | { string } } | LOCAL }`

带偏移时间戳换算到指定时区时保持同一瞬时。无偏移输入按会话时区解释。

示例 `TIMESTAMP WITH TIME ZONE '2024-01-01 12:00:00+02:00' AT TIME ZONE 'UTC'`。本例返回 `TIMESTAMP WITH TIME ZONE`，`2024-01-01 10:00:00+00`。

# 查询与诊断语句 · SELECT 至 Table value

> 筛选、分组、窗口后筛选、集合查询、稳定分页或查看 SQL 执行计划时读。SELECT、CALL、EXPLAIN、SHOW、Explicit table、Table value。

## SELECT

`SELECT [DISTINCT [ON (keys)] | ALL] items [FROM sources] [WHERE pred] [GROUP BY keys] [HAVING pred] [WINDOW windows] [QUALIFY pred] [{UNION [ALL] | EXCEPT | INTERSECT} query] [ORDER BY keys] [OFFSET n ROWS] [FETCH FIRST|NEXT [n [PERCENT]] ROWS ONLY|WITH TIES]`

WHERE 在聚合前筛行，HAVING 在聚合后筛组，QUALIFY 在窗口计算后筛行。DISTINCT 或 DISTINCT ON 可去重，ORDER BY 决定保留次序。UNION 默认去重，UNION ALL 保留重复，EXCEPT 求差，INTERSECT 求交。OFFSET/FETCH 可选 PERCENT 或 WITH TIES，LIMIT … OFFSET 为桌面兼容写法。

示例 `SELECT x FROM (VALUES (2),(2),(4)) t(x) QUALIFY ROW_NUMBER() OVER (PARTITION BY x ORDER BY x)=1 ORDER BY x`。本例返回 `INTEGER`，`2 / 4`。

## CALL

`CALL expression`

求标量表达式并返回单行结果。DataEase 自定义 SQL 使用 SELECT ABS(-7) AS amount 产生可命名的业务列。

示例 `CALL ABS(-7)`。本例返回 `INTEGER`，`7`。

## EXPLAIN

`EXPLAIN [PLAN FOR | ANALYZE] query`

查看只读查询的执行计划，返回计划文本。EXPLAIN ANALYZE 会真实执行被解释的语句，仅用于现场只读诊断。

示例 `EXPLAIN SELECT n FROM sample WHERE n>0`。本例返回 `CHARACTER VARYING`，计划文本随索引和统计信息变化。

## SHOW

`SHOW { SCHEMAS | TABLES [ FROM schemaName ] | COLUMNS FROM tableName [ FROM schemaName ] }`

列出数据库对象元数据。正式助手使用当前数据源的授权元数据工具选择表与列。

示例 `SHOW COLUMNS FROM sample`。本例返回 `VARCHAR_IGNORECASE, CHARACTER VARYING, VARCHAR_IGNORECASE, CHARACTER VARYING, VARCHAR_IGNORECASE`，每个可见列一行，包含列名及类型等属性。

## Explicit table

`TABLE [schemaName.]tableName [ ORDER BY selectOrder [,...] ] [ OFFSET expression { ROW | ROWS } ] [ FETCH { FIRST | NEXT } [ expression [ PERCENT ] ] { ROW | ROWS } { ONLY | WITH TIES } ]`

直接读取显式表，可附排序与分页。嵌入 SELECT 时也可用作派生表。

示例 `SELECT * FROM (TABLE sample) t`。本例返回 `INTEGER`，`空行集`。

## Table value

`VALUES rowValueExpression [,...] [ ORDER BY selectOrder [,...] ] [ OFFSET expression { ROW | ROWS } ] [ FETCH { FIRST | NEXT } [ expression [ PERCENT ] ] { ROW | ROWS } { ONLY | WITH TIES } ]`

行值列表构造临时行集，同一列中的值需具有公共类型。

示例 `SELECT n FROM (VALUES (3),(7)) t(n) ORDER BY n`。本例返回 `INTEGER`，`3 / 7`。

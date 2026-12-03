# 分组统计、字符串聚合及近似分位数

> 计数、求和、去重、近似统计、标准差、分组小计或按序合并文本。

```sql
SELECT COUNT(*) AS rows_total,
       COUNT(v) AS nonnull_count,
       SUM(v) AS sum_v,
       STRING_AGG(CAST(v AS varchar(12)), ',') WITHIN GROUP (ORDER BY v) AS items
FROM (VALUES (3),(2),(NULL)) AS s(v)
```

预期为 3、2、5 和 2,3。分组聚合通常忽略 NULL。

## APPROX_COUNT_DISTINCT

`APPROX_COUNT_DISTINCT ( expression )`

SQL Server 2019 起近似统计不同的非空值，返回 bigint。

## APPROX_PERCENTILE_CONT

`APPROX_PERCENTILE_CONT (numeric_literal) WITHIN GROUP (ORDER BY order_by_expression [ASC|DESC])`

SQL Server 2022 起按给定顺序估计 0 到 1 分位。CONT 插值返回 float，DISC 返回实际排序值及其类型。

## APPROX_PERCENTILE_DISC

`APPROX_PERCENTILE_DISC (numeric_literal) WITHIN GROUP (ORDER BY order_by_expression [ASC|DESC])`

SQL Server 2022 起按给定顺序估计 0 到 1 分位。CONT 插值返回 float，DISC 返回实际排序值及其类型。

## AVG

`AVG ( [ ALL | DISTINCT ] expression ) [ OVER ( [ partition_by_clause ] order_by_clause ) ]`

SUM 求和，AVG 取平均。int 输入的 AVG 仍为 int，需要小数平均值时先转 decimal。SUM 对全空集合返回 NULL。

## BINARY_CHECKSUM

`BINARY_CHECKSUM ( * | expression [ , ...n ] )`

CHECKSUM_AGG 对 int 集合返回 int。后两者对一行或多列表达式返回 int。不同数据可能碰撞，不用于唯一性判断。 示例 `BINARY_CHECKSUM(N'ab', 7)`。

## CHECKSUM_AGG

`CHECKSUM_AGG ( [ ALL | DISTINCT ] expression )`

CHECKSUM_AGG 对 int 集合返回 int。后两者对一行或多列表达式返回 int。不同数据可能碰撞，不用于唯一性判断。

## CHECKSUM

`CHECKSUM ( * | expression [ ,...n ] )`

CHECKSUM_AGG 对 int 集合返回 int。后两者对一行或多列表达式返回 int。不同数据可能碰撞，不用于唯一性判断。 示例 `CHECKSUM(N'ab', 7)`。

## COUNT_BIG

`COUNT_BIG ( { [ [ ALL | DISTINCT ] expression ] | * } )`

`COUNT_BIG ( { [ ALL ] expression | * } ) OVER ( [ <partition_by_clause> ] )`

COUNT(*) 数行，COUNT(expr) 数非空值，DISTINCT 去重后再数。COUNT 返回 int，COUNT_BIG 返回 bigint。

## COUNT

`COUNT ( { [ [ ALL | DISTINCT ] expression ] | * } )`

`COUNT ( { [ ALL ] expression | * } ) OVER ( [ <partition_by_clause> ] )`

COUNT(*) 数行，COUNT(expr) 数非空值，DISTINCT 去重后再数。COUNT 返回 int，COUNT_BIG 返回 bigint。

## GROUPING_ID

`GROUPING_ID ( <column_expression> [ , ...n ] )`

GROUPING 返回 tinyint 汇总标记。GROUPING_ID 按参数位次把标记编码成 int。

## GROUPING

`GROUPING ( <column_expression> )`

GROUPING 返回 tinyint 汇总标记。GROUPING_ID 按参数位次把标记编码成 int。

## MAX

`MAX ( [ ALL | DISTINCT ] expression )`

`MAX ( [ ALL ] expression) OVER ( [ <partition_by_clause> ] [ <order_by_clause> ] )`

按类型和排序规则取非空最小/最大值。全空时返回 NULL。

## MIN

`MIN ( [ ALL | DISTINCT ] expression )`

`MIN ( [ ALL ] expression ) OVER ( [ <partition_by_clause> ] [ <order_by_clause> ] )`

按类型和排序规则取非空最小/最大值。全空时返回 NULL。

## STDEV

`STDEV ( [ ALL | DISTINCT ] expression )`

`STDEV ([ ALL ] expression) OVER ( [ partition_by_clause ] order_by_clause)`

按样本或总体计算标准差/方差并返回 float。样本版本至少需要两个非空值。

## STDEVP

`STDEVP ( [ ALL | DISTINCT ] expression )`

`STDEVP ([ ALL ] expression) OVER ( [ partition_by_clause ] order_by_clause)`

按样本或总体计算标准差/方差并返回 float。样本版本至少需要两个非空值。

## STRING_AGG

`STRING_AGG ( expression , separator ) [ <order_clause> ] <order_clause> ::= WITHIN GROUP ( ORDER BY <order_by_expression_list> [ ASC | DESC ] )`

忽略 NULL，按可选 WITHIN GROUP 排序后连接。首参数决定返回 varchar/nvarchar 长度。长结果显式转 max。

## SUM

`SUM ( [ ALL | DISTINCT ] expression )`

`SUM ( [ ALL ] expression) OVER ( [ partition_by_clause ] [ order_by_clause ] )`

SUM 求和，AVG 取平均。int 输入的 AVG 仍为 int，需要小数平均值时先转 decimal。SUM 对全空集合返回 NULL。

## VAR

`VAR ( [ ALL | DISTINCT ] expression )`

`VAR ([ ALL ] expression) OVER ( [ partition_by_clause ] order_by_clause)`

按样本或总体计算标准差/方差并返回 float。样本版本至少需要两个非空值。

## VARP

`VARP ( [ ALL | DISTINCT ] expression )`

`VARP ([ ALL ] expression) OVER ( [ partition_by_clause ] order_by_clause)`

按样本或总体计算标准差/方差并返回 float。样本版本至少需要两个非空值。

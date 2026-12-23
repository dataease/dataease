# 查询表达式与运算符 · Quoted Name 至 Sort specification

> 需要查询表达式与运算符的签名、输入条件或返回值时读。Quoted Name、Select order、Row value expression、Select Expression、Sequence value expression、Sort specification。

## Quoted Name

`"anythingExceptDoubleQuote" | U&"anythingExceptDoubleQuote" [ UESCAPE 'singleCharacter' ]`

含空格或保留字用双引号包裹，内部双引号写两次。

示例 `SELECT "net amount" FROM (VALUES (8)) t("net amount")`。本例返回 `INTEGER`，`8`。

## Select order

`{ expression | { int } } [ ASC | DESC ] [ NULLS { FIRST | LAST } ]`

最终输出依次按排序项确定顺序，最后加唯一键能稳定分页。

示例 `SELECT X FROM SYSTEM_RANGE(1,3) ORDER BY X DESC FETCH FIRST ROW ONLY`。本例返回 `BIGINT`，`3`。

## Row value expression

`ROW (expression, [,...]) | ( [ expression, expression [,...] ] ) | expression`

行构造器形成带有多个成员的单个值，成员之间可以有不同类型。

示例 `ROW(3,'A')`。本例返回 `ROW("C1" INTEGER, "C2" CHARACTER VARYING(1))`，`ROW (3, A)`。

## Select Expression

`wildcardExpression | expression [ [ AS ] columnAlias ]`

每个投影表达式产生一列。通配项展开源表的可见列。

示例 `SELECT 4 * 3 AS amount`。本例返回 `INTEGER`，`12`。

## Sequence value expression

`CURRENT VALUE FOR [schema.]sequence`

仅在当前会话已分配值时读取当前序列值。NEXT VALUE FOR 会推进序列，业务只读查询应避开。

示例 `CURRENT VALUE FOR demo_seq`。本例返回 `BIGINT`，`7`。

## Sort specification

`expression [ ASC | DESC ] [ NULLS { FIRST | LAST } ]`

每个排序项可分别指定升降序和空值位置。

示例 `SELECT x FROM (VALUES (NULL),(1),(2)) t(x) ORDER BY x DESC NULLS LAST`。本例返回 `INTEGER`，`2 / 1 / NULL`。

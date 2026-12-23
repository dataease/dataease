# 查询表达式与运算符 · Alias 至 Case expression

> 为投影命名、取数组元素或行成员时读。Alias、And Condition、Array element reference、Field reference、Array value constructor by query、Case expression。

## Alias

`name`

表达式别名给结果列命名。派生表别名可带列名列表。

示例 `SELECT 7 AS amount`。本例返回 `INTEGER`，`7`。

## And Condition

`condition [ { AND condition } [...] ]`

逻辑且须两侧真才为真，FALSE 与 UNKNOWN 相与为假。

示例 `TRUE AND UNKNOWN`。本例返回 `BOOLEAN`，`NULL`。

## Array element reference

`{ array | json } '[' indexInt ']'`

方括号按从一开始的位置读取数组元素，也可取 JSON 数组元素。

示例 `(ARRAY[3,5])[2]`。本例返回 `INTEGER`，`5`。

## Field reference

`(expression).fieldName`

用括号确定行值，再以点和成员名取单个字段。JSON 对象也支持按字段名取值。

示例 `(CAST(ROW(5) AS ROW(v INT))).v`。本例返回 `INTEGER`，`5`。

## Array value constructor by query

`ARRAY (query)`

用单列子查询构造数组。需要稳定次序时在子查询内排序。

示例 `ARRAY(SELECT X FROM SYSTEM_RANGE(2,4) ORDER BY X)`。本例返回 `BIGINT ARRAY`，`[2, 3, 4]`。

## Case expression

`simpleCase | searchedCase`

选择第一个匹配分支的值，无匹配且没有 ELSE 返回 NULL。

示例 `CASE WHEN 2<3 THEN 'yes' END`。本例返回 `CHARACTER VARYING`，`yes`。

# 空值、数组、会话或元数据 · ABORT_SESSION 至 ARRAY_APPEND

> 读取数组元素、计数、拼接或追加元素时读。ABORT_SESSION、ARRAY_GET、CARDINALITY、ARRAY_CONTAINS、ARRAY_CAT、ARRAY_APPEND。

## ABORT_SESSION

管理员断开指定会话，影响其他工作。 此项仅用于辨认边界，助手查询使用授权的业务列。

## ARRAY_GET

`ARRAY_GET(arrayExpression, indexExpression)`

按从一起算的下标读取元素，结果类型由数组元素决定。

示例 `ARRAY_GET(ARRAY[10,20],2)`。本例返回 `INTEGER`，`20`。

## CARDINALITY

`{ CARDINALITY | { ARRAY_LENGTH } } (arrayExpression)`

求实际元素数，包括空元素位置。

示例 `CARDINALITY(ARRAY[7,8])`。本例返回 `INTEGER`，`2`。

## ARRAY_CONTAINS

`ARRAY_CONTAINS(arrayExpression, value)`

判断给定值是否属于数组。

示例 `ARRAY_CONTAINS(ARRAY[7,8],8)`。本例返回 `BOOLEAN`，`TRUE`。

## ARRAY_CAT

`ARRAY_CAT(arrayExpression, arrayExpression)`

依次连接两个兼容元素类型的数组。

示例 `ARRAY_CAT(ARRAY[1,2],ARRAY[3])`。本例返回 `INTEGER ARRAY`，`[1, 2, 3]`。

## ARRAY_APPEND

`ARRAY_APPEND(arrayExpression, value)`

在尾端追加一个可转换为元素类型的值。

示例 `ARRAY_APPEND(ARRAY[1,2],3)`。本例返回 `INTEGER ARRAY`，`[1, 2, 3]`。

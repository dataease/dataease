# 空值、数组、会话或元数据 · ARRAY_MAX_CARDINALITY 至 CASEWHEN Function

> 检查数组声明长度、切片或布尔条件分支时读。ARRAY_MAX_CARDINALITY、TRIM_ARRAY、ARRAY_SLICE、AUTOCOMMIT、CANCEL_SESSION、CASEWHEN。

## ARRAY_MAX_CARDINALITY

`ARRAY_MAX_CARDINALITY(arrayExpression)`

返回声明允许的最大基数，实际长度用 CARDINALITY。

示例 `ARRAY_MAX_CARDINALITY(CAST(ARRAY[4] AS INTEGER ARRAY[8]))`。本例返回 `INTEGER`，`8`。

## TRIM_ARRAY

`TRIM_ARRAY(arrayExpression, int)`

从末尾移除指定数目的元素，保留前缀。

示例 `TRIM_ARRAY(ARRAY[1,2,3],1)`。本例返回 `INTEGER ARRAY`，[1, 2]。

## ARRAY_SLICE

`ARRAY_SLICE(arrayExpression, lowerBoundInt, upperBoundInt)`

按一开始的起止下标截取，包含两端。

示例 `ARRAY_SLICE(ARRAY[2,4,6],1,2)`。本例返回 `INTEGER ARRAY`，`[2, 4]`。

## AUTOCOMMIT

`AUTOCOMMIT()`

读取本会话自动提交状态。

示例 `AUTOCOMMIT()`。本例返回 `BOOLEAN`，`TRUE`。

## CANCEL_SESSION

管理员取消指定会话执行中的语句。 此项仅用于辨认边界，助手查询使用授权的业务列。

## CASEWHEN Function

`CASEWHEN(boolean, aValue, bValue)`

条件成立选第二个参数，否则选第三个，分支需有公共类型。

示例 `CASEWHEN(3>1,'high','low')`。本例返回 `CHARACTER VARYING`，`high`。

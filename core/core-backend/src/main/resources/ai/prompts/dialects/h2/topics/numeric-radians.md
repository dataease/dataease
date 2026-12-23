# 数值、位运算与二进制变换 · RADIANS 至 RANDOM_UUID

> 开平方、求幂、生成随机数或 UUID时读。RADIANS、SQRT、PI、POWER、RAND、RANDOM_UUID。

## RADIANS

`RADIANS(numeric)`

将角度换算为弧度。

示例 `RADIANS(180)`。本例返回 `DOUBLE PRECISION`，`3.141592653589793`。

## SQRT

`SQRT(numeric)`

对非负数开平方。

示例 `SQRT(16)`。本例返回 `DOUBLE PRECISION`，`4.0`。

## PI

`PI()`

返回圆周率近似值。

示例 `PI()`。本例返回 `DOUBLE PRECISION`，`3.141592653589793`。

## POWER

`POWER(numeric, numeric)`

求底数的指定次幂。

示例 `POWER(3,2)`。本例返回 `DOUBLE PRECISION`，`9.0`。

## RAND

`{ RAND | RANDOM } ( [ int ] )`

生成大于等于零且小于一的随机小数。传入种子会重置本会话随机序列。

示例 `RAND()`。本例返回 `DOUBLE PRECISION`，区间 [0,1) 的随机数。

## RANDOM_UUID

`{ RANDOM_UUID | UUID } ()`

每次生成一个随机 UUID。

示例 `RANDOM_UUID()`。本例返回 `UUID`，随机生成的 UUID。

# 数值、位运算与二进制变换 · URSHIFT 至 DEGREES

> 循环移位、求余数、向上取整或转角度时读。URSHIFT、ROTATELEFT、ROTATERIGHT、MOD、CEIL、DEGREES。

## URSHIFT

`URSHIFT(expression, long)`

无符号右移，高位补零。

示例 `URSHIFT(-8,2)`。本例返回 `INTEGER`，`1073741822`。

## ROTATELEFT

`ROTATELEFT(expression, long)`

在输入位宽内向左循环，移出高位回填低位。

示例 `ROTATELEFT(CAST(65 AS TINYINT),1)`。本例返回 `TINYINT`，`-126`。

## ROTATERIGHT

`ROTATERIGHT(expression, long)`

在输入位宽内向右循环，移出低位回填高位。

示例 `ROTATERIGHT(CAST(65 AS TINYINT),1)`。本例返回 `TINYINT`，`-96`。

## MOD

`MOD(dividendNumeric, divisorNumeric)`

返回除法余数。除数须非零。

示例 `MOD(17,5)`。本例返回 `INTEGER`，`2`。

## CEIL

`{ CEIL | CEILING } (numeric)`

向上取整，负数也向正无穷方向取整。

示例 `CEIL(4.2)`。本例返回 `NUMERIC`，`5`。

## DEGREES

`DEGREES(numeric)`

将弧度换算为角度。

示例 `DEGREES(PI())`。本例返回 `DOUBLE PRECISION`，`180.0`。

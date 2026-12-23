# 数值、位运算与二进制变换 · BITXNOR 至 ULSHIFT

> 测试某一位、统计位数或移位时读。BITXNOR、BITGET、BITCOUNT、LSHIFT、RSHIFT、ULSHIFT。

## BITXNOR

`BITXNOR(expression, expression)`

逐位异或后取反。

示例 `BITXNOR(6,3)`。本例返回 `INTEGER`，`-6`。

## BITGET

`BITGET(expression, long)`

测试从零编号的指定位是否为一。

示例 `BITGET(6,0)`。本例返回 `BOOLEAN`，`FALSE`。

## BITCOUNT

`BITCOUNT(expression)`

统计整数或二进制串中值为一的位数。

示例 `BITCOUNT(6)`。本例返回 `BIGINT`，`2`。

## LSHIFT

`LSHIFT(expression, long)`

左移指定位数，低位补零。负位数反向移动。

示例 `LSHIFT(6,2)`。本例返回 `INTEGER`，`24`。

## RSHIFT

`RSHIFT(expression, long)`

整数做带符号右移。

示例 `RSHIFT(-8,2)`。本例返回 `INTEGER`，`-2`。

## ULSHIFT

`ULSHIFT(expression, long)`

无符号左移，负位数时无符号右移。

示例 `ULSHIFT(6,2)`。本例返回 `INTEGER`，`24`。

# 数值、位运算与二进制变换 · BITAND 至 BITNOR

> 按位合并标记或反转位图时读。BITAND、BITOR、BITXOR、BITNOT、BITNAND、BITNOR。

## BITAND

`BITAND(expression, expression)`

两组位逐位相与。按整数或二进制串的相应类型返回位图。

示例 `BITAND(6,3)`。本例返回 `INTEGER`，`2`。

## BITOR

`BITOR(expression, expression)`

两组位逐位相或。

示例 `BITOR(6,3)`。本例返回 `INTEGER`，`7`。

## BITXOR

`BITXOR(expression, expression)`

两组位逐位异或，同位相异时置一。

示例 `BITXOR(6,3)`。本例返回 `INTEGER`，`5`。

## BITNOT

`BITNOT(expression)`

翻转该整数宽度或二进制串中的每一位。

示例 `BITNOT(6)`。本例返回 `INTEGER`，`-7`。

## BITNAND

`BITNAND(expression, expression)`

逐位相与后取反。

示例 `BITNAND(6,3)`。本例返回 `INTEGER`，`-3`。

## BITNOR

`BITNOR(expression, expression)`

逐位相或后取反。

示例 `BITNOR(6,3)`。本例返回 `INTEGER`，`-8`。

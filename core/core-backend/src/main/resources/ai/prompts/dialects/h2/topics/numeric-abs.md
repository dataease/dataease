# 数值、位运算与二进制变换 · ABS 至 COSH

> 计算绝对值、反三角函数或余弦时读。ABS、ACOS、ASIN、ATAN、COS、COSH。

## ABS

`ABS( { numeric | interval } )`

取绝对值，保留数值或区间类型。对最小的有符号整数先扩宽类型，以免正值溢出。

示例 `ABS(-7)`。本例返回 `INTEGER`，`7`。

## ACOS

`ACOS(numeric)`

反余弦，输入范围为 −1 至 1，结果为弧度。

示例 `ACOS(1)`。本例返回 `DOUBLE PRECISION`，`0.0`。

## ASIN

`ASIN(numeric)`

反正弦，输入范围为 −1 至 1，结果为弧度。

示例 `ASIN(1)`。本例返回 `DOUBLE PRECISION`，`1.5707963267948966`。

## ATAN

`ATAN(numeric)`

反正切的主值，以弧度表示。

示例 `ATAN(1)`。本例返回 `DOUBLE PRECISION`，`0.7853981633974483`。

## COS

`COS(numeric)`

计算以弧度表示的角的余弦。

示例 `COS(0)`。本例返回 `DOUBLE PRECISION`，`1.0`。

## COSH

`COSH(numeric)`

计算双曲余弦。

示例 `COSH(0)`。本例返回 `DOUBLE PRECISION`，`1.0`。

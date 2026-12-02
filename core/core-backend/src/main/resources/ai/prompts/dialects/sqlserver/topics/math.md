# 数值计算、三角函数和位操作

> 计算绝对值、舍入截断、角度、指数、随机数或位标志。

```sql
SELECT ROUND(12.55,1) AS rounded,
       ROUND(12.55,1,1) AS truncated,
       GET_BIT(6,1) AS bit_value
```

结果为 12.60、12.50 和 1。整数除法要先提升实参精度。

## ABS

`ABS ( numeric_expression )`

绝对值。最小有符号整数的正值可能溢出。 示例 `ABS(-7)`。

## ACOS

`ACOS ( float_expression )`

反三角函数返回弧度 float。ACOS/ASIN 的输入限 [-1,1]。 示例 `ACOS(0.5)`。

## ASIN

`ASIN ( float_expression )`

反三角函数返回弧度 float。ACOS/ASIN 的输入限 [-1,1]。 示例 `ASIN(0.5)`。

## ATAN

`ATAN ( float_expression )`

反三角函数返回弧度 float。ACOS/ASIN 的输入限 [-1,1]。 示例 `ATAN(0.5)`。

## ATN2

`ATN2 ( float_expression , float_expression )`

按 y、x 两坐标的象限返回弧度 float。 示例 `ATN2(1,0)`。

## BIT_COUNT

`BIT_COUNT ( expression_value )`

2022 的整数/二进制位函数。偏移 0 为最低位。BIT_COUNT 返回 bigint，GET_BIT 返回 bit，SET_BIT 和移位返回修改后的值。 示例 `BIT_COUNT(7)`。

## CEILING

`CEILING ( numeric_expression )`

分别向正无穷和负无穷取整，返回类型依输入。 示例 `CEILING(0.5)`。

## COS

`COS ( float_expression )`

输入弧度，输出 float。 示例 `COS(0.5)`。

## COT

`COT ( float_expression )`

输入弧度，输出 float。 示例 `COT(0.5)`。

## DEGREES

`DEGREES ( numeric_expression )`

在弧度与角度之间换算，注意整数输入的精度。 示例 `DEGREES(0.5)`。

## EXP

`EXP ( float_expression )`

自然指数、自然或指定底数对数、十进制对数，输出 float。 示例 `EXP(0.5)`。

## FLOOR

`FLOOR ( numeric_expression )`

分别向正无穷和负无穷取整，返回类型依输入。 示例 `FLOOR(0.5)`。

## GET_BIT

`GET_BIT ( expression_value , bit_offset )`

2022 的整数/二进制位函数。偏移 0 为最低位。BIT_COUNT 返回 bigint，GET_BIT 返回 bit，SET_BIT 和移位返回修改后的值。 示例 `GET_BIT(6, 1)`。

## LEFT_SHIFT

`LEFT_SHIFT ( expression_value , shift_amount ) expression_value << shift_amount`

2022 的整数/二进制位函数。偏移 0 为最低位。BIT_COUNT 返回 bigint，GET_BIT 返回 bit，SET_BIT 和移位返回修改后的值。 示例 `LEFT_SHIFT(6, 1)`。

## LOG

`LOG ( float_expression [, base ] )`

`LOG ( float_expression )`

自然指数、自然或指定底数对数、十进制对数，输出 float。 示例 `LOG(100.0)`。

## LOG10

`LOG10 ( float_expression )`

自然指数、自然或指定底数对数、十进制对数，输出 float。 示例 `LOG10(100.0)`。

## PI

`PI ( )`

圆周率的 float 近似值。 示例 `PI()`。

## POWER

`POWER ( float_expression , y )`

按底数的数据类型求幂。负指数需要浮点或定点底数。 示例 `POWER(2.0,-2)`。

## RADIANS

`RADIANS ( numeric_expression )`

在弧度与角度之间换算，注意整数输入的精度。 示例 `RADIANS(0.5)`。

## RAND

`RAND ( [ seed ] )`

按可选整数种子生成 [0,1) 的 float。同一语句中不保证每行独立。 示例 `RAND(37)`。

## RIGHT_SHIFT

`RIGHT_SHIFT ( expression_value , shift_amount ) expression_value >> shift_amount`

2022 的整数/二进制位函数。偏移 0 为最低位。BIT_COUNT 返回 bigint，GET_BIT 返回 bit，SET_BIT 和移位返回修改后的值。 示例 `RIGHT_SHIFT(6, 1)`。

## ROUND

`ROUND ( numeric_expression , length [ , function ] )`

length 为负则在小数点左侧舍入。第三参数非零表示截断。 示例 `ROUND(CAST(12.65 AS decimal(6,2)), 1)`。

## SET_BIT

`SET_BIT(expression_value, bit_offset [, bit_value])`

2022 的整数/二进制位函数。偏移 0 为最低位。BIT_COUNT 返回 bigint，GET_BIT 返回 bit，SET_BIT 和移位返回修改后的值。 示例 `SET_BIT(4, 0, 1)`。

## SIGN

`SIGN ( numeric_expression )`

返回与输入符号对应的 -1、0、1。 示例 `SIGN(0.5)`。

## SIN

`SIN ( float_expression )`

输入弧度，输出 float。 示例 `SIN(0.5)`。

## SQRT

`SQRT ( float_expression )`

平方根、平方。SQRT 要求非负数，结果为 float。 示例 `SQRT(0.5)`。

## SQUARE

`SQUARE ( float_expression )`

平方根、平方。SQRT 要求非负数，结果为 float。 示例 `SQUARE(0.5)`。

## TAN

`TAN ( float_expression )`

输入弧度，输出 float。 示例 `TAN(0.5)`。

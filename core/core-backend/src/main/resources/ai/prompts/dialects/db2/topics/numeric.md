# 数值、角度与分桶

> 需要取整、幂和对数、三角函数、角度弧度转换、直方图分桶或随机数时读。

### ABS / ABSVAL

`ABS(x)`。数值的绝对值。例如 `ABS(-4)`。

### ACOS

`ACOS(x)`。反余弦，x 在 −1 到 1 内，结果为弧度。例如 `ACOS(1)`。

### ASIN

`ASIN(x)`。反正弦，x 在 −1 到 1 内，结果为弧度。例如 `ASIN(0)`。

### ATAN

`ATAN(x)`。反正切，返回弧度。例如 `ATAN(1)`。

### ATAN2

`ATAN2(y, x)`。按象限求反正切，返回弧度。例如 `ATAN2(1,1)`。

### ATANH

`ATANH(x)`。反双曲正切，实数输入满足绝对值小于 1。例如 `ATANH(0.5)`。

### CEILING / CEIL

`CEILING(x)`。大于等于 x 的最小整数值。例如 `CEILING(-2.1)`。

### FLOOR

`FLOOR(x)`。小于等于 x 的最大整数值。例如 `FLOOR(-2.1)`。

### COS

`COS(radians)`。余弦。例如 `COS(0)`。

### COSH

`COSH(x)`。双曲余弦。例如 `COSH(0)`。

### COT

`COT(radians)`。余切；取正切的倒数。例如 `COT(1)`。

### SIN

`SIN(radians)`。正弦。例如 `SIN(0)`。

### SINH

`SINH(x)`。双曲正弦。例如 `SINH(0)`。

### TAN

`TAN(radians)`。正切。例如 `TAN(0)`。

### TANH

`TANH(x)`。双曲正切。例如 `TANH(0)`。

### DEGREES

`DEGREES(radians)`。弧度转换成角度。例如 `DEGREES(1)`。

### RADIANS

`RADIANS(degrees)`。角度转换成弧度。例如 `RADIANS(180)`。

### EXP

`EXP(x)`。自然常数 e 的 x 次幂。例如 `EXP(0)`。

### LN / LOG

`LN(x)`。正数的自然对数。例如 `LN(1)`。

### LOG10

`LOG10(x)`。正数的常用对数。例如 `LOG10(100)`。

### POWER / POW

`POWER(base, exponent)`。幂值。例如 `POWER(2,3)`。

### SQRT

`SQRT(x)`。非负数的平方根。例如 `SQRT(9)`。

### SIGN

`SIGN(x)`。负数、零、正数分别返回 −1、0、1。例如 `SIGN(-4)`。

### MOD

`MOD(dividend, divisor)`。余数；SYSFUN.MOD 有独立的参数类型规则。例如 `MOD(7,3)`。

### MULTIPLY_ALT

`MULTIPLY_ALT(x, y)`。对十进制乘积按 Db2 替代精度与标度规则计算，适用于要控制中间结果的情况。例如 `MULTIPLY_ALT(DECIMAL(2,8,2),DECIMAL(3,8,2))`。

### ROUND

`ROUND(x [, digits])`。按指定小数位置舍入，也有日期时间重载。例如 `ROUND(12.345,2)`。

### TRUNCATE / TRUNC

`TRUNCATE(x [, digits])`。截去指定位之后的数字，也有日期时间重载。例如 `TRUNCATE(12.349,2)`。

### RAND / RANDOM

`RAND([seed])`。返回 [0,1] 区间的伪随机浮点数，种子影响序列；SYSIBM 和 SYSFUN 提供变体。例如 `RAND(17)`。

### WIDTH_BUCKET

`WIDTH_BUCKET(x, low, high, n)`。等宽分桶返回桶号；对于升序边界，小于 low 为 0，大于等于 high 为 n+1。例如 `WIDTH_BUCKET(25,0,100,4)`。

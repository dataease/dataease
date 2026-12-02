# numeric functions · ABS 至 ROUND

> 在 Apache Doris 3.x 查询 numeric functions 的参数、写法或返回值时读。

### ABS

`ABS(<x>)`

返回一个值的绝对值。

示例 `select abs(-2)`

### ACOS

`ACOS(<x>)`

返回`x`的反余弦值，若 `x`不在`-1`到 `1`的范围之内，则返回 `nan`.

示例 `select acos(1)`

### ASIN

`ASIN(<x>)`

返回`x`的反正弦值，若 `x`不在`-1`到 `1`的范围之内，则返回 `nan`.

示例 `select asin(0.5)`

### ATAN

`ATAN(<x>)`

返回`x`的反正切值，`x`为弧度值。

示例 `select atan(0)`

### ATAN2

`ATAN2(<y>, <x>)`

返回 'y' / 'x' 的反正切。

示例 `select atan2(0.1, 0.2)`

### BIN

`BIN(<a>)`

将十进制数字转换为二进制文本。

示例 `select bin(0)`

### CBRT

`CBRT(<a>)`

计算参数的立方根

示例 `select cbrt(0)`

### CEIL

`CEIL(<a>[, <d>])`

对浮点及定点小数按特定位数向上取整，返回取整过后的浮点或定点数。

示例 `select ceil(123.456)`

### CONV

`CONV(<input>, <from_base>, <to_base>)`

对输入的数字进行进制转换

示例 `SELECT CONV(15,10,2)`

### COS

`COS(<a>)`

计算参数的余弦值

示例 `select cos(1)`

### COSH

`COSH(<x>)`

返回 `x` 的双曲余弦。

示例 `select cosh(0)`

### DEGREES

`DEGREES(<a>)`

输入一个 double 类型的浮点数，由弧度转换为角度。

示例 `select degrees(3.14),degrees(1),degrees(-1),degrees(NULL)`

### E

`E()`

返回常量 `e` 值。

示例 `select e()`

### EXP

`EXP(<x>)`

返回以`e`为底的`x`的幂。

示例 `select exp(2)`

### FLOOR

`FLOOR(<a>[, <d>])`

对浮点及定点小数按特定位数向下取整，返回取整过后的浮点或定点数。

示例 `select floor(123.456)`

### FMOD

`MOD(<col_a> , <col_b>)`

求浮点数类型，a / b 的余数，整数类型请使用 mod 函数。

示例 `select fmod(10.1, 3.2)`

### FORMAT_ROUND

`FORMAT_ROUND(<number>, <D>)`

示例 `select format_round(17014116, 2)`

### LN

`LN(<x>)`

返回以`e`为底的`x`的自然对数。

示例 `select ln(1)`

### LOG

`LOG([<b>, ]<x>)`

返回基于底数`b`的`x`的对数。

示例 `select log(5,1)`

### LOG10

`LOG10(<x>)`

返回以`10`为底的`x`的自然对数。

示例 `select log10(1)`

### LOG2

`LOG2(<x>)`

返回以`2`为底的`x`的自然对数。

示例 `select log2(1)`

### MOD

`MOD(<col_a> , <col_b>)`

求整数类型，a / b 的余数，浮点类型请使用 fmod 函数。

示例 `select mod(10, 3)`

### MONEY_FORMAT

`MONEY_FORMAT(<number>)`

将数字按照货币格式输出，整数部分每隔 3 位用逗号分隔，小数部分保留 2 位

示例 `select money_format(17014116)`

### NEGATIVE

`NEGATIVE(<x>)`

返回传参 x 的负值

示例 `SELECT negative(-10)`

### NORMAL_CDF

`NORMAL_CDF(<mean>, <sd>, <x>)`

计算正态分布在值 `x` 处的累积分布函数 (CDF)。

示例 `select normal_cdf(10, 9, 10)`

### PI

`PI()`

返回常量`Pi`值。

示例 `select Pi()`

### PMOD

`PMOD(<x> , <y>)`

返回模运算 x mod y 在模系中的最小正数解，即通过计算 (x % y + y) % y 得出结果。

示例 `SELECT PMOD(13,5)`

### POSITIVE

`POSITIVE(<x>)`

返回数值本身。

示例 `SELECT positive(-10)`

### POW

`POW(<a>, <b>)`

用于计算 `a` 的 `b` 次方。

示例 `select pow(2, 0)`

### RADIANS

`RADIANS(<x>)`

返回`x`的弧度值，从度转换为弧度。

示例 `select radians(0)`

### RANDOM

`RANDOM() -- Generates a random number between 0 and 1`

`RANDOM(<seed>) -- Generates a fixed sequence of random numbers between 0 and 1 based on the seed value`

`RANDOM(<a> , <b>) -- Generates a random number between a and b`

返回 0-1 之间的随机数，或者根据参数返回需要的随机数。

示例 `select random()`

### ROUND

`ROUND(<x> [ , <d> ])`

将数字 `x` 四舍五入后保留 `d` 位小数。 - 如果没有指定 `d`，则将 `x` 四舍五入到最近的整数。 - 如果 `d` 为负数，则结果小数点左边 `d` 位为 0。 - 如果 `x` 或 `d` 为 `null` ，返回 `null`。 - 如果 `d` 为一个列，并且第一个参数为 `Decimal` 类型，那么结果 `Decimal` 会跟入参 `Decimal` 具有相同的小数部分长度。

示例 `select round(2.4)`

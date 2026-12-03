# math functions · round, dround 至 truncate

> 在 StarRocks 3.5 查询 math functions 的参数、写法或返回值时读。

### round, dround

`ROUND(x [,n])`

将数字四舍五入到指定的位数。

### sign

`SIGN(x)`

返回参数 `x` 的符号。

示例 `select sign(3.14159)`

### sin

`SIN(x)`

计算参数 `x` 的正弦，`x` 为弧度值。

示例 `select sin(3.14)`

### sinh

`DOUBLE sinh(DOUBLE arg)`

计算输入数值的双曲正弦值。

### sqrt, dsqrt

`DOUBLE SQRT(DOUBLE x)`

`DOUBLE DSQRT(DOUBLE x)`

返回参数 `x` 的平方根。dsqrt() 和 sqrt() 功能相同。

### square

`square(arg)`

计算参数的平方。

### tan

`TAN(x)`

计算参数 `x` 的正切，`x` 为弧度值。

示例 `select tan(3.14)`

### tanh

`DOUBLE tanh(DOUBLE arg)`

计算输入数值的双曲正切值。

### truncate

`truncate(arg1,arg2)`

返回数值 `x` 保留到小数点后 `y` 位的值。

示例 `select truncate(3.14,1)`

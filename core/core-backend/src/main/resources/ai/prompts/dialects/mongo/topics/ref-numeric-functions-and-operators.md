# Numeric Functions and Operators · %, MOD 至 TRUNCATE()

> 在 MongoDB Connector for BI 2.x 查 Numeric Functions and Operators 的参数、写法或返回结果时读。

### %, MOD

`N % M`

`N MOD M`

示例 `amount % 2`

### *

`*`

示例 `amount * 2`

### +

`+`

示例 `amount + 2`

### -

`-`

示例 `amount - 2`

### -（一元负号）

`-amount`

对单个数值取相反数。

### /

`/`

示例 `amount / 2`

### ABS()

`ABS(X)`

返回绝对值。

示例 `ABS(0.5)`

### ACOS()

`ACOS(X)`

返回反三角函数的角度值，单位为弧度。

示例 `ACOS(0.5)`

### ASIN()

`ASIN(X)`

返回反三角函数的角度值，单位为弧度。

示例 `ASIN(0.5)`

### ATAN()

`ATAN(Y,X)`

`ATAN2(Y,X)`

返回反三角函数的角度值，单位为弧度。

示例 `ATAN(0.5)`

### ATAN2(), ATAN()

`ATAN2(3,2)`

返回反三角函数的角度值，单位为弧度。

### CEIL()

`CEIL(X)`

返回不小于输入的最小整数。

示例 `CEIL(0.5)`

### CEILING()

`CEILING(X)`

返回不小于输入的最小整数。

示例 `CEILING(0.5)`

### COS()

`COS(X)`

输入弧度，返回三角函数值。

示例 `COS(0.5)`

### COT()

`COT(X)`

输入弧度，返回三角函数值。

示例 `COT(0.5)`

### DEGREES()

`DEGREES(X)`

从弧度换算为角度。

示例 `DEGREES(0.5)`

### DIV

`DIV`

示例 `amount DIV 2`

### EXP()

`EXP(X)`

返回 e 的指定次幂。

示例 `EXP(0.5)`

### FLOOR()

`FLOOR(X)`

返回不大于输入的最大整数。

示例 `FLOOR(0.5)`

### LN()

`LN(X)`

单参数形式返回自然对数。

示例 `LN(0.5)`

### LOG()

`LOG(X)`

`LOG(B,X)`

单参数形式返回自然对数。

示例 `LOG(0.5)`

### LOG10()

`LOG10(X)`

返回以 10 为底的对数。

示例 `LOG10(0.5)`

### LOG2()

`LOG2(X)`

返回以 2 为底的对数。

示例 `LOG2(0.5)`

### MOD()

`MOD(N,M)`

`N % M`

`N MOD M`

返回两数相除的余数。

示例 `MOD(3,2)`

### PI()

`PI()`

返回常量。

### POW()

`POW(X,Y)`

返回第一个参数的指定次幂。

示例 `POW(3,2)`

### POWER()

`POWER(X,Y)`

返回第一个参数的指定次幂。

示例 `POWER(3,2)`

### RADIANS()

`RADIANS(X)`

从角度换算为弧度。

示例 `RADIANS(0.5)`

### ROUND()

`ROUND(X)`

`ROUND(X,D)`

对数值四舍五入。

示例 `ROUND(0.5)`

### SIGN()

`SIGN(X)`

负值、零、正值分别返回 -1、0、1。

示例 `SIGN(0.5)`

### SIN()

`SIN(X)`

输入弧度，返回三角函数值。

示例 `SIN(0.5)`

### SQRT()

`SQRT(X)`

返回平方根。

示例 `SQRT(0.5)`

### TAN()

`TAN(X)`

输入弧度，返回三角函数值。

示例 `TAN(0.5)`

### TRUNCATE()

`TRUNCATE(X,D)`

按第 2 个参数指定的小数位截断。

示例 `TRUNCATE(3,2)`

# Numeric Functions · ABS 至 TRUNCATE

> 计算绝对值、金额舍入、整除或 CRC32 校验和时读。

### ABS

`ABS(X)`

返回绝对值。例如 `ABS(-7)` 得 7；对有符号 BIGINT 最小值取绝对值会溢出。

### ACOS

`ACOS(X)`

该示例返回 `0`。

示例 `SELECT ACOS(1)`

### ASIN

`ASIN(X)`

该示例返回 `0.2013579207903308`。

示例 `SELECT ASIN(0.2)`

### ATAN

`ATAN(X)`

该示例返回 `1.1071487177940904`。

示例 `SELECT ATAN(2)`

### ATAN2

`ATAN(Y,X), ATAN2(Y,X)`

该示例返回 `-0.7853981633974483`。

示例 `SELECT ATAN(-2,2)`

### CEIL

`CEIL(X)`

### CEILING

`CEILING(X)`

该示例返回 `2`。

示例 `SELECT CEILING(1.23)`

### CONV

`CONV(N,from_base,to_base)`

该示例返回 `1010`。

示例 `SELECT CONV('a',16,2)`

### COS

`COS(X)`

该示例返回 `-1`。

示例 `SELECT COS(PI())`

### COT

`COT(X)`

该示例返回 `0.4364167060752729`。

示例 `SELECT COT(42)`

### CRC32

`CRC32([par,]expr)` 返回 32 位无符号校验值。单参数形式对整个字符串计算，输入 NULL 返回 NULL。
10.8 起可用前一段的校验值作首参继续计算。

示例 `SELECT CRC32('MariaDB'), CRC32(CRC32('Maria'),'DB')`，两列均为 4227209140。

### CRC32C

`CRC32C([par,]expr)`

该示例返回 `809606978`。

示例 `SELECT CRC32C('MariaDB')`

### DEGREES

`DEGREES(X)`

该示例返回 `180`。

示例 `SELECT DEGREES(PI())`

### DIV

`DIV`

该示例返回 `42`。

示例 `SELECT 300 DIV 7`

### EXP

`EXP(X)`

该示例返回 `7.38905609893065`。

示例 `SELECT EXP(2)`

### FLOOR

`FLOOR(X)`

该示例返回 `1`。

示例 `SELECT FLOOR(1.23)`

### LN

`LN(X)`

该示例返回 `0.693147180559945`。

示例 `SELECT LN(2)`

### LOG

`LOG(X), LOG(B,X)`

该示例返回 `0.693147180559945`。

示例 `SELECT LOG(2)`

### LOG10

`LOG10(X)`

该示例返回 `0.301029995663981`。

示例 `SELECT LOG10(2)`

### LOG2

`LOG2(X)`

该示例返回 `42`。

示例 `SELECT LOG2(4398046511104)`

### MOD

`MOD(N,M), N % M, N MOD M`

该示例返回 `42`。

示例 `SELECT 1042 % 50`

### OCT

`OCT(N)`

该示例返回 `42`。

示例 `SELECT OCT(34)`

### PI

`PI()`

该示例返回 `3.141593`。

示例 `SELECT PI()`

### POW

`POW(X,Y)`

该示例返回 `8`。

示例 `SELECT POW(2,3)`

### POWER

`POWER(X,Y)`

### RADIANS

`RADIANS(X)`

该示例返回 `0.785398163397448`。

示例 `SELECT RADIANS(45)`

### RAND

`RAND(), RAND(N)`

示例 `SELECT * FROM my_table ORDER BY RAND() LIMIT 10`

### ROUND

`ROUND(X), ROUND(X,D)`

精确数半值向远离零的方向舍入，浮点数的舍入取决于平台数学库。
例如 13.0.2 的 Linux 实例中，`ROUND(2.5)` 得定点数 3，`ROUND(25E-1)` 得浮点数 2。

### SIGN

`SIGN(X)`

该示例返回 `-1`。

示例 `SELECT SIGN(-32)`

### SIN

`SIN(X)`

该示例返回 `1`。

示例 `SELECT SIN(1.5707963267948966)`

### SQRT

`SQRT(X)`

该示例返回 `2`。

示例 `SELECT SQRT(4)`

### TAN

`TAN(X)`

该示例返回 `0.9999999999999999`。

示例 `SELECT TAN(0.7853981633974483)`

### TRUNCATE

`TRUNCATE(X,D)`

该示例返回 `1.2`。

示例 `SELECT TRUNCATE(1.223,1)`

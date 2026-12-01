# Math · ABS 至 TRUNC

> 在 Amazon Redshift 查 Math 的参数、写法或返回结果时读。

### ABS

`ABS( number )`

示例 `SELECT ABS(-38)`

### ACOS

`ACOS( number )`

返回 DOUBLE PRECISION。

示例 `SELECT ACOS(-1)`

### ASIN

`ASIN( number )`

返回 DOUBLE PRECISION。

示例 `SELECT ASIN(1) AS halfpi`

### ATAN

`ATAN( number )`

返回 DOUBLE PRECISION。

示例 `SELECT ATAN(1) * 4 AS pi`

### ATAN2

`ATAN2( number1 , number2 )`

返回 DOUBLE PRECISION。

示例 `SELECT ATAN2(2,2) * 4 AS PI`

### CBRT

`CBRT( number )`

返回 DOUBLE PRECISION。

示例 `SELECT CBRT(commission) FROM sales WHERE salesid=10000`

### CEILING (or CEIL)

`{ CEIL | CEILING}( number )`

示例 `SELECT CEILING(commission) FROM sales WHERE salesid=10000`

### COS

`COS( double_precision )`

返回 DOUBLE PRECISION。

示例 `SELECT COS(0)`

### COT

`COT( number )`

返回 DOUBLE PRECISION。

示例 `SELECT COT(1)`

### DEGREES

`DEGREES( number )`

返回 DOUBLE PRECISION。

示例 `SELECT DEGREES(.5)`

### DEXP

`DEXP( number )`

返回 DOUBLE PRECISION。

示例 `SELECT (SELECT SUM(qtysold) FROM sales, date WHERE sales.dateid=date.dateid AND year=2008) * DEXP((7::FLOAT/100)*10) qty2010`

### DLOG10

`DLOG10( number )`

返回 DOUBLE PRECISION。

示例 `SELECT DLOG10(100)`

### EXP

`EXP( expression )`

返回 DOUBLE PRECISION。

示例 `SELECT (SELECT SUM(qtysold) FROM sales, date WHERE sales.dateid=date.dateid AND year=2008) * EXP((7::FLOAT/100)*10) qty2018`

### FLOOR

`FLOOR( number )`

示例 `SELECT FLOOR(commission) FROM sales WHERE salesid=10000`

### LN

`LN( expression )`

示例 `SELECT LN(2.718281828)`

### LOG

`LOG([ base , ] argument )`

返回 DOUBLE PRECISION。

示例 `SELECT LOG(2, 100)`

### MOD

`MOD( number1 , number2 )`

示例 `SELECT MOD(10, 4)`

### PI

`PI()`

返回 DOUBLE PRECISION。

示例 `SELECT PI()`

### POWER

`{ POW | POWER}( expression1 , expression2 )`

返回 DOUBLE PRECISION。

### RADIANS

`RADIANS( number )`

返回 DOUBLE PRECISION。

示例 `SELECT RADIANS(180)`

### RANDOM

`RANDOM()`

返回 DOUBLE PRECISION。

示例 `SELECT CAST(RANDOM() * 100 AS INT)`

### ROUND

`ROUND( number [ , integer ] )`

示例 `SELECT commission, ROUND(commission) FROM sales WHERE salesid=10000`

### SIGN

`SIGN( number )`

示例 `SELECT SIGN(d) AS d, SIGN(n) AS n FROM t1`

### SIN

`SIN( number )`

返回 DOUBLE PRECISION。

示例 `SELECT SIN(-PI())`

### SQRT

`SQRT( expression )`

返回 DOUBLE PRECISION。

示例 `SELECT SQRT(16)`

### TAN

`TAN( number )`

返回 DOUBLE PRECISION。

示例 `SELECT TAN(0)`

### TRUNC

`TRUNC( number [ , integer ])`

示例 `SELECT commission, TRUNC(commission) FROM sales WHERE salesid=784`

# math · ABS 至 TRUNCATE/TRUNC

> 在 Elasticsearch SQL 8.17 查 math 的参数、写法或返回结果时读。

### ABS

`ABS(numeric_exp)`

返回 numeric。

示例 `SELECT ABS(-123.5), ABS(55)`

### ACOS

`ACOS(numeric_exp)`

返回 double numeric value。

示例 `SELECT ACOS(COS(PI())), PI()`

### ASIN

`ASIN(numeric_exp)`

返回 double numeric value。

示例 `SELECT ROUND(DEGREES(ASIN(0.7071067811865475))) AS "ASIN(0.707)", ROUND(SIN(RADIANS(45)), 3) AS "SIN(45)"`

### ATAN

`ATAN(numeric_exp)`

返回 double numeric value。

示例 `SELECT DEGREES(ATAN(TAN(RADIANS(90))))`

### ATAN2

`ATAN2( ordinate, abscisa)`

返回 double numeric value。

示例 `SELECT ATAN2(5 * SIN(RADIANS(45)), 5 * COS(RADIANS(45))) AS "ATAN2(5*SIN(45), 5*COS(45))", RADIANS(45)`

### CBRT

`CBRT(numeric_exp)`

返回 double numeric value。

示例 `SELECT CBRT(-125.5)`

### CEIL/CEILING

同一函数的登记名称为 `CEIL`、`CEILING`。

`CEIL(numeric_exp)`

返回 integer or long numeric value。

示例 `SELECT CEIL(125.01), CEILING(-125.99)`

### COS

`COS(numeric_exp)`

返回 double numeric value。

示例 `SELECT COS(RADIANS(180)), POWER(SIN(RADIANS(54)), 2) + POWER(COS(RADIANS(54)), 2) AS pythagorean_identity`

### COSH

`COSH(numeric_exp)`

返回 double numeric value。

示例 `SELECT COSH(5), (POWER(E(), 5) + POWER(E(), -5)) / 2 AS "(e^5 + e^-5)/2"`

### COT

`COT(numeric_exp)`

返回 double numeric value。

示例 `SELECT COT(RADIANS(30)) AS "COT(30)", COS(RADIANS(30)) / SIN(RADIANS(30)) AS "COS(30)/SIN(30)"`

### DEGREES

`DEGREES(numeric_exp)`

返回 double numeric value。

示例 `SELECT DEGREES(PI() * 2), DEGREES(PI())`

### E

`E()`

返回 2.718281828459045。

示例 `SELECT E(), CEIL(E())`

### EXP

`EXP(numeric_exp)`

返回 double numeric value。

示例 `SELECT EXP(1), E(), EXP(2), E() * E()`

### EXPM1

`EXPM1(numeric_exp)`

返回 double numeric value。

示例 `SELECT E(), EXP(2), EXPM1(2)`

### FLOOR

`FLOOR(numeric_exp)`

返回 integer or long numeric value。

示例 `SELECT FLOOR(125.01), FLOOR(-125.99)`

### LOG

`LOG(numeric_exp)`

返回 double numeric value。

示例 `SELECT EXP(3), LOG(20.085536923187668)`

### LOG10

`LOG10(numeric_exp)`

返回 double numeric value。

示例 `SELECT LOG10(5), LOG(5)/LOG(10)`

### PI

`PI()`

返回 3.141592653589793。

示例 `SELECT PI()`

### POWER

`POWER( numeric_exp, integer_exp)`

返回 double numeric value。

示例 `SELECT POWER(3, 2), POWER(3, 3)`

### RADIANS

`RADIANS(numeric_exp)`

返回 double numeric value。

示例 `SELECT RADIANS(90), PI()/2`

### RANDOM/RAND

同一函数的登记名称为 `RANDOM`、`RAND`。

`RANDOM(seed)`

返回 double numeric value。

示例 `SELECT RANDOM(123)`

### ROUND

`ROUND( numeric_exp [, integer_exp])`

返回 numeric。

示例 `SELECT ROUND(-345.153, 1) AS rounded`

### SIGN/SIGNUM

同一函数的登记名称为 `SIGN`、`SIGNUM`。

`SIGN(numeric_exp)`

返回 [-1, 0, 1]。

示例 `SELECT SIGN(-123), SIGN(0), SIGN(415)`

### SIN

`SIN(numeric_exp)`

返回 double numeric value。

示例 `SELECT SIN(RADIANS(90)), POWER(SIN(RADIANS(67)), 2) + POWER(COS(RADIANS(67)), 2) AS pythagorean_identity`

### SINH

`SINH(numeric_exp)`

返回 double numeric value。

示例 `SELECT SINH(5), (POWER(E(), 5) - POWER(E(), -5)) / 2 AS "(e^5 - e^-5)/2"`

### SQRT

`SQRT(numeric_exp)`

返回 double numeric value。

示例 `SELECT SQRT(EXP(2)), E(), SQRT(25)`

### TAN

`TAN(numeric_exp)`

返回 double numeric value。

示例 `SELECT TAN(RADIANS(66)) AS "TAN(66)", SIN(RADIANS(66))/COS(RADIANS(66)) AS "SIN(66)/COS(66)=TAN(66)"`

### TRUNCATE/TRUNC

同一函数的登记名称为 `TRUNCATE`、`TRUNC`。

`TRUNCATE( numeric_exp [, integer_exp])`

返回 numeric。

示例 `SELECT TRUNC(-345.153, 1) AS trimmed`

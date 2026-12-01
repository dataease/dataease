# Functions and Modifiers for Use with GROUP BY · AVG 至 VAR_SAMP

> 在 MariaDB 13.0.2 查 Functions and Modifiers for Use with GROUP BY 的参数、写法或返回结果时读。

### AVG

`AVG([DISTINCT] expr)`

该示例返回 `22.5000`。

示例 `SELECT AVG(sales_value) FROM sales`

### BIT_AND

`BIT_AND(expr) [over_clause]`

示例 `SELECT BIT_AND(x), BIT_OR(x), BIT_XOR(x) FROM vals`

### BIT_OR

`BIT_OR(expr) [over_clause]`

示例 `SELECT BIT_AND(x), BIT_OR(x), BIT_XOR(x) FROM vals`

### BIT_XOR

`BIT_XOR(expr) [over_clause]`

示例 `SELECT BIT_AND(x), BIT_OR(x), BIT_XOR(x) FROM vals`

### COUNT

`COUNT(expr)`

该示例返回 `8`。

示例 `SELECT COUNT(*) FROM student`

### COUNT DISTINCT

`COUNT(DISTINCT expr,[expr...])`

该示例返回 `8`。

示例 `SELECT COUNT(*) FROM student`

### GROUP_CONCAT

`GROUP_CONCAT(expr)`

### MAX

`MAX([DISTINCT] expr)`

示例 `SELECT name, MAX(score) FROM student GROUP BY name`

### MIN

`MIN([DISTINCT] expr)`

示例 `SELECT name, MIN(score) FROM student GROUP BY name`

### STD

`STD(expr)`

示例 `SELECT category, STDDEV_POP(x), STDDEV_SAMP(x), VAR_POP(x) FROM stats GROUP BY category`

### STDDEV

`STDDEV(expr)`

示例 `SELECT category, STDDEV_POP(x), STDDEV_SAMP(x), VAR_POP(x) FROM stats GROUP BY category`

### STDDEV_POP

`STDDEV_POP(expr)`

示例 `SELECT category, STDDEV_POP(x), STDDEV_SAMP(x), VAR_POP(x) FROM stats GROUP BY category`

### STDDEV_SAMP

`STDDEV_SAMP(expr)`

### SUM

`SUM([DISTINCT] expr)`

该示例返回 `90`。

示例 `SELECT SUM(sales_value) FROM sales`

### Stored Aggregate Functions

`Stored Aggregate Functions`

示例 `SELECT * FROM marks`

### VARIANCE

`VARIANCE(expr)`

该示例返回 `1.0000`。

示例 `SELECT VARIANCE(i) FROM v`

### VAR_POP

`VAR_POP(expr)`

该示例返回 `1.0000`。

示例 `SELECT VAR_POP(i) FROM v`

### VAR_SAMP

`VAR_SAMP(expr)`

示例 `SELECT category, STDDEV_POP(x), STDDEV_SAMP(x), VAR_POP(x) FROM stats GROUP BY category`

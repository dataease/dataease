# aggs · AVG 至 VAR_SAMP

> 在 Elasticsearch SQL 8.17 查 aggs 的参数、写法或返回结果时读。

### AVG

`AVG(numeric_field)`

返回 double numeric value。

示例 `SELECT AVG(salary) AS avg FROM emp`

### COUNT

`COUNT(expression)`

返回 numeric value。

示例 `SELECT COUNT(*) AS count FROM emp`

### COUNT(ALL)

`COUNT(ALL field_name)`

返回 numeric value。

示例 `SELECT COUNT(ALL last_name) AS count_all, COUNT(DISTINCT last_name) count_distinct FROM emp`

### COUNT(DISTINCT)

`COUNT(DISTINCT field_name)`

返回 numeric value. If this field contains only null values, the function。

示例 `SELECT COUNT(DISTINCT hire_date) unique_hires, COUNT(hire_date) AS hires FROM emp`

### FIRST/FIRST_VALUE

同一函数的登记名称为 `FIRST`、`FIRST_VALUE`。

`FIRST( field_name [, ordering_field_name])`

返回 same type as the input。

示例 `SELECT FIRST(first_name) FROM emp`

### KURTOSIS

`KURTOSIS(field_name)`

返回 double numeric value。

示例 `SELECT MIN(salary) AS min, MAX(salary) AS max, KURTOSIS(salary) AS k FROM emp`

### LAST/LAST_VALUE

同一函数的登记名称为 `LAST`、`LAST_VALUE`。

`LAST( field_name [, ordering_field_name])`

返回 same type as the input。

示例 `SELECT LAST(first_name) FROM emp`

### MAD

`MAD(field_name)`

返回 double numeric value。

示例 `SELECT MIN(salary) AS min, MAX(salary) AS max, AVG(salary) AS avg, MAD(salary) AS mad FROM emp`

### MAX

`MAX(field_name)`

返回 same type as the input。

示例 `SELECT MAX(salary) AS max FROM emp`

### MIN

`MIN(field_name)`

返回 same type as the input。

示例 `SELECT MIN(salary) AS min FROM emp`

### PERCENTILE

`PERCENTILE( field_name, percentile[, method[, method_parameter]])`

返回 double numeric value。

示例 `SELECT languages, PERCENTILE(salary, 95) AS "95th" FROM emp`

### PERCENTILE_RANK

`PERCENTILE_RANK( field_name, value[, method[, method_parameter]])`

返回 double numeric value。

示例 `SELECT languages, PERCENTILE_RANK(salary, 65000) AS rank FROM emp GROUP BY languages`

### SKEWNESS

`SKEWNESS(field_name)`

返回 double numeric value。

示例 `SELECT MIN(salary) AS min, MAX(salary) AS max, SKEWNESS(salary) AS s FROM emp`

### STDDEV_POP

`STDDEV_POP(field_name)`

返回 double numeric value。

示例 `SELECT MIN(salary) AS min, MAX(salary) AS max, STDDEV_POP(salary) AS stddev FROM emp`

### STDDEV_SAMP

`STDDEV_SAMP(field_name)`

返回 double numeric value。

示例 `SELECT MIN(salary) AS min, MAX(salary) AS max, STDDEV_SAMP(salary) AS stddev FROM emp`

### SUM

`SUM(field_name)`

返回 bigint for integer input, double for floating points。

示例 `SELECT SUM(salary) AS sum FROM emp`

### SUM_OF_SQUARES

`SUM_OF_SQUARES(field_name)`

返回 double numeric value。

示例 `SELECT MIN(salary) AS min, MAX(salary) AS max, SUM_OF_SQUARES(salary) AS sumsq`

### VAR_POP

`VAR_POP(field_name)`

返回 double numeric value。

示例 `SELECT MIN(salary) AS min, MAX(salary) AS max, VAR_POP(salary) AS varpop FROM emp`

### VAR_SAMP

`VAR_SAMP(field_name)`

返回 double numeric value。

示例 `SELECT MIN(salary) AS min, MAX(salary) AS max, VAR_SAMP(salary) AS varsamp FROM emp`

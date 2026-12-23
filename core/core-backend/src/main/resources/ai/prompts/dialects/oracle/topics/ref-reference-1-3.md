# 聚合函数 · STDDEV_SAMP 至 XMLAGG

> 在 Oracle Database 19c 查 聚合函数 的参数、写法或返回结果时读。

### STDDEV_SAMP

`STDDEV_SAMP(expr) [ OVER (analytic_clause) ]`

示例 `SELECT department_id, last_name, hire_date, salary, STDDEV_SAMP(salary) OVER (PARTITION BY department_id ORDER BY hire_date ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS cum_sdev FROM employees ORDER BY department_id, last_name, hire_date, salary, cum_sdev`

### SUM

`SUM([ DISTINCT | ALL ] expr) [ OVER (analytic_clause) ]`

示例 `SELECT SUM(salary) "Total" FROM employees`

### SYS_OP_ZONE_ID

`SYS_OP_ZONE_ID( [ [ schema. ] table. | t_alias. ] rowid [, scale ] )`

返回 NUMBER。

示例 `SELECT SYS_OP_ZONE_ID(rowid), MIN(time_id), MAX(time_id) FROM sales GROUP BY SYS_OP_ZONE_ID(rowid)`

### SYS_XMLAGG

`SYS_XMLAGG(expr [, fmt ])`

示例 `SELECT SYS_XMLAGG(SYS_XMLGEN(last_name)) XMLAGG FROM employees WHERE last_name LIKE 'R%' ORDER BY xmlagg`

### TO_APPROX_COUNT_DISTINCT

`TO_APPROX_COUNT_DISTINCT(detail)`

### TO_APPROX_PERCENTILE

`TO_APPROX_PERCENTILE(detail, expr, 'datatype' [, { 'DESC' | 'ASC' | 'ERROR_RATE' | 'CONFIDENCE' } ])`

从近似分位数状态求结果，类型由指定的原始数据类型和返回选项决定。

### VARIANCE

`VARIANCE([ DISTINCT | ALL ] expr) [ OVER (analytic_clause) ]`

示例 `SELECT VARIANCE(salary) "Variance" FROM employees`

### VAR_POP

`VAR_POP(expr) [ OVER (analytic_clause) ]`

示例 `SELECT VAR_POP(salary) FROM employees`

### VAR_SAMP

`VAR_SAMP(expr) [ OVER (analytic_clause) ]`

示例 `SELECT VAR_SAMP(salary) FROM employees`

### XMLAGG

`XMLAGG(XMLType_instance [ order_by_clause ])`

示例 `SELECT XMLELEMENT("Department", XMLAGG(XMLELEMENT("Employee", e.job_id||' '||e.last_name) ORDER BY last_name)) as "Dept_list" FROM employees e WHERE e.department_id = 30`

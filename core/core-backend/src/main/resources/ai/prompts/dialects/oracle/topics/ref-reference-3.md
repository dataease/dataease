# 分析函数 · PREDICTION_SET 至 ROW_NUMBER

> 在 Oracle Database 19c 查 分析函数 的参数、写法或返回结果时读。

### PREDICTION_SET

`PREDICTION_SET ( [ schema . ] model [ , bestN [ , cutoff ] ] [ cost_matrix_clause ] mining_attribute_clause )`

`PREDICTION_SET ( ( OF ANOMALY | FOR "expr" ) [ , bestN [ , cutoff ] ] [ cost_matrix_clause ] mining_attribute_clause ) OVER ( mining_analytic_clause )`

`COST { MODEL [AUTO] | ( class_value [, class_value]... ) VALUES ( ( cost_value [, cost_value]...) [ , (cost_value [, cost_value]... ) ]... ) }`

`USING { * | { [ schema . ] table . * | expr [ [ AS ]alias ] } [, { [ schema . ] table . * | expr [ [ AS ] alias ] } ]... }`

`[ query_partition_clause ] [ order_by_clause ]`

示例 `SELECT T.cust_id, S.prediction, S.probability, S.cost FROM (SELECT cust_id, PREDICTION_SET(dt_sh_clas_sample COST MODEL USING *) pset FROM mining_data_apply_v WHERE cust_id < 100006) T, TABLE(T.pset) S ORDER BY cust_id, S.prediction`

### RATIO_TO_REPORT

`RATIO_TO_REPORT(expr) OVER ([ query_partition_clause ])`

示例 `SELECT last_name, salary, RATIO_TO_REPORT(salary) OVER () AS rr FROM employees WHERE job_id = 'PU_CLERK' ORDER BY last_name, salary, rr`

### ROW_NUMBER

`ROW_NUMBER( ) OVER ([ query_partition_clause ] order_by_clause)`

示例 `SELECT department_id, first_name, last_name, salary FROM ( SELECT department_id, first_name, last_name, salary, ROW_NUMBER() OVER (PARTITION BY department_id ORDER BY salary desc) rn FROM employees ) WHERE rn <= 3 ORDER BY department_id, salary DESC, last_name`

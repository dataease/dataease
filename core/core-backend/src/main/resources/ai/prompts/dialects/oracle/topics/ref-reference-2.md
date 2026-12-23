# 分析函数 · LAG 至 PREDICTION_PROBABILITY

> 在 Oracle Database 19c 查 分析函数 的参数、写法或返回结果时读。

### LAG

`LAG { ( value_expr [, offset [, default]]) [ { RESPECT | IGNORE } NULLS ] | ( value_expr [ { RESPECT | IGNORE } NULLS ] [, offset [, default]] ) } OVER ([ query_partition_clause ] order_by_clause)`

示例 `SELECT hire_date, last_name, salary, LAG(salary, 1, 0) OVER (ORDER BY hire_date) AS prev_sal FROM employees WHERE job_id = 'PU_CLERK' ORDER BY hire_date`

### LAST_VALUE

`LAST_VALUE { (expr) [ { RESPECT | IGNORE } NULLS ] | (expr [ { RESPECT | IGNORE } NULLS ]) OVER (analytic_clause)`

示例 `SELECT employee_id, last_name, salary, hire_date, LAST_VALUE(hire_date) OVER (ORDER BY salary DESC ROWS BETWEEN UNBOUNDED PRECEDING AND UNBOUNDED FOLLOWING) AS lv FROM (SELECT * FROM employees WHERE department_id = 90 ORDER BY hire_date)`

### LEAD

`LEAD { ( value_expr [, offset [, default]] ) [ { RESPECT | IGNORE } NULLS ] | ( value_expr [ { RESPECT | IGNORE } NULLS ] [, offset [, default]] ) } OVER ([ query_partition_clause ] order_by_clause)`

示例 `SELECT hire_date, last_name, LEAD(hire_date, 1) OVER (ORDER BY hire_date) AS "NextHired" FROM employees WHERE department_id = 30 ORDER BY hire_date`

### NTH_VALUE

`NTH_VALUE (measure_expr, n) [ FROM { FIRST | LAST } ][ { RESPECT | IGNORE } NULLS ] OVER (analytic_clause)`

示例 `SELECT prod_id, channel_id, MIN(amount_sold), NTH_VALUE(MIN(amount_sold), 2) OVER (PARTITION BY prod_id ORDER BY channel_id ROWS BETWEEN UNBOUNDED PRECEDING AND UNBOUNDED FOLLOWING) nv FROM sales WHERE prod_id BETWEEN 13 and 16 GROUP BY prod_id, channel_id`

### NTILE

`NTILE(expr) OVER ([ query_partition_clause ] order_by_clause)`

返回 NUMBER。

示例 `SELECT last_name, salary, NTILE(4) OVER (ORDER BY salary DESC) AS quartile FROM employees WHERE department_id = 100 ORDER BY last_name, salary, quartile`

### NUMTODSINTERVAL

`NUMTODSINTERVAL(n, 'interval_unit')`

示例 `SELECT manager_id, last_name, hire_date, COUNT(*) OVER (PARTITION BY manager_id ORDER BY hire_date RANGE NUMTODSINTERVAL(100, 'day') PRECEDING) AS t_count FROM employees ORDER BY last_name, hire_date`

### NUMTOYMINTERVAL

`NUMTOYMINTERVAL(n, 'interval_unit')`

示例 `SELECT last_name, hire_date, salary, SUM(salary) OVER (ORDER BY hire_date RANGE NUMTOYMINTERVAL(1,'year') PRECEDING) AS t_sal FROM employees ORDER BY last_name, hire_date`

### PREDICTION

`PREDICTION ( [ grouping_hint ] [ schema . ] model [ cost_matrix_clause ] mining_attribute_clause )`

`PREDICTION ( ( OF ANOMALY | FOR expr ) [ cost_matrix_clause ] mining_attribute_clause ) OVER ( mining_analytic_clause )`

`COST { MODEL [AUTO] | ( class_value [, class_value]... ) VALUES ( ( cost_value [, cost_value]...) [ , (cost_value [, cost_value]... ) ]... ) }`

`USING { * | { [ schema . ] table . * | expr [ [ AS ]alias ] } [, { [ schema . ] table . * | expr [ [ AS ] alias ] } ]... }`

`[ query_partition_clause ] [ order_by_clause ]`

示例 `SELECT cust_gender, COUNT(*) AS cnt, ROUND(AVG(age)) AS avg_age FROM mining_data_apply_v WHERE PREDICTION(dt_sh_clas_sample COST MODEL USING cust_marital_status, education, household_size) = 1 GROUP BY cust_gender ORDER BY cust_gender`

### PREDICTION_COST

`PREDICTION_COST ( [ schema . ] model [ , class ] cost_matrix_clause mining_attribute_clause )`

`PREDICTION_COST ( ( OF ANOMALY | FOR expr ) [ , class ] cost_matrix_clause mining_attribute_clause ) OVER (mining_analytic_clause)`

`COST { MODEL [AUTO] | ( class_value [, class_value]... ) VALUES ( ( cost_value [, cost_value]...) [ , (cost_value [, cost_value]... ) ]... ) }`

`USING { * | { [ schema . ] table . * | expr [ [ AS ]alias ] } [, { [ schema . ] table . * | expr [ [ AS ] alias ] } ]... }`

`[ query_partition_clause ] [ order_by_clause ]`

示例 `SELECT cust_id FROM (SELECT cust_id,rank() OVER (ORDER BY PREDICTION_COST(DT_SH_Clas_sample, 1 COST MODEL USING *) ASC, cust_id) rnk FROM mining_data_apply_v WHERE country_name = 'Italy') WHERE rnk <= 10 ORDER BY rnk`

### PREDICTION_DETAILS

`PREDICTION_DETAILS ( [ schema . ] model [ , class_value [ , topN ] ] [ DESC | ASC | ABS ] mining_attribute_clause )`

`PREDICTION_DETAILS ( ( OF ANOMALY | FOR expr ) [ , class_value [ , topN ] ] [ DESC | ASC | ABS ] mining_attribute_clause ) OVER ( mining_analytic_clause )`

`USING { * | { [ schema . ] table . * | expr [ [ AS ]alias ] } [, { [ schema . ] table . * | expr [ [ AS ] alias ] } ]... }`

`[ query_partition_clause ] [ order_by_clause ]`

示例 `SELECT PREDICTION_DETAILS(svmr_sh_regr_sample, null, 3 USING *) prediction_details FROM mining_data_apply_v WHERE cust_id = 100001`

### PREDICTION_PROBABILITY

`PREDICTION_PROBABILITY ( [ schema . ] model [ , class ] mining_attribute_clause )`

`PREDICTION_PROBABILITY ( ( OF ANOMALY | FOR expr ) [ , class ] mining_attribute_clause ) OVER (mining_analytic_clause )`

`USING { * | { [ schema . ] table . * | expr [ [ AS ]alias ] } [, { [ schema . ] table . * | expr [ [ AS ] alias ] } ]... }`

`[ query_partition_clause ] [ order_by_clause ]`

示例 `SELECT cust_id FROM ( SELECT cust_id FROM mining_data_apply_v WHERE country_name = 'Italy' ORDER BY PREDICTION_PROBABILITY(DT_SH_Clas_sample, 1 USING *) DESC, cust_id) WHERE rownum < 11`

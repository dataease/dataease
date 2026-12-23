# 聚合函数 · APPROX_COUNT 至 GROUP_ID

> 在 Oracle Database 19c 查 聚合函数 的参数、写法或返回结果时读。

### APPROX_COUNT

`APPROX_COUNT ( ( * | expr ) [ , 'MAX_ERROR' ] )`

示例 `SELECT department_id, job_id, APPROX_COUNT(*) FROM employees GROUP BY department_id, job_id HAVING APPROX_RANK ( PARTITION BY department_id ORDER BY APPROX_COUNT(*) DESC ) <= 10`

### APPROX_COUNT_DISTINCT

`APPROX_COUNT_DISTINCT(expr)`

返回 NUMBER。

示例 `SELECT APPROX_COUNT_DISTINCT(manager_id) AS "Active Managers" FROM employees`

### APPROX_COUNT_DISTINCT_AGG

`APPROX_COUNT_DISTINCT_AGG( detail )`

返回可继续聚合的 BLOB 中间状态；读取最终值时使用对应的 TO_APPROX 函数。

### APPROX_COUNT_DISTINCT_DETAIL

`APPROX_COUNT_DISTINCT_DETAIL( expr )`

返回可继续聚合的 BLOB 中间状态；读取最终值时使用对应的 TO_APPROX 函数。

示例 `SELECT t.calendar_year year, t.calendar_month_number month, t.day_number_in_month day, APPROX_COUNT_DISTINCT_DETAIL(s.prod_id) daily_detail FROM times t, sales s WHERE t.time_id = s.time_id GROUP BY t.calendar_year, t.calendar_month_number, t.day_number_in_month`

### APPROX_MEDIAN

`APPROX_MEDIAN( expr [ DETERMINISTIC ] [, { 'ERROR_RATE' | 'CONFIDENCE' } ] )`

结果类型取决于输入和 DETERMINISTIC 选项；选择误差或置信度时返回统计量。

示例 `SELECT department_id "Department", APPROX_MEDIAN(salary DETERMINISTIC) "Median Salary" FROM employees GROUP BY department_id ORDER BY department_id`

### APPROX_PERCENTILE

`APPROX_PERCENTILE( expr [ DETERMINISTIC ] [, { 'ERROR_RATE' | 'CONFIDENCE' } ] ) WITHIN GROUP ( ORDER BY expr [ DESC | ASC ] )`

结果类型取决于输入和 DETERMINISTIC 选项；选择误差或置信度时返回统计量。

### APPROX_PERCENTILE_AGG

`APPROX_PERCENTILE_AGG(expr)`

返回可继续聚合的 BLOB 中间状态；读取最终值时使用对应的 TO_APPROX 函数。

### APPROX_PERCENTILE_DETAIL

`APPROX_PERCENTILE_DETAIL( expr [ DETERMINISTIC ] )`

返回可继续聚合的 BLOB 中间状态；读取最终值时使用对应的 TO_APPROX 函数。

示例 `SELECT c.country_id country, c.cust_state_province state, c.cust_city city, APPROX_PERCENTILE_DETAIL(s.amount_sold) city_detail FROM customers c, sales s WHERE c.cust_id = s.cust_id GROUP BY c.country_id, c.cust_state_province, c.cust_city`

### APPROX_RANK

`APPROX_RANK ( expr [ PARTITION BY partition_by_clause ] [ ORDER BY order_by_clause DESC] )`

示例 `SELECT job_id, APPROX_SUM(sal), APPROX_RANK(PARTITION BY department_id ORDER BY APPROX_SUM(salary) DESC) FROM employees GROUP BY department_id, job_id HAVING APPROX_RANK( PARTITION BY department_id ORDER BY APPROX_SUM (salary) DESC) <= 10`

### APPROX_SUM

`APPROX_SUM ( ( * | expr )[ , 'MAX_ERROR' ] )`

示例 `SELECT department_id, job_id, APPROX_SUM(salary) FROM employees GROUP BY department_id, job_id HAVING APPROX_RANK ( PARTITION BY department_id ORDER BY APPROX_SUM(salary) DESC ) <= 10`

### AVG

`AVG([ DISTINCT | ALL ] expr) [ OVER(analytic_clause) ]`

示例 `SELECT AVG(salary) "Average" FROM employees`

### COLLECT

`COLLECT( [ DISTINCT | UNIQUE ] column [ ORDER BY expr ] )`

示例 `SELECT CAST(COLLECT(phone_numbers) AS phone_book_t) "Income Level L Phone Book" FROM customers WHERE income_level = 'L: 300,000 and above'`

### CORR

`CORR(expr1, expr2) [ OVER (analytic_clause) ]`

按成对非空数值计算相关系数或协方差。多个数值类型按数值优先级转换。

示例 `SELECT weight_class, CORR(list_price, min_price) "Correlation" FROM product_information GROUP BY weight_class ORDER BY weight_class, "Correlation"`

### COUNT

`COUNT({ * | [ DISTINCT | ALL ] expr }) [ OVER (analytic_clause) ]`

返回 NUMBER。

示例 `SELECT COUNT(*) "Total" FROM employees`

### COVAR_POP

`COVAR_POP(expr1, expr2) [ OVER (analytic_clause) ]`

按成对非空数值计算相关系数或协方差。多个数值类型按数值优先级转换。

示例 `SELECT job_id, COVAR_POP(SYSDATE-hire_date, salary) AS covar_pop, COVAR_SAMP(SYSDATE-hire_date, salary) AS covar_samp FROM employees WHERE department_id in (50, 80) GROUP BY job_id ORDER BY job_id, covar_pop, covar_samp`

### COVAR_SAMP

`COVAR_SAMP(expr1, expr2) [ OVER (analytic_clause) ]`

按成对非空数值计算相关系数或协方差。多个数值类型按数值优先级转换。

### CUME_DIST

`CUME_DIST(expr[,expr ]...) WITHIN GROUP (ORDER BY expr [ DESC | ASC ] [ NULLS { FIRST | LAST } ] [, expr [ DESC | ASC ] [ NULLS { FIRST | LAST } ] ]... )`

`CUME_DIST() OVER ([ query_partition_clause ] order_by_clause)`

返回 NUMBER。

示例 `SELECT CUME_DIST(15500, .05) WITHIN GROUP (ORDER BY salary, commission_pct) "Cume-Dist of 15500" FROM employees`

### DENSE_RANK

`DENSE_RANK(expr [, expr ]...) WITHIN GROUP (ORDER BY expr [ DESC | ASC ] [ NULLS { FIRST | LAST } ] [,expr [ DESC | ASC ] [ NULLS { FIRST | LAST } ] ]... )`

`DENSE_RANK( ) OVER([ query_partition_clause ] order_by_clause)`

返回 NUMBER。

示例 `SELECT DENSE_RANK(15500, .05) WITHIN GROUP (ORDER BY salary DESC, commission_pct) "Dense Rank" FROM employees`

### FIRST

`aggregate_function KEEP ( DENSE_RANK FIRST ORDER BY expr [ DESC | ASC ] [ NULLS { FIRST | LAST } ] [, expr [ DESC | ASC ] [ NULLS { FIRST | LAST } ] ]... ) [ OVER ( [query_partition_clause] ) ]`

示例 `SELECT department_id, MIN(salary) KEEP (DENSE_RANK FIRST ORDER BY commission_pct) "Worst", MAX(salary) KEEP (DENSE_RANK LAST ORDER BY commission_pct) "Best" FROM employees GROUP BY department_id ORDER BY department_id`

### GROUPING

`GROUPING(expr)`

### GROUPING_ID

`GROUPING_ID(expr [, expr ]...)`

返回 NUMBER。

示例 `SELECT channel_id, promo_id, sum(amount_sold) s_sales, GROUPING(channel_id) gc, GROUPING(promo_id) gp, GROUPING_ID(channel_id, promo_id) gcp, GROUPING_ID(promo_id, channel_id) gpc FROM sales WHERE promo_id > 496 GROUP BY CUBE(channel_id, promo_id) ORDER BY channel_id, promo_id, s_sales, gc`

### GROUP_ID

`GROUP_ID( )`

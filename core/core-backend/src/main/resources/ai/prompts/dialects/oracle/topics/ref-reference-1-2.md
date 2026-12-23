# 聚合函数 · JSON_ARRAYAGG 至 STDDEV_POP

> 在 Oracle Database 19c 查 聚合函数 的参数、写法或返回结果时读。

### JSON_ARRAYAGG

`JSON_ARRAYAGG ( expr [ FORMAT JSON ] [ order_by_clause ] [ JSON_on_null_clause ] [ JSON_agg_returning_clause ] [ STRICT ] )`

`{ NULL | ABSENT } ON NULL`

`RETURNING { VARCHAR2 [ ( size [BYTE | CHAR] ) ] | CLOB | BLOB }`

示例 `SELECT JSON_ARRAYAGG(id ORDER BY id RETURNING VARCHAR2(100)) ID_NUMBERS FROM id_table`

### JSON_OBJECTAGG

`JSON_OBJECTAGG ( [ KEY ] key_expr VALUE val_expr [ JSON_on_null_clause ] [ JSON_agg_returning_clause ] [ STRICT ] [ WITH UNIQUE KEYS ] )`

`{ NULL | ABSENT } ON NULL`

`RETURNING { VARCHAR2 [ ( size [BYTE | CHAR] ) ] | CLOB | BLOB }`

示例 `SELECT JSON_OBJECTAGG(KEY department_name VALUE department_id) "Department Numbers" FROM departments WHERE department_id <= 30`

### LAST

`aggregate_function KEEP (DENSE_RANK LAST ORDER BY expr [ DESC | ASC ] [ NULLS { FIRST | LAST } ] [, expr [ DESC | ASC ] [ NULLS { FIRST | LAST } ] ]... ) [ OVER ( [query_partition_clause] ) ]`

### LISTAGG

`LISTAGG( [ ALL | DISTINCT ] measure_expr [, ' delimiter ' ] [ listagg_overflow_clause ] ) [ WITHIN GROUP ( order_by_clause ) ] [ OVER ( [ query_partition_clause ] ) ]`

`{ ON OVERFLOW ERROR } | { ON OVERFLOW TRUNCATE [ 'truncation-indicator' ] [ { WITH | WITHOUT } COUNT ] }`

### MAX

`MAX([ DISTINCT | ALL ] expr) [ OVER (analytic_clause) ]`

示例 `SELECT MAX(salary) "Maximum" FROM employees`

### MEDIAN

`MEDIAN(expr) [ OVER ( [ query_partition_clause ] ) ]`

示例 `SELECT department_id, MEDIAN(salary) FROM employees GROUP BY department_id ORDER BY department_id`

### MIN

`MIN([ DISTINCT | ALL ] expr) [ OVER (analytic_clause) ]`

示例 `SELECT MIN(hire_date) "Earliest" FROM employees`

### PERCENTILE_CONT

`PERCENTILE_CONT(expr) WITHIN GROUP (ORDER BY expr [ DESC | ASC ]) [ OVER (query_partition_clause) ]`

示例 `SELECT department_id, PERCENTILE_CONT(0.5) WITHIN GROUP (ORDER BY salary DESC) "Median cont", PERCENTILE_DISC(0.5) WITHIN GROUP (ORDER BY salary DESC) "Median disc" FROM employees GROUP BY department_id ORDER BY department_id`

### PERCENTILE_DISC

`PERCENTILE_DISC(expr) WITHIN GROUP (ORDER BY expr [ DESC | ASC ]) [ OVER (query_partition_clause) ]`

### PERCENT_RANK

`PERCENT_RANK(expr [, expr ]...) WITHIN GROUP (ORDER BY expr [ DESC | ASC ] [NULLS { FIRST | LAST } ] [, expr [ DESC | ASC ] [NULLS { FIRST | LAST } ] ]... )`

`PERCENT_RANK( ) OVER ([ query_partition_clause ] order_by_clause)`

返回 NUMBER。

示例 `SELECT PERCENT_RANK(15000, .05) WITHIN GROUP (ORDER BY salary, commission_pct) "Percent-Rank" FROM employees`

### RANK

`RANK(expr [, expr ]...) WITHIN GROUP (ORDER BY expr [ DESC | ASC ] [ NULLS { FIRST | LAST } ] [, expr [ DESC | ASC ] [ NULLS { FIRST | LAST } ] ]... )`

`RANK( ) OVER ([ query_partition_clause ] order_by_clause)`

返回 NUMBER。

示例 `SELECT RANK(15500, .05) WITHIN GROUP (ORDER BY salary, commission_pct) "Rank" FROM employees`

### STATS_BINOMIAL_TEST

`STATS_BINOMIAL_TEST(expr1, expr2, p [, { 'TWO_SIDED_PROB' | 'EXACT_PROB' | 'ONE_SIDED_PROB_OR_MORE' | 'ONE_SIDED_PROB_OR_LESS' } ] )`

示例 `SELECT AVG(DECODE(cust_gender, 'M', 1, 0)) real_proportion, STATS_BINOMIAL_TEST (cust_gender, 'M', 0.68, 'EXACT_PROB') exact, STATS_BINOMIAL_TEST (cust_gender, 'M', 0.68, 'ONE_SIDED_PROB_OR_LESS') prob_or_less FROM sh.customers`

### STATS_CROSSTAB

`STATS_CROSSTAB(expr1, expr2 [, { 'CHISQ_OBS' | 'CHISQ_SIG' | 'CHISQ_DF' | 'PHI_COEFFICIENT' | 'CRAMERS_V' | 'CONT_COEFFICIENT' | 'COHENS_K' } ] )`

示例 `SELECT STATS_CROSSTAB (cust_gender, cust_income_level, 'CHISQ_OBS') chi_squared, STATS_CROSSTAB (cust_gender, cust_income_level, 'CHISQ_SIG') p_value, STATS_CROSSTAB (cust_gender, cust_income_level, 'PHI_COEFFICIENT') phi_coefficient FROM sh.customers`

### STATS_F_TEST

`STATS_F_TEST(expr1, expr2 [, { { 'STATISTIC' | 'DF_NUM' | 'DF_DEN' | 'ONE_SIDED_SIG' } , expr3 | 'TWO_SIDED_SIG' } ] )`

### STATS_KS_TEST

`STATS_KS_TEST(expr1, expr2 [, { 'STATISTIC' | 'SIG' } ] ) [ FILTER ( WHERE condition )]`

示例 `SELECT stats_ks_test(cust_gender, amount_sold, 'STATISTIC') ks_statistic, stats_ks_test(cust_gender, amount_sold) p_value FROM sh.customers c, sh.sales s WHERE c.cust_id = s.cust_id`

### STATS_MODE

`STATS_MODE(expr)`

示例 `SELECT department_id, STATS_MODE(salary) FROM employees GROUP BY department_id ORDER BY department_id, stats_mode(salary)`

### STATS_MW_TEST

`STATS_MW_TEST(expr1, expr2 [, { 'STATISTIC' | 'U_STATISTIC' | 'ONE_SIDED_SIG' , expr3 | 'TWO_SIDED_SIG' } ] )`

示例 `SELECT STATS_MW_TEST (cust_gender, amount_sold, 'STATISTIC') z_statistic, STATS_MW_TEST (cust_gender, amount_sold, 'ONE_SIDED_SIG', 'F') one_sided_p_value FROM sh.customers c, sh.sales s WHERE c.cust_id = s.cust_id`

### STATS_ONE_WAY_ANOVA

`STATS_ONE_WAY_ANOVA(expr1, expr2 [, { 'SUM_SQUARES_BETWEEN' | 'SUM_SQUARES_WITHIN' | 'DF_BETWEEN' | 'DF_WITHIN' | 'MEAN_SQUARES_BETWEEN' | 'MEAN_SQUARES_WITHIN' | 'F_RATIO' | 'SIG' } ] )`

示例 `SELECT cust_gender, STATS_ONE_WAY_ANOVA(cust_income_level, amount_sold, 'F_RATIO') f_ratio, STATS_ONE_WAY_ANOVA(cust_income_level, amount_sold, 'SIG') p_value FROM sh.customers c, sh.sales s WHERE c.cust_id = s.cust_id GROUP BY cust_gender ORDER BY cust_gender`

### STATS_WSR_TEST

`STATS_WSR_TEST(expr1, expr2 [, { 'STATISTIC' | 'ONE_SIDED_SIG' | 'TWO_SIDED_SIG' } ] )`

### STDDEV

`STDDEV([ DISTINCT | ALL ] expr) [ OVER (analytic_clause) ]`

示例 `SELECT STDDEV(salary) "Deviation" FROM employees`

### STDDEV_POP

`STDDEV_POP(expr) [ OVER (analytic_clause) ]`

示例 `SELECT STDDEV_POP(amount_sold) "Pop", STDDEV_SAMP(amount_sold) "Samp" FROM sales`

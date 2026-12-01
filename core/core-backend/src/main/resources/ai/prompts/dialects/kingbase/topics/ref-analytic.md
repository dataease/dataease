# 窗口与聚合 · ARRAY_AGG 至 VARIANCE

> 在 KingbaseES V8 查 窗口与聚合 的参数、写法或返回结果时读。

### ARRAY_AGG

`array_agg(expression)`

示例 `SELECT array_agg(array[i, nullif(i, 3), i+1]) FROM generate_series(1,4) g(i)`

### DENSE_RANK

`dense_rank()`

示例 `SELECT dense_rank(x) WITHIN GROUP (ORDER BY x) FROM (VALUES (1),(1),(2),(2),(3),(3)) v(x) GROUP BY (x) ORDER BY 1`

### LAG

`lag(value anyelement[, offset integer [,default anyelement ]])`

示例 `SELECT id, lag(id, 1, 0) FROM test`

### LEAD

`lead(value any, offset integer [, default any]) over ([PARTITION BY partition_expression] [ORDER BY sort_expression [ASC|DESC]])`

示例 `SELECT lead(ten) OVER (PARTITION BY four ORDER BY ten), ten, four FROM tenk1 WHERE unique2 < 10`

### LISTAGG

`listagg (measure_expr[,’delimiter’]) WITHIN GROUP (order_by_clause) [OVER query_partition_clause]`

示例 `SELECT *, listagg(user_name,',') within group (dr user_name) over (PARTITION BY phone_num) FROM account`

### NTILE

`ntile(num_buckets integer)`

示例 `SELECT ntile(3) OVER (ORDER BY ten, four), ten, four FROM tenk1 WHERE unique2 < 10`

### PERCENTILE_CONT

`percentile_cont({fraction | fractions}) WITHIN GROUP (ORDER BY expr [ DESC | ASC | USING operator ] ) [ FILTER ( WHERE filter_clause ) ] OVER ( [ query_partition_clause ] )`

`query_partition_clause: PARTITION BY expr [ , … ] 或PARTITION BY ( expr [ , … ] )`

### PERCENTILE_DISC

`percentile_disc({fraction | fractions}) WITHIN GROUP (ORDER BY expr [ DESC | ASC | USING operator ] ) [ FILTER ( WHERE filter_clause ) ] OVER ( [ query_partition_clause ] )`

`query_partition_clause: PARTITION BY expr [ , … ] 或PARTITION BY ( expr [ , … ] )`

### PERCENT_RANK

`PERCENT_RANK(expr [, expr ]...) WITHIN GROUP (ORDER BY expr [ DESC | ASC ] [NULLS { FIRST | LAST } ] [, expr [ DESC | ASC ] [NULLS { FIRST | LAST } ] ]... )`

`PERCENT_RANK( ) OVER ([ query_partition_clause ] order_by_clause)`

返回NUMBER。

示例 `SELECT PERCENT_RANK(15000, .05) WITHIN GROUP (ORDER BY salary, commission_pct) "Percent-Rank" FROM employees`

### RANK

`rank(args) WITHIN GROUP (ORDER BY sorted_args)`

`rank() OVER ([query_partition_clause] order_by_clause)`

返回NUMBER。

示例 `SELECT RANK(15500) WITHIN GROUP (ORDER BY salary DESC) "Rank of 15500" FROM employees`

### STDDEV

`STDDEV ([DISTINCT|ALL] expr) [over (analytic_clause)]`

示例 `SELECT STDDEV(salary) "Deviation" FROM employees`

### STDDEV_POP

`STDDEV_POP (expr) [over (analytic_clause)]`

示例 `SELECT STDDEV_POP(amount_sold) "Pop", STDDEV_SAMP(amount_sold) "Samp" FROM sales`

### STDDEV_SAMP

`STDDEV_SAMP (expr) [over (analytic_clause)]`

### STRING_AGG

`string_agg(expr1, delimiter)`

示例 `SELECT string_agg(a,',') FROM (VALUES('aaaa'),('bbbb'),('cccc')) g(a)`

### VARIANCE

`variance([DISTINCT | all] expr) [over (analytic_clause)]`

示例 `SELECT variance(c1) FROM (VALUES(1),(2),(3),(4),(5)) AS t(c1)`

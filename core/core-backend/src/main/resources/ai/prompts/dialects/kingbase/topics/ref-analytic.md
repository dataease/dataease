# 窗口与聚合 · ARRAY_AGG 至 VARIANCE

> 在 KingbaseES V8 查并列排名、上下行、分位数、按序拼接或样本标准差时读。

以下为原生 SQL。排名只用决定并列的业务键，取上下行另用唯一排序键。含 OVER、WITHIN GROUP 的表达式不能直接作为计算字段助手的公式。

### ARRAY_AGG

`array_agg(expression)`

示例 `SELECT array_agg(array[i, nullif(i, 3), i+1]) FROM generate_series(1,4) g(i)`

### DENSE_RANK

`dense_rank()`

逐行排名用 `DENSE_RANK() OVER (ORDER BY amount)`。
假设一个数值 15 加入现有组后会排第几，用 `DENSE_RANK(15) WITHIN GROUP (ORDER BY amount)`，每组只返回一行。

### LAG

`lag(value anyelement[, offset integer [,default anyelement ]])`

例如 `LAG(id, 1, 0) OVER (ORDER BY id)`。分区第一行没有前一行，返回 0。如果前一行存在但取值为 NULL，结果仍为 NULL。

### LEAD

`lead(value any, offset integer [, default any]) over ([PARTITION BY partition_expression] [ORDER BY sort_expression [ASC|DESC]])`

示例 `SELECT lead(ten) OVER (PARTITION BY four ORDER BY ten), ten, four FROM tenk1 WHERE unique2 < 10`

### LISTAGG

按组拼接优先用 PostgreSQL 写法 `STRING_AGG(user_name, ',' ORDER BY user_name)`。
V8 手册另列 `LISTAGG(measure_expr, delimiter) WITHIN GROUP (ORDER BY sort_expr)`
及其 OVER 变体，使用前按实例版本和模式核对。

### NTILE

`ntile(num_buckets integer)`

示例 `SELECT ntile(3) OVER (ORDER BY ten, four), ten, four FROM tenk1 WHERE unique2 < 10`

### PERCENTILE_CONT

分组聚合优先用 PostgreSQL 的 `PERCENTILE_CONT(0.5) WITHIN GROUP (ORDER BY amount)`。
对 10、20、NULL 求连续中位数，结果为 15。以下附加 OVER 的形式按实例兼容条件核对。

`percentile_cont({fraction | fractions}) WITHIN GROUP (ORDER BY expr [ DESC | ASC | USING operator ] ) [ FILTER ( WHERE filter_clause ) ] OVER ( [ query_partition_clause ] )`

`query_partition_clause: PARTITION BY expr [ , … ] 或PARTITION BY ( expr [ , … ] )`

### PERCENTILE_DISC

分组聚合优先用 PostgreSQL 的 `PERCENTILE_DISC(0.5) WITHIN GROUP (ORDER BY amount)`。
同样的输入求离散中位数，返回已有输入 10。以下附加 OVER 的形式按实例兼容条件核对。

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

上面的两种调用分别返回假设行和实际行的名次。返回类型按版本、重载及模式核对。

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

示例 `STRING_AGG(a, ',' ORDER BY a)`。用聚合内部的排序确定拼接顺序，NULL 输入不参与拼接。

### VARIANCE

`variance([DISTINCT | all] expr) [over (analytic_clause)]`

示例 `SELECT variance(c1) FROM (VALUES(1),(2),(3),(4),(5)) AS t(c1)`

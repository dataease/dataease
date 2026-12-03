# Window Functions · Aggregate Functions as Window Fu 至 Window Functions Overview

> 在 MariaDB 13.0.2 查 Window Functions 的参数、写法或返回结果时读。

### Aggregate Functions as Window Functions

`Aggregate Functions as Window Functions`

示例 `select COUNT(*) over (order by column) from table`

### CUME_DIST

`CUME_DIST() OVER ( [ PARTITION BY partition_expression ] [ ORDER BY order_list ] )`

### ColumnStore Window Functions

`A window function is applied in the select clause using the following syntax:`

### DENSE_RANK

`DENSE_RANK() OVER ( [ PARTITION BY partition_expression ] [ ORDER BY order_list ] )`

### FIRST_VALUE

`FIRST_VALUE(expr) OVER ( [ PARTITION BY partition_expression ] [ ORDER BY order_list ] )`

### LAG

`LAG (expr[, offset]) OVER ( [ PARTITION BY partition_expression ] < ORDER BY order_list > )`

### LEAD

`LEAD (expr[, offset]) OVER ( [ PARTITION BY partition_expression ] [ ORDER BY order_list ] )`

### Median Window Function

`MEDIAN(median expression) OVER ( [ PARTITION BY partition_expression ] )`

示例 `SELECT name, median(star_rating) OVER (PARTITION BY name) FROM book_rating`

### NTH_VALUE

`NTH_VALUE (expr[, num_row]) OVER ( [ PARTITION BY partition_expression ] [ ORDER BY order_list ] )`

### NTILE

`NTILE (expr) OVER ( [ PARTITION BY partition_expression ] [ ORDER BY order_list ] )`

示例 `select pk, a, b, ntile(1) over (order by pk) from t1`

### PERCENTILE_CONT

`Description -----------`

示例 `SELECT name, PERCENTILE_CONT(0.5) WITHIN GROUP (ORDER BY star_rating) OVER (PARTITION BY name) AS pc FROM book_rating`

### PERCENTILE_DISC

`Description -----------`

示例 `SELECT name, PERCENTILE_DISC(0.5) WITHIN GROUP (ORDER BY star_rating) OVER (PARTITION BY name) AS pc FROM book_rating`

### PERCENT_RANK

`PERCENT_RANK() OVER ( [ PARTITION BY partition_expression ] [ ORDER BY order_list ] )`

### RANK

`RANK() OVER ( [ PARTITION BY partition_expression ] [ ORDER BY order_list ] )`

### ROW_NUMBER

`ROW_NUMBER() OVER ( [ PARTITION BY partition_expression ] [ ORDER BY order_list ] )`

### Window Frames

`frame_clause: {ROWS | RANGE} {frame_border | BETWEEN frame_border AND frame_border}`

示例 `SELECT name, test, score, SUM(score) OVER () AS total_score FROM student_test`

### Window Functions Overview

`function (expression) OVER ( [ PARTITION BY expression_list ] [ ORDER BY order_list [ frame_clause ] ] )`

示例 `SELECT name, test, score, AVG(score) OVER (PARTITION BY test) AS average_by_test FROM student`

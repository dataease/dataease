# Window Functions · Aggregate Functions as Window Fu 至 Window Functions Overview

> 在 MariaDB 13.0.2 做并列排名、逐笔累计、环比、分位数或过滤窗口结果时读。

### ColumnStore Window Functions

使用 ColumnStore 引擎时，窗口能力还取决于 ColumnStore 版本。

### 并列排名与逐笔累计

{{shared:mysql/ranking}}

### Aggregate Functions as Window Functions

普通 SUM、AVG、COUNT 等聚合加 OVER 后保留明细。带 DISTINCT 的聚合不能直接作为窗口。

### CUME_DIST

`CUME_DIST() OVER ( [ PARTITION BY partition_expression ] [ ORDER BY order_list ] )`

### DENSE_RANK

`DENSE_RANK() OVER ( [ PARTITION BY partition_expression ] [ ORDER BY order_list ] )`

### FIRST_VALUE

`FIRST_VALUE(expr) OVER ( [ PARTITION BY partition_expression ] [ ORDER BY order_list ] )`

### LAG

`LAG(expr[, offset]) OVER ([PARTITION BY key] ORDER BY sort_key)`

### LEAD

`LEAD (expr[, offset]) OVER ( [ PARTITION BY partition_expression ] [ ORDER BY order_list ] )`

### Median Window Function

`MEDIAN(expr) OVER ([PARTITION BY key])`

示例 `SELECT name, median(star_rating) OVER (PARTITION BY name) FROM book_rating`

### NTH_VALUE

`NTH_VALUE (expr[, num_row]) OVER ( [ PARTITION BY partition_expression ] [ ORDER BY order_list ] )`

### NTILE

`NTILE (expr) OVER ( [ PARTITION BY partition_expression ] [ ORDER BY order_list ] )`

示例 `select pk, a, b, ntile(1) over (order by pk) from t1`

### PERCENTILE_CONT

`PERCENTILE_CONT(p) WITHIN GROUP (ORDER BY expr) OVER ([PARTITION BY key])`

连续分位数可在相邻值间插值，PERCENTILE_DISC 则选择实际存在的值。

示例 `SELECT name, PERCENTILE_CONT(0.5) WITHIN GROUP (ORDER BY star_rating) OVER (PARTITION BY name) AS pc FROM book_rating`

### PERCENTILE_DISC

`PERCENTILE_DISC(p) WITHIN GROUP (ORDER BY expr) OVER ([PARTITION BY key])`

取有序样本中累计比例首次达到 p 的值。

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

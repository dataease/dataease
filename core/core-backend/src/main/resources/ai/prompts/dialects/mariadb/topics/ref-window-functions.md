# Window Functions · Aggregate Functions as Window Fu 至 Window Functions Overview

> 在 MariaDB 13.0.2 做并列排名、逐笔累计、环比、分位数或过滤窗口结果时读。

明细订单 1、2、3 的金额依次为 10、10、25。按金额升序排名时只用金额决定并列；逐笔累计另加唯一订单号，并显式指定 ROWS 帧。

```sql
SELECT id,
       RANK() OVER (ORDER BY amt) AS place,
       DENSE_RANK() OVER (ORDER BY amt) AS dense_place,
       SUM(amt) OVER (ORDER BY amt,id
                      ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW)
           AS running
FROM (SELECT 1 AS id,10 AS amt UNION ALL SELECT 2,10 UNION ALL SELECT 3,25) o
ORDER BY id
```

三笔的名次为 1、1、3，连续名次为 1、1、2，累计额为 10、20、45。
只按金额排序且省略帧时，默认 RANGE 将相同金额一并纳入，累计额为 20、20、45。
要按名次筛选，在外层 SELECT 使用 WHERE。以上窗口表达式写在 SQL 编辑器；计算字段的行级公式不能包含 OVER。

### Aggregate Functions as Window Functions

普通 SUM、AVG、COUNT 等聚合加 OVER 后保留明细。带 DISTINCT 的聚合不能直接作为窗口。

### CUME_DIST

`CUME_DIST() OVER ( [ PARTITION BY partition_expression ] [ ORDER BY order_list ] )`

### ColumnStore Window Functions

使用 ColumnStore 引擎时，窗口能力还取决于 ColumnStore 版本。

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

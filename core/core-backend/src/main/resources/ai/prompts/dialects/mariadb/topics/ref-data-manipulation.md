# Data Manipulation · Comment Syntax 至 WITH

> 在 MariaDB 13.0.2 查 Data Manipulation 的参数、写法或返回结果时读。

### Comment Syntax

`Comment Syntax`

### DUAL

`DUAL`

该示例返回 `2`。

示例 `SELECT 1 + 1 FROM DUAL`

### EXCEPT

`SELECT ... (INTERSECT [ALL | DISTINCT] | EXCEPT [ALL | DISTINCT] | UNION [ALL | DISTINCT]) SELECT ... [(INTERSECT [ALL | DISTINCT] | EXCEPT [ALL | DISTINCT] | UNION [ALL | DISTINCT]) SELECT ...] [ORDER BY [{col_name | expr | position} [ASC | DESC] [, {col_name | expr | position} [ASC | DESC] ...]]] [LIMIT {[offset,] row_count | row_count OFFSET offset} | OFFSET start { ROW | ROWS } | FETCH { FIRST | NEXT } [ count ] { ROW | ROWS } { ONLY | WITH TIES } ]`

该示例返回 `1`。

示例 `SELECT i FROM seqs WHERE i <= 3 UNION SELECT i FROM seqs WHERE i>=3`

### GROUP BY

`GROUP BY`

示例 `SELECT wins, COUNT(*) FROM plays GROUP BY wins`

### INTERSECT

`SELECT ... (INTERSECT [ALL | DISTINCT] | EXCEPT [ALL | DISTINCT] | UNION [ALL | DISTINCT]) SELECT ... [(INTERSECT [ALL | DISTINCT] | EXCEPT [ALL | DISTINCT] | UNION [ALL | DISTINCT]) SELECT ...] [ORDER BY [column [, column ...]]] [LIMIT {[offset,] row_count | row_count OFFSET offset}]`

该示例返回 `1`。

示例 `SELECT i FROM seqs WHERE i <= 3 UNION SELECT i FROM seqs WHERE i>=3`

### JOIN Syntax

`JOIN Syntax`

示例 `SELECT left_tbl.* FROM left_tbl LEFT JOIN right_tbl ON left_tbl.id = right_tbl.id WHERE right_tbl.id IS NULL`

### LIMIT

`LIMIT`

该示例返回 `Jagdish`。

示例 `SELECT * FROM members`

### Non-Recursive Common Table Expressions Overview

`Non-Recursive Common Table Expressions Overview`

示例 `SELECT ... FROM eu_engineers`

### ORDER BY

`ORDER BY`

示例 `SELECT * FROM seq ORDER BY i`

### Precedence Control in Table Operations

`( expression ) [ORDER BY [column[, column...]]] [LIMIT {[offset,] row_count | row_count OFFSET offset}]`

### Recursive Common Table Expressions Overview

`Recursive Common Table Expressions Overview`

该示例返回 `New York`。

示例 `SELECT * FROM bus_dst`

### Row Subqueries

`Row Subqueries`

示例 `SELECT * FROM staff WHERE (name,age) = (SELECT name,age FROM customer WHERE name='Valerius')`

### SELECT

`SELECT`

示例 `SELECT field1 FROM table_name ORDER BY field1`

### SELECT ... OFFSET ... FETCH

`OFFSET start { ROW | ROWS } FETCH { FIRST | NEXT } [ count ] { ROW | ROWS } { ONLY | WITH TIES }`

示例 `SELECT i FROM t1 FETCH FIRST 2 ROWS WITH TIES`

### SELECT WITH ROLLUP

`GROUP BY column [, column ...] WITH ROLLUP` 在各分组的聚合行后追加汇总。多列分组可产生逐级小计，汇总行中被合并的分组列显示为 NULL。

示例 `SELECT year, SUM(sales) FROM booksales GROUP BY year` 返回各年份的销售额。在末尾加上 `WITH ROLLUP` 会追加一行总销售额。

### Scalar Subqueries

`Scalar Subqueries`

该示例返回 `10`。

示例 `SELECT * FROM sq2`

### Subqueries and ALL

`scalar_expression comparison_operator ALL <Table subquery>`

该示例返回 `100`。

示例 `SELECT * FROM sq1 WHERE num > ALL (SELECT * FROM sq2)`

### Subqueries and ANY

`The required syntax for an ANY or SOME quantified comparison is:`

该示例返回 `100`。

示例 `SELECT * FROM sq1 WHERE num > ANY (SELECT * FROM sq2)`

### Subqueries and EXISTS

`SELECT ... WHERE EXISTS <Table subquery>`

示例 `SELECT col1 FROM t1 WHERE EXISTS (SELECT * FROM t2)`

### Subqueries and JOINs

`Subqueries and JOINs`

示例 `SELECT * FROM table1 WHERE col1 IN (SELECT col1 FROM table2)`

### Subqueries in a FROM Clause

`Subqueries in a FROM Clause`

示例 `SELECT AVG(SUM(score)) FROM student GROUP BY name`

### Subquery Limitations

`Subquery Limitations`

示例 `SELECT * FROM staff WHERE name IN (SELECT name FROM customer ORDER BY name)`

### UNION

`SELECT ... UNION [ALL | DISTINCT] SELECT ... [UNION [ALL | DISTINCT] SELECT ...] [ORDER BY [column [, column ...]]] [LIMIT {[offset,] row_count | row_count OFFSET offset}]`

该示例返回 `x`。

示例 `SELECT CAST('x' AS CHAR(1)) UNION SELECT REPEAT('y',4)`

### WITH

`WITH [RECURSIVE] table_reference [(columns_list)] AS ( SELECT ... ) [CYCLE cycle_column_list RESTRICT] SELECT ...`

示例 `SELECT * FROM t2, t WHERE t2.c = t.a`

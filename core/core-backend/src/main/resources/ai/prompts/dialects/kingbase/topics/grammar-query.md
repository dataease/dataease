# query · DUAL表查询 至 递归查询求值

> 在 KingbaseES V8 查 query 的参数、写法或返回结果时读。

### DUAL表查询

示例 `SELECT SYSDATE AS CURRENT_DATE_TIME FROM DUAL;`

### PIVOT行转列

示例 `SELECT select_list FROM table_expression [ PIVOT aggfunction FOR column... IN (('column_const','column_const'...) [AS alais], ....) ]`

### SELECT子句（MySQL模式）

示例 `SELECT 字段值/列名 [as] 'alias'`

### UNPIVOT列转行

示例 `SELECT select_list FROM table_expression [ UNPIVOT new_column... FOR new_column... IN ((column,...) [AS alais], ....) ]`

### 使用子查询

`FROM (SELECT * FROM table1) AS alias_name 或者 FROM (SELECT * FROM table1)`

`FROM (VALUES ('anne', 'smith'), ('bob', 'jones'), ('joe', 'blow')) AS names(first, last)`

### 关于查询和子查询

`[WITH with_queries] SELECT select_list FROM table_expression [sort_specification]`

`FROM (SELECT * FROM table1) AS alias_name 或者 FROM (SELECT * FROM table1)`

`FROM (VALUES ('anne', 'smith'), ('bob', 'jones'), ('joe', 'blow')) AS names(first, last)`

示例 `SELECT * FROM table1;`

### 层次查询示例

示例 `SELECT LEVEL, LPAD (' ', 2 * (LEVEL - 1)) || ename "employee", empno, mgr FROM emp START WITH mgr IS NULL CONNECT BY PRIOR empno = mgr;`

### 查询结果排序

`ORDER BY expression [ ASC | DESC | USING operator ] [ NULLS { FIRST | LAST } ] [, ...]`

示例 `SELECT name FROM distributors ORDER BY code;`

### 递归查询求值

示例 `WITH RECURSIVE included_parts(sub_part, part, quantity) AS ( SELECT sub_part, part, quantity FROM parts WHERE part = 'our_product' UNION ALL SELECT p.sub_part, p.part, p.quantity FROM included_parts pr, parts p WHERE p.part = pr.sub_part ) SELECT sub_part, SUM(quantity) AS total_quantity FROM included_parts GROUP BY sub_part`

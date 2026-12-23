# expressions · CASE表达式 至 表达式列表

> 在 KingbaseES V8 查 expressions 的参数、写法或返回结果时读。

### CASE表达式

`case_expression ::= CASE ( 'simple_case_expression' | 'searched_case_expression' ) ( 'else_clause' )? END`

`simple_case_expression::= expr ( WHEN 'comparison_expr' THEN 'return_expr' )+`

`searched_case_expression ::= ( WHEN 'condition' THEN 'return_expr' )+`

### Interval表达式（MySQL模式）

`INTERVAL expr unit`

### SQL表达式简介

`2*2`

`TO_CHAR (TRUNC (SYSDATE + 7))`

### 函数表达式

`LENGTH('BLAKE')`

输入字符值，返回字符数。多个函数嵌套时先计算内层表达式。

### 占位符表达式

`:host_variable [ [ INDICATOR ] :indicator_variable ]`

`:employee_name INDICATOR :employee_name_indicator_var :department_location`

### 复合表达式

`{ (expr) | { + | - | PRIOR } expr | expr { * | / | + | - | || } expr | expr COLLATE collation_name }`

`('ZhangSan'||'LiSi') LENGTH('WangWu') * 57 SQRT(144) + 72 my_func(TO_CHAR(sysdate,'DD-MM-YY')) name COLLATE BINARY_CI`

### 简单表达式

`{ [ query_name. | [schema.] { table. | view. | materialized view. } | t_alias. ] { column | ROWID } | ROWNUM | string | number | sequence. { CURRVAL | NEXTVAL } | NULL }`

`employees.last_name 'this is a text string' 10`

### 类型构造表达式

`[ NEW ] [ schema. ]type_name ([ expr [, expr ]... ])`

### 表达式列表

`{ expr [, expr ]... | ( [expr [, expr ]] ...) }`

`(10, 20, 40) ('SCOTT', 'BLAKE', 'TAYLOR') ( ('Guy', 'Himuro', 'GHIMURO'),('Karen', 'Colmenares', 'KCOLMENA') )`

示例 `SELECT * FROM employees WHERE ( first_name, last_name, email ) IN (('Guy', 'Himuro', 'GHIMURO'),('Karen', 'Colmenares', 'KCOLMENA'));`

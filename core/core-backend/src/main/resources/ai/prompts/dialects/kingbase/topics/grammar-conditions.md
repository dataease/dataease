# conditions · BETWEEN条件 至 逻辑条件

> 在 KingbaseES V8 查 conditions 的参数、写法或返回结果时读。

### BETWEEN条件

`expr1 [ NOT ] BETWEEN expr2 AND expr3`

`expr1 NOT BETWEEN expr2 AND expr3`

`NOT（expr1 BETWEEN expr2 AND expr3）`

示例 `SELECT * FROM employees WHERE salary BETWEEN 2000 AND 3000 ORDER BY employee_id;`

### EXISTS条件

`EXISTS (subquery)`

示例 `SELECT department_id FROM departments d WHERE EXISTS (SELECT * FROM employees e WHERE d.department_id = e.department_id) ORDER BY department_id;`

### IN条件

`{ expr [ NOT ] IN [(]{ expression_list | subquery }[)] | [(] expr [, expr ]... [)] [ NOT ] IN [(]{ expression_list [, expression_list ]... | subquery } [)] }`

`{ expr [, expr ]... | [(] [expr [, expr ]] ...[)] }`

`department_id！= 10 AND department_id！= 20 AND department_id！= null`

示例 `SELECT * FROM employees WHERE job_id IN ('PU_CLERK','SH_CLERK') ORDER BY employee_id; SELECT * FROM employees WHERE salary IN (SELECT salary FROM employees WHERE department_id = 30) ORDER BY employee_id;`

### SQL/JSON条件

`expr IS [NOT] JSON [ { VALUE | SCALAR | ARRAY | OBJECT } ] [STRICT | LAX][{WITH | WITHOUT} UNIQUE KEYS ]`

`expr IS [ NOT ] JSON [ { VALUE | SCALAR | ARRAY | OBJECT } ] [ { WITH | WITHOUT } UNIQUE [ KEYS ] ]`

`JSON_EQUAL(expr, expr [{ TRUE | FALSE | ERROR } ON ERROR])`

### SQL条件简介

`{ comparison_condition | floating_point_condition | logical_condition | pattern_matching_condition | null_condition | JSON_condition | BETWEEN_condition | compound_condition | exists_condition | in_condition }`

`1 = 1`

`NVL(salary, 0) + NVL(salary + (salary*commission_pct, 0) > 25000)`

### 复合条件

`{ (condition) | NOT condition | condition { AND | OR } condition }`

### 模式匹配条件

`char1 [NOT] LIKE char2 ESCAPE esc_char`

`last_name LIKE 'Ma%'`

`last_name LIKE 'SMITH_'`

示例 `SELECT salary FROM employees WHERE last_name LIKE 'R%' ORDER BY salary;`

### 比较条件

`{ expr { = | != | ^= | | < | >= | } ( expression_list | subquery ) }`

`{ expr [, expr ]... | ( [expr [, expr ]] ...) }`

`{ expr { = | != | ^= | | < | >= | ANY | SOME | ALL } ({ expression_list | subquery }) | ( expr [, expr ]... ) { = | != | ^= | ANY | SOME | ALL } ({ expression_list [, expression_list ]... | subquery } ) }`

示例 `SELECT * FROM employees WHERE salary = 2500 ORDER BY employee_id;`

### 浮点条件

`expr IS [ NOT ] { NAN | INFINITE }`

示例 `SELECT COUNT(*) FROM employees WHERE commission_pct IS NOT NAN;`

### 空条件

`expr IS [ NOT ] NULL`

示例 `SELECT last_name FROM employees WHERE commission_pct IS NULL ORDER BY last_name;`

### 逻辑条件

示例 `SELECT * FROM employees WHERE NOT (job_id is NULL) ORDER BY employee_id; SELECT * from employees WHERE NOT (salary BETWEEN 1000 AND 2000) ORDER BY employee_id;`

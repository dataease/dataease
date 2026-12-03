# 内置函数 · REGEXP_MATCHES 至 SYS_GET_FUNCTION_ARGUMENTS

> 做字符串截取、按分隔符拆列、查字符位置与全部正则匹配，或核对本页其他内置函数时读。

### REGEXP_MATCHES

`regexp_matches( source, pattern [,match_param])`

g 标志返回所有匹配。例如 `SELECT * FROM regexp_matches('a1a2','a[0-9]', 'g')` 返回两行文本数组，
无匹配时为零行。集合函数放在数据集 SQL 中展开。

### REGEXP_REPLACE

`regexp_replace(source, pattern, replacement [, match_param])`

示例 `SELECT regexp_replace('Thomas', '.[mN]a.', 'M')`

### REGEXP_SPLIT_TO_ARRAY

`regexp_split_to_array(source, pattern, [, match_param])`

示例 `SELECT regexp_split_to_array('hello world', '\s+')`

### REGEXP_SPLIT_TO_TABLE

`regexp_split_to_table(source, pattern, [, match_param])`

示例 `SELECT regexp_split_to_table('hello world', '\s+')`

### REMAINDER

`remainder(n1 number, n2 number)`

示例 `SELECT remainder(3.5, 2)`

### REPEAT

`repeat(string text, number int)`

示例 `SELECT REPEAT('abc', 3) "REPEAT" FROM DUAL`

### REPLACE

`REPLACE(string text, from text, to text)`

示例 `SELECT REPLACE('JACK and JUE','J','BL') "Changes" FROM DUAL`

### REVERSE

`reverse(str)`

示例 `SELECT REVERSE('ABCDEF') "Changes" FROM DUAL`

### RIGHT

`right(string,count)`

示例 `SELECT right('abcde',2)`

### ROUND

`round(date) round({dp|numeric}) round(v numeric, s int)`

返回date。

示例 `SELECT ROUND (TO_DATE ('2020/07/26'),'YYYY') "New Year" FROM DUAL`

### ROWIDTOCHAR

`rowidtochar(rowid)`

返回text。

示例 `SELECT rowidtochar(rowid) FROM tst1`

### ROW_NUMBER

`row_number() over([query_partition_clause,] order_by_clause)`

### RPAD

`rpad(string text, length int [, fill text])`

示例 `SELECT last_name, RPAD(' ', salary/1000/1, '*') "Salary" FROM employees WHERE department_id = 80 ORDER BY last_name, "Salary"`

### RTRIM

`rtrim(string text [, characters text])`

示例 `SELECT RTRIM('<=====>BROWNING<=====>', '<>=') "RTRIM Example" FROM DUAL`

### SCALE

`scale(numeric)`

示例 `SELECT scale(8.41)`

### SCORE

`SCORE(lable number)`

### SESSIONTIMEZONE

`sessiontimezone`

示例 `SELECT sessiontimezone FROM DUAL`

### SESSION_ID

`session_id()`

示例 `SELECT session_id()`

### SESSION_USER

`session_user`

示例 `SELECT session_user`

### SETSEED

`setseed(dp)`

示例 `SELECT setseed(0.12)`

### SETWEIGHT

`setweight(vector tsvector, weight "char")`

示例 `SELECT setweight('fat:2,4 cat:3 rat:5B'::tsvector,'A')`

### SHA224

`sha224(bytea)`

示例 `SELECT SHA224('abc'::bytea)`

### SHA256

`sha256(bytea)`

示例 `SELECT SHA256('abc'::bytea)`

### SHA384

`sha384(bytea)`

示例 `SELECT SHA384('abc'::bytea)`

### SHA512

`sha512(bytea)`

示例 `SELECT SHA512('abc'::bytea)`

### SIGN

`sign({dp|numeric})`

返回NUMBER。

示例 `SELECT SIGN(-15) "Sign" FROM DUAL`

### SIN

`sin({dp|numeric})`

示例 `SELECT SIN(30 * 3.14159265359/180) "Sine of 30 degrees" FROM DUAL`

### SINH

`sinh({dp|numeric})`

示例 `SELECT SINH(1) "Hyperbolic sine of 1" FROM DUAL`

### SPLIT_PART

`split_part(string text, delimiter text, field int)`

### SQRT

`sqrt(n)`

示例 `SELECT SQRT(26) "Square root" FROM DUAL`

### STATEMENT_TIMESTAMP

`statement_timestamp()`

返回timestamp。

示例 `SELECT STATEMENT_TIMESTAMP()`

### STRING_TO_ARRAY

`STRING_TO_ARRAY(expr1,delimiter [,null_expr])`

示例 `SELECT string_to_array('1,2,3,4,*,6', ',', '*')`

### STRIP

`strip(tsvector)`

示例 `SELECT STRIP('fat:2,4 cat:3 rat:5A'::tsvector)`

### STRPOS

`strpos(expr1,expr2)`

返回第一次匹配的整数位置，从 1 按字符计数。未找到返回 0；例如 `STRPOS('沪A沪','A')` 得 2，查找 'X' 得 0。

### STR_TO_DATE

`STR_TO_DATE(str,format)`

返回timestamp。

示例 `SELECT str_to_date('2022-03-14 13:14:15','yyyy-MM-dd hh24:mi:ss') FROM dual`

### STR_VALID

`str_valid(expr1 text, expr2 oid)`

示例 `SELECT STR_VALID('1981-10-19AD', CAST('DATE' AS REGTYPE))`

### SUBSTR

`[ SUBSTR |SUBSTRB |SUBSTRC |SUBSTR2 |SUBSTR4 ] ( char , position [, substring_length] )`

返回VARCHAR。

示例 `SELECT SUBSTR('ABCDEFG',3,4) "Substring" FROM DUAL`

### SUBSTRB

`[ SUBSTR |SUBSTRB |SUBSTRC |SUBSTR2 |SUBSTR4 ] ( char , position [, substring_length] )`

返回VARCHAR。

示例 `SELECT SUBSTRB('ABCDEFG',3,4) "Substring" FROM DUAL`

### SUBSTRING

`substring(string [from int] [for int])`

按字符截取优先用 PostgreSQL 写法。`SUBSTRING('沪A' FROM 2 FOR 1)` 返回 A；
计算字段可用 `SUBSTRING([工单代码], 1, 2)` 绑定文本字段。

### SUM

`sum( exp )`

返回bigint。

示例 `SELECT x, SUM(y) FROM test1 GROUP BY x HAVING sum(y) > 3`

### SUPPRESS_REDUNDANT_UPDATES_TRIGGER

`suppress_redundant_updates_trigger()`

### SYSDATE

`SYSDATE()`

示例 `SELECT SYSDATE`

### SYS_BACKEND_PID

`sys_backend_pid()`

示例 `SELECT SYS_BACKEND_PID()`

### SYS_COLUMN_SIZE

`sys_column_size(any)`

示例 `SELECT SYS_COLUMN_SIZE('abc')`

### SYS_CONTEXT

`sys_context(namespace text, parameter text, length int default 256)`

返回字符串。

示例 `SELECT SYS_CONTEXT ('USERENV', 'CURRENT_SCHEMA') FROM DUAL`

### SYS_DATABASE_SIZE

`sys_database_size({oid|name})`

返回bigint。

示例 `SELECT SYS_DATABASE_SIZE('test')`

### SYS_EVENT_TRIGGER_DDL_COMMANDS

`sys_event_trigger_ddl_commands()`

### SYS_EVENT_TRIGGER_DROPPED_OBJECTS

`sys_event_trigger_dropped_objects()`

### SYS_FUNCTION_IS_VISIBLE

`sys_function_is_visible(function_oid)`

### SYS_GET_CONSTRAINTDEF

`sys_get_constraintdef(constraint_oid) sys_get_constraintdef(constraint_oid, pretty_bool)`

### SYS_GET_EXPR

`sys_get_expr(sys_node_tree, relation_oid) sys_get_expr(sys_node_tree, relation_oid, pretty_bool)`

### SYS_GET_FUNCTIONDEF

`sys_get_functiondef(func_oid)`

### SYS_GET_FUNCTION_ARGUMENTS

`sys_get_function_arguments(func_oid)`

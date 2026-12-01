# 标量函数 · POWERMULTISET_BY_CARDINALITY 至 SYS_XMLGEN

> 在 Oracle Database 19c 查 标量函数 的参数、写法或返回结果时读。

### POWERMULTISET_BY_CARDINALITY

`POWERMULTISET_BY_CARDINALITY(expr, cardinality)`

示例 `SELECT CAST(POWERMULTISET_BY_CARDINALITY(cust_address_ntab, 2) AS cust_address_tab_tab_typ) FROM customers_demo`

### PREDICTION_BOUNDS

`PREDICTION_BOUNDS ( [schema.] model [, confidence_level [, class_value]] mining_attribute_clause )`

`USING { * | { [ schema . ] table . * | expr [ [ AS ]alias ] } [, { [ schema . ] table . * | expr [ [ AS ] alias ] } ]... }`

示例 `SELECT count(cust_id) cust_count, cust_marital_status FROM (SELECT cust_id, cust_marital_status FROM mining_data_apply_v WHERE PREDICTION_BOUNDS(glmr_sh_regr_sample,0.98 USING *).LOWER > 24 AND PREDICTION_BOUNDS(glmr_sh_regr_sample,0.98 USING *).UPPER < 46) GROUP BY cust_marital_status`

### RAWTOHEX

`RAWTOHEX(raw)`

返回 VARCHAR2。

示例 `SELECT RAWTOHEX(raw_column) "Graphics" FROM graphics`

### RAWTONHEX

`RAWTONHEX(raw)`

示例 `SELECT RAWTONHEX(raw_column), DUMP ( RAWTONHEX (raw_column) ) "DUMP" FROM graphics`

### REGEXP_COUNT

`REGEXP_COUNT (source_char, pattern [, position [, match_param]])`

返回 INTEGER。

示例 `SELECT REGEXP_COUNT('123123123123123', '(12)3', 1, 'i') REGEXP_COUNT FROM DUAL`

### REGEXP_INSTR

`REGEXP_INSTR ( source_char, pattern [, position [, occurrence [, return_opt [, match_param [, subexpr ] ] ] ] ] )`

返回 INTEGER。

示例 `SELECT REGEXP_INSTR('500 Oracle Parkway, Redwood Shores, CA', '[^ ]+', 1, 6) "REGEXP_INSTR" FROM DUAL`

### REGEXP_REPLACE

`REGEXP_REPLACE ( source_char, pattern [, replace_string [, position [, occurrence [, match_param ] ] ] ] )`

首个参数为 LOB 时返回 CLOB，普通字符输入返回 VARCHAR2。

示例 `SELECT REGEXP_REPLACE(phone_number, '([[:digit:]]{3})\.([[:digit:]]{3})\.([[:digit:]]{4})', '(\1) \2-\3') "REGEXP_REPLACE" FROM employees ORDER BY "REGEXP_REPLACE"`

### REGEXP_SUBSTR

`REGEXP_SUBSTR ( source_char, pattern [, position [, occurrence [, match_param [, subexpr ] ] ] ] )`

示例 `SELECT REGEXP_SUBSTR('500 Oracle Parkway, Redwood Shores, CA', ',[^,]+,') "REGEXPR_SUBSTR" FROM DUAL`

### REMAINDER

`REMAINDER(n2, n1)`

示例 `SELECT bin_float, bin_double, REMAINDER(bin_float, bin_double) FROM float_point_demo`

### REPLACE

`REPLACE(char, search_string [, replacement_string ] )`

首个参数为 LOB 时返回 CLOB，普通字符输入返回 VARCHAR2。

示例 `SELECT REPLACE('JACK and JUE','J','BL') "Changes" FROM DUAL`

### ROUND (date)

`ROUND(date [, fmt ])`

返回 DATE。

示例 `SELECT ROUND (TO_DATE ('27-OCT-00'),'YEAR') "New Year" FROM DUAL`

### ROUND (number)

`ROUND(n [, integer ])`

省略小数位参数时保留输入数值类型；传入位数时返回 NUMBER。

示例 `SELECT ROUND(15.193,1) "Round" FROM DUAL`

### ROWIDTOCHAR

`ROWIDTOCHAR(rowid)`

示例 `SELECT ROWID FROM employees WHERE ROWIDTOCHAR(ROWID) LIKE '%JAAB%' ORDER BY ROWID`

### ROWIDTONCHAR

`ROWIDTONCHAR(rowid)`

示例 `SELECT LENGTHB( ROWIDTONCHAR(ROWID) ) Length, ROWIDTONCHAR(ROWID) FROM employees ORDER BY length`

### RPAD

`RPAD(expr1 , n [, expr2 ])`

示例 `SELECT last_name, RPAD(' ', salary/1000/1, '*') "Salary" FROM employees WHERE department_id = 80 ORDER BY last_name, "Salary"`

### RTRIM

`RTRIM(char [, set ])`

示例 `SELECT RTRIM('<=====>BROWNING<=====>', '<>=') "RTRIM Example" FROM DUAL`

### SCN_TO_TIMESTAMP

`SCN_TO_TIMESTAMP(number)`

示例 `SELECT SCN_TO_TIMESTAMP(ORA_ROWSCN) FROM employees WHERE employee_id = 188`

### SESSIONTIMEZONE

`SESSIONTIMEZONE`

返回当前时区的字符表示，可为偏移量或地区名。

示例 `SELECT SESSIONTIMEZONE FROM DUAL`

### SET

`SET (nested_table)`

示例 `SELECT customer_id, SET(cust_address_ntab) address FROM customers_demo ORDER BY customer_id`

### SIGN

`SIGN(n)`

返回 NUMBER。

示例 `SELECT SIGN(-15) "Sign" FROM DUAL`

### SIN

`SIN(n)`

数值参数为 BINARY_FLOAT 时结果提升为 BINARY_DOUBLE；其他数值输入保留其数值类型。

示例 `SELECT SIN(30 * 3.14159265359/180) "Sine of 30 degrees" FROM DUAL`

### SINH

`SINH(n)`

数值参数为 BINARY_FLOAT 时结果提升为 BINARY_DOUBLE；其他数值输入保留其数值类型。

示例 `SELECT SINH(1) "Hyperbolic sine of 1" FROM DUAL`

### SOUNDEX

`SOUNDEX(char)`

示例 `SELECT last_name, first_name FROM hr.employees WHERE SOUNDEX(last_name) = SOUNDEX('SMYTHE') ORDER BY last_name, first_name`

### SQRT

`SQRT(n)`

示例 `SELECT SQRT(26) "Square root" FROM DUAL`

### STANDARD_HASH

`STANDARD_HASH(expr [, 'method' ])`

### SUBSTR

`{ SUBSTR | SUBSTRB | SUBSTRC | SUBSTR2 | SUBSTR4 } (char, position [, substring_length ])`

示例 `SELECT SUBSTR('ABCDEFG',3,4) "Substring" FROM DUAL`

### SYSDATE

`SYSDATE`

返回 DATE。

示例 `SELECT TO_CHAR (SYSDATE, 'MM-DD-YYYY HH24:MI:SS') "NOW" FROM DUAL`

### SYSTIMESTAMP

`SYSTIMESTAMP`

返回 TIMESTAMP WITH TIME ZONE。

示例 `SELECT SYSTIMESTAMP FROM DUAL`

### SYS_CONNECT_BY_PATH

`SYS_CONNECT_BY_PATH(column, char)`

示例 `SELECT LPAD(' ', 2*level-1)||SYS_CONNECT_BY_PATH(last_name, '/') "Path" FROM employees START WITH last_name = 'Kochhar' CONNECT BY PRIOR employee_id = manager_id`

### SYS_CONTEXT

`SYS_CONTEXT('namespace', 'parameter' [, length ])`

返回 VARCHAR2。

示例 `SELECT SYS_CONTEXT('SYS_SESSION_ROLES', 'RESOURCE') FROM DUAL`

### SYS_DBURIGEN

`SYS_DBURIGEN({ column | attribute } [ rowid ] [, { column | attribute } [ rowid ] ]... [, 'text ( )' ] )`

示例 `SELECT SYS_DBURIGEN(employee_id, email) FROM employees WHERE employee_id = 206`

### SYS_EXTRACT_UTC

`SYS_EXTRACT_UTC(datetime_with_timezone)`

示例 `SELECT SYS_EXTRACT_UTC(TIMESTAMP '2000-03-28 11:30:00.00 -08:00') FROM DUAL`

### SYS_GUID

`SYS_GUID( )`

### SYS_TYPEID

`SYS_TYPEID(object_type_value)`

示例 `SELECT name, SYS_TYPEID(VALUE(p)) "Type_id" FROM persons p`

### SYS_XMLGEN

`SYS_XMLGEN(expr [, fmt ])`

示例 `SELECT SYS_XMLGEN(email) FROM employees WHERE employee_id = 205`

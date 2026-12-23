# 标量函数 · JSON_VALUE 至 POWERMULTISET

> 在 Oracle Database 19c 查 标量函数 的参数、写法或返回结果时读。

### JSON_VALUE

`JSON_VALUE ( expr [ FORMAT JSON ], [ JSON_basic_path_expression ] [ JSON_value_returning_clause ] [ JSON_value_on_error_clause ] [ JSON_value_on_empty_clause ][ JSON_value_on_mismatch_clause ] )`

`[ RETURNING JSON_value_return_type ] [ ASCII ]`

`{ VARCHAR2 [ ( size [BYTE | CHAR] [ TRUNCATE ] ) ] | NUMBER [ ( precision [, scale] ) ] | DATE | TIMESTAMP [ WITH TIME ZONE ] | CLOB | SDO_GEOMETRY | JSON_value_return_object_instance }`

`object_type_name [ JSON_value_mapper_clause ]`

`USING CASE-SENSITIVE MAPPING`

`{ ERROR | NULL | DEFAULT literal } ON ERROR`

`{ ERROR | NULL | DEFAULT literal } ON EMPTY`

`JSON_value_on_mismatch ( ( IGNORE | ERROR | NULL ) ON MISMATCH [ ( (MISSING DATA) | (EXTRA DATA) | (TYPE ERROR) ) ] ) ...`

示例 `SELECT JSON_VALUE('{a:100}', '$.a') AS value FROM DUAL`

### LAST_DAY

`LAST_DAY(date)`

返回 DATE。

示例 `SELECT SYSDATE, LAST_DAY(SYSDATE) "Last", LAST_DAY(SYSDATE) - SYSDATE "Days Left" FROM DUAL`

### LEAST

`LEAST(expr [, expr ]...)`

示例 `SELECT LEAST('HARRY','HARRIOT','HAROLD') "Least" FROM DUAL`

### LENGTH

`{ LENGTH | LENGTHB | LENGTHC | LENGTH2 | LENGTH4 } (char)`

示例 `SELECT LENGTH('CANDIDE') "Length in characters" FROM DUAL`

### LN

`LN(n)`

数值参数为 BINARY_FLOAT 时结果提升为 BINARY_DOUBLE；其他数值输入保留其数值类型。

示例 `SELECT LN(95) "Natural log of 95" FROM DUAL`

### LNNVL

`LNNVL(condition)`

示例 `SELECT COUNT(*) FROM employees WHERE LNNVL(commission_pct >= .2)`

### LOCALTIMESTAMP

`LOCALTIMESTAMP [ (timestamp_precision) ]`

返回 TIMESTAMP。

示例 `SELECT CURRENT_TIMESTAMP, LOCALTIMESTAMP FROM DUAL`

### LOG

`LOG(n2, n1)`

任一参数为 BINARY_FLOAT 或 BINARY_DOUBLE 时返回 BINARY_DOUBLE，其他数值输入返回 NUMBER。

示例 `SELECT LOG(10,100) "Log base 10 of 100" FROM DUAL`

### LOWER

`LOWER(char)`

返回值沿用输入字符类型。

示例 `SELECT LOWER('MR. SCOTT MCMILLAN') "Lowercase" FROM DUAL`

### LPAD

`LPAD(expr1, n [, expr2 ])`

示例 `SELECT LPAD('Page 1',15,'*.') "LPAD example" FROM DUAL`

### LTRIM

`LTRIM(char [, set ])`

示例 `SELECT LTRIM('<=====>BROWNING<=====>', '<>=') "LTRIM Example" FROM DUAL`

### MOD

`MOD(n2, n1)`

示例 `SELECT MOD(11,4) "Modulus" FROM DUAL`

### MONTHS_BETWEEN

`MONTHS_BETWEEN(date1, date2)`

返回 NUMBER。

示例 `SELECT MONTHS_BETWEEN (TO_DATE('02-02-1995','MM-DD-YYYY'), TO_DATE('01-01-1995','MM-DD-YYYY') ) "Months" FROM DUAL`

### NANVL

`NANVL(n2, n1)`

示例 `SELECT bin_float, NANVL(bin_float,0) FROM float_point_demo`

### NCHR

`NCHR(number)`

示例 `SELECT NCHR(187) FROM DUAL`

### NEW_TIME

`NEW_TIME(date, timezone1, timezone2)`

返回 DATE。

示例 `SELECT NEW_TIME(TO_DATE('11-10-09 01:23:45', 'MM-DD-YY HH24:MI:SS'), 'AST', 'PST') "New Date and Time" FROM DUAL`

### NEXT_DAY

`NEXT_DAY(date, char)`

返回 DATE。

示例 `SELECT NEXT_DAY('15-OCT-2009','TUESDAY') "NEXT DAY" FROM DUAL`

### NLSSORT

`NLSSORT(char [, 'nlsparam' ])`

返回 RAW 排序键，可用于按指定语言排序。

示例 `SELECT * FROM test ORDER BY NLSSORT(name, 'NLS_SORT = XDanish')`

### NLS_CHARSET_DECL_LEN

`NLS_CHARSET_DECL_LEN(byte_count, char_set_id)`

示例 `SELECT NLS_CHARSET_DECL_LEN(200, nls_charset_id('ja16eucfixed')) FROM DUAL`

### NLS_CHARSET_ID

`NLS_CHARSET_ID(string)`

示例 `SELECT NLS_CHARSET_ID('ja16euc') FROM DUAL`

### NLS_CHARSET_NAME

`NLS_CHARSET_NAME(number)`

返回 VARCHAR2。

示例 `SELECT NLS_CHARSET_NAME(2) FROM DUAL`

### NLS_COLLATION_ID

`NLS_COLLATION_ID(expr)`

返回 NUMBER。

示例 `SELECT NLS_COLLATION_ID('BINARY_CI') FROM DUAL`

### NLS_COLLATION_NAME

`NLS_COLLATION_NAME(expr [, flag ])`

返回 VARCHAR2。

示例 `SELECT NLS_COLLATION_NAME(81919) FROM DUAL`

### NLS_INITCAP

`NLS_INITCAP(char [, 'nlsparam' ])`

返回与输入字符集一致的 VARCHAR2；大小写转换依赖 NLS 规则。

示例 `SELECT NLS_INITCAP('ijsland') "InitCap" FROM DUAL`

### NLS_LOWER

`NLS_LOWER(char [, 'nlsparam' ])`

返回与输入字符集一致的 VARCHAR2；大小写转换依赖 NLS 规则。

示例 `SELECT NLS_LOWER('NOKTASINDA', 'NLS_SORT = XTurkish') "Lowercase" FROM DUAL`

### NLS_UPPER

`NLS_UPPER(char [, 'nlsparam' ])`

返回与输入字符集一致的 VARCHAR2；大小写转换依赖 NLS 规则。

示例 `SELECT NLS_UPPER('große') "Uppercase" FROM DUAL`

### NULLIF

`NULLIF(expr1, expr2)`

示例 `SELECT e.last_name, NULLIF(j.job_id, e.job_id) "Old Job ID" FROM employees e, job_history j WHERE e.employee_id = j.employee_id ORDER BY last_name, "Old Job ID"`

### NVL

`NVL(expr1, expr2)`

示例 `SELECT last_name, NVL(TO_CHAR(commission_pct), 'Not Applicable') commission FROM employees WHERE last_name LIKE 'B%' ORDER BY last_name`

### NVL2

`NVL2(expr1, expr2, expr3)`

示例 `SELECT last_name, salary, NVL2(commission_pct, salary + (salary * commission_pct), salary) income FROM employees WHERE last_name like 'B%' ORDER BY last_name`

### ORA_DM_PARTITION_NAME

`ORA_DM_PARTITION_NAME ( [ schema . ] model mining_attribute_clause )`

`USING { * | { [ schema . ] table . * | expr [ [ AS ]alias ] } [, { [ schema . ] table . * | expr [ [ AS ] alias ] } ]... }`

示例 `SELECT prediction(mymodel using *) pred, ora_dm_partition_name(mymodel USING *) pname FROM customers`

### ORA_DST_AFFECTED

`ORA_DST_AFFECTED(datetime_expr)`

### ORA_DST_CONVERT

`ORA_DST_CONVERT(datetime_expr [, integer [, integer ]])`

### ORA_DST_ERROR

`ORA_DST_ERROR(datetime_expr)`

### ORA_HASH

`ORA_HASH(expr [, max_bucket [, seed_value ] ])`

返回 NUMBER。

示例 `SELECT SUM(amount_sold) FROM sales WHERE ORA_HASH(CONCAT(cust_id, prod_id), 99, 5) = 0`

### PATH

`PATH(correlation_integer)`

### POWER

`POWER(n2, n1)`

任一参数为 BINARY_FLOAT 或 BINARY_DOUBLE 时返回 BINARY_DOUBLE，其他数值输入返回 NUMBER。

示例 `SELECT POWER(3,2) "Raised" FROM DUAL`

### POWERMULTISET

`POWERMULTISET(expr)`

示例 `SELECT CAST(POWERMULTISET(cust_address_ntab) AS cust_address_tab_tab_typ) FROM customers_demo`

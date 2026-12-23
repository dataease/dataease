# 标量函数 · TAN 至 VALIDATE_CONVERSION

> 在 Oracle Database 19c 查 标量函数 的参数、写法或返回结果时读。

### TAN

`TAN(n)`

数值参数为 BINARY_FLOAT 时结果提升为 BINARY_DOUBLE；其他数值输入保留其数值类型。

示例 `SELECT TAN(135 * 3.14159265359/180) "Tangent of 135 degrees" FROM DUAL`

### TANH

`TANH(n)`

数值参数为 BINARY_FLOAT 时结果提升为 BINARY_DOUBLE；其他数值输入保留其数值类型。

示例 `SELECT TANH(.5) "Hyperbolic tangent of .5" FROM DUAL`

### TIMESTAMP_TO_SCN

`TIMESTAMP_TO_SCN(timestamp)`

示例 `SELECT TIMESTAMP_TO_SCN(order_date) FROM orders WHERE order_id = 5000`

### TO_BINARY_DOUBLE

`TO_BINARY_DOUBLE(expr [ DEFAULT return_value ON CONVERSION ERROR ] [, fmt [, 'nlsparam' ] ])`

示例 `SELECT dec_num, TO_BINARY_DOUBLE(dec_num) FROM float_point_demo`

### TO_BINARY_FLOAT

`TO_BINARY_FLOAT(expr [ DEFAULT return_value ON CONVERSION ERROR ] [, fmt [, 'nlsparam' ] ])`

示例 `SELECT dec_num, TO_BINARY_FLOAT(dec_num) FROM float_point_demo`

### TO_BLOB (raw)

`TO_BLOB ( raw_value )`

示例 `SELECT TO_BLOB(raw_column) blob FROM raw_table`

### TO_CHAR (character)

`TO_CHAR(nchar | clob | nclob)`

示例 `SELECT TO_CHAR('01110') FROM DUAL`

### TO_CHAR (datetime)

`TO_CHAR({ datetime | interval } [, fmt [, 'nlsparam' ] ])`

示例 `SELECT TO_CHAR(ts_col, 'DD-MON-YYYY HH24:MI:SSxFF') AS ts_date, TO_CHAR(tstz_col, 'DD-MON-YYYY HH24:MI:SSxFF TZH:TZM') AS tstz_date FROM date_tab ORDER BY ts_date, tstz_date`

### TO_CHAR (number)

`TO_CHAR(n [, fmt [, 'nlsparam' ] ])`

示例 `SELECT TO_CHAR('01110' + 1) FROM DUAL`

### TO_CLOB (character)

`TO_CLOB(lob_column | char)`

### TO_DATE

`TO_DATE(char [ DEFAULT return_value ON CONVERSION ERROR ] [, fmt [, 'nlsparam' ] ])`

示例 `SELECT TO_DATE( 'January 15, 1989, 11:00 A.M.', 'Month dd, YYYY, HH:MI A.M.', 'NLS_DATE_LANGUAGE = American') FROM DUAL`

### TO_DSINTERVAL

`TO_DSINTERVAL ( ' { sql_format | ds_iso_format } ' [ DEFAULT return_value ON CONVERSION ERROR ] )`

`[+ | -] days hours : minutes : seconds [. frac_secs ]`

`[-] P [days D] [T [hours H] [minutes M] [seconds [. frac_secs] S ] ]`

示例 `SELECT employee_id, last_name FROM employees WHERE hire_date + TO_DSINTERVAL('100 00:00:00') <= DATE '2002-11-01' ORDER BY employee_id`

### TO_LOB

`TO_LOB(long_column)`

示例 `SELECT o.col1, o.col2, ... TO_LOB(o.old_long_col) FROM old_table o`

### TO_MULTI_BYTE

`TO_MULTI_BYTE(char)`

返回值沿用输入字符类型。

示例 `SELECT dump(TO_MULTI_BYTE( 'A')) FROM DUAL`

### TO_NCHAR (character)

`TO_NCHAR({char | clob | nclob})`

示例 `SELECT TO_NCHAR(cust_last_name) FROM customers WHERE customer_id=103`

### TO_NCHAR (datetime)

`TO_NCHAR({ datetime | interval } [, fmt [, 'nlsparam' ] ] )`

示例 `SELECT TO_NCHAR(ORDER_DATE) AS order_date FROM ORDERS WHERE ORDER_STATUS > 9 ORDER BY order_date`

### TO_NCHAR (number)

`TO_NCHAR(n [, fmt [, 'nlsparam' ] ])`

示例 `SELECT TO_NCHAR(customer_id) "NCHAR_Customer_ID" FROM orders WHERE order_status > 9 ORDER BY "NCHAR_Customer_ID"`

### TO_NCLOB

`TO_NCLOB(lob_column | char)`

### TO_NUMBER

`TO_NUMBER(expr [ DEFAULT return_value ON CONVERSION ERROR ] [, fmt [, 'nlsparam' ] ])`

示例 `SELECT TO_NUMBER('-AusDollars100','L9G999D99', ' NLS_NUMERIC_CHARACTERS = '',.'' NLS_CURRENCY = ''AusDollars'' ') "Amount" FROM DUAL`

### TO_SINGLE_BYTE

`TO_SINGLE_BYTE(char)`

返回值沿用输入字符类型。

示例 `SELECT TO_SINGLE_BYTE( CHR(15711393)) FROM DUAL`

### TO_TIMESTAMP

`TO_TIMESTAMP(char [ DEFAULT return_value ON CONVERSION ERROR ] [, fmt [, 'nlsparam' ] ])`

示例 `SELECT TO_TIMESTAMP ('10-Sep-02 14:10:10.123000', 'DD-Mon-RR HH24:MI:SS.FF') FROM DUAL`

### TO_TIMESTAMP_TZ

`TO_TIMESTAMP_TZ(char [ DEFAULT return_value ON CONVERSION ERROR ] [, fmt [, 'nlsparam' ] ])`

示例 `SELECT TO_TIMESTAMP_TZ('1999-12-01 11:00:00 -8:00', 'YYYY-MM-DD HH:MI:SS TZH:TZM') FROM DUAL`

### TO_YMINTERVAL

`TO_YMINTERVAL ( ' { [+|-] years - months | ym_iso_format } ' [ DEFAULT return_value ON CONVERSION ERROR ] )`

`[-] P [ years Y ] [months M] [days D] [T [hours H] [minutes M] [seconds [. frac_secs] S ] ]`

示例 `SELECT hire_date, hire_date + TO_YMINTERVAL('01-02') "14 months" FROM employees`

### TRANSLATE

`TRANSLATE(expr, from_string, to_string)`

示例 `SELECT TRANSLATE('SQL*Plus User''s Guide', ' */''', '___') FROM DUAL`

### TREAT

`TREAT( expr AS [ REF ] [ schema. ]type | JSON )`

示例 `SELECT name, TREAT(VALUE(p) AS employee_t).salary salary FROM persons p`

### TRIM

`TRIM([ { { LEADING | TRAILING | BOTH } [ trim_character ] | trim_character } FROM ] trim_source )`

示例 `SELECT employee_id, TO_CHAR(TRIM(LEADING 0 FROM hire_date)) FROM employees WHERE department_id = 60 ORDER BY employee_id`

### TRUNC (date)

`TRUNC(date [, fmt ])`

返回 DATE。

示例 `SELECT TRUNC(TO_DATE('27-OCT-92','DD-MON-YY'), 'YEAR') "New Year" FROM DUAL`

### TRUNC (number)

`TRUNC(n1 [, n2 ])`

省略小数位参数时保留输入数值类型；传入位数时返回 NUMBER。

示例 `SELECT TRUNC(15.79,1) "Truncate" FROM DUAL`

### TZ_OFFSET

`TZ_OFFSET({ 'time_zone_name' | '{ + | - } hh : mi' | SESSIONTIMEZONE | DBTIMEZONE } )`

返回时区参数对应的字符形式偏移量。

示例 `SELECT TZ_OFFSET('US/Eastern') FROM DUAL`

### UID

`UID`

返回 INTEGER。

示例 `SELECT UID FROM DUAL`

### UNISTR

`UNISTR( string )`

示例 `SELECT UNISTR('abc\00e5\00f1\00f6') FROM DUAL`

### UPPER

`UPPER(char)`

返回值沿用输入字符类型。

示例 `SELECT UPPER(last_name) "Uppercase" FROM employees`

### USER

`USER`

返回 VARCHAR2。

示例 `SELECT USER, UID FROM DUAL`

### USERENV

`USERENV('parameter')`

返回 VARCHAR2。

示例 `SELECT USERENV('LANGUAGE') "Language" FROM DUAL`

### VALIDATE_CONVERSION

`VALIDATE_CONVERSION(expr AS type_name [, fmt [, 'nlsparam' ] ])`

示例 `SELECT VALIDATE_CONVERSION(1000 AS BINARY_DOUBLE) FROM DUAL`

# 标量函数 · ABS 至 EXTRACT (datetime)

> 在 Oracle Database 19c 查 标量函数 的参数、写法或返回结果时读。

### ABS

`ABS(n)`

示例 `SELECT ABS(-15) "Absolute" FROM DUAL`

### ACOS

`ACOS(n)`

数值参数为 BINARY_FLOAT 时结果提升为 BINARY_DOUBLE；其他数值输入保留其数值类型。

示例 `SELECT ACOS(.3)"Arc_Cosine" FROM DUAL`

### ADD_MONTHS

`ADD_MONTHS(date, integer)`

返回 DATE。

示例 `SELECT TO_CHAR(ADD_MONTHS(hire_date, 1), 'DD-MON-YYYY') "Next month" FROM employees WHERE last_name = 'Baer'`

### ASCII

`ASCII(char)`

返回 NUMBER，其值是输入首字符在数据库字符集中的十进制表示。

示例 `SELECT last_name FROM employees WHERE ASCII(SUBSTR(last_name, 1, 1)) = 76 ORDER BY last_name`

### ASCIISTR

`ASCIISTR(char)`

示例 `SELECT ASCIISTR('ABÄCDE') FROM DUAL`

### ASIN

`ASIN(n)`

数值参数为 BINARY_FLOAT 时结果提升为 BINARY_DOUBLE；其他数值输入保留其数值类型。

示例 `SELECT ASIN(.3) "Arc_Sine" FROM DUAL`

### ATAN

`ATAN(n)`

数值参数为 BINARY_FLOAT 时结果提升为 BINARY_DOUBLE；其他数值输入保留其数值类型。

示例 `SELECT ATAN(.3) "Arc_Tangent" FROM DUAL`

### ATAN2

`ATAN2(n1 , n2)`

任一参数为 BINARY_FLOAT 或 BINARY_DOUBLE 时返回 BINARY_DOUBLE，其他数值输入返回 NUMBER。

示例 `SELECT ATAN2(.3, .2) "Arc_Tangent2" FROM DUAL`

### BIN_TO_NUM

`BIN_TO_NUM(expr [, expr ]... )`

示例 `SELECT BIN_TO_NUM(1,0,1,0) FROM DUAL`

### BITAND

`BITAND(expr1, expr2)`

返回 NUMBER。

示例 `SELECT BITAND(6,3) FROM DUAL`

### CARDINALITY

`CARDINALITY(nested_table)`

返回 NUMBER。

示例 `SELECT product_id, CARDINALITY(ad_textdocs_ntab) cardinality FROM print_media ORDER BY product_id`

### CAST

`CAST({ expr | MULTISET (subquery) } AS type_name [ DEFAULT return_value ON CONVERSION ERROR ] [, fmt [, 'nlsparam' ] ])`

示例 `SELECT CAST('22-OCT-1997' AS TIMESTAMP WITH LOCAL TIME ZONE) FROM DUAL`

### CEIL

`CEIL(n)`

示例 `SELECT order_total, CEIL(order_total) FROM orders WHERE order_id = 2434`

### CHARTOROWID

`CHARTOROWID(char)`

示例 `SELECT last_name FROM employees WHERE ROWID = CHARTOROWID('AAAFd1AAFAAAABSAA/')`

### CHR

`CHR(n [ USING NCHAR_CS ])`

示例 `SELECT CHR(67)||CHR(65)||CHR(84) "Dog" FROM DUAL`

### COALESCE

`COALESCE(expr [, expr ]...)`

示例 `SELECT product_id, list_price, min_price, COALESCE(0.9*list_price, min_price, 5) "Sale" FROM product_information WHERE supplier_id = 102050 ORDER BY product_id`

### COLLATION

`COLLATION(expr)`

返回 VARCHAR2。

示例 `SELECT COLLATION(name), COLLATION(id) FROM id_table`

### COMPOSE

`COMPOSE(char)`

示例 `SELECT COMPOSE( 'o' || UNISTR('\0308') ) FROM DUAL`

### CONCAT

`CONCAT(char1, char2)`

示例 `SELECT CONCAT(CONCAT(last_name, '''s job category is '), job_id) "Job" FROM employees WHERE employee_id = 152`

### CONVERT

`CONVERT(char, dest_char_set[, source_char_set ])`

示例 `SELECT CONVERT('Ä Ê Í Õ Ø A B C D E ', 'US7ASCII', 'WE8ISO8859P1') FROM DUAL`

### CON_DBID_TO_ID

`CON_DBID_TO_ID(container_dbid)`

返回 NUMBER。

示例 `SELECT CON_DBID_TO_ID(2256797992) "Container ID" FROM DUAL`

### CON_GUID_TO_ID

`CON_GUID_TO_ID(container_guid)`

返回 NUMBER。

示例 `SELECT CON_GUID_TO_ID(HEXTORAW('D990F4BD938865C1E04305B4F00ACA18')) "Container ID" FROM DUAL`

### CON_NAME_TO_ID

`CON_NAME_TO_ID(container_name)`

返回 NUMBER。

示例 `SELECT CON_NAME_TO_ID('SALESPDB') "Container ID" FROM DUAL`

### CON_UID_TO_ID

`CON_UID_TO_ID(container_uid)`

返回 NUMBER。

示例 `SELECT CON_UID_TO_ID(2256797992) "Container ID" FROM DUAL`

### COS

`COS(n)`

数值参数为 BINARY_FLOAT 时结果提升为 BINARY_DOUBLE；其他数值输入保留其数值类型。

示例 `SELECT COS(180 * 3.14159265359/180) "Cosine of 180 degrees" FROM DUAL`

### COSH

`COSH(n)`

数值参数为 BINARY_FLOAT 时结果提升为 BINARY_DOUBLE；其他数值输入保留其数值类型。

示例 `SELECT COSH(0) "Hyperbolic cosine of 0" FROM DUAL`

### CURRENT_DATE

`CURRENT_DATE`

示例 `SELECT SESSIONTIMEZONE, CURRENT_DATE FROM DUAL`

### CURRENT_TIMESTAMP

`CURRENT_TIMESTAMP [ (precision) ]`

返回 TIMESTAMP WITH TIME ZONE。

示例 `SELECT SESSIONTIMEZONE, CURRENT_TIMESTAMP FROM DUAL`

### DBTIMEZONE

`DBTIMEZONE`

返回当前时区的字符表示，可为偏移量或地区名。

示例 `SELECT DBTIMEZONE FROM DUAL`

### DECODE

`DECODE(expr, search, result [, search, result ]... [, default ])`

示例 `SELECT product_id, DECODE (warehouse_id, 1, 'Southlake', 2, 'San Francisco', 3, 'New Jersey', 4, 'Seattle', 'Non domestic') "Location" FROM inventories WHERE product_id < 1775 ORDER BY product_id, "Location"`

### DECOMPOSE

`DECOMPOSE( string [, { 'CANONICAL' | 'COMPATIBILITY' } ] )`

示例 `SELECT DECOMPOSE ('Châteaux') FROM DUAL`

### DEPTH

`DEPTH(correlation_integer)`

返回 NUMBER。

示例 `SELECT PATH(1), DEPTH(2) FROM RESOURCE_VIEW WHERE UNDER_PATH(res, '/sys/schemas/OE', 1)=1 AND UNDER_PATH(res, '/sys/schemas/OE', 2)=1`

### DUMP

`DUMP(expr[, return_fmt [, start_position [, length ] ] ])`

返回 VARCHAR2。

示例 `SELECT DUMP('abc', 1016) FROM DUAL`

### EXISTSNODE

`EXISTSNODE(XMLType_instance, XPath_string [, namespace_string ])`

返回 NUMBER。

示例 `SELECT warehouse_id, warehouse_name FROM warehouses WHERE EXISTSNODE(warehouse_spec, '/Warehouse/Docks') = 1 ORDER BY warehouse_id`

### EXP

`EXP(n)`

数值参数为 BINARY_FLOAT 时结果提升为 BINARY_DOUBLE；其他数值输入保留其数值类型。

示例 `SELECT EXP(4) "e to the 4th power" FROM DUAL`

### EXTRACT (XML)

`EXTRACT(XMLType_instance, XPath_string [, namespace_string ])`

示例 `SELECT warehouse_name, EXTRACT(warehouse_spec, '/Warehouse/Docks') "Number of Docks" FROM warehouses WHERE warehouse_spec IS NOT NULL ORDER BY warehouse_name`

### EXTRACT (datetime)

`EXTRACT( { YEAR | MONTH | DAY | HOUR | MINUTE | SECOND | TIMEZONE_HOUR | TIMEZONE_MINUTE | TIMEZONE_REGION | TIMEZONE_ABBR } FROM { expr } )`

示例 `SELECT EXTRACT(month FROM order_date) "Month", COUNT(order_date) "No. of Orders" FROM orders GROUP BY EXTRACT(month FROM order_date) ORDER BY "No. of Orders" DESC, "Month"`

# Information Functions · CHARSET 至 VERSION

> 在 MariaDB 13.0.2 查 Information Functions 的参数、写法或返回结果时读。

### CHARSET

`CHARSET(str)`

该示例返回 `latin1`。

示例 `SELECT CHARSET('abc')`

### COERCIBILITY

`COERCIBILITY(str)`

该示例返回 `0`。

示例 `SELECT COERCIBILITY('abc' COLLATE latin1_swedish_ci)`

### COLLATION

`COLLATION(str)`

该示例返回 `latin1_swedish_ci`。

示例 `SELECT COLLATION('abc')`

### CONNECTION_ID

`CONNECTION_ID()`

该示例返回 `3`。

示例 `SELECT CONNECTION_ID()`

### CURRENT_ROLE

`CURRENT_ROLE, CURRENT_ROLE()`

示例 `SELECT CURRENT_ROLE`

### CURRENT_USER

`CURRENT_USER, CURRENT_USER()`

示例 `select user(),current_user()`

### DATABASE

`DATABASE() SCHEMA()`

该示例返回 `NULL`。

示例 `SELECT DATABASE()`

### DECODE_HISTOGRAM

`DECODE_HISTOGRAM(hist_type,histogram)`

示例 `SELECT db_name,table_name,column_name,hist_type, hex(histogram),decode_histogram(hist_type,histogram) FROM mysql.column_stats WHERE db_name='test' and table_name='origin'`

### DEFAULT

`DEFAULT(col_name)`

示例 `SELECT i FROM t WHERE i != DEFAULT(i)`

### FOUND_ROWS

`FOUND_ROWS()`

该示例返回 `8`。

示例 `SELECT FOUND_ROWS()`

### LAST_VALUE

`LAST_VALUE(expr,[expr,...])`

### ROWNUM

`ROWNUM()`

示例 `SELECT * from t1 LIMIT 10`

### ROW_COUNT

`ROW_COUNT()`

该示例返回 `3`。

示例 `SELECT ROW_COUNT()`

### SCHEMA

`SCHEMA()`

### SESSION_USER

`SESSION_USER()`

### SYSTEM_USER

`SYSTEM_USER()`

### USER

`USER()`

示例 `SELECT USER(),CURRENT_USER()`

### VERSION

`VERSION()`

该示例返回 `10.4.7-MariaDB`。

示例 `SELECT VERSION()`

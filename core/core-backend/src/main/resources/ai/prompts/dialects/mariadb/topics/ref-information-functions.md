# Information Functions · CHARSET 至 VERSION

> 查看 MariaDB 产品版本、连接编号、登录身份、当前数据库、字符集或上条语句行数时读。

### CHARSET

`CHARSET(str)`

返回参数的字符集；普通字符串字面量受连接设置影响。

示例 `SELECT CHARSET(_latin1'abc')` 返回 latin1。

### COERCIBILITY

`COERCIBILITY(str)`

该示例返回 `0`。

示例 `SELECT COERCIBILITY(_latin1'abc' COLLATE latin1_swedish_ci)`

### COLLATION

`COLLATION(str)`

返回参数使用的排序规则。

示例 `SELECT COLLATION(_latin1'abc' COLLATE latin1_swedish_ci)` 返回 latin1_swedish_ci。

### CONNECTION_ID

`CONNECTION_ID()`

返回当前连接编号，随连接而变。

示例 `SELECT CONNECTION_ID()`

### CURRENT_ROLE

`CURRENT_ROLE, CURRENT_ROLE()`

示例 `SELECT CURRENT_ROLE`

### CURRENT_USER

`CURRENT_USER, CURRENT_USER()`

示例 `select user(),current_user()`

### DATABASE

`DATABASE() SCHEMA()`

返回当前默认数据库名；未选择数据库时返回 NULL。

示例 `SELECT DATABASE()`

### DECODE_HISTOGRAM

`DECODE_HISTOGRAM(hist_type,histogram)`

示例 `SELECT db_name,table_name,column_name,hist_type, hex(histogram),decode_histogram(hist_type,histogram) FROM mysql.column_stats WHERE db_name='test' and table_name='origin'`

### DEFAULT

`DEFAULT(col_name)`

示例 `SELECT i FROM t WHERE i != DEFAULT(i)`

### FOUND_ROWS

`FOUND_ROWS()`

结果取决于同一连接的先前语句。连接池中的前一次查询可能使用另一个连接；按筛选条件统计业务行数可直接用 COUNT(*)。

示例 `SELECT FOUND_ROWS()`

### LAST_VALUE

`LAST_VALUE(expr[,expr,...])` 返回参数列表中的最后一个值，包括 NULL。分区窗口的 LAST_VALUE 另见窗口专题。

### ROWNUM

`ROWNUM()`

10.6.1 起 ROWNUM() 返回当前已接受的行序号，早于当前层的排序。稳定排序后分页见分页专题。

### ROW_COUNT

`ROW_COUNT()`

返回同一连接先前语句的影响行数。普通返回行集的 SELECT 之后，ROW_COUNT() 为 -1。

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

返回包含当前 MariaDB 发行版本的字符串。只知道协议类型时，应先确认服务端版本再选用特定版本功能。

示例 `SELECT VERSION()`

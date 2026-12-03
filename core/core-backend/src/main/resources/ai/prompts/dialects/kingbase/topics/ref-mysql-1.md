# MySQL模式 · ADDDATE（MySQL模式） 至 MAKE_SET（MySQL模式）

> 查询 KingbaseES V8 的 MySQL 兼容模式函数，或判断 CONCAT 遇到 NULL 时的结果时读。

这些签名来自 KingbaseES V8 的 MySQL 兼容模式。
DataEase 单源默认按 PostgreSQL 生成。即使已知是 MySQL 模式，仍优先选 PostgreSQL 写法。
PG 写法无法解决当前问题时，再核实版本与模式，考虑本篇函数。计算字段需从编辑器的公式清单选函数并绑定实际字段。

### ADDDATE（MySQL模式）

`adddate(n, interval)`

返回date。

示例 `SELECT ADDDATE(date'2022-04-01',interval '1' week)`

### ADDTIME（MySQL模式）

`addtime(n1，n2)`

返回date。

示例 `SELECT ADDTIME(date'2020-01-01',time'12:00:00') "ADDTIME"`

### CHAR（MySQL模式）

`char(expr1 [,expr2, ...] [, using charset_name])`

示例 `SELECT CHAR(54992, 47610, '54992','47610',54992.123456, 47610.123456,5.4992E4,4.761E4 using 'gbk')`

### CONCAT（MySQL模式）

`concat(str [, str ...])`

任一参数为 NULL 时返回 NULL。参数含 binary、varbinary 或 bytea 时，结果类型为 varbinary，其他情况为 text。

示例 `SELECT concat('abcde',2, NULL, 22)`

### CONVERT_TZ（MySQL模式）

`convert_tz(dt,from_tz,to_tz)`

示例 `SELECT CONVERT_TZ(date'2000-01-01','+0:00','+1:00') "CONVERT_TZ"`

### CONVERT（MySQL模式）

`convert(expr，type)`

示例 `SELECT CONVERT('123', char(100)) AS res`

### CURDATE（MySQL模式）

`curDate()`

示例 `SELECT curDate()`

### CURRENT_TIMESTAMP（MySQL模式）

`current_timestamp([n])`

示例 `SELECT CURRENT_TIMESTAMP() "CURRENT_TIMESTAMP"`

### CURRENT_TIME（MySQL模式）

`current_time([n])`

示例 `SELECT CURRENT_TIME() "CURRENT_TIME"`

### CURTIME（MySQL模式）

`curtime()`

示例 `SELECT curtime()`

### DATEDIFF（MySQL模式）

`datediff(n1,n2)`

示例 `SELECT DATEDIFF(DATE'2022-01-02',TIME'10:00:00') "DATEDIFF"`

### DATE_ADD（MySQL模式）

`date_add(n, interval)`

返回date。

示例 `SELECT DATE_ADD(date'2024-05-08',interval '1' week)`

### DATE_SUB（MySQL模式）

`date_sub(n,interval)`

返回date。

示例 `SELECT DATE_SUB(date'2022-03-10' , interval '2-4' year_month)`

### DAYNAME（MySQL模式）

`dayname(n)`

示例 `SELECT DAYNAME(DATE'2022-01-02') "DAYNAME"`

### DAYOFMONTH（MySQL模式）

`dayofmonth(n)`

示例 `SELECT DAYOFMONTH(DATE'2022-01-02') "DAYOFMONTH"`

### DAYOFWEEK（MySQL模式）

`dayofweek(n)`

示例 `SELECT DAYOFWEEK(DATE'2022-01-02') "DAYOFWEEK"`

### DAYOFYEAR（MySQL模式）

`dayofyear(n)`

示例 `SELECT DAYOFYEAR(DATE'2022-01-02') "DAYOFYEAR"`

### DAY（MySQL模式）

`day(n)`

示例 `SELECT DAY(TIME'2:00:00') "DAY"`

### DEFAULT（MySQL模式）

`DEFAULT(col_name)`

示例 `SELECT DEFAULT(b) FROM t1`

### EXPORT_SET（MySQL模式）

`EXPORT_SET(bits,on,off,separator,number_of_bits)`

返回字符串。

示例 `SELECT EXPORT_SET(6,'1','0',',',5)`

### EXTRACT（MySQL模式）

`EXTRACT( ['] unit ['] from source)`

示例 `SELECT EXTRACT(day FROM date'2022-01-02')`

### FIELD（MySQL模式）

`field(val, val1, val2, val3,…)`

示例 `SELECT field('Bb', 'Aa', 'BB', 'Cc', 'Bb', 'Ff')`

### FIND_IN_SET（MySQL模式）

`FIND_IN_SET(str, { strlist | oid } )`

示例 `SELECT FIND_IN_SET('b','a,b,c,d')`

### FORMAT_PICO_TIME（MySQL模式）

`format_pico_time(n)`

示例 `SELECT FORMAT_PICO_TIME(1000000) "FORMAT_PICO_TIME"`

### FROM_BASE64（MySQL模式）

`from_base64(string text)`

示例 `SELECT from_base64(to_base64('abc'))`

### FROM_DAYS（MySQL模式）

`from_days(n)`

示例 `SELECT FROM_DAYS(10000) "FROM_DAYS"`

### FROM_UNIXTIME（MySQL模式）

`from_unixtime(n [, 'format'])`

返回timestamp。

示例 `SELECT FROM_UNIXTIME(0) "FROM_UNIXTIME"`

### GET_FORMAT（MySQL模式）

`get_format(date,'format')`

示例 `SELECT GET_FORMAT('date','EUR') "GET_FORMAT"`

### GROUP_CONCAT（MySQL模式）

`GROUP_CONCAT([DISTINCT] expr [,expr ...] [ORDER BY order_expr [ASC | DESC] [,order_expr...]] [SEPARATOR str_val])`

示例 `SELECT sname, GROUP_CONCAT(score SEPARATOR '') AS scores FROM student GROUP BY sname`

### HOUR（MySQL模式）

`hour(n)`

示例 `SELECT HOUR(DATE'2022-01-02') "HOUR"`

### IFNULL（MySQL模式）

`ifnull(expr1, expr2)`

示例 `SELECT ifnull(createdt,2) FROM t1`

### ISNULL（MySQL模式）

`isnull(expr)`

示例 `SELECT isnull(10)`

### JSON_ARRAYAGG（MySQL模式）

`JSON_ARRAYAGG(col_or_expr)`

### JSON_ARRAY（MySQL模式）

`JSON_ARRAY ( [{value_expression} [, ...] ] )`

示例 `SELECT JSON_ARRAY(1, "abc", NULL, TRUE, CURTIME())`

### JSON_OBJECTAGG（MySQL模式）

`JSON_OBJECTAGG(key,value）`

### JSON_OBJECT（MySQL模式）

`JSON_OBJECT([key,value[,key,value,…]])`

示例 `SELECT JSON_OBJECT('id', 87, 'name', 'carrot')`

### JSON_TABLE（MySQL模式）

`JSON_TABLE( expr, path COLUMNS (column_list) ) [AS] alias`

`column[, column][, ...]`

`name FOR ORDINALITY | name type PATH string path [on_error] [on_empty] | name type EXISTS PATH string path | NESTED [PATH] path COLUMNS (column_list)`

`{NULL | ERROR | DEFAULT json_string} ON ERROR`

`{NULL | ERROR | DEFAULT json_string} ON EMPTY`

### JSON_VALUE（MySQL模式）

`JSON_VALUE(json_doc,path[RETURNING type] [{NULL | ERROR | DEFAULT value} ON EMPTY] [{NULL | ERROR | DEFAULT value} ON ERROR])`

返回字符串。

示例 `SELECT JSON_VALUE('{"fname":"Joe","lname":"Palmer"}','$.fname')`

### LAST_INSERT_ID（MySQL模式）

`last_insert_id([expr])`

示例 `SELECT last_insert_id()`

### LOCALTIMESTAMP（MySQL模式）

`localtimestamp([n])`

示例 `SELECT LOCALTIMESTAMP() "LOCALTIMESTAMP"`

### LOCALTIME（MySQL模式）

`localtime([n])`

示例 `SELECT LOCALTIME() "LOCALTIME"`

### LOCATE（MySQL模式）

`locate(substr, str [, pos] )`

示例 `SELECT locate('bc', 'abc,ABC,bcd,BCD')`

### MAKEDATE（MySQL模式）

`makedate(year,dayofyear)`

示例 `SELECT MAKEDATE(2000.7,1) "MAKEDATE"`

### MAKETIME（MySQL模式）

`maketime(hour,minute,second)`

示例 `SELECT MAKETIME(12,1,1) "MAKETIME"`

### MAKE_SET（MySQL模式）

`MAKE_SET(bits,oid)`

示例 `SELECT MAKE_SET(6,16393)`

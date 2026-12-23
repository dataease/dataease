# 内置函数 · GROUPING_ID 至 LOG

> 在 KingbaseES V8 核对数据库连接权限、表列访问权限，或查询 GROUPING_ID 至 LOG 的内置函数时读。

### GROUPING_ID

`grouping_id(args...)`

示例 `SELECT make, model, GROUPING_ID(make,model), sum(sales) FROM items_sold GROUP BY ROLLUP(make,model)`

### GROUP_CONCAT

`GROUP_CONCAT([DISTINCT] col [ORDER BY col ] [SEPARATOR str_val])`

示例 `SELECT group_concat(a) FROM group_concat_test`

### HAS_ANY_COLUMN_PRIVILEGE

`has_any_column_privilege( [ user,] table, privilege)`

示例 `SELECT has_any_column_privilege('tbl', 'INSERT, UPDATE, REFERENCES')`

### HAS_COLUMN_PRIVILEGE

`has_column_privilege( [ user,] table, column, privilege)`

示例 `SELECT has_column_privilege(9999,'nosuchcol','SELECT')`

### HAS_DATABASE_PRIVILEGE

`has_database_privilege( [ user,] database, privilege)`

示例 `SELECT has_database_privilege(current_database(), 'CONNECT')`。
返回当前角色是否有该库的连接权限。会话权限检查使用原生 SQL；计算字段需按已绑定字段和公式函数校验。

### HAS_FOREIGN_DATA_WRAPPER_PRIVILEGE

`has_foreign_data_wrapper_privilege( [ user,] fdw, privilege)`

示例 `SELECT has_foreign_data_wrapper_privilege('foo', 'USAGE')`

### HAS_FUNCTION_PRIVILEGE

`has_function_privilege( [ user,] function, privilege)`

示例 `SELECT has_function_privilege('joeuser', 'myfunc(int, text)', 'execute')`

### HAS_LANGUAGE_PRIVILEGE

`has_language_privilege( [ user,] language, privilege)`

### HAS_PACKAGE_PRIVILEGE

`has_package_privilege( [ user,] package, privilege)`

示例 `SELECT has_package_privilege('pkg1','execute')`

### HAS_SCHEMA_PRIVILEGE

`has_schema_privilege( [ user,] schema, privilege)`

示例 `SELECT has_schema_privilege('public', 'USAGE')`

### HAS_SEQUENCE_PRIVILEGE

`has_sequence_privilege( [ user,] sequence, privilege)`

示例 `SELECT has_sequence_privilege('x_seq', 'SELECT')`

### HAS_SERVER_PRIVILEGE

`has_server_privilege( [ user,] server, privilege)`

示例 `SELECT has_server_privilege('regress_test_role',(SELECT oid FROM sys_foreign_server WHERE srvname='s8'), 'USAGE')`

### HAS_TABLESPACE_PRIVILEGE

`has_tablespace_privilege( [ user,] tablespace, privilege)`

示例 `SELECT has_tablespace_privilege('mytsp', 'CREATE')`

### HAS_TABLE_PRIVILEGE

`has_table_privilege( [ user,] table, privilege)`

示例 `SELECT has_table_privilege('myschema.mytable', 'SELECT')`

### HAS_TYPE_PRIVILEGE

`has_type_privilege( [ user,] type, privilege)`

示例 `SELECT has_type_privilege('int8', 'USAGE')`

### HEIGHT

`height(box)`

示例 `SELECT height(box '((0,0),(1,1))')`

### HEXTORAW

`hextoraw(varchar2)`

示例 `SELECT hextoraw('abcd') FROM DUAL`

### HOST

`host(inet)`

示例 `SELECT host('192.168.1.5/24')`

### HOSTMASK

`hostmask(inet)`

示例 `SELECT hostmask('192.168.23.20/30')`

### IF

`if(expr1 INT兼容类型, expr2 任意类型, expr3 任意类型)`

### IFNULL

`ifnull(expr1, expr2)`

示例 `SELECT ifnull(NULL,'exp2')`

### INET_CLIENT_ADDR

`inet_client_addr()`

示例 `SELECT inet_client_addr()`

### INET_CLIENT_PORT

`inet_client_port()`

示例 `SELECT inet_client_port()`

### INET_MERGE

`inet_merge(inet,inet)`

示例 `SELECT inet_merge('192.168.1.5/24', '192.168.2.5/24')`

### INET_SAME_FAMILY

`inet_same_family(inet, inet)`

示例 `SELECT inet_same_family('192.168.1.5/24', '::1')`

### INET_SERVER_ADDR

`inet_server_addr()`

示例 `SELECT inet_server_addr()`

### INET_SERVER_PORT

`inet_server_port()`

示例 `SELECT inet_server_port()`

### INITCAP

`initcap(string)`

示例 `SELECT initcap('hi THOMAS')`

### INSTR

`instr(expr1 text, expr2 text,[expr3 int[,expr4 int]])`

示例 `SELECT instr('bcaaaaabbc', 'a', -2)`

### INSTRB

`instrb(expr1 text,expr2 text,[expr3 int[,expr4 int]])`

示例 `SELECT instrb('bcaaaaabbc', 'a', -2)`

### ISEMPTY

`isempty(anyrange)`

示例 `SELECT isempty(numrange(1.1,2.2))`

### ISFINITE

`isfinite(date) isfinite(timestamp) isfinite(interval)`

示例 `SELECT isfinite(date '2001-02-16')`

### ISNULL

`isnull(expr1, expr2)`

### ISOPEN

`isopen(path)`

### JUSTIFY_DAYS

`justify_days(interval)`

示例 `SELECT justify_days(interval '35 days')`

### JUSTIFY_HOURS

`justify_hours(interval)`

示例 `SELECT justify_hours(interval '27 hours')`

### JUSTIFY_INTERVAL

`justify_interval(interval)`

示例 `SELECT justify_interval(interval '1 month -1 hour') AS "1 month -1 hour"`

### LAST

`aggregate_function KEEP ( DENSE_RANK LAST ORDER BY expr [ DESC | ASC ] [ NULLS { FIRST | LAST } ] [ , … ] ) [ OVER ( [ query_partition_clause ] ) ] [ FILTER ( WHERE filter_clause ) ]`

`aggregate_function::= MIN | MAX | SUM | AVG | COUNT | VARIANCE | STDDEV`

`query_partition_clause::= PARTITION BY expr [ , … ] 或PARTITION BY ( expr [ , … ] )`

### LASTVAL

`lastval()`

### LAST_DAY

`last_day(date date1)`

返回date。

示例 `SELECT last_day('2013-7-15 12:12:11')`

### LAST_VALUE

`last_value(value any)`

### LCASE

`lcase(string)`

示例 `SELECT LCASE('AAFcdEF') "Change" FROM DUAL`

### LEAST

`least(value[,...])`

示例 `SELECT least(3,5,9,2,1) FROM dual`

### LEFT

`left(str text, n int)`

返回字符串。

示例 `SELECT left('abcde',2)`

### LENGTH

`length(string)`

示例 `SELECT LENGTH('CANDIDE') "Length in characters" FROM DUAL`

### LENGTHB

`lengthb(string text )`

示例 `SELECT LENGTHB('1001'::bit) bit_lengthb, lengthb('100111111110000000000000000000000000001111'::bytea) bytea_lengthb FROM DUAL`

### LN

`ln({dp|numeric})`

示例 `SELECT LN(95) "Natural log of 95" FROM DUAL`

### LNNVL

`lnnvl(condition)`

示例 `SELECT lnnvl(true)`

### LOCALTIME

`localtime`

示例 `SELECT localtime`

### LOCALTIMESTAMP

`localtimestamp()`

返回timestamp。

示例 `SELECT localtimestamp`

### LOG

`log({dp|numeric}) log(n2 numeric, n1 numeric)`

返回NUMBER。

示例 `SELECT LOG(10,100) "Log base 10 of 100" FROM DUAL`

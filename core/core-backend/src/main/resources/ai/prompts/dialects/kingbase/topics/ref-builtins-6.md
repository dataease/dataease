# 内置函数 · SYS_GET_FUNCTION_IDENTITY_ARGUME 至 TO_DATE

> 在 KingbaseES V8 查询视图定义、函数签名、表大小或 SYS_GUID 返回类型时读。

### SYS_GET_FUNCTION_IDENTITY_ARGUMENTS

`sys_get_function_identity_arguments (func_oid)`

### SYS_GET_FUNCTION_RESULT

`sys_get_function_result(func_oid)`

### SYS_GET_INDEXDEF

`sys_get_indexdef(index_oid) sys_get_indexdef(index_oid, column_no, pretty_bool)`

### SYS_GET_KEYWORDS

`sys_get_keywords()`

示例 `SELECT sys_get_keywords()`

### SYS_GET_OBJECT_ADDRESS

`sys_get_object_address(type text, name text[], args text[])`

示例 `SELECT sys_get_object_address('function','{public,func_test}','{int}')`

### SYS_GET_PACKAGE_BODY_FUNCTION_DETAIL

`sys_get_package_body_function_detail(schname text, pkgname text)`

示例 `SELECT * FROM sys_get_package_body_function_detail('public','detail_pkg1')`

### SYS_GET_PACKAGE_FUNCTION_DETAIL

`sys_get_package_function_detail(schname text, pkgname text)`

示例 `SELECT * FROM sys_get_package_function_detail('public', 'pkg')`

### SYS_GET_RULEDEF

`sys_get_ruledef(rule_oid) sys_get_ruledef(rule_oid, pretty_bool)`

### SYS_GET_SERIAL_SEQUENCE

`sys_get_serial_sequence(table_name, column_name)`

### SYS_GET_STATISTICSOBJDEF

`sys_get_statisticsobjdef(statobj_oid)`

示例 `SELECT sys_get_statisticsobjdef(oid) FROM sys_statistic_ext WHERE stxname = 'ab1_a_b_stats'`

### SYS_GET_TRIGGERDEF

`sys_get_triggerdef(trigger_oid) sys_get_triggerdef(trigger_oid, pretty_bool)`

示例 `SELECT sys_get_triggerdef(oid) FROM sys_trigger WHERE tgname = 'tri_test_1'`

### SYS_GET_USERBYID

`sys_get_userbyid(role_oid)`

示例 `SELECT sys_get_userbyid(9)`

### SYS_GET_VIEWDEF

`sys_get_viewdef(view_name)`

`sys_get_viewdef(view_name, pretty_bool)`

`sys_get_viewdef(view_oid)`

`sys_get_viewdef(view_oid, pretty_bool)`

`sys_get_viewdef(view_oid, wrap_column_int)`

### SYS_GUID

`sys_guid()`

V8 手册列出该生成函数，返回类型由实例的 `guid_default_return_type` 配置决定（name 或 bytea）。版本未知时先确认函数是否存在和返回类型。调整该配置属于管理员操作。

### SYS_HAS_ROLE

`sys_has_role(user, role, privilege) sys_has_role(role, privilege)`

示例 `SELECT sys_has_role('system', 'usage')`

### SYS_IDENTIFY_OBJECT

`sys_identify_object(catalog_id oid, object_id oid, object_sub_id integer)`

示例 `SELECT * FROM sys_identify_object(1259, 14886, 0)`

### SYS_IDENTIFY_OBJECT_AS_ADDRESS

`sys_identify_object_as_address(catalog_id oid, object_id oid, object_sub_id integer)`

示例 `SELECT * FROM sys_identify_object_as_address(1259, 14886, 0)`

### SYS_INDEXES_SIZE

`sys_indexes_size(regclass)`

示例 `SELECT sys_indexes_size('test')`

### SYS_RELATION_SIZE

`sys_relation_size(relation regclass) sys_relation_size(relation regclass, fork text)`

示例 `SELECT sys_relation_size('test','main')`

### SYS_SIZE_BYTES

`sys_size_bytes(text)`

示例 `SELECT size, sys_size_bytes(size) FROM (VALUES ('1'), ('123bytes'), ('1kB'), ('1MB'), (' 1 GB'), ('1.5 GB '),('1TB'), ('3000 TB'), ('1e6 MB')) x(size)`

### SYS_SIZE_PRETTY

`sys_size_pretty(bigint) sys_size_pretty(numeric)`

示例 `SELECT sys_size_pretty(sys_relation_size('test'))`

### SYS_TABLESPACE_DATABASES

`sys_tablespace_databases(tablespace_oid)`

示例 `SELECT SYS_TABLESPACE_DATABASES(1663)`

### SYS_TABLESPACE_LOCATION

`sys_tablespace_location(tablespace_oid)`

示例 `SELECT SYS_TABLESPACE_LOCATION(1663)`

### SYS_TABLESPACE_SIZE

`sys_tablespace_size(tablespace_oid)`

示例 `SELECT SYS_TABLESPACE_SIZE(1663)`

### SYS_TABLE_IS_VISIBLE

`sys_table_is_visible(table_oid)`

示例 `SELECT sys_table_is_visible(24878)`

### SYS_TABLE_SIZE

`sys_table_size(regclass)`

示例 `SELECT sys_table_size('test')`

### SYS_TOTAL_RELATION_SIZE

`sys_total_relation_size (oid bigint)`

示例 `SELECT sys_total_relation_size (1259)`

### TAN

`tan(n)`

示例 `SELECT TAN(135 * 3.14159265359/180) "Tangent of 135 degrees" FROM DUAL`

### TANH

`tanh(n)`

示例 `SELECT TANH(.5) "Hyperbolic tangent of .5" FROM DUAL`

### TIMEOFDAY

`TIMEOFDAY()`

示例 `SELECT timeofday()`

### TIMESUB

`TIMESUB(head, tail)`

示例 `SELECT timesub('2017-2-28 23:59:1'::timestamptz, '2017-3-1 1:1:1'::timestamptz)`

### TO_ASCII

`to_ascii(string text [, encoding text])`

示例 `SELECT to_ascii('Karel')`

### TO_BINARY_DOUBLE

`to_binary_double( varchar|numeric )`

示例 `SELECT to_binary_double('5.98989')`

### TO_CHAR

`TO_CHAR( { bfile | blob } [, csid ] )`

`TO_CHAR( nchar | clob | nclob )`

`TO_CHAR( { datetime | interval } [, fmt [, 'nlsparam'] ] )`

`TO_CHAR( n [, fmt [, 'nlsparam'] ] )`

`TO_CHAR(varchar,fmt)`

示例 `SELECT TO_CHAR(media_col, 873) FROM media_tab`

### TO_DATE

`TO_DATE( char [, fmt ])`

示例 `SELECT TO_DATE('2000/June', 'YYYY MON') FROM dual`

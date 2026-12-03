# 版本扩展与别名 · ST_MULTIPOLYGONFROMTEXT 至 VEC_TOTEXT

> 在 MariaDB 13.0.2 查版本扩展、别名，或计算向量距离（欧氏或余弦）时读。

### ST_MULTIPOLYGONFROMTEXT

`ST_GeomFromText(wkt[,srid]) ST_GeometryFromText(wkt[,srid]) GeomFromText(wkt[,srid]) GeometryFromText(wkt[,srid]) ST_MultiLineStringFromText(wkt[,srid]) ST_MLineFromText(wkt[,srid]) ST_MPointFromText(wkt[,srid]) ST_MultiPointFromText(wkt[,srid])`

### ST_MULTIPOLYGONFROMWKB

`ST_GeomFromWKB(wkb[,srid]) ST_GeometryFromWKB(wkb[,srid]) GeomFromWKB(wkb[,srid]) GeometryFromWKB(wkb[,srid])`

### ST_POINTFROMGEOHASH

`ST_PointFromGeoHash(geohash, srid)`

示例 `SELECT ST_ASTEXT(ST_POINTFROMGEOHASH("s00twy01mtw037m",0))`

### ST_SIMPLIFY

`ST_Simplify(g, max_distance)`

示例 `SELECT ST_AsText(ST_Simplify(ST_GeomFromText('LINESTRING(0 0,0 2,2 2,2 4,4 4,4 6,6 6)'), 0.5))`

### ST_VALIDATE

`ST_Validate(g)`

示例 `SELECT ST_ASTEXT(ST_VALIDATE(ST_GeomFromText('POINT(1 0)')))`

### SUBSTR_ORACLE

`SUBSTR_ORACLE(s, pos[, len])`

Oracle 兼容的子串提取，位置按字符解释。

### SYS.EXTRACT_SCHEMA_FROM_FILE_NAME

`sys.extract_schema_from_file_name(path)`

示例 `SELECT sys.extract_schema_from_file_name('/usr/local/mysql/data/db/t1.ibd')`

### SYS.EXTRACT_TABLE_FROM_FILE_NAME

`sys.extract_table_from_file_name(path)`

示例 `SELECT sys.extract_table_from_file_name('/usr/local/mysql/data/db/t1.ibd')`

### SYS.FORMAT_BYTES

`sys.format_bytes(double)`

示例 `SELECT sys.format_bytes(1000),sys.format_bytes(1024)`

### SYS.FORMAT_PATH

`sys.format_path(path)`

### SYS.FORMAT_STATEMENT

`sys.format_statement(statement)`

示例 `SELECT sys.format_statement( 'SELECT field1, field2, field3, field4, field5, field6 FROM table1' ) AS formatted_statement`

### SYS.FORMAT_TIME

`sys.format_time(picoseconds)`

### SYS.LIST_ADD

`sys.list_add(list,value)`

### SYS.LIST_DROP

`sys.list_drop(list,value)`

### SYS.PS_IS_ACCOUNT_ENABLED

`sys.ps_is_account_enabled(host,user)`

示例 `SELECT sys.ps_is_account_enabled('localhost', 'root')`

### SYS.PS_IS_CONSUMER_ENABLED

`sys.ps_is_consumer_enabled(consumer)`

示例 `SELECT sys.ps_is_consumer_enabled('global_instrumentation')`

### SYS.PS_IS_INSTRUMENT_DEFAULT_ENABLED

`sys.ps_is_instrument_default_enabled(instrument)`

示例 `SELECT sys.ps_is_instrument_default_enabled('statement/sql/select')`

### SYS.PS_IS_INSTRUMENT_DEFAULT_TIMED

`sys.ps_is_instrument_default_timed(instrument)`

示例 `SELECT sys.ps_is_instrument_default_timed('statement/sql/select')`

### SYS.PS_IS_THREAD_INSTRUMENTED

`sys.ps_is_thread_instrumented(connection_id)`

示例 `SELECT sys.ps_is_thread_instrumented(CONNECTION_ID())`

### SYS.PS_THREAD_ACCOUNT

`sys.ps_thread_account(thread_id)`

示例 `SELECT sys.ps_thread_account(sys.ps_thread_id(CONNECTION_ID()))`

### SYS.PS_THREAD_ID

`sys.ps_thread_id(connection_id)`

示例 `SELECT sys.ps_thread_id(3)`

### SYS.PS_THREAD_STACK

`sys.ps_thread_stack(thread_id, verbose)`

### SYS.PS_THREAD_TRX_INFO

`sys.ps_thread_trx_info(thread_id)`

### SYS.QUOTE_IDENTIFIER

`sys.quote_identifier(str)`

示例 `SELECT sys.quote_identifier("Identifier with spaces")`

### SYS.SYS_GET_CONFIG

`sys.sys_get_config(name,default)`

示例 `SELECT sys.sys_get_config('ps_thread_trx_info.max_length',NULL)`

### SYS.VERSION_MAJOR

`sys.version_major()`

### SYS.VERSION_MINOR

`sys.version_minor()`

### SYS.VERSION_PATCH

`sys.version_patch()`

### TO_NUMBER

`TO_NUMBER(number_or_string_subject) TO_NUMBER(string_subject,string_format)`

示例 `SELECT TO_NUMBER('100.00')`

### TRIM_ORACLE

`TRIM_ORACLE([{BOTH | LEADING | TRAILING} [remstr] FROM] str), TRIM_ORACLE([remstr FROM] str)`

Oracle 兼容语义，特别留意空字符串与 NULL。

### TRUNC

`TRUNC(date[,fmt])`

示例 `SELECT TRUNC('2025-09-24 12:43','DD')`

### UUIDV4

`UUID_v4()`

### UUIDV7

`UUID_v7()`

### UUID_V4

`UUID_v4()`

生成随机 UUID。每次求值可能不同。

### UUID_V7

`UUID_v7()`

生成带时间顺序的 UUID。每次求值可能不同。

### VALUES OR VALUE

`VALUE(col_name)`

### VEC_DISTANCE

`VEC_DISTANCE(a,b)`

距离度量由向量索引的距离设置决定；未索引的常量请显式指定度量。

示例 `SELECT id FROM v ORDER BY VEC_DISTANCE(v, x'6ca1d43e9df91b3fe580da3e1c247d3f147cf33e') LIMIT 10`

### VEC_DISTANCE_COSINE

`VEC_DISTANCE_COSINE(a,b)`

计算等长非零向量的余弦距离，值越小方向越相近。正交单位向量的距离为 1。13.0.2 对 [1,0] 与零向量 [0,0] 返回 0，应在排名前过滤零向量。

示例 `SELECT VEC_DISTANCE_COSINE(vec_fromtext('[1,2,3]'), vec_fromtext('[3,5,7]'))`

### VEC_DISTANCE_EUCLIDEAN

`VEC_DISTANCE_EUCLIDEAN(a,b)`

计算等长向量的欧氏距离；[1,0] 与 [1,1] 的结果为 1。13.0.2 的异维输入 [1] 与 [0,1] 返回 NULL。

### VEC_FROMTEXT

`VEC_FromText(s)`

将含数字的 JSON 数组文本转换为二进制向量。

示例 `SELECT HEX(vec_fromtext('[1,2,3]'))`

### VEC_TOTEXT

`VEC_ToText(v)`

将向量二进制值显示为带方括号的数字列表。

示例 `SELECT VEC_ToText(x'e360d63ebe554f3fcdbc523f4522193f5236083d')`

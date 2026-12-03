# 内置函数 · CONVERT 至 GROUPING

> 在 KingbaseES V8 查相关系数、协方差、空值计数、累计分布、编码、日期或会话函数时读。

### CONVERT

`convert(string bytea,src_encoding name,dest_encoding name)`

示例 `SELECT CONVERT('中国','UTF8','GBK')`

### CONVERT_FROM

`convert_from(string bytea, src_encoding name)`

示例 `SELECT convert_from(’text_in_utf8’,’UTF8’)`

### CONVERT_TO

`convert_to(string text,dest_encoding name)`

示例 `SELECT convert_to(’some text’, ’UTF8’)`

### CORR

`corr(y,x)` 以两个数值都非 NULL 的观测对计算相关系数。线性拟合的斜率与截距见 regression-and-mid。

示例 `SELECT corr(b, a) FROM aggtest`

### COS

`cos(n)`

示例 `SELECT COS(180 * 3.14159265359/180)`

### COSH

`cosh(n)`

示例 `SELECT COSH(0)`

### COT

`cot(n)`

示例 `SELECT cot(1::tinyint)`

### COUNT

{{shared:pg/counts}}

示例 `SELECT count(*) "Total" FROM students`

### COVAR_POP

`covar_pop(Y, X)`

示例 `SELECT covar_pop(b, a) FROM aggtest`

### COVAR_SAMP

`covar_samp(Y, X)`

示例 `SELECT covar_samp(b, a) FROM aggtest`

### CUME_DIST

`cume_dist() cume_dist(args)`

返回NUMBER。

示例 `SELECT CUME_DIST(15500, .05) WITHIN GROUP (ORDER BY salary, commission_pct) "Cume-Dist of 15500" FROM employees`

### CURRENT_DATABASE

`current_database()`

示例 `SELECT current_database()`

### CURRENT_DATE

`current_date()`

示例 `SELECT current_date()`

### CURRENT_QUERY

`current_query()`

示例 `SELECT current_query()`

### CURRENT_SCHEMA

`current_schema()`

示例 `SELECT current_schema()`

### CURRENT_SCHEMAS

`current_schemas(boolean)`

示例 `SELECT current_schemas(true)`

### CURRENT_SETTING

`current_setting(setting_name [, missing_ok])`

示例 `SELECT current_setting('datestyle')`

### CURRENT_TIME

`current_time(precision)`

示例 `SELECT current_time(8)`

### CURRENT_TIMESTAMP

`current_timestamp(precision)`

示例 `SELECT current_timestamp(8)`

### CURRVAL

`currval(regclass)`

### DATE_PART

{{shared:pg/date-part}}

`date_part(text,{timestamp | interval} )`

示例 `SELECT date_part('hour', timestamp '2001-02-16 20:38:40')`

### DATE_TRUNC

`date_trunc(field, source [, time_zone ])`

示例 `SELECT date_trunc('hour', TIMESTAMP '2001-02-16 20:38:40')`

### DAYS_BETWEEN

`days_between(date1,date2)`

返回date。

示例 `SELECT days_between('2020-01-01','2021-01-01')`

### DECODE

`decode(expr,search,result,[search,result, ...] default)`

示例 `SELECT decode(NULL,1,3,NULL,4)`

### DECODING

`decoding(string text,format text)`

示例 `SELECT decoding('MTIzAAE=','base64')`

### DEGREES

`degrees(dp)`

示例 `SELECT degrees(0.5)`

### DIAMETER

`diameter(circle)`

示例 `SELECT diameter(circle '((0,0),2.0)')`

### DIV

`div(y numeric, x numeric)`

示例 `SELECT div(9,4)`

### EMPTY_BLOB

`empty_blob()`

示例 `SELECT empty_blob()`

### EMPTY_CLOB

`empty_clob()`

示例 `SELECT empty_clob()`

### EMPTY_NCLOB

`empty_nclob()`

示例 `SELECT empty_nclob()`

### ENCODE

`encode(data bytea,format text)`

示例 `SELECT encode('123000001','base64')`

### ENUM_FIRST

`enum_first(anyenum)`

示例 `SELECT enum_first(null::rainbow)`

### ENUM_LAST

`enum_last(anyenum)`

示例 `SELECT enum_last(null::rainbow)`

### ENUM_RANGE

`enum_range(anyenum [, anyenum])`

### EVERY

`every(expression)`

示例 `SELECT every(boolcol) FROM table`

### EXISTSNODE

`existsnode(text PASSING [BY { REF | VALUE }] xml [BY { REF | VALUE }]) existsnode(xml_instance xml, xpath text)`

示例 `SELECT existsnode('//town[text() = ''Toronto'']' PASSING BY REF '<towns><town>Bidford-on-Avon</town><town>Cwmbran</town><town>Bristol</town></towns>')`

### EXP

`exp({dp|numeric})`

示例 `SELECT exp(1.0)`

### EXTRACT

`EXTRACT(field FROM source) EXTRACT(xml_instance xml, xpath text)`

返回double。

示例 `SELECT EXTRACT(xml('<行><ID>1</ID></行>'), '/行/ID')`

### EXTRACTVALUE

`extractvalue(xml_instance xml, xpath text [, namespace _text] )`

示例 `SELECT extractvalue('<a><b>b</b></a>','/a/b')`

### FAMILY

`family(inet)`

示例 `SELECT family('::1')`

### FIRST

`aggregate_function KEEP ( DENSE_RANK FIRST ORDER BY expr [ DESC | ASC ] [ NULLS { FIRST | LAST } ] [ , … ] ) [ OVER ( [ query_partition_clause ] ) ] [ FILTER ( WHERE filter_clause ) ]`

`aggregate_function::= MIN | MAX | SUM | AVG | COUNT | VARIANCE | STDDEV`

`query_partition_clause::= PARTITION BY expr [ , … ] 或PARTITION BY ( expr [ , … ] )`

### FIRST_VALUE

`first_value(value any)`

### FLOOR

`floor(n)`

示例 `SELECT FLOOR(42.3)`

### FORMAT

`format(formatstr text [, formatarg "any" [, ...] ])`

示例 `SELECT format('Hello %s', 'World')`

### FORMAT_TYPE

`format_type(type_oid, typemod)`

示例 `SELECT format_type('varchar'::regtype, 42)`

### GENERATE_SERIES

{{shared:pg/series}}

`generate_series(start, stop) generate_series(start, stop, step) generate_series(start, stop, step, interval)`

示例 `SELECT * FROM generate_series(2,4)`

### GENERATE_SUBSCRIPTS

{{shared:pg/subscripts}}

`generate_subscripts(array anyarray, dim int [, reverse boolean] )`

示例 `SELECT generate_subscripts('{NULL,1,NULL,2}'::int[], 1) AS s`

### GETUSERNAME

`getusername()`

示例 `SELECT getusername()`

### GET_BIT

`get_bit(string, offset)`

示例 `SELECT get_bit('Th\000omas'::bytea, 45)`

### GET_BYTE

`get_byte(string, offset)`

示例 `SELECT get_byte('Th\000omas'::bytea, 4)`

### GET_CURRENT_TS_CONFIG

`get_current_ts_config()`

示例 `SELECT get_current_ts_config()`

### GET_DISK_INFO

`get_disk_info(file_path IN TEXT, dev OUT TEXT, mount_point OUT TEXT, size OUT TEXT, used OUT TEXT))`

示例 `SELECT get_disk_info(sys_tablespace_location(1663))`

### GET_LICENSE_VALIDDAYS

`get_license_validdays()`

示例 `SELECT get_license_validdays()`

### GREATEST

`GREATEST(value [, ...])`

示例 `SELECT greatest('abc','abb','aba','bbb')`

### GROUPING

`grouping(args...)`

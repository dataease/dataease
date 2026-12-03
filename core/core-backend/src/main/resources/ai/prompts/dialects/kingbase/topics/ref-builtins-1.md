# 内置函数 · ABBREV 至 CONTAINS

> 按 KingbaseES V8 手册查数组下标、维度和元素定位，或 ABBREV 至 CONTAINS 的数值、几何、文本函数时读。

### ABBREV

`abbrev({inet | cidr})`

### ABS

`abs (n)`

示例 `SELECT abs(-10)`

### ACOS

`acos（n）`

示例 `SELECT acos('0.5')`

### ACOSH

`acosh（n）`

示例 `SELECT acosh(float8 '3')`

### AGE

`age（timestamp[,timestamp]）`

示例 `SELECT age(timestamptz '2013-07-01 12:00:00', timestamptz '2011-03-01 12:00:00')`

### ANY_VALUE

`any_value(expr)`

示例 `SELECT a, any_value(b) FROM t1 GROUP BY a`

### ARRAY_APPEND

`array_append(anyarray, anyelement)`

示例 `SELECT array_append( ARRAY[1,2], 3)`

### ARRAY_CAT

`array_cat(anyarray1, anyarray2)`

示例 `SELECT array_cat( ARRAY[1,2], ARRAY[3,4])`

### ARRAY_DIMS

`array_dims(anyarray)`

示例 `SELECT array_dims( ARRAY[[1,2,3], [4,5,6]])`

### ARRAY_FILL

`array_fill(anyelement, int[], int[])`

示例 `SELECT array_fill( 7, ARRAY[3], ARRAY[2])`

### ARRAY_LENGTH

`array_length(anyarray,int)`

示例 `SELECT array_length( array[1,2,3,4], 1)`

### ARRAY_LOWER

取指定维度的真实下界。示例数组 `[0:1]={7,9}` 从 0 开始。
需要所有元素时可用 `unnest(CAST('[0:1]={7,9}' AS pg_catalog._int4))` 展开成 7、9。
V009R001C010 的 PG、SQL Server 两个模式都接受该 PostgreSQL 写法；空数组产生零行。

`array_lower(anyarray, int)`

示例 `SELECT array_lower( array[1,2,3,4], 1)`

### ARRAY_NDIMS

`array_ndims(anyarray)`

示例 `SELECT array_ndims( ARRAY[[1,2,3], [4,5,6]])`

### ARRAY_POSITION

`array_position(anyarray, anyelement[, int])`

示例 `SELECT array_position( ARRAY['sun', 'mon', 'tue', 'wed', 'thu', 'fri', 'sat'], 'mon')`

### ARRAY_POSITIONS

`array_positions(anyarray, anyelement)`

示例 `SELECT array_positions( ARRAY['A', 'A', 'B', 'A'], 'A')`

### ARRAY_PREPEND

`array_prepend(anyelement, anyarray)`

示例 `SELECT array_prepend( 1, ARRAY[2,3])`

### ARRAY_REMOVE

`array_remove(anyarray, anyelement)`

示例 `SELECT array_remove( ARRAY[1,2,3,2], 2)`

### ARRAY_REPLACE

`array_replace(anyarray, anyelement1, anyelement2)`

示例 `SELECT array_replace( ARRAY[1,2,5,4], 5, 3)`

### ARRAY_TO_STRING

`array_to_string(anyarray, text [, text])`

示例 `SELECT array_to_string( ARRAY[1, 2, 3, NULL, 5],',', '*')`

### ARRAY_TO_TSVECTOR

`array_to_tsvector(text[])`

示例 `SELECT array_to_tsvector('{fat,cat,rat}'::text[])`

### ARRAY_UPPER

`array_upper(anyarray, int)`

示例 `SELECT array_upper( ARRAY[1,8,3,7], 1)`

### ASIN

`asin(n)`

示例 `SELECT ASIN(0.5)`

### ASINH

`asinh(n)`

示例 `SELECT asinh(2)`

### ATAN

`atan(n)`

示例 `SELECT ATAN(0.5)`

### ATAN2

`atan2(n1, n2)`

返回NUMBER。

示例 `SELECT atan2(1,2)`

### ATANH

`atanh(n)`

示例 `SELECT atanh(0.2)`

### AVG

`avg(expression)`

示例 `SELECT avg(score) FROM students`

### BFILENAME

`bfilename('directory','filename')`

### BITAND

`bitand(expr1, expr2)`

示例 `SELECT BITAND(6,3)`

### BITTONUMERIC

`bittonumeric(expr)`

示例 `SELECT bittonumeric('0110')`

### BIT_AND

`bit_and(expression)`

示例 `SELECT bit_and(a) FROM tinyint_fun`

### BIT_LENGTH

`bit_length(string)`

示例 `SELECT bit_length('jose')`

### BIT_OR

`bit_or(expression)`

示例 `SELECT bit_or(a) FROM tinyint_fun`

### BOOL_AND

`bool_and(expression)`

示例 `SELECT bool_and(boolcol) FROM table`

### BOOL_OR

`bool_or(expression)`

示例 `SELECT bool_or(boolcol) FROM table`

### BOUND_BOX

`bound_box(box, box)`

示例 `SELECT bound_box(box '((0,0),(1,1))', box '((3,3),(4,4))')`

### BOX

`box(circle) box(point) box(point, point) box(polygon)`

示例 `SELECT box(circle '((0,0),2.0)')`

### BTRIM

`btrim(string text [,characters text]) btrim(string bytea, bytes bytea)`

示例 `SELECT btrim('\000trim\001'::bytea, '\000\001'::bytea)`

### CARDINALITY

`cardinality(anyarray)`

示例 `SELECT cardinality( ARRAY[[1,2], [3,4]])`

### CAST

`cast(expression AS target_type)`

示例 `SELECT CAST ('2023-02-21' AS DATE)`

### CBRT

`cbrt(dp)`

示例 `SELECT cbrt(27.0)`

### CEIL

`ceil(n)`

示例 `SELECT ceil(-42.8)`

### CEILING

`ceiling({dp|numeric}) ceiling()`

示例 `SELECT ceiling(-95.3)`

### CENTER

`center(object)`

示例 `SELECT center(box '((0,0),(1,2))')`

### CHARACTER_LENGTH

`character_length(string)`

返回字符数。

示例 `SELECT character_length('hello')`

### CHARINDEX

`charindex(sub_str varchar, src_str varchar[, start_location int default 1])`

示例 `SELECT charindex('bar', 'foobarbar', 5)`

### CHARTOROWID

`chartorowid(string)`

示例 `SELECT chartorowid('AAAAAAAAAAPiAAAAAAAAAAB')`

### CHAR_LENGTH

`char_length(string)`

返回字符数。

示例 `SELECT char_length('hello')`

### CHR

`chr(int)`

示例 `SELECT chr(65)`

### CIRCLE

`circle(box) circle(point ,double precision) circle(polygon)`

示例 `SELECT circle(box '((0,0),(1,1))')`

### CLOCK_TIMESTAMP

`clock_timestamp()`

示例 `SELECT clock_timestamp()`

### COALESCE

`COALESCE(value [, ...])`

示例 `SELECT product_id, list_price, min_price, COALESCE(0.9*list_price, min_price, 5) "Sale" FROM product_information WHERE supplier_id = 102050 ORDER BY product_id`

### COL_DESCRIPTION

`col_description(table_oid, column_number)`

示例 `SELECT col_description('comment_test'::regclass, 1) AS comment`

### CONCAT_WS

`concat_ws(sep text,str ” any” [,str ” any” [, ...]])`

示例 `SELECT concat_ws(',','abcde', 2,NULL, 22)`

### CONNECTIONS

`connections()`

示例 `SELECT connections()`

### CONTAINS

`contains(expr1 text,expr2 text [,label Numeric])`

示例 `SELECT CONTAINS('test of contains','contain')`

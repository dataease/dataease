# Apache Doris 3.x 内置函数别名与参数

> 在 Apache Doris 3.x 查询 aggregate functions 的参数、写法或返回值时读。

### ADDDATE

`ADDDATE(date, INTERVAL quantity unit)`

DATE_ADD 的同义写法。

### ANY

`ANY(<expr>)`

与 ANY_VALUE 使用相同参数和返回语义。

### CARDINALITY

`CARDINALITY(<arr>)`

与 ARRAY_SIZE 使用相同参数和返回语义。

### CEILING

`CEILING(<a>[, <d>])`

与 CEIL 使用相同参数和返回语义。

### CHARACTER_LENGTH

`CHARACTER_LENGTH ( <str> )`

与 CHAR_LENGTH 使用相同参数和返回语义。

### DATE_ADD

`DATE_ADD(date, INTERVAL quantity unit)`

为日期增加指定单位的时间间隔。

### DATE_SUB

`DATE_SUB(date, INTERVAL quantity unit)`

从日期减去指定单位的时间间隔。

### DAYOFMONTH

`DAYOFMONTH(date)`

返回日期在当月的日号。

### DCEIL

`DCEIL(<a>[, <d>])`

与 CEIL 使用相同参数和返回语义。

### DEXP

`DEXP(<x>)`

与 EXP 使用相同参数和返回语义。

### DFLOOR

`DFLOOR(<a>[, <d>])`

与 FLOOR 使用相同参数和返回语义。

### DLOG1

`DLOG1(<x>)`

与 LN 使用相同参数和返回语义。

### DLOG10

`DLOG10(<x>)`

与 LOG10 使用相同参数和返回语义。

### DPOW

`DPOW(<a>, <b>)`

与 POW 使用相同参数和返回语义。

### DROUND

`DROUND(<x> [ , <d> ])`

与 ROUND 使用相同参数和返回语义。

### DSQRT

`DSQRT(<a>)`

与 SQRT 使用相同参数和返回语义。

### FPOW

`FPOW(<a>, <b>)`

与 POW 使用相同参数和返回语义。

### GROUP_ARRAY

`GROUP_ARRAY(<expr> [,<max_size>])`

与 COLLECT_LIST 使用相同参数和返回语义。

### GROUP_UNIQ_ARRAY

`GROUP_UNIQ_ARRAY(<expr> [,<max_size>])`

与 COLLECT_SET 使用相同参数和返回语义。

### HIST

`HIST(<expr>[, <num_buckets>])`

与 HISTOGRAM 使用相同参数和返回语义。

### HLL_UNION

`HLL_UNION(<hll>)`

与 HLL_RAW_AGG 使用相同参数和返回语义。

### INET6_ATON

`INET6_ATON(<ipv6_string>)`

与 IPV6_STRING_TO_NUM_OR_NULL 使用相同参数和返回语义。

### INET6_NTOA

`INET6_NTOA(<ipv6_num>)`

与 IPV6_NUM_TO_STRING 使用相同参数和返回语义。

### INET_ATON

`INET_ATON(<ipv4_string>)`

与 IPV4_STRING_TO_NUM_OR_NULL 使用相同参数和返回语义。

### INET_NTOA

`INET_NTOA(<ipv4_num>)`

与 IPV4_NUM_TO_STRING 使用相同参数和返回语义。

### JSONB_EXISTS_PATH

`JSONB_EXISTS_PATH (<json_str>, <path>)`

与 JSON_EXISTS_PATH 使用相同参数和返回语义。

### JSONB_KEYS

`JSONB_KEYS(<str> [, <path>])`

与 JSON_KEYS 使用相同参数和返回语义。

### JSONB_PARSE_NOTNULL_ERROR_TO_INVALID

`JSONB_PARSE_NOTNULL_ERROR_TO_INVALID( <str> )`

与 JSON_PARSE_NOTNULL_ERROR_TO_INVALID 使用相同参数和返回语义。

### JSONB_PARSE_NOTNULL_ERROR_TO_VALUE

`JSONB_PARSE_NOTNULL_ERROR_TO_VALUE(< str >, <default_value>)`

与 JSON_PARSE_NOTNULL_ERROR_TO_VALUE 使用相同参数和返回语义。

### JSONB_PARSE_NULLABLE

`JSONB_PARSE_NULLABLE( <str> )`

与 JSON_PARSE_NULLABLE 使用相同参数和返回语义。

### JSONB_PARSE_NULLABLE_ERROR_TO_INVALID

`JSONB_PARSE_NULLABLE_ERROR_TO_INVALID( <str> )`

与 JSON_PARSE_NULLABLE_ERROR_TO_INVALID 使用相同参数和返回语义。

### JSONB_PARSE_NULLABLE_ERROR_TO_NULL

`JSONB_PARSE_NULLABLE_ERROR_TO_NULL( <str> )`

与 JSON_PARSE_NULLABLE_ERROR_TO_NULL 使用相同参数和返回语义。

### JSONB_PARSE_NULLABLE_ERROR_TO_VALUE

`JSONB_PARSE_NULLABLE_ERROR_TO_VALUE( <str> , <default_value>)`

与 JSON_PARSE_NULLABLE_ERROR_TO_VALUE 使用相同参数和返回语义。

### JSONB_TYPE

`JSONB_TYPE( <json>, <json_path> )`

与 JSON_TYPE 使用相同参数和返回语义。

### JSONB_VALID

`JSONB_VALID( <str> )`

与 JSON_VALID 使用相同参数和返回语义。

### LEFT

`LEFT(<str>, <len>)`

与 STRLEFT 使用相同参数和返回语义。

### NVL

`NVL(<expr1>, <expr2>)`

与 IFNULL 使用相同参数和返回语义。

### POWER

`POWER(<a>, <b>)`

与 POW 使用相同参数和返回语义。

### RAND

`RAND() -- Generates a random number between 0 and 1`

与 RANDOM 使用相同参数和返回语义。

### RIGHT

`RIGHT(<str>, <len>)`

与 STRRIGHT 使用相同参数和返回语义。

### SCHEMA

`SCHEMA()`

与 DATABASE 使用相同参数和返回语义。

### SEQUENCE

`SEQUENCE(<end>)`

与 ARRAY_RANGE 使用相同参数和返回语义。

### SHA

`SHA( <str> )`

与 SHA1 使用相同参数和返回语义。

### SHUFFLE

`SHUFFLE(<array>, <seed>)`

与 ARRAY_SHUFFLE 使用相同参数和返回语义。

### SIZE

`SIZE(<arr>)`

与 ARRAY_SIZE 使用相同参数和返回语义。

### ST_ASWKT

`ST_ASWKT( <geo>)`

与 ST_ASTEXT 使用相同参数和返回语义。

### ST_GEOMFROMTEXT

`ST_GEOMFROMTEXT( <wkt>)`

与 ST_GEOMETRYFROMTEXT 使用相同参数和返回语义。

### ST_GEOMFROMWKB

`ST_GEOMFROMWKB( <wkb>)`

与 ST_GEOMETRYFROMWKB 使用相同参数和返回语义。

### ST_LINESTRINGFROMTEXT

`ST_LINESTRINGFROMTEXT( <wkt>)`

与 ST_LINEFROMTEXT 使用相同参数和返回语义。

### ST_POLYFROMTEXT

`ST_POLYFROMTEXT(wkt)`

ST_POLYGON 的别名，把 WKT 多边形文本解析为几何对象。

### ST_POLYGONFROMTEXT

`ST_POLYGONFROMTEXT(wkt)`

ST_POLYGON 的别名，把 WKT 多边形文本解析为几何对象。

### SUBDATE

`SUBDATE(date, INTERVAL quantity unit)`

DATE_SUB 的同义写法。

### SUBSTR

`SUBSTR(<str>, <pos> [, <len>])`

与 SUBSTRING 使用相同参数和返回语义。

### XXHASH3_64

`XXHASH3_64( <str> [ , <str> ... ] )`

与 XXHASH_64 使用相同参数和返回语义。

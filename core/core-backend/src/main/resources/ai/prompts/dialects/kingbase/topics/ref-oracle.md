# Oracle模式 · ADD_MONTHS（Oracle模式） 至 YEAR（Oracle模式）

> 查询 KingbaseES V8 的 Oracle 兼容模式函数，包括月份偏移、文本拼接及 JSON 函数时读。

以下签名适用于 KingbaseES V8 的 Oracle 兼容模式。
DataEase 单源默认按 PostgreSQL 生成。已知是 Oracle 模式也优先使用 PostgreSQL 写法。
PG 写法无法解决当前问题时，再核实版本与模式，考虑本篇的 Oracle 兼容函数。计算字段在编辑器的公式清单中选择并用实际字段校验。

### ADD_MONTHS（Oracle模式）

`add_months(expr1,expr2)`

返回TIMESTAMP。

示例 `SELECT ADD_MONTHS(date'2012-1-20',-1) AS RESULT`

### CONCAT（Oracle模式）

`concat( text , text )`

拼接两个文本参数。其中一个参数为 NULL 时返回另一个参数。以下示例返回 `abcdekingbase`。

示例 `SELECT concat('abcde','kingbase')`

### JSON_ARRAYAGG（Oracle模式）

`JSON_ARRAYAGG ( [ value_expression ] [ ORDER BY sort_expression ] [ { NULL | ABSENT } ON NULL ] [ RETURNING data_type [ FORMAT JSON [ ENCODING UTF8 ] ] ] )`

示例 `SELECT JSON_ARRAYAGG( f.title ORDER BY f.title ASC) AS film_titles FROM films AS f`

### JSON_ARRAY（Oracle模式）

`JSON_ARRAY ( [ { value_expression [ FORMAT JSON ] } [, ...] ] [ { NULL | ABSENT } ON NULL ] [ RETURNING data_type [ FORMAT JSON [ ENCODING UTF8 ] ] ] )`

`JSON_ARRAY ( [ query_expression ] [ RETURNING data_type [ FORMAT JSON [ ENCODING UTF8 ] ] ] )`

`JSON[ [ { value_expression [ FORMAT JSON ] } [, ...] ] [ { NULL | ABSENT } ON NULL ] [ RETURNING data_type [ FORMAT JSON [ ENCODING UTF8 ] ] ] ]`

示例 `SELECT JSON_ARRAY(f.code,f.title,f.did) AS films FROM films AS f WHERE f.did = 103`

### JSON_EQUAL（Oracle模式）

`JSON_EQUAL(expr1,expr2 [{ERROR|FALSE|TRUE} ON ERROR ])`

示例 `SELECT json_equal(json('{"Name":"John","Age":"16","Name":"John"}'),json('{"Age":"16","Name": "John"}'))`

### JSON_EXISTS（Oracle模式）

`json_exists( context_item, path_expression [ PASSING { value AS varname }[, ...]] [ RETURNING data_type ] [ { TRUE | FALSE | UNKNOWN | ERROR } ON ERROR ] )`

### JSON_OBJECTAGG（Oracle模式）

`json_objectagg( [ { key_expression { VALUE | ':' } value_expression } ] [ { NULL | ABSENT } ON NULL ] [ { WITH | WITHOUT } UNIQUE [ KEYS ] ] [ RETURNING data_type [ FORMAT JSON [ ENCODING UTF8 ] ] ] )`

`json_objectarray( [ { key_expression { VALUE | ':' } value_expression } ] [ { NULL | ABSENT } ON NULL ] [ RETURNING data_type [ FORMAT JSON [ ENCODING UTF8 ] ] ] [ { WITH | WITHOUT } UNIQUE [ KEYS ] ] )`

示例 `SELECT json_objectagg(id : name) FROM t1`

### JSON_OBJECT（Oracle模式）

`JSON_OBJECT ( [ { key_expression { VALUE | ':' } value_expression [ FORMAT JSON [ ENCODING UTF8 ] ] }[, ...] ] [ { NULL | ABSENT } ON NULL ] [ { WITH | WITHOUT } UNIQUE [ KEYS ] ] [ RETURNING data_type [ FORMAT JSON [ ENCODING UTF8 ] ] ] )`

`JSON { [ { key_expression { VALUE | ':' } value_expression [ FORMAT JSON [ ENCODING UTF8 ] ] }[, ...] ] [ { NULL | ABSENT } ON NULL ] [ { WITH | WITHOUT } UNIQUE [ KEYS ] ] [ RETURNING data_type [ FORMAT JSON [ ENCODING UTF8 ] ] ] }`

示例 `SELECT JSON_OBJECT('a' VALUE '1' FORMAT JSON NULL ON NULL WITH UNIQUE KEYS RETURNING text)`

### JSON_QUERY（Oracle模式）

`JSON_QUERY`

### JSON_SCALAR（Oracle模式）

`json_scalar ( expression [ RETURNING json_data_type ] )`

返回json。

示例 `SELECT json_scalar(true )`

### JSON_SERIALIZE（Oracle模式）

`json_serialize ( expression [ FORMAT JSON [ ENCODING UTF8 ] ] [ RETURNING data_type [ FORMAT JSON [ ENCODING UTF8 ] ] ] )`

示例 `SELECT json_serialize('{"a":{"a":"c"}}' RETURNING varchar(10) )`

### JSON_TABLE（Oracle模式）

`json_table ( context_item, path_expression [ AS json_path_name ] [ PASSING { value AS varname } [, ...] ] COLUMNS ( json_table_column [, ...] ) [ PLAN ( json_table_plan ) | PLAN DEFAULT ( { INNER | OUTER } [ , { CROSS | UNION } ] | { CROSS | UNION } [ , { INNER | OUTER } ] ) ] [{ERROR | EMPTY} ON ERROR] )`

### JSON_VALUE（Oracle模式）

`json_value( expression [ format json [ encoding utf8 ] ], json_basic_path_expression [returning json_value_return_type] [{ null|error|default literal} on error] [{ null|error|default literal} on empty] )`

示例 `SELECT json_value('{"a": 1, "b": 2}','$.b' )`

### JSON（Oracle模式）

`json ( expression [ FORMAT JSON [ ENCODING UTF8 ] ] [ { WITH | WITHOUT } UNIQUE [ KEYS ] ] [ RETURNING json_data_type ] )`

返回JSON。

示例 `SELECT json('{"aa":"bb","aa":"cc"}')`

### MOD（Oracle模式）

`n1 MOD n2`

示例 `SELECT id MOD value FROM t1`

### MONTH（Oracle模式）

`month(datetime date)`

示例 `SELECT month('2013-7-15 14:10:30')`

### NLS_INITCAP（Oracle模式）

`nls_initcap(str text [, nlsparam text])`

示例 `SELECT NLS_INITCAP('db test')`

### NLS_LOWER（Oracle模式）

`nls_lower(str text [, nlsparam text])`

示例 `SELECT NLS_LOWER('DB test')`

### NLS_UPPER（Oracle模式）

`nls_upper(str text [, nlsparam text])`

示例 `SELECT NLS_UPPER('db test')`

### REGEXP_REPLACE（Oracle模式）

`REGEXP_REPLACE (source, pattern, replacement [, position [, occurrence [, flag ] ] ] )`

### SYSDATE（Oracle模式）

`SYSDATE`

示例 `SELECT sysdate FROM dual`

### TO_BLOB（Oracle模式）

`to_blob(bfile [, mime_type ]) to_blob(raw)`

示例 `SELECT TO_BLOB(BFILENAME('BFILEDIR', '1.jpg'), 'JPEG') FROM dual`

### TO_CLOB（Oracle模式）

`to_clob(bfile|blob [,charset_oid [,mime_type] ]) to_clob(character)`

示例 `SELECT TO_CLOB(lob_blob, 0, 'JPEG') FROM t1`

### WM_CONCAT（Oracle模式）

`wmsys.wm_concat(column)`

### YEAR（Oracle模式）

`year(text)`

示例 `SELECT year('2021-10-05')`

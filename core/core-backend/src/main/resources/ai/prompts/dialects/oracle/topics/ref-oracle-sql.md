# Oracle SQL 函数 · ANY_VALUE 至 TO_UTC_TIMESTAMP_TZ

> 在 Oracle Database 19c 查 Oracle SQL 函数 的参数、写法或返回结果时读。

### ANY_VALUE

`ANY_VALUE( [ DISTINCT | ALL ] expr )`

示例 `SELECT c.cust_id, ANY_VALUE(cust_last_name), SUM(amount_sold) FROM customers c, sales s WHERE s.cust_id = c.cust_id GROUP BY c.cust_id`

### BITMAP_BIT_POSITION

`BITMAP_BIT_POSITION ( expr )`

返回 NUMBER。

### BITMAP_BUCKET_NUMBER

`BITMAP_BUCKET_NUMBER ( expr )`

返回 NUMBER。

### BITMAP_CONSTRUCT_AGG

`BITMAP_CONSTRUCT_AGG ( expr )`

返回 BLOB。

### BITMAP_COUNT

`BITMAP_BUCKET_NUMBER ( expr )`

返回 NUMBER。

### BITMAP_OR_AGG

`BITMAP_OR_AGG ( expr )`

返回 BLOB。

### CON_ID_TO_CON_NAME

`CON_ID_TO_CON_NAME (container_id)`

输入容器 ID，返回容器名称。

示例 `SELECT CON_ID_TO_CON_NAME(4) "CON_NAME" FROM DUAL`

### CON_ID_TO_DBID

`CON_ID_TO_DBID(container_id)`

返回 NUMBER。

示例 `SELECT CON_ID_TO_DBID(4) FROM DUAL`

### DATAOBJ_TO_MAT_PARTITION

`DATAOBJ_TO_MAT_PARTITION( table, partition_id )`

### DATAOBJ_TO_PARTITION

`DATAOBJ_TO_PARTITION( table, partition_id )`

### JSON_MERGEPATCH

`JSON_MERGEPATCH ( target_expr , patch_expr [ returning_clause ] [ PRETTY ] [ ASCII ] [ TRUNCATE ] [ on_error_clause ] )`

`( ERROR | NULL ) ON ERROR`

Oracle 19c 起支持此函数。默认返回 VARCHAR2(4000)。需要更长的文本结果时可指定 `RETURNING CLOB`，返回二进制结果可指定 `RETURNING BLOB`。

### JSON_SERIALIZE

Oracle 19c 起支持此函数，用于将 JSON 序列化为文本或 UTF-8 编码的 BLOB。

`JSON_SERIALIZE "(" ( expr ) [ JSON_returning_clause ] [ PRETTY ] [ ASCII ] [ TRUNCATE ] [ { NULL | ERROR | EMPTY { ARRAY | OBJECT} } ON ERROR ")"`

### JSON_TRANSFORM

`JSON_TRANSFORM ( input_expr , operation [ , operation ]... [ JSON_TRANSFORM_returning_clause ] )`

`RETURNING ( VARCHAR2 [ ( size [BYTE | CHAR] ) ] | CLOB | BLOB ) [ (ALLOW | DISALLOW) ]`

`removeOp | insertOp | replaceOp | appendOp | setOp | renameOp | keepOp`

`REMOVE pathExpr [ (IGNORE | ERROR) ON MISSING ]`

`INSERT pathExpr = rhsExpr [ ( REPLACE | IGNORE | ERROR) ON EXISTING ] [ ( NULL | IGNORE | ERROR | REMOVE ) ON NULL ]`

`REPLACE pathExpr = rhsExpr [ ( CREATE | IGNORE | ERROR) ON MISSING ] [ ( NULL | IGNORE | ERROR | REMOVE ) ON NULL ]`

`sqlExpr [ FORMAT JSON ]`

`APPEND pathExpr = rhsExpr [ ( CREATE | IGNORE | ERROR) ON MISSING ] [ ( NULL | IGNORE | ERROR) ON NULL ]`

`SET pathExpr = rhsExpr [ (IGNORE | ERROR | REPLACE) ON EXISTING ] [ ( CREATE | IGNORE | ERROR) ON MISSING ] [ ( NULL | IGNORE | ERROR) ON NULL ]`

`RENAME pathExpr WITH stringLiteral [ (IGNORE | ERROR) ON MISSING ]`

`KEEP ( pathExpr [( IGNORE | ERROR ) ON MISSING ] ) ...`

示例 `SELECT JSON_TRANSFORM (jcol, REMOVE '$.ssn') FROM t WHERE ...`

### ROUND_TIES_TO_EVEN (number)

`ROUND_TIES_TO_EVEN ( n [, integer ] )`

示例 `SELECT ROUND_TIES_TO_EVEN (0.05, 1) from DUAL`

### TO_UTC_TIMESTAMP_TZ

`TO_UTC_TIMESTAMP_TZ ( varchar )`

示例 `SELECT TO_UTC_TIMESTAMP_TZ('1998-01-01') FROM DUAL`

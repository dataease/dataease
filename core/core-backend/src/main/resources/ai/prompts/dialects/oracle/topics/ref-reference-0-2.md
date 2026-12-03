# 标量函数 · EXTRACTVALUE 至 JSON_TABLE

> 在 Oracle Database 19c 查 标量函数 的参数、写法或返回结果时读。

### EXTRACTVALUE

`EXTRACTVALUE(XMLType_instance, XPath_string [, namespace_string ])`

示例 `SELECT warehouse_name, EXTRACTVALUE(e.warehouse_spec, '/Warehouse/Docks') "Docks" FROM warehouses e WHERE warehouse_spec IS NOT NULL ORDER BY warehouse_name`

### FEATURE_COMPARE

`FEATURE_COMPARE ( [ schema . ] model mining_attribute_clause AND mining_attribute_clause )`

`USING { * | { [ schema . ] table . * | expr [ [ AS ]alias ] } [, { [ schema . ] table . * | expr [ [ AS ] alias ] } ]... }`

示例 `SELECT 1-FEATURE_COMPARE(esa_wiki_mod USING 'There are several PGA tour golfers from South Africa' text AND USING 'Nick Price won the 2002 Mastercard Colonial Open' text) similarity FROM DUAL`

### FLOOR

`FLOOR(n)`

示例 `SELECT FLOOR(15.7) "Floor" FROM DUAL`

### FROM_TZ

`FROM_TZ(timestamp_value, time_zone_value)`

示例 `SELECT FROM_TZ(TIMESTAMP '2000-03-28 08:00:00', '3:00') FROM DUAL`

### GREATEST

`GREATEST(expr [, expr ]...)`

示例 `SELECT GREATEST('HARRY', 'HARRIOT', 'HAROLD') "Greatest" FROM DUAL`

### HEXTORAW

`HEXTORAW(char)`

示例 `SELECT UTL_RAW.CAST_TO_VARCHAR2(HEXTORAW('4041424344')) FROM DUAL`

### INITCAP

`INITCAP(char)`

返回值沿用输入字符类型。

示例 `SELECT INITCAP('the soap') "Capitals" FROM DUAL`

### INSTR

`{ INSTR | INSTRB | INSTRC | INSTR2 | INSTR4 } (string , substring [, position [, occurrence ] ])`

返回 INTEGER。

示例 `SELECT INSTR('CORPORATE FLOOR','OR', 3, 2) "Instring" FROM DUAL`

### JSON_ARRAY

`JSON_ARRAY ( JSON_ARRAY_content )`

`( JSON_ARRAY_element [ , JSON_ARRAY_element ] ... ) [ JSON_on_null_clause ] [ JSON_returning_clause ] [ STRICT ]`

`expr [ format_clause ]`

`{ NULL | ABSENT } ON NULL`

`RETURNING { VARCHAR2 [( size [BYTE | CHAR] )] | CLOB | BLOB }`

示例 `SELECT JSON_ARRAY ( JSON_OBJECT('percentage' VALUE .50), JSON_ARRAY(1,2,3), 100, 'California', null NULL ON NULL ) "JSON Array Example" FROM DUAL`

### JSON_DATAGUIDE

`JSON_DATAGUIDE (expr [ , format [ , flag ] ])`

返回 CLOB。

示例 `SELECT EXTRACT(YEAR FROM date_loaded) YEAR, JSON_DATAGUIDE(po_document) "DATA GUIDE" FROM j_purchaseorder GROUP BY extract(YEAR FROM date_loaded) ORDER BY extract(YEAR FROM date_loaded) DESC`

### JSON_OBJECT

`JSON_OBJECT ( JSON_OBJECT_content ) JSON | { JSON_OBJECT_content }`

`JSON_OBJECT ( * | entry [ , entry ] ... ) [ JSON_on_null_clause ] [ JSON_returning_clause ] [ STRICT ] [ WITH UNIQUE KEYS ]`

`( regular_entry [ format_clause ] ) | wildcard`

`[ KEY ] expr VALUE expr | expr [ ":" expr ]`

`FORMAT JSON`

`[ id "." ] id "." "*"`

`{ NULL | ABSENT } ON NULL`

`RETURNING { VARCHAR2 [( size [BYTE | CHAR] )] | CLOB | BLOB }`

示例 `SELECT JSON_OBJECT( 'name' : first_name || ' ' || last_name, 'email' : email, 'phone' : phone_number, 'hire_date' : hire_date ) FROM employees WHERE employee_id = 140`

### JSON_QUERY

`JSON_QUERY ( expr [ FORMAT JSON ], JSON_basic_path_expression [ JSON_query_returning_clause ] [ JSON_query_wrapper_clause ] [ JSON_query_on_error_clause ] [ JSON_query_on_empty_clause ] )`

`[ RETURNING JSON_query_return_type ] [ PRETTY ] [ ASCII ]`

`VARCHAR2 [ ( size [BYTE | CHAR] [ TRUNCATE ]) ] | CLOB | BLOB`

`WITHOUT [ ARRAY ] WRAPPER | WITH [ UNCONDITIONAL | CONDITIONAL ] [ ARRAY ] WRAPPER`

`{ ERROR | NULL | EMPTY | EMPTY ARRAY | EMPTY OBJECT } ON ERROR`

`{ ERROR | NULL | EMPTY | EMPTY ARRAY | EMPTY OBJECT } ON EMPTY`

示例 `SELECT JSON_QUERY('{a:100, b:200, c:300}', '$') AS value FROM DUAL`

### JSON_TABLE

`JSON_TABLE ( expr [ FORMAT JSON ] [ , JSON_basic_path_expression ] [ JSON_table_on_error_clause ] [ JSON_table_on_empty_clause ] JSON_columns_clause )`

`{ ERROR | NULL } ON ERROR`

`{ ERROR | NULL } ON EMPTY`

`COLUMNS ( JSON_column_definition [, JSON_column_definition ]... )`

`JSON_exists_column | JSON_query_column | JSON_value_column | JSON_nested_path | ordinality_column`

`column_name [ JSON_value_return_type ] EXISTS PATH JSON_basic_path_expression [ JSON_exists_on_error_clause ] [ JSON_exists_on_empty_clause ]`

`column_name [ JSON_query_return_type ] FORMAT JSON [ JSON_query_wrapper_clause ] PATH JSON_basic_path_expression [ JSON_query_on_error_clause ] [ JSON_query_on_empty_clause ]`

`column_name [ JSON_value_return_type ] PATH JSON_basic_path_expression [ JSON_value_on_error_clause ] [ JSON_value_on_empty_clause ]`

`NESTED PATH JSON_basic_path_expression JSON_columns_clause`

`column_name FOR ORDINALITY`

`JSON_basic_path_expression | JSON_relative_object_access`

`JSON_object_key [ array_step ] ( "." JSON_object_key [ array_step ] )...`

`table_reference (NESTED [PATH]) identifier [ ("." [ JSON_object_key array_step ] ) | ("," JSON_basic_path_expression ) ] [ JSON_table_on_error_clause ] [ JSON_table_on_empty_clause ] JSON_columns_clause`

示例 `SELECT t.* FROM j_purchaseOrder LEFT OUTER JOIN JSON_TABLE(po_document COLUMNS(PONumber, Reference, Requestor)) t ON 1=1`

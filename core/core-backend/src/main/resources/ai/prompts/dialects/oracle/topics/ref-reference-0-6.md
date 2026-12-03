# 标量函数 · VSIZE 至 XMLTRANSFORM

> 在 Oracle Database 19c 查 标量函数 的参数、写法或返回结果时读。

### VSIZE

`VSIZE(expr)`

返回 NUMBER。

示例 `SELECT last_name, VSIZE (last_name) "BYTES" FROM employees WHERE department_id = 10 ORDER BY employee_id`

### WIDTH_BUCKET

`WIDTH_BUCKET (expr, min_value, max_value, num_buckets)`

示例 `SELECT customer_id, cust_last_name, credit_limit, WIDTH_BUCKET(credit_limit, 100, 5000, 10) "Credit Group" FROM customers WHERE nls_territory = 'SWITZERLAND' ORDER BY "Credit Group", customer_id, cust_last_name, credit_limit`

### XMLCAST

`XMLCAST ( value_expression AS datatype )`

### XMLCDATA

`XMLCDATA ( value_expr )`

### XMLCOLATTVAL

`XMLCOLATTVAL (value_expr [ AS { c_alias | EVALNAME value_expr } ] [, value_expr [ AS { c_alias | EVALNAME value_expr } ] ]... )`

示例 `SELECT XMLELEMENT("Emp", XMLCOLATTVAL(e.employee_id, e.last_name, e.salary)) "Emp Element" FROM employees e WHERE employee_id = 204`

### XMLCOMMENT

`XMLCOMMENT ( value_expr )`

示例 `SELECT XMLCOMMENT('OrderAnalysisComp imported, reconfigured, disassembled') AS "XMLCOMMENT" FROM DUAL`

### XMLCONCAT

`XMLCONCAT(XMLType_instance [, XMLType_instance ]...)`

示例 `SELECT XMLCONCAT(XMLELEMENT("First", e.first_name), XMLELEMENT("Last", e.last_name)) AS "Result" FROM employees e WHERE e.employee_id > 202`

### XMLDIFF

`XMLDIFF ( XMLType_document, XMLType_document [ , integer, string ] )`

### XMLELEMENT

`XMLELEMENT ( [ ENTITYESCAPING | NOENTITYESCAPING ] { ( [ NAME ] identifier ) | ( EVALNAME value_expr ) } [ , XML_attributes_clause ] [ , value_expr [ [ AS ] c_alias ]]... )`

`XMLATTRIBUTES ( [ ENTITYESCAPING | NOENTITYESCAPING ] [ SCHEMACHECK | NOSCHEMACHECK ] value_expr [ { [AS] c_alias } | { AS EVALNAME value_expr } ] [, value_expr [ { [AS] c_alias } | { AS EVALNAME value_expr } ] ]... )`

示例 `SELECT XMLELEMENT("Emp", XMLELEMENT("Name", e.job_id||' '||e.last_name), XMLELEMENT("Hiredate", e.hire_date)) as "Result" FROM employees e WHERE employee_id > 200`

### XMLEXISTS

`XMLEXISTS ( XQuery_string [ XML_passing_clause ] )`

`PASSING [ BY VALUE ] expr [ AS identifier ] [, expr [ AS identifier ] ]...`

### XMLFOREST

`XMLFOREST ( value_expr [ AS { c_alias | EVALNAME value_expr } ] [, value_expr [ AS { c_alias | EVALNAME value_expr } ] ]... )`

示例 `SELECT XMLELEMENT("Emp", XMLFOREST(e.employee_id, e.last_name, e.salary)) "Emp Element" FROM employees e WHERE employee_id = 204`

### XMLISVALID

`XMLISVALID ( XMLType_instance [, XMLSchema_URL [, element ]] )`

### XMLPARSE

`XMLPARSE ({ DOCUMENT | CONTENT } value_expr [ WELLFORMED ] )`

示例 `SELECT XMLPARSE(CONTENT '124 <purchaseOrder poNo="12435"> <customerName> Acme Enterprises</customerName> <itemNo>32987457</itemNo> </purchaseOrder>' WELLFORMED) AS PO FROM DUAL`

### XMLPATCH

`XMLPATCH ( XMLType_document, XMLType_document )`

### XMLPI

`XMLPI ( { ( [ NAME ] identifier ) | ( EVALNAME value_expr ) } [ , value_expr ] )`

示例 `SELECT XMLPI(NAME "Order analysisComp", 'imported, reconfigured, disassembled') AS "XMLPI" FROM DUAL`

### XMLQUERY

`XMLQUERY ( XQuery_string [ XML_passing_clause ] RETURNING CONTENT [NULL ON EMPTY] )`

`PASSING [ BY VALUE ] expr [ AS identifier ] [, expr [ AS identifier ] ]...`

### XMLROOT

`XMLROOT ( value_expr, VERSION { value_expr | NO VALUE } [, STANDALONE { YES | NO | NO VALUE } ] )`

示例 `SELECT XMLROOT ( XMLType('<poid>143598</poid>'), VERSION '1.0', STANDALONE YES) AS "XMLROOT" FROM DUAL`

### XMLSEQUENCE

`XMLSEQUENCE( XMLType_instance | sys_refcursor_instance [, fmt ] )`

示例 `SELECT VALUE(p) FROM warehouses w, TABLE(XMLSEQUENCE(EXTRACT(warehouse_spec, '/Warehouse/*'))) p WHERE w.warehouse_name = 'San Francisco'`

### XMLSERIALIZE

`XMLSERIALIZE ( { DOCUMENT | CONTENT } value_expr [ AS datatype ] [ ENCODING xml_encoding_spec ] [ VERSION string_literal ] [ NO INDENT | { INDENT [SIZE = number] } ] [ { HIDE | SHOW } DEFAULTS ] )`

示例 `SELECT XMLSERIALIZE(CONTENT XMLTYPE('<Owner>Grandco</Owner>')) AS xmlserialize_doc FROM DUAL`

### XMLTABLE

`XMLTABLE ( [ XMLnamespaces_clause , ] XQuery_string XMLTABLE_options )`

`XMLNAMESPACES ( { string AS identifier } | { DEFAULT string } [, { string AS identifier } | { DEFAULT string } ]... )`

`[ XML_passing_clause ] [ RETURNING SEQUENCE BY REF ] [ COLUMNS XML_table_column [, XML_table_column]...]`

`PASSING [ BY VALUE ] expr [ AS identifier ] [, expr [ AS identifier ] ]...`

`column { FOR ORDINALITY | { datatype | XMLTYPE [ (SEQUENCE) BY REF ] } [ PATH string ] [ DEFAULT expr ] }`

示例 `SELECT warehouse_name warehouse, warehouse2."Water", warehouse2."Rail" FROM warehouses, XMLTABLE('/Warehouse' PASSING warehouses.warehouse_spec COLUMNS "Water" varchar2(6) PATH 'WaterAccess', "Rail" varchar2(6) PATH 'RailAccess') warehouse2`

### XMLTRANSFORM

`XMLTRANSFORM(XMLType_instance, { XMLType_instance | string } )`

示例 `SELECT XMLTRANSFORM(w.warehouse_spec, x.col1).GetClobVal() FROM warehouses w, xsl_tab x WHERE w.warehouse_name = 'San Francisco'`

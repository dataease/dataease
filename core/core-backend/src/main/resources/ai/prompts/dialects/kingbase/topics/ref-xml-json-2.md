# XML 与 JSON · JSON_ARRAY_LENGTH 至 XMLSERIALIZE

> 在 KingbaseES V8 查 XML 与 JSON 的参数、写法或返回结果时读。

### JSON_ARRAY_LENGTH

`json_array_length(json)`

示例 `SELECT json_array_length('[1,2,3,{"f1":1,"f2":[5,6]},4]')`

### JSON_BUILD_ARRAY

`json_build_array( VARIADIC "any")`

示例 `SELECT json_build_array(1,2,'3',4,5)`

### JSON_BUILD_OBJECT

`json_build_object( VARIADIC "any")`

示例 `SELECT json_build_object('foo',1,'bar',2)`

### JSON_EACH

`json_each(json)`

示例 `SELECT * FROM json_each('{"a":"foo", "b":"bar"}')`

### JSON_EACH_TEXT

`json_each_text(json)`

返回text。

示例 `SELECT * FROM json_each_text('{"a":"foo", "b":"bar"}')`

### JSON_EXTRACT_PATH

`json_extract_path(from_json json, VARIADIC path_elems text[])`

示例 `SELECT json_extract_path('{"f2":{"f3":1},"f4":{"f5":99,"f6":"foo"}}','f4')`

### JSON_EXTRACT_PATH_TEXT

`json_extract_path_text(from_json json, VARIADIC path_elems text[])`

示例 `SELECT json_extract_path_text('{"f2":{"f3":1},"f4":{"f5":99,"f6":"foo"}}','f4', 'f6')`

### JSON_OBJECT_AGG

`json_object_agg(name, value)`

示例 `SELECT json_object_agg(name, type) FROM foo`

### JSON_OBJECT_KEYS

`json_object_keys(json)`

示例 `SELECT json_object_keys('{"f1":"abc","f2":{"f3":"a", "f4":"b"}}')`

### JSON_POPULATE_RECORD

`json_populate_record(base anyelement,from_json json)`

示例 `SELECT * FROM json_populate_record(null::myrowtype,'{"a":1, "b": ["2", "a b"],"c": {"d":4, "e": "ab c"}}')`

### JSON_STRIP_NULLS

`json_strip_nulls(from_json json)`

示例 `SELECT json_strip_nulls('[{"f1":1,"f2":null},2,null,3]')`

### JSON_TO_RECORD

`json_to_record(json)`

示例 `SELECT * FROM json_to_record('{"a":1,"b":[1,2,3],"c":[1,2,3],"e":"bar","r": {"a": 123, "b": "a b c"}}') AS x(a int,b text, c int[], d text, r myrowtype)`

### JSON_TO_RECORDSET

`json_to_recordset(json)`

示例 `SELECT * FROM json_to_recordset ('[{"a":1,"b":"foo"},{"a":"2","c":"bar"}]')AS x(a int, b text)`

### JSON_TYPEOF

`json_typeof(json)`

示例 `SELECT json_typeof('-123.4')`

### QUERY_TO_XML

`query_to_xml(query text, nulls boolean, tableforest boolean, targetns text)`

### ROW_TO_JSON

`row_to_json(record [, pretty_bool])`

示例 `SELECT row_to_json(row(1,'foo'))`

### TABLE_TO_XML

`table_to_xml(tbl regclass, nulls boolean, tableforest boolean, targetns text)`

### TO_JSON

`to_json(anyelement)`

示例 `SELECT to_json('Fred said "Hi."'::text)`

### TO_JSONB

`to_jsonb(anyelement)`

返回jsonb。

示例 `SELECT to_jsonb('Fred said "Hi."'::text)`

### UPDATEXML

`updatexml(xml_instance xml, xpath text, value_expr xml) updatexml(xml_instance xml, xpath text, value_expr text) updatexml(xml_instance xml, xpath text, value_expr text, namespace text)`

示例 `SELECT updatexml('<value>oldnode</value>', '/value', '<newvalue>newnode</newvalue>')`

### XMLAGG

`XMLAGG(XMLType_instance [order_by_clause])`

示例 `SELECT XMLELEMENT("Department",XMLAGG(XMLELEMENT("Employee", e.job_id||' '||e.last_name) ORDER BY last_name)) AS "Dept_list" FROM employees e WHERE e.department_id = 30`

### XMLCOMMENT

`XMLCOMMENT(values_expr)`

示例 `SELECT XMLCOMMENT('OrderAnalysisComp imported, reconfigured, disassembled') AS "XMLCOMMENT" FROM DUAL`

### XMLCONCAT

`XMLCONCAT(XMLType_instance [,...])`

示例 `SELECT XMLCONCAT(XMLELEMENT("First", e.first_name),XMLELEMENT("Last", e.last_name)) AS "Result"FROM employees e WHERE e.employee_id > 202`

### XMLELEMENT

`XMLELEMENT([{ENTITYESCAPING|NOENTITYESCAPING}] {NAME identifier|EVALNAME value_expr} [, XML_attributes_clause] [,value_expr [[AS] c_alias]][,...]) XML_attributes_clause: XML_ATTRIBUTES( [{ENTITYESCAPING|NOENTITYESCAPING}] [{SCHEMACHECK|NOSCHEMACHECK}] value [{[AS] c_alias| AS EVALINAME value_expr}] )`

示例 `SELECT XMLELEMENT("Emp", XMLELEMENT("Name", e.job_id||' '||e.last_name),XMLELEMENT("Hiredate", e.hire_date)) AS "Result" FROM employees e WHERE employee_id > 200`

### XMLEXISTS

`XMLEXISTS(XQuery_string [XML_passing_clause])`

`PASSING [ BY VALUE ] expr [AS identifier] [, ... ]`

返回XML。

示例 `SELECT cit FROM CUSTOMER WHERE XMLEXISTS('$d//addr[city='tianjin']', passing info aa "d")`

### XMLFOREST

`XMLFOREST(value_expr [as {c_alias|EVALINAME value_expr]}][,...])`

返回XML。

示例 `SELECT XMLELEMENT("Emp", XMLFOREST(e.employee_id, e.last_name, e.salary))"Emp Element" FROM employees e WHERE employee_id = 204`

### XMLPARSE

`XMLPARSE({DOCUMENT|CONTENT} value_expr )`

示例 `SELECT XMLPARSE(CONTENT '124 <purchaseOrder poNo="12435"> <customerName> Acme Enterprises</customerName><itemNo>32987457</itemNo></purchaseOrder>' ) AS PO FROM DUAL`

### XMLPI

`XMLPI({[NAME]idenfitier|EVALNAME value_expr} [, value_expr])`

示例 `SELECT XMLPI(NAME "Order analysisComp", 'imported, reconfigured, disassembled') AS "XMLPI" FROM DUAL`

### XMLROOT

`XMLROOT(value_expr,VERSION {value_expr| NO VALUE} [,STANDALONE {YES|NO|NO VALUE}])`

示例 `SELECT XMLROOT ( XMLType('<poid>143598</poid>'), VERSION '1.0', STANDALONE YES) AS "XMLROOT" FROM DUAL`

### XMLSEQUENCE

`XMLSEQUENCE(xml_instance xml)`

示例 `SELECT t.* FROM tab_xml, table(xmlsequence(extract(b, '/a/*'))) AS t`

### XMLSERIALIZE

`XMLSERIALIZE({DOCUMENT|CONTENT} value_expr [AS datatype][ENCODING xml_encoding_spec][VERSION string_literal] [{NO INDENT|INDENT[SIZE=number]}] [{HIDE|SHOW} DEFAULTS])`

示例 `SELECT XMLSERIALIZE(CONTENT XMLTYPE('<Owner>Grandco</Owner>')) AS xmlserialize_doc FROM DUAL`

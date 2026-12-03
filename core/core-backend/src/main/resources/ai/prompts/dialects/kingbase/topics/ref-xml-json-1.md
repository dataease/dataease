# XML 与 JSON · APPENDCHILDXML 至 JSON_ARRAY_ELEMENTS_TEXT

> 按 KingbaseES V8 手册判断 JSONB 缺键、提取嵌套属性、展开对象或数组，或查 KingbaseES 的 XML 构造函数时读。

SQL 编辑器和计算字段助手均先选 PostgreSQL 写法，包括已知为其他兼容模式的实例。
若符号形式报错，先试同义 PostgreSQL 函数。确实无法表达需求时，再核实当前产品版本和模式支持的专用写法。
计算字段只接受公式目录允许的表达式；需要展开对象、读取 JSON 路径时，可在数据集 SQL 中先产生明细列。

### APPENDCHILDXML

`appendchildxml(xml_instance xml, xpath text , value_expr xml [,namespace _text] )`

示例 `SELECT appendchildxml('<test><value></value><value></value></test>', '/test/value', XMLPARSE(CONTENT '<name>newnode</name>'))`

### ARRAY_TO_JSON

`array_to_json(anyarray [, pretty_bool])`

示例 `SELECT array_to_json('{{1,5},{99,100}}'::int[],true)`

### CURSOR_TO_XML

`cursor_to_xml(cursor refcursor, count int, nulls boolean,tableforest boolean, targetns text)`

### DELETEXML

`deletexml(xml_instance xml, xpath text) deletexml(xml_instance xml, xpath text, namespace _text)`

示例 `SELECT deletexml('<test><value>oldnode</value><value>oldnode</value></test>','/test/value')`

### INSERTCHILDXML

`insertchildxml(xml_instance xml, xpath text , child_expr text ,value_expr xml [, namespace text] )`

示例 `SELECT insertchildxml('<a>one <b></b> three <b></b></a>', '//b', 'name', '<name>newnode</name>')`

### INSERTCHILDXMLAFTER

`insertchildxmlafter(xml_instance xml, xpath text , child_expr text ,value_expr xml [, namespace text] )`

示例 `SELECT insertchildxmlafter('<a>one<b>two</b><b>four</b></a>', '/a', 'b', '<c>three</c>')`

### INSERTCHILDXMLBEFORE

`insertchildxmlbefore(xml_instance xml, xpath text , child_expr text , value_expr xml [, namespace text] )`

示例 `SELECT insertchildxmlbefore('<a>one<b>23</b><b>two<d>four</d></b></a>', '/a', 'b', '<c>three</c>')`

### INSERTXMLAFTER

`insertxmlafter(xml_instance xml, xpath text , value_expr xml[, namespace text] )`

### INSERTXMLBEFORE

`insertxmlbefore(xml_instance xml, xpath text , value_expr xml[, namespace text] )`

示例 `SELECT insertxmlbefore('<a><b>b</b></a>','/a/b','<c>c</c>')`

### JSONB_AGG

`jsonb_agg(expression) [OVER (analytic_clause)]`

### JSONB_ARRAY_ELEMENTS

`jsonb_array_elements(jsonb)`

示例 `SELECT * FROM jsonb_array_elements('["a","b"]')`

### JSONB_ARRAY_ELEMENTS_TEXT

`jsonb_array_elements_text(jsonb)`

示例 `SELECT * FROM jsonb_array_elements_text('["foo","bar"]')`

### JSONB_ARRAY_LENGTH

`jsonb_array_length(jsonb)`

示例 `SELECT jsonb_array_length('[1,2,3,{"f1":1,"f2":[5,6]},4]')`

### JSONB_BUILD_ARRAY

`jsonb_build_array( VARIADIC "any")`

示例 `SELECT jsonb_build_array(1,2,'3',4,5)`

### JSONB_BUILD_OBJECT

`jsonb_build_object( VARIADIC "any")`

示例 `SELECT jsonb_build_object('foo',1,'bar',2)`

### JSONB_EACH

`jsonb_each(jsonb)`

示例 `SELECT * FROM jsonb_each('{"a":"foo", "b":"bar"}')`

### JSONB_EACH_TEXT

`jsonb_each_text(jsonb)`

每个顶层对象成员产生一条键值行，key 和 value 两列都是 text。

示例 `SELECT * FROM jsonb_each_text('{"a":"foo", "b":"bar"}')`

### JSONB_EXTRACT_PATH

`jsonb_extract_path(from_json jsonb, VARIADIC path_elems text[])`

示例 `SELECT jsonb_extract_path('{"f2":{"f3":1},"f4":{"f5":99,"f6":"foo"}}','f4')`

### JSONB_EXTRACT_PATH_TEXT

`jsonb_extract_path_text(from_json jsonb, VARIADIC path_elems text[])`

缺键返回 SQL NULL。`jsonb_extract_path_text(j,'nil')` 遇到 JSON null 也返回 SQL NULL；
要区别二者，用 `jsonb_typeof(jsonb_extract_path(j,'nil'))`，
分别得到 SQL NULL 和文本 null。嵌套数组从 0 计数。

示例 `SELECT jsonb_extract_path_text('{"f2":{"f3":1},"f4":{"f5":99,"f6":"foo"}}','f4', 'f6')`

### JSONB_INSERT

`jsonb_insert(target jsonb, path text[], new_value jsonb [, insert_after boolean])`

示例 `SELECT jsonb_insert('{"a": [0,1,2]}', '{a,1}', '"new_value"')`

### JSONB_OBJECT

`jsonb_object(text[])`

`jsonb_object( keys text[], values text[])`

示例 `SELECT jsonb_object('{a, 1, b, "def", c, 3.5}')`

### JSONB_OBJECT_AGG

`jsonb_object_agg(name any, value any)`

示例 `SELECT jsonb_object_agg(name, type) FROM foo`

### JSONB_OBJECT_KEYS

`jsonb_object_keys(jsonb)`

### JSONB_PATH_EXISTS

`jsonb_path_exists(target jsonb, path jsonpath[, vars jsonb [, silent bool]])`

### JSONB_PATH_MATCH

`jsonb_path_match(target jsonb, path jsonpath [, vars jsonb [, silent bool]])`

### JSONB_PATH_QUERY

`jsonb_path_query(target jsonb, path jsonpath [, vars jsonb [, silent bool]])`

### JSONB_PATH_QUERY_ARRAY

`jsonb_path_query_array(target jsonb, path jsonpath[, vars jsonb [, silent bool]])`

### JSONB_PATH_QUERY_FIRST

`jsonb_path_query_first(target jsonb, path jsonpath [, vars jsonb [, silent bool]])`

### JSONB_POPULATE_RECORD

`jsonb_populate_record(base anyelement,from_json jsonb)`

示例 `SELECT * FROM jsonb_populate_record(null::myrowtype,'{"a":1, "b": ["2", "a b"],"c": {"d":4, "e": "ab c"}}')`

### JSONB_POPULATE_RECORDSET

`jsonb_populate_recordset(base anyelement,from_json jsonb)`

示例 `SELECT * FROM jsonb_populate_recordset(null::twoints, '[{"a":1,"b":2}, {"a":3,"b":4}]')`

### JSONB_PRETTY

`jsonb_pretty(from_json jsonb)`

示例 `SELECT jsonb_pretty('[{"f1":1,"f2":null},2,null,3]')`

### JSONB_SET

`jsonb_set(target jsonb, path text[],new_value jsonb[, create_missing boolean])`

示例 `SELECT jsonb_set('[{"f1":1,"f2":null},2,null,3]', '{0,f1}', '[2,3,4]', false)`

### JSONB_STRIP_NULLS

`jsonb_strip_nulls(from_json jsonb)`

示例 `SELECT jsonb_strip_nulls('[{"f1":1,"f2":null},2,null,3]')`

### JSONB_TO_RECORD

`jsonb_to_record(jsonb)`

示例 `SELECT * FROM jsonb_to_record('{"a":1,"b":[1,2,3],"c":[1,2,3],"e":"bar","r": {"a": 123, "b": "a b c"}}') AS x(a int,b text, c int[], d text, r myrowtype)`

### JSONB_TO_RECORDSET

`jsonb_to_recordset(jsonb)` → setof record。用列定义指定输出字段的名称和 SQL 类型。

示例 `SELECT * FROM jsonb_to_recordset ('[{"a":1,"b":"foo"},{"a":"2","c":"bar"}]')AS x(a int, b text)`

### JSONB_TYPEOF

`jsonb_typeof(jsonb)`

示例 `SELECT jsonb_typeof('-123.4')`

### JSON_AGG

`json_agg(expression)`

### JSON_ARRAY_ELEMENTS

`json_array_elements(json)`

示例 `SELECT json_array_elements('[1,true,[1,[2,3]],null,{"f1":1,"f2":[7,8,9]},false,"stringy"]')`

### JSON_ARRAY_ELEMENTS_TEXT

`json_array_elements_text(json)`

示例 `SELECT * FROM json_array_elements_text('["foo","bar"]')`

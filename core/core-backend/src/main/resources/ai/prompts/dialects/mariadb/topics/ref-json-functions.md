# JSON Functions · JSONPath Expressions 至 JSON_VALUE

> 在 MariaDB 13.0.2 构造 JSON、区分缺键与 JSON null、查标量、对象或数组的路径时读。

### JSONPath Expressions

路径以 $ 表示根，$.city 取一个对象属性，$[0] 取首个数组元素。不同函数对多匹配和空匹配的返回行为不同。

### JSON_ARRAY

`JSON_ARRAY([value[, value2] ...])`

该示例返回 `[56, 3.1416, "My name is \"Foo\"", null]`。

示例 `SELECT Json_Array(56, 3.1416, 'My name is "Foo"', NULL)`

### JSON_ARRAYAGG

`JSON_ARRAYAGG(column_or_expression)`

示例 `SELECT JSON_ARRAYAGG(a), JSON_ARRAYAGG(b) FROM t1`

### JSON_ARRAY_APPEND

`JSON_ARRAY_APPEND(json_doc, path, value[, path, value] ...)`

### JSON_ARRAY_INSERT

`JSON_ARRAY_INSERT(json_doc, path, value[, path, value] ...)`

### JSON_ARRAY_INTERSECT

`JSON_ARRAY_INTERSECT(arr1, arr2)`

### JSON_COMPACT

`JSON_COMPACT(json_doc)`

### JSON_CONTAINS

`JSON_CONTAINS(json_doc, val[, path])`

### JSON_CONTAINS_PATH

`JSON_CONTAINS_PATH(json_doc, return_arg, path[, path] ...)`

### JSON_DEPTH

`JSON_DEPTH(json_doc)`

示例 `SELECT JSON_DEPTH('[]'), JSON_DEPTH('true'), JSON_DEPTH('{}')`

### JSON_DETAILED

`JSON_DETAILED(json_doc[, tab_size]) JSON_PRETTY(json_doc[, tab_size])`

### JSON_EQUALS

`JSON_EQUALS(json1, json2)`

示例 `SELECT JSON_EQUALS('{"a" :[1, 2, 3],"b":[4]}', '{"b":[4],"a":[1, 2, 3.0]}')`

### JSON_EXISTS

`JSON_EXISTS(json_doc, path)`

命中路径返回 1，即使该值为 JSON null。缺键返回 0，输入文档为 SQL NULL 时返回 SQL NULL。

该示例返回 `1`。

示例 `SELECT JSON_EXISTS('{"key1":"xxxx", "key2":[1, 2, 3]}', "$.key2")`

### JSON_EXTRACT

`JSON_EXTRACT(json_doc, path[, path] ...)`

### JSON_INSERT

`JSON_INSERT(json_doc, path, val[, path, val] ...)`

### JSON_KEYS

`JSON_KEYS(json_doc[, path])`

该示例返回 `["A", "B"]`。

示例 `SELECT JSON_KEYS('{"A": 1, "B": {"C": 2}}')`

### JSON_LENGTH

`JSON_LENGTH(json_doc[, path])`

### JSON_LOOSE

`JSON_LOOSE(json_doc)`

### JSON_MERGE

`JSON_MERGE(json_doc, json_doc[, json_doc] ...)`

### JSON_MERGE_PATCH

`JSON_MERGE_PATCH(json_doc, json_doc[, json_doc] ...)`

### JSON_MERGE_PRESERVE

`JSON_MERGE_PRESERVE(json_doc, json_doc[, json_doc] ...)`

### JSON_NORMALIZE

`JSON_NORMALIZE(json)`

### JSON_OBJECT

`JSON_OBJECT([key, value[, key, value] ...])`

该示例返回 `{"id": 1, "name": "Monty"}`。

示例 `SELECT JSON_OBJECT("id", 1, "name", "Monty")`

### JSON_OBJECTAGG

`JSON_OBJECTAGG(key, value)`

示例 `SELECT JSON_OBJECTAGG(k,v) FROM (SELECT 'qty' AS k,2 AS v) AS items`，
结果为含 `"qty":2` 的对象。

### JSON_OBJECT_FILTER_KEYS

`JSON_OBJECT_FILTER_KEYS(obj, array_keys)`

### JSON_OBJECT_TO_ARRAY

`JSON_OBJECT_TO_ARRAY(Obj)`

### JSON_OVERLAPS

`JSON_OVERLAPS(json_doc1, json_doc2)`

该示例返回 `1`。

示例 `SELECT JSON_OVERLAPS('false', 'false')`

### JSON_PRETTY

JSON_DETAILED(document) 的别名，用于格式化 JSON 文本；不改变 JSON 值。

### JSON_QUERY

`JSON_QUERY(json_doc, path)`

该示例返回 `{"a":1, "b":[1,2]}`。

示例 `select json_query('{"key1":{"a":1, "b":[1,2]}}', '$.key1')`

### JSON_QUOTE

`JSON_QUOTE(json_value)`

示例 `SELECT JSON_QUOTE('A'), JSON_QUOTE("B"), JSON_QUOTE('"C"')`

### JSON_REMOVE

`JSON_REMOVE(json_doc, path[, path] ...)`

该示例返回 `{"A": 1, "B": 2}`。

示例 `SELECT JSON_REMOVE('{"A": 1, "B": 2, "C": {"D": 3}}', '$.C')`

### JSON_REPLACE

`JSON_REPLACE(json_doc, path, val[, path, val] ...)`

该示例返回 `{ "A": 1, "B": [2, 4]}`。

示例 `SELECT JSON_REPLACE('{ "A": 1, "B": [2, 3]}', '$.B[1]', 4)`

### JSON_SCHEMA_VALID

`JSON_SCHEMA_VALID(schema, json);`

示例 `SELECT JSON_SCHEMA_VALID('{"type":"array"}','[2]')` 返回 1。

### JSON_SEARCH

`JSON_SEARCH(json_doc, return_arg, search_str[, escape_char[, path] ...])`

### JSON_SET

`JSON_SET(json_doc, path, val[, path, val] ...)`

### JSON_TABLE

`JSON_TABLE(json_doc, context_path COLUMNS (column_list) ) [AS] alias`

示例 `SELECT * FROM JSON_TABLE('{"foo": [1,2,3,4]}','$' columns( jscol json path '$.foo') ) AS T`

### JSON_TYPE

`JSON_TYPE(json_val)`

该示例返回 `OBJECT`。

示例 `SELECT JSON_TYPE('{"A": 1, "B": 2, "C": 3}')`

### JSON_UNQUOTE

`JSON_UNQUOTE(val)`

该示例返回 `Monty`。

示例 `SELECT JSON_UNQUOTE('"Monty"')`

### JSON_VALID

`JSON_VALID(value)`

该示例返回 `1`。

示例 `SELECT JSON_VALID('{"id": 1, "name": "Monty"}')`

### JSON_VALUE

`JSON_VALUE(json_doc, path)`

该示例返回 `123`。

示例 `select json_value('{"key1":123}', '$.key1')`

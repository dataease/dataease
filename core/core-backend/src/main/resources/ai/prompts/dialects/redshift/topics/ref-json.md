# JSON · CAN_JSON_PARSE 至 JSON_SERIALIZE_TO_VARBYTE

> 在 Amazon Redshift 查 JSON 的参数、写法或返回结果时读。

### CAN_JSON_PARSE

`CAN_JSON_PARSE( { json_string | binary_value } )`

返回 BOOLEAN。

示例 `SELECT CASE WHEN CAN_JSON_PARSE('[10001,10002,"abc"]') THEN JSON_PARSE('[10001,10002,"abc"]') END`

### IS_VALID_JSON

`IS_VALID_JSON(' json_string ')`

返回 BOOLEAN。

示例 `SELECT id, json_strings, IS_VALID_JSON(json_strings) FROM test_json ORDER BY id`

### IS_VALID_JSON_ARRAY

`IS_VALID_JSON_ARRAY(' json_array ')`

返回 BOOLEAN。

示例 `SELECT json_arrays, IS_VALID_JSON_ARRAY(json_arrays) FROM test_json_arrays ORDER BY id`

### JSON_ARRAY_LENGTH

`JSON_ARRAY_LENGTH(' json_array ' [, null_if_invalid ] )`

返回 INTEGER。

示例 `SELECT JSON_ARRAY_LENGTH('[11,12,13,{"f1":21,"f2":[25,26]},14]')`

### JSON_EXTRACT_ARRAY_ELEMENT_TEXT

`JSON_EXTRACT_ARRAY_ELEMENT_TEXT(' json string ', pos [, null_if_invalid ] )`

示例 `SELECT JSON_EXTRACT_ARRAY_ELEMENT_TEXT('[111,112,113]', 2)`

### JSON_EXTRACT_PATH_TEXT

`JSON_EXTRACT_PATH_TEXT(' json_string ', ' path_elem ' [,' path_elem '[, …] ] [, null_if_invalid ] )`

示例 `SELECT JSON_EXTRACT_PATH_TEXT('{"f2":{"f3":1},"f4":{"f5":99,"f6":"star"}}','f4', 'f6')`

### JSON_PARSE

`JSON_PARSE( { json_string | binary_value } )`

返回 SUPER。

示例 `SELECT JSON_PARSE('[10001,10002,"abc"]')`

### JSON_SERIALIZE

`JSON_SERIALIZE( super_expression )`

返回 VARCHAR。

示例 `SELECT JSON_SERIALIZE(JSON_PARSE('[10001,10002,"abc"]'))`

### JSON_SERIALIZE_TO_VARBYTE

`JSON_SERIALIZE_TO_VARBYTE( super_expression )`

返回 VARBYTE。

示例 `SELECT JSON_SERIALIZE_TO_VARBYTE(JSON_PARSE('[10001,10002,"abc"]'))`

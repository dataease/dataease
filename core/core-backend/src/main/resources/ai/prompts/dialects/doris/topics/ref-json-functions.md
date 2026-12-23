# json functions · GET_JSON_BIGINT 至 JSON_VALID

> 在 Apache Doris 3.x 查询 json functions 的参数、写法或返回值时读。

### GET_JSON_BIGINT

`GET_JSON_BIGINT( <json_str>, <json_path>)`

解析并获取 json 字符串内指定路径的整型 (BIGINT) 内容。

### GET_JSON_DOUBLE

`GET_JSON_DOUBLE( <json_str>, <json_path>)`

函数用于从 JSON 文档中提取一个字段的值并将其转换为 `DOUBLE` 类型。该函数会返回指定路径上的字段值，如果该值无法转换为 `DOUBLE` 类型，或者路径指向的字段不存在，则返回 `NULL`。

### GET_JSON_INT

`GET_JSON_INT( <json_str>, <json_path>)`

函数用于从 JSON 文档中提取一个字段的值并将其转换为 `INT` 类型。该函数会返回指定路径上的字段值，如果该值无法转换为 `INT` 类型，或者路径指向的字段不存在，则返回 `NULL`。

### GET_JSON_STRING

`GET_JSON_STRING( <json_str>, <json_path>)`

函数用于从 JSON 文档中提取一个字段的值，并将其转换为 `STRING` 类型。该函数返回指定路径上的字段值，如果该值无法转换为字符串，或者路径指向的字段不存在，则返回 `NULL`。

### JSON_ARRAY

`JSON_ARRAY (<a>, ...)`

生成一个包含制定元素的 json 数组，未指定时返回空数组

示例 `select json_array()`

### JSON_CONTAINS

`JSON_CONTAINS(<json_str>, <candidate> [, <json_path>])`

用于判断一个 JSON 文档是否包含指定的 JSON 元素。如果指定的元素存在于 JSON 文档中，则返回 1，否则返回 0。如果 JSON 文档或查询的元素无效，则返回 `NULL`。

示例 `SELECT json_contains('[1, 2, {"x": 3}]', '1')`

### JSON_EXISTS_PATH

`JSON_EXISTS_PATH (<json_str>, <path>)`

用来判断 `json_path` 指定的字段在 JSON 数据中是否存在，如果存在返回 TRUE，不存在返回 FALSE

### JSON_EXTRACT

`JSON_EXTRACT (<json_str>, <path>[, path] ...)`

`JSON_EXTRACT_NO_QUOTES (<json_str>, <path>[, path] ...)`

`JSON_EXTRACT_ISNULL (<json_str>, <path>)`

`JSON_EXTRACT_BOOL (<json_str>, <path>)`

`JSON_EXTRACT_INT (<json_str>, <path>)`

`JSON_EXTRACT_BIGINT (<json_str>, <path>)`

`JSON_EXTRACT_LARGEINT (<json_str>, <path>)`

`JSON_EXTRACT_DOUBLE (<json_str>, <path>)`

`JSON_EXTRACT_STRING (<json_str>, <path>)`

JSON_EXTRACT 是一系列函数，从 JSON 类型的数据中提取 json_path 指定的字段，根据要提取的字段类型不同提供不同的系列函数。

### JSON_INSERT

`JSON_INSERT (<json_str>, <path>, <val>[, <path>, <val>, ...])`

`JSON_INSERT` 函数用于在 JSON 中插入数据并返回结果。

示例 `select json_insert(null, null, null)`

### JSON_KEYS

`JSON_KEYS(<str> [, <path>])`

用于从 JSON 对象的顶级值中返回键。这些键作为数组返回，或者如果给定了路径参数，则返回所选路径的顶级键。您需要将 JSON 文档作为函数的参数提供。您还可以（可选地）提供第二个参数，以指定 JSON 文档中“顶级”路径从何处开始。 其中，json_doc 是 JSON 文档，path 是一个可选参数，用于确定 JSON 文档中“顶级”路径从何处开始。

### JSON_LENGTH

`JSON_LENGTH(<json_str> [ , <json_path> ])`

`JSON_LENGTH` 函数用于返回给定 JSON 文档的长度或元素个数。如果 JSON 文档是一个数组，则返回数组中元素的个数；如果 JSON 文档是一个对象，则返回对象中键值对的个数。如果 JSON 文档为空或无效，返回 `NULL`。

### JSON_OBJECT

`JSON_OBJECT (<key>, <value>[,<key>, <value>, ...])`

生成一个或者多个包含指定 Key-Value 对的 json object, 当 Key 值为 NULL 或者传入参数为奇数个时，返回异常错误。

### JSON_PARSE

`JSON_PARSE (<json_str>)`

`JSON_PARSE_ERROR_TO_INVALID (<json_str>)`

`JSON_PARSE_ERROR_TO_NULL (<json_str>)`

`JSON_PARSE_ERROR_TO_VALUE (<json_str>, <default_json_str>)`

`JSONB_PARSE_NOTNULL (<json_str>)`

示例 `SELECT json_parse('{"k1":"v31","k2":300}')`

### JSON_PARSE_NOTNULL_ERROR_TO_INVALID

`JSON_PARSE_NOTNULL_ERROR_TO_INVALID( <str> )`

用于解析 JSON 字符串。如果 JSON 字符串格式无效或发生解析错误，函数会返回一个无效的 JSON 对象（通常是 `{}`）。该函数的主要作用是确保在出现 JSON 格式错误时，返回一个安全的默认值，避免由于解析错误导致的查询失败。

示例 `SELECT JSON_PARSE_NOTNULL_ERROR_TO_INVALID('{"name": "Alice", "age": 30}') AS parsed_json`

### JSON_PARSE_NOTNULL_ERROR_TO_VALUE

`JSON_PARSE_NOTNULL_ERROR_TO_VALUE(< str >, <default_value>)`

函数用于解析 JSON 字符串。如果 JSON 字符串格式无效或发生解析错误，函数会返回用户指定的默认值，而不是返回无效的 JSON 对象。该函数的主要作用是提供一个默认值，用于替代解析错误时的无效结果，确保查询返回合理的值。

### JSON_PARSE_NULLABLE

`JSON_PARSE_NULLABLE( <str> )`

`JSON_PARSE_NULLABLE` 函数用于解析一个 JSON 字符串为有效的 JSON 对象。如果输入字符串无效或为 NULL，它将返回 NULL，而不会抛出错误。

示例 `SELECT JSON_PARSE_NULLABLE('{"name": "John", "age": 30}')`

### JSON_PARSE_NULLABLE_ERROR_TO_INVALID

`JSON_PARSE_NULLABLE_ERROR_TO_INVALID( <str> )`

`JSON_PARSE_NULLABLE_ERROR_TO_INVALID` 函数用于解析一个 JSON 字符串为有效的 JSON 对象。如果输入的 JSON 字符串无效，它将返回一个 "无效的 JSON" 标记（通常为 `INVALID_JSON`），而不会抛出错误。如果输入为 `NULL`，也会返回 `INVALID_JSON`。

示例 `SELECT JSON_PARSE_NULLABLE_ERROR_TO_INVALID('{"name": "John", "age": 30}')`

### JSON_PARSE_NULLABLE_ERROR_TO_NULL

`JSON_PARSE_NULLABLE_ERROR_TO_NULL( <str> )`

`JSON_PARSE_NULLABLE_ERROR_TO_NULL` 函数用于解析一个 JSON 字符串为有效的 JSON 对象。如果输入的 JSON 字符串无效，它将返回 `NULL`，而不会抛出错误。如果输入为 `NULL`，则直接返回 `NULL`。

示例 `SELECT JSON_PARSE_NULLABLE_ERROR_TO_NULL('{"name": "John", "age": 30}')`

### JSON_PARSE_NULLABLE_ERROR_TO_VALUE

`JSON_PARSE_NULLABLE_ERROR_TO_VALUE( <str> , <default_value>)`

`JSON_PARSE_NULLABLE_ERROR_TO_VALUE` 函数用于解析一个 JSON 字符串为有效的 JSON 对象。如果输入的 JSON 字符串无效，它将返回用户指定的默认值，而不是抛出错误。如果输入为 `NULL`，则返回默认值。

示例 `SELECT JSON_PARSE_NULLABLE_ERROR_TO_VALUE('{"name": "John", "age": 30}', 'default')`

### JSON_QUOTE

`JSON_QUOTE (<a>)`

将 json_value 用双引号（"）括起来，跳过其中包含的特殊转义字符。

示例 `SELECT json_quote('null'), json_quote('"null"')`

### JSON_REPLACE

`JSON_REPLACE (<json_str>, <path>, <val>[, <jsonPath>, <val>, ...])`

`JSON_REPLACE` 函数用于在 JSON 中更新数据并返回结果。

示例 `select json_replace(null, null, null)`

### JSON_SEARCH

`JSON_SEARCH(<str>, <one_or_all>, <search_value> [, <start_path> [, <escape_char>]])`

`JSON_SEARCH` 函数用于在 JSON 文档中查找指定的值。如果找到该值，则返回值的路径。如果没有找到该值，则返回 `NULL`。该函数可以在 JSON 数据结构中递归查找。

### JSON_SET

`JSON_SET (<json_str>, <path>, <val> [, <path>, <val>, ...])`

`json_set` 函数在 JSON 中插入或更新数据并返回结果。

示例 `select json_set(null, null, null)`

### JSON_TYPE

`JSON_TYPE( <json>, <json_path> )`

用来判断 JSON 对象中 `<json_path>` 指定的字段的类型，如果字段不存在返回 NULL，如果存在返回下面的类型之一： * object * array * null * bool * int * bigint * largeint * double * string

### JSON_UNQUOTE

`JSON_UNQUOTE (<a>)`

这个函数将去掉 JSON 值中的引号，并将结果作为 utf8mb4 字符串返回。如果参数为 NULL，则返回 NULL。

示例 `SELECT json_unquote('"doris"')`

### JSON_VALID

`JSON_VALID( <str> )`

JSON_VALID 函数返回 0 或 1 以表明是否为有效的 JSON, 如果参数是 NULL 则返回 NULL。

示例 `SELECT json_valid('{"k1":"v31","k2":300}')`

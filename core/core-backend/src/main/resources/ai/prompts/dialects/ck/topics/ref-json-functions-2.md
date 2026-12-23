# json-functions · JSONLength 至 toJSONString

> 在 ClickHouse 查 json-functions 的参数、写法或返回结果时读。

### JSONLength

`JSONLength(json [, indices_or_keys, ...])`

返回 JSON 数组或 JSON 对象的长度；如果值不存在或类型不正确，则返回 0。UInt64

### JSONMergePatch

`JSONMergePatch(json1[, json2, ...])`

适用于 23.10.0 起。别名 jsonMergePatch。在 JSON 对象字符串有效的情况下，返回合并后的 JSON 对象字符串。String

### JSONSharedDataPaths

`JSONSharedDataPaths(json)`

适用于 24.8.0 起。返回一个字符串数组，包含存储在该 JSON 列共享数据结构中的各个路径。Array(String)

示例 `SELECT json, JSONSharedDataPaths(json) FROM test`

### JSONSharedDataPathsWithTypes

`JSONSharedDataPathsWithTypes(json)`

返回一个映射，内容为存储在共享的数据结构中的路径及其在 JSON 列中的数据类型。Map(String, String)

示例 `SELECT json, JSONSharedDataPathsWithTypes(json) FROM test`

### JSONType

`JSONType(json[, indices_or_keys, ...])`

以字符串形式返回 JSON 值的类型；如果该值不存在，则返回枚举值 Null=0 Enum

### JSON_EXISTS

`JSON_EXISTS(json, path)`

适用于 21.8.0 起。如果该值在 JSON 文档中存在，则返回 1，否则返回 0。UInt8

### JSON_QUERY

`JSON_QUERY(json, path)`

适用于 21.8.0 起。返回提取出的 JSON 数组或 JSON 对象的字符串形式，若该值不存在，则返回空字符串。String

### JSON_VALUE

`JSON_VALUE(json, path)`

适用于 21.11.0 起。返回提取到的 JSON 标量值（以字符串形式），如果该值不存在则返回空字符串。String

### dynamicElement

`dynamicElement(dynamic, type_name)`

适用于 24.1.0 起。返回 Dynamic 列中指定类型的值。对于类型不匹配的值返回 NULL（对于数组类型则返回空数组）。Any

示例 `SELECT d, dynamicType(d), dynamicElement(d, 'String'), dynamicElement(d, 'Int64'), dynamicElement(d, 'Array(Int64)'), dynamicElement(d, 'Date'), dynamicElement(d, 'Array(String)') FROM test`

### dynamicType

`dynamicType(dynamic)`

适用于 24.1.0 起。返回每一行中存储的值的类型名称，对于 NULL 值返回 &#39;None&#39;。String

示例 `SELECT d, dynamicType(d) FROM test`

### isDynamicElementInSharedData

`isDynamicElementInSharedData(dynamic)`

适用于 24.1.0 起。如果值以 shared variant 格式存储，则返回 true；如果作为单独的子列存储或为 NULL，则返回 false。Bool

示例 `SELECT d, isDynamicElementInSharedData(d) FROM test`

### isValidJSON

`isValidJSON(json)`

适用于 20.1.0 起。如果字符串是有效的 JSON，则返回 1，否则返回 0。UInt8

示例 `SELECT isValidJSON('not JSON') = 0`

### prettyPrintJSON

`prettyPrintJSON(json [, indent])`

适用于 26.4.0 起。格式化后的 JSON 字符串。String

### simpleJSONExtractBool

`simpleJSONExtractBool(json, field_name)`

适用于 21.4.0 起。别名 visitParamExtractBool。如果字段的值为 true，则返回 1，否则返回 0。这意味着函数在包括但不限于以下情况时都会返回 0：

示例 `SELECT simpleJSONExtractBool(json, 'bar') FROM jsons ORDER BY json`

### simpleJSONExtractFloat

`simpleJSONExtractFloat(json, field_name)`

别名 visitParamExtractFloat。如果字段存在且包含数字，则返回从该字段解析出的数字，否则返回 0。Float64

示例 `SELECT simpleJSONExtractFloat(json, 'foo') FROM jsons ORDER BY json`

### simpleJSONExtractInt

`simpleJSONExtractInt(json, field_name)`

别名 visitParamExtractInt。如果字段存在且包含数字，则返回从该字段中解析出的数字，否则返回 0。Int64

示例 `SELECT simpleJSONExtractInt(json, 'foo') FROM jsons ORDER BY json`

### simpleJSONExtractRaw

`simpleJSONExtractRaw(json, field_name)`

适用于 21.4.0 起。别名 visitParamExtractRaw。如果字段存在，则返回该字段的值（包含分隔符），否则返回空字符串。String

示例 `SELECT simpleJSONExtractRaw(json, 'foo') FROM jsons ORDER BY json`

### simpleJSONExtractString

`simpleJSONExtractString(json, field_name)`

适用于 21.4.0 起。别名 visitParamExtractString。返回字段经反转义后的字符串值（包括分隔符）。如果字段不包含带双引号的字符串、反转义失败或字段不存在，则返回空字符串。String

示例 `SELECT simpleJSONExtractString(json, 'foo') FROM jsons ORDER BY json`

### simpleJSONExtractUInt

`simpleJSONExtractUInt(json, field_name)`

适用于 21.4.0 起。别名 visitParamExtractUInt。如果字段存在且包含数值，则返回从该字段解析出的数字，否则返回 0。UInt64

示例 `SELECT simpleJSONExtractUInt(json, 'foo') FROM jsons ORDER BY json`

### simpleJSONHas

`simpleJSONHas(json, field_name)`

别名 visitParamHas。如果字段存在则返回 1，否则返回 0。UInt8

示例 `SELECT simpleJSONHas(json, 'foo') FROM jsons`

### toJSONString

`toJSONString(value)`

适用于 21.7.0 起。返回该值的 JSON 表示形式。String

示例 `SELECT toJSONString(map('key1', 1, 'key2', 2))`

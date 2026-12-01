# 注册表 JSON · JSONRemove 至 visitParamHas

> 在 ClickHouse 26.11 查 注册表 JSON 的参数、写法或返回结果时读。

### JSONRemove

`JSONRemove(json, path[, path ...])`

起始版本 26.10.0。参数类型 json String；path[, path ...] String。返回 String。

### JSON_ARRAY_LENGTH

`JSON_ARRAY_LENGTH(json)`

等价名称 JSONArrayLength。起始版本 23.2.0。参数类型 json String。返回 Nullable(UInt64)。

示例 `SELECT JSON_ARRAY_LENGTH('[3,7]')`

### JSON_REMOVE

`JSON_REMOVE(json, path[, path ...])`

等价名称 JSONRemove。起始版本 26.10.0。参数类型 json String；path[, path ...] String。返回 String。

### visitParamExtractBool

`visitParamExtractBool(json, field_name)`

等价名称 simpleJSONExtractBool。起始版本 21.4.0。参数类型 json String；field_name const String。返回 UInt8。

示例 `SELECT simpleJSONExtractBool(json, 'bar') FROM jsons ORDER BY json`

### visitParamExtractFloat

`visitParamExtractFloat(json, field_name)`

等价名称 simpleJSONExtractFloat。起始版本 21.4.0。参数类型 json String；field_name const String。返回 Float64。

示例 `SELECT simpleJSONExtractFloat(json, 'foo') FROM jsons ORDER BY json`

### visitParamExtractInt

`visitParamExtractInt(json, field_name)`

等价名称 simpleJSONExtractInt。起始版本 21.4.0。参数类型 json String；field_name const String。返回 Int64。

示例 `SELECT simpleJSONExtractInt(json, 'foo') FROM jsons ORDER BY json`

### visitParamExtractRaw

`visitParamExtractRaw(json, field_name)`

等价名称 simpleJSONExtractRaw。起始版本 21.4.0。参数类型 json String；field_name const String。返回 String。

示例 `SELECT simpleJSONExtractRaw(json, 'foo') FROM jsons ORDER BY json`

### visitParamExtractString

`visitParamExtractString(json, field_name)`

等价名称 simpleJSONExtractString。起始版本 21.4.0。参数类型 json String；field_name const String。返回 String。

示例 `SELECT simpleJSONExtractString(json, 'foo') FROM jsons ORDER BY json`

### visitParamExtractUInt

`visitParamExtractUInt(json, field_name)`

等价名称 simpleJSONExtractUInt。起始版本 21.4.0。参数类型 json String；field_name const String。返回 UInt64。

示例 `SELECT simpleJSONExtractUInt(json, 'foo') FROM jsons ORDER BY json`

### visitParamHas

`visitParamHas(json, field_name)`

等价名称 simpleJSONHas。起始版本 21.4.0。参数类型 json String；field_name const String。返回 UInt8。

示例 `SELECT simpleJSONHas(json, 'foo') FROM jsons`

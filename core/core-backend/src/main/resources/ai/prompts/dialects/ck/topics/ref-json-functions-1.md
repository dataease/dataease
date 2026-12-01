# json-functions · JSONAllPaths 至 JSONKey

> 在 ClickHouse 查 json-functions 的参数、写法或返回结果时读。

### JSONAllPaths

`JSONAllPaths(json)`

适用于 24.8.0 起。返回由 JSON 列中所有路径组成的数组。Array(String)

示例 `SELECT json, JSONAllPaths(json) FROM test`

### JSONAllPathsWithTypes

`JSONAllPathsWithTypes(json)`

返回 JSON 列中所有路径及其数据类型的映射。Map(String, String)

示例 `SELECT json, JSONAllPathsWithTypes(json) FROM test`

### JSONAllValues

`JSONAllValues(json)`

适用于 26.4.0 起。返回由 JSON 列中所有值组成的字符串数组。Array(String)

示例 `SELECT json, JSONAllValues(json) FROM test`

### JSONArrayLength

`JSONArrayLength(json)`

适用于 23.2.0 起。别名 JSON_ARRAY_LENGTH。如果 json 是有效的 JSON 数组字符串，则返回数组元素的个数，否则返回 NULL。Nullable(UInt64)

### JSONDynamicPaths

`JSONDynamicPaths(json)`

返回一个包含 JSON 列中动态路径的数组。Array(String)

示例 `SELECT json, JSONDynamicPaths(json) FROM test`

### JSONDynamicPathsWithTypes

`JSONDynamicPathsWithTypes(json)`

适用于 24.8.0 起。返回一个包含动态路径及其在 JSON 列中数据类型的映射。Map(String, String)

示例 `SELECT json, JSONDynamicPathsWithTypes(json) FROM test`

### JSONExtract

`JSONExtract(json[, indices_or_keys, ...], return_type)`

在可能的情况下，返回指定的 ClickHouse 数据类型的值，否则返回该类型的默认值。

### JSONExtractArrayRaw

`JSONExtractArrayRaw(json[, indices_or_keys, ...])`

返回一个由 JSON 数组元素组成的字符串数组。如果相应部分不是数组或不存在，则返回空数组。Array(String)

### JSONExtractArrayRawCaseInsensitive

`JSONExtractArrayRawCaseInsensitive(json [, indices_or_keys]...)`

适用于 25.8.0 起。返回原始 JSON 字符串的数组。Array(String)

### JSONExtractBool

`JSONExtractBool(json[, indices_or_keys, ...])`

适用于 20.1.0 起。如果存在则返回 Bool 值，否则返回 0。Bool

### JSONExtractBoolCaseInsensitive

`JSONExtractBoolCaseInsensitive(json [, indices_or_keys]...)`

返回提取的布尔值（true 为 1，false 为 0），未找到时返回 0。UInt8

### JSONExtractCaseInsensitive

`JSONExtractCaseInsensitive(json [, indices_or_keys...], return_type)`

适用于 25.8.0 起。返回提取出的值，类型为指定的数据类型。Any

### JSONExtractFloat

`JSONExtractFloat(json[, indices_or_keys, ...])`

适用于 20.1.0 起。如果存在则返回 Float 值，否则返回 0。Float64

### JSONExtractFloatCaseInsensitive

`JSONExtractFloatCaseInsensitive(json [, indices_or_keys]...)`

返回提取到的浮点数值，若未找到或无法转换则返回 0。Float64

### JSONExtractInt

`JSONExtractInt(json[, indices_or_keys, ...])`

如果对应值存在则返回整型值，否则返回 0。Int64

### JSONExtractIntCaseInsensitive

`JSONExtractIntCaseInsensitive(json [, indices_or_keys]...)`

适用于 25.8.0 起。返回提取到的 Int 值；如果未找到或无法转换则返回 0。Int64

### JSONExtractKeys

`JSONExtractKeys(json[, indices_or_keys, ...])`

返回一个包含该 JSON 对象键的数组。Array(String)

### JSONExtractKeysAndValues

`JSONExtractKeysAndValues(json[, indices_or_keys, ...], value_type)`

返回一个元组数组，其中包含解析出的键值对。Array(Tuple(String, value_type))

### JSONExtractKeysAndValuesCaseInsensitive

`JSONExtractKeysAndValuesCaseInsensitive(json [, indices_or_keys...], value_type)`

返回一个包含键值对的元组数组。Array(Tuple(String, T))

### JSONExtractKeysAndValuesRaw

`JSONExtractKeysAndValuesRaw(json[, indices_or_keys, ...])`

返回一个包含已解析键值对的元组数组，其中各值为未进一步解析的字符串。Array(Tuple(String, String))

### JSONExtractKeysAndValuesRawCaseInsensitive

`JSONExtractKeysAndValuesRawCaseInsensitive(json [, indices_or_keys]...)`

适用于 25.8.0 起。返回一个由元组组成的数组，每个元组包含一组键值对的原始字符串形式。Array(Tuple(String, String))

### JSONExtractKeysCaseInsensitive

`JSONExtractKeysCaseInsensitive(json [, indices_or_keys]...)`

适用于 25.8.0 起。返回 JSON 对象中的键组成的数组。Array(String)

### JSONExtractRaw

`JSONExtractRaw(json[, indices_or_keys, ...])`

返回 JSON 中对应部分的原始未解析字符串。如果该部分不存在或类型不匹配，则返回空字符串。String

### JSONExtractRawCaseInsensitive

`JSONExtractRawCaseInsensitive(json [, indices_or_keys]...)`

适用于 25.8.0 起。返回提取元素的原始 JSON 字符串。String

### JSONExtractString

`JSONExtractString(json[, indices_or_keys, ...])`

如果存在则返回一个 String 类型的值，否则返回空字符串。String

### JSONExtractStringCaseInsensitive

`JSONExtractStringCaseInsensitive(json [, indices_or_keys]...)`

返回提取出的字符串值，如果未找到则返回空字符串。String

### JSONExtractUInt

`JSONExtractUInt(json [, indices_or_keys, ...])`

如果对应值存在则返回一个 UInt 值，否则返回 0。UInt64

### JSONExtractUIntCaseInsensitive

`JSONExtractUIntCaseInsensitive(json [, indices_or_keys]...)`

适用于 25.8.0 起。返回提取到的 UInt 值；如果未找到或无法转换，则返回 0。UInt64

### JSONHas

`JSONHas(json[ ,indices_or_keys, ...])`

适用于 20.1.0 起。如果该值在 json 中存在，则返回 1，否则返回 0 UInt8

### JSONKey

`JSONKey(json[, indices_or_keys, ...])`

适用于 20.1.0 起。返回 JSON 对象中指定位置的键名。String

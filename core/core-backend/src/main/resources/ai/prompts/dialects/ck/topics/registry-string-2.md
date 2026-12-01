# 注册表 String · regexpInstr 至 ucase

> 在 ClickHouse 26.11 查 注册表 String 的参数、写法或返回结果时读。

### regexpInstr

`regexpInstr(haystack, pattern[, position[, occurrence[, return_option[, flags[, subexpression]]]]])`

等价名称 regexpPosition。起始版本 26.5.0。参数类型 haystack String；pattern const String；position (U)Int*；occurrence (U)Int*；return_option (U)Int*；flags const String；subexpression (U)Int*。返回 UInt64。

示例 `SELECT regexpInstr('city-42', '[0-9]+')`

### regexp_instr

`regexp_instr(haystack, pattern[, position[, occurrence[, return_option[, flags[, subexpression]]]]])`

等价名称 regexpPosition。起始版本 26.5.0。参数类型 haystack String；pattern const String；position (U)Int*；occurrence (U)Int*；return_option (U)Int*；flags const String；subexpression (U)Int*。返回 UInt64。

示例 `SELECT regexp_instr('city-42', '[0-9]+')`

### rpad

`rpad(string, length[, pad_string])`

等价名称 rightPad。起始版本 21.8.0。参数类型 string String；length (U)Int*；pad_string String。返回 String。

示例 `SELECT rightPad('abc', 7, '*'), rightPad('abc', 7)`

### rtrim

`rtrim(s[, trim_characters])`

等价名称 trimRight。起始版本 20.1.0。参数类型 s String；trim_characters String。返回 String。

示例 `SELECT trimRight('ClickHouse','House')`

### starts_with

`starts_with(s, prefix)`

等价名称 startsWith。起始版本 1.1.0。参数类型 s String；prefix String。返回 UInt8。

示例 `SELECT startsWith('ClickHouse', 'Click')`

### stringSimilarityRatio

`stringSimilarityRatio(s1, s2)`

起始版本 26.11.0。参数类型 s1 String；s2 String。返回 Float64。

示例 `SELECT stringSimilarityRatio('kitten', 'sitting')`

### stringSimilarityRatioUTF8

`stringSimilarityRatioUTF8(s1, s2)`

起始版本 26.11.0。参数类型 s1 String；s2 String。返回 Float64。

示例 `SELECT stringSimilarityRatioUTF8('我是谁', '我是我') AS ratio`

### substr

`substr(s, offset[, length])`

等价名称 substring。起始版本 1.1.0。参数类型 s String / FixedString / Enum；offset (U)Int*；length (U)Int*。返回 String。

示例 `SELECT 'database' AS db, substr(db, 5), substr(db, 5, 1)`

### to_base32

`to_base32(plaintext)`

等价名称 base32Encode。起始版本 25.6.0。参数类型 plaintext String。返回 String, FixedString。

示例 `SELECT base32Encode('Encoded')`

### to_base64url

`to_base64url(plaintext)`

等价名称 base64URLEncode。起始版本 18.16.0。参数类型 plaintext String。返回 String。

### trim

`trim(s[, trim_characters])`

等价名称 trimBoth。起始版本 20.1.0。参数类型 s String；trim_characters String。返回 String。

示例 `SELECT trimBoth('$$ClickHouse$$', '$')`

### ucase

`ucase(s)`

等价名称 upper。起始版本 1.1.0。参数类型 s String。返回 String。

示例 `SELECT upper('clickhouse')`

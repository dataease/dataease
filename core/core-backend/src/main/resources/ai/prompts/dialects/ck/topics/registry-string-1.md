# 注册表 String · CHARACTER_LENGTH 至 mismatches

> 在 ClickHouse 26.11 查 注册表 String 的参数、写法或返回结果时读。

### CHARACTER_LENGTH

`CHARACTER_LENGTH(s)`

等价名称 lengthUTF8。起始版本 1.1.0。参数类型 s String。返回 UInt64。

示例 `SELECT lengthUTF8('Здравствуй, мир!')`

### CHAR_LENGTH

`CHAR_LENGTH(s)`

等价名称 lengthUTF8。起始版本 1.1.0。参数类型 s String。返回 UInt64。

示例 `SELECT lengthUTF8('Здравствуй, мир!')`

### FROM_BASE64

`FROM_BASE64(encoded)`

等价名称 base64Decode。起始版本 18.16.0。参数类型 encoded String。返回 String。

示例 `SELECT base64Decode('Y2xpY2tob3VzZQ==')`

### NATURAL_SORT_KEY

`NATURAL_SORT_KEY(s)`

等价名称 naturalSortKey。起始版本 26.3.0。参数类型 s String。返回 String。

示例 `SELECT s FROM t ORDER BY naturalSortKey(s)`

### REGEXP_EXTRACT

`REGEXP_EXTRACT(haystack, pattern[, index])`

等价名称 regexpExtract。起始版本 23.2.0。参数类型 haystack String；pattern const String；index (U)Int*。返回 String。

示例 `SELECT REGEXP_EXTRACT('a3', '[0-9]')`

### REGEXP_SUBSTR

`REGEXP_SUBSTR(haystack, pattern[, index])`

等价名称 regexpExtract。起始版本 23.2.0。参数类型 haystack String；pattern const String；index (U)Int*。返回 String。

示例 `SELECT REGEXP_SUBSTR('a3', '[0-9]')`

### SUBSTRING_INDEX

`SUBSTRING_INDEX(s, delim, count)`

等价名称 substringIndex。起始版本 23.7.0。参数类型 s String；delim String；count UInt / Int。返回 String。

示例 `SELECT substringIndex('www.clickhouse.com', '.', 2)`

### TO_BASE64

`TO_BASE64(plaintext)`

等价名称 base64Encode。起始版本 18.16.0。参数类型 plaintext String。返回 String。

示例 `SELECT base64Encode('clickhouse')`

### byteSlice

`byteSlice(s, offset[, length])`

等价名称 substring。起始版本 1.1.0。参数类型 s String / FixedString / Enum；offset (U)Int*；length (U)Int*。返回 String。

示例 `SELECT 'database' AS db, substr(db, 5), substr(db, 5, 1)`

### concat_ws

`concat_ws(sep[, exp1, exp2, ...])`

等价名称 concatWithSeparator。起始版本 22.12.0。参数类型 sep const String / const FixedString；exp1, exp2, ... Any。返回 String。

示例 `SELECT concatWithSeparator('a', '1', '2', '3', '4')`

### editDistanceRatio

`editDistanceRatio(s1, s2)`

起始版本 26.11.0。参数类型 s1 String；s2 String。返回 Float64。

示例 `SELECT editDistanceRatio('kitten', 'sitting')`

### editDistanceRatioUTF8

`editDistanceRatioUTF8(s1, s2)`

起始版本 26.11.0。参数类型 s1 String；s2 String。返回 Float64。

示例 `SELECT editDistanceRatioUTF8('我是谁', '我是我') AS ratio`

### ends_with

`ends_with(s, suffix)`

等价名称 endsWith。起始版本 1.1.0。参数类型 s String；suffix String。返回 UInt8。

示例 `SELECT endsWith('ClickHouse', 'House')`

### from_base32

`from_base32(encoded)`

等价名称 base32Decode。起始版本 25.6.0。参数类型 encoded String。返回 String。

示例 `SELECT base32Decode('IVXGG33EMVSA====')`

### from_base64url

`from_base64url(encoded)`

等价名称 base64URLDecode。起始版本 24.6.0。参数类型 encoded String。返回 String。

示例 `SELECT base64URLDecode('aHR0cHM6Ly9jbGlja2hvdXNlLmNvbQ')`

### isASCII

`isASCII(str)`

等价名称 isValidASCII。起始版本 25.9.0。

示例 `SELECT isValidASCII('hello') AS is_ascii, isValidASCII('你好') AS is_not_ascii`

### lcase

`lcase(s)`

等价名称 lower。起始版本 1.1.0。参数类型 s String。返回 String。

示例 `SELECT lower('CLICKHOUSE')`

### levenshteinDistance

`levenshteinDistance(s1, s2)`

等价名称 editDistance。起始版本 23.9.0。参数类型 s1 String；s2 String。返回 UInt64。

示例 `SELECT editDistance('clickhouse', 'mouse')`

### levenshteinDistanceUTF8

`levenshteinDistanceUTF8(s1, s2)`

等价名称 editDistanceUTF8。起始版本 24.6.0。参数类型 s1 String；s2 String。返回 UInt64。

示例 `SELECT editDistanceUTF8('我是谁', '我是我') AS distance`

### levenshteinRatio

`levenshteinRatio(s1, s2)`

等价名称 editDistanceRatio。起始版本 26.11.0。参数类型 s1 String；s2 String。返回 Float64。

示例 `SELECT editDistanceRatio('kitten', 'sitting')`

### levenshteinRatioUTF8

`levenshteinRatioUTF8(s1, s2)`

等价名称 editDistanceRatioUTF8。起始版本 26.11.0。参数类型 s1 String；s2 String。返回 Float64。

示例 `SELECT editDistanceRatioUTF8('我是谁', '我是我') AS ratio`

### levenshtein_distance

`levenshtein_distance(s1, s2)`

等价名称 editDistanceUTF8。起始版本 24.6.0。参数类型 s1 String；s2 String。返回 UInt64。

示例 `SELECT editDistanceUTF8('我是谁', '我是我') AS distance`

### lpad

`lpad(string, length[, pad_string])`

等价名称 leftPad。起始版本 21.8.0。参数类型 string String；length (U)Int*；pad_string String。返回 String。

示例 `SELECT leftPad('abc', 7, '*'), leftPad('def', 7)`

### ltrim

`ltrim(input[, trim_characters])`

等价名称 trimLeft。起始版本 20.1.0。参数类型 input String；trim_characters String。返回 String。

示例 `SELECT trimLeft('ClickHouse', 'Click')`

### mid

`mid(s, offset[, length])`

等价名称 substring。起始版本 1.1.0。参数类型 s String / FixedString / Enum；offset (U)Int*；length (U)Int*。返回 String。

示例 `SELECT 'database' AS db, substr(db, 5), substr(db, 5, 1)`

### mismatches

`mismatches(s1, s2)`

等价名称 byteHammingDistance。起始版本 23.9.0。参数类型 s1 String；s2 String。返回 UInt64。

示例 `SELECT byteHammingDistance('karolin', 'kathrin')`

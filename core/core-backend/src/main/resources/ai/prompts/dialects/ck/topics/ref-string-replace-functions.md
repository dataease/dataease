# string-replace-functions · format 至 translateUTF8

> 在 ClickHouse 查 string-replace-functions 的参数、写法或返回结果时读。

### format

`format(pattern, s0[, s1, ...])`

适用于 20.1.0 起。返回格式化后的字符串。String

### overlay

`overlay(s, replace, offset[, length])`

返回一个替换后的字符串。String

示例 `SELECT overlay('My father is from Mexico.', 'mother', 4) AS res`

### overlayUTF8

`overlayUTF8(s, replace, offset[, length])`

适用于 24.9.0 起。返回替换后的字符串。String

示例 `SELECT overlayUTF8('Mein Vater ist aus Österreich.', 'der Türkei', 20) AS res`

### printf

`printf(format[, sub1, sub2, ...])`

返回格式化后的字符串。String

示例 `SELECT printf('%%%s %s %d', 'Hello', 'World', 2024)`

### regexpQuoteMeta

`regexpQuoteMeta(s)`

适用于 20.1.0 起。返回一个已对正则表达式特殊字符完成转义的字符串。String

示例 `SELECT regexpQuoteMeta('Hello. [World]? (Yes)*') AS res`

### replaceAll

`replaceAll(haystack, pattern, replacement)`

别名 replace。返回一个字符串，其中所有匹配的子串都已被替换。String

示例 `SELECT replaceAll('Hello, Hello world', 'Hello', 'Hi') AS res`

### replaceOne

`replaceOne(haystack, pattern, replacement)`

返回一个字符串，其中第一次出现的匹配子串被替换。String

示例 `SELECT replaceOne('Hello, Hello world', 'Hello', 'Hi') AS res`

### replaceRegexpAll

`replaceRegexpAll(haystack, pattern, replacement)`

别名 REGEXP_REPLACE。返回一个字符串，其中所有正则匹配结果都已被替换。String

示例 `SELECT replaceRegexpAll('Hello123', '.', '\\\\0\\\\0') AS res`

### replaceRegexpOne

`replaceRegexpOne(haystack, pattern, replacement)`

适用于 1.1.0 起。返回一个字符串，其中第一个正则匹配已被替换。String

示例 `SELECT DISTINCT`

### translate

`translate(s, from, to)`

适用于 22.7.0 起。返回应用了字符转换后的字符串。String

示例 `SELECT translate('Hello, World!', 'delor', 'DELOR') AS res`

### translateUTF8

`translateUTF8(s, from, to)`

返回一个 String 数据类型的值。String

示例 `SELECT translateUTF8('Münchener Straße', 'üß', 'us') AS res`

# string-search-functions · positionCaseInsensitiveUTF8 至 string-search-functions

> 在 ClickHouse 查 string-search-functions 的参数、写法或返回结果时读。

### positionCaseInsensitiveUTF8

`positionCaseInsensitiveUTF8(haystack, needle[, start_pos])`

如果找到子字符串，则返回从 1 开始计数的起始字节位置；如果未找到子字符串，则返回 0。UInt64

示例 `SELECT positionCaseInsensitiveUTF8('Привет мир', 'МИР')`

### positionUTF8

`positionUTF8(haystack, needle[, start_pos])`

如果找到子字符串，则返回其起始位置的字节偏移 (从 1 开始计数) ；如果未找到子字符串，则返回 0。UInt64

示例 `SELECT positionUTF8('Motörhead', 'r')`

### string-search-functions

`like(haystack, pattern[, escape_character]) -- haystack LIKE pattern [ESCAPE 'escape_character']`

如果字符串与 LIKE 模式匹配，则返回 1，否则返回 0。UInt8

示例 `SELECT like('ClickHouse', '%House')`

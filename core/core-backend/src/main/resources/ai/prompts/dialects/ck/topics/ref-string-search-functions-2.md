# string-search-functions · match 至 multiSearchFirstIndexCaseInsensi

> 在 ClickHouse 查 string-search-functions 的参数、写法或返回结果时读。

### match

`match(haystack, pattern)`

适用于 1.1.0 起。别名 REGEXP_MATCHES。如果模式匹配则返回 1，否则返回 0。UInt8

示例 `SELECT match('Hello World', 'Hello.*')`

### multiFuzzyMatchAllIndices

`multiFuzzyMatchAllIndices(haystack, distance, [pattern1, pattern2, ..., patternN])`

适用于 20.1.0 起。返回一个数组，其中包含所有在指定编辑距离内与 haystack 匹配的索引 (从 1 开始) ，顺序不固定。如果未找到匹配项，则返回空数组。Array(UInt64)

示例 `SELECT multiFuzzyMatchAllIndices('ClickHouse', 2, ['ClickHouse', 'ClckHouse', 'ClickHose', 'House'])`

### multiFuzzyMatchAny

`multiFuzzyMatchAny(haystack, distance, [pattern1, pattern2, ..., patternN])`

适用于 20.1.0 起。如果任意模式在指定编辑距离范围内匹配 haystack，则返回 1，否则返回 0。UInt8

示例 `SELECT multiFuzzyMatchAny('ClickHouse', 2, ['ClickHouse', 'ClckHouse', 'ClickHose'])`

### multiFuzzyMatchAnyIndex

`multiFuzzyMatchAnyIndex(haystack, distance, [pattern1, pattern2, ..., patternN])`

适用于 20.1.0 起。返回在指定编辑距离内与 haystack 中任意一个模式匹配的索引 (从 1 开始) ，否则返回 0。UInt64

示例 `SELECT multiFuzzyMatchAnyIndex('ClickHouse', 2, ['ClckHouse', 'ClickHose', 'ClickHouse'])`

### multiMatchAllIndices

`multiMatchAllIndices(haystack, [pattern1, pattern2, ..., patternN])`

所有匹配项的索引 (从 1 开始) 组成的数组，索引顺序任意。如果未找到匹配，则返回空数组。Array(UInt64)

示例 `SELECT multiMatchAllIndices('ClickHouse', ['[0-9]', 'House', 'Click', 'ouse'])`

### multiMatchAny

`multiMatchAny(haystack, pattern1[, pattern2, ...])`

适用于 20.1.0 起。如果任一模式匹配则返回 1，否则返回 0。UInt8

示例 `SELECT multiMatchAny('Hello World', ['Hello.*', 'foo.*'])`

### multiMatchAnyIndex

`multiMatchAnyIndex(haystack, [pattern1, pattern2, ..., patternN])`

适用于 20.1.0 起。返回第一个匹配成功的模式的索引 (从 1 开始) ，如果未找到匹配则返回 0。UInt64

示例 `SELECT multiMatchAnyIndex('ClickHouse', ['[0-9]', 'House', 'Click'])`

### multiSearchAllPositions

`multiSearchAllPositions(haystack, needle1[, needle2, ...])`

适用于 20.1.0 起。返回一个数组，元素为子字符串的起始位置 (以字节为单位，从 1 开始计数) ；如果找到子字符串则返回其位置，未找到则返回 0。Array(UInt64)

示例 `SELECT multiSearchAllPositions('Hello, World!', ['hello', '!', 'world'])`

### multiSearchAllPositionsCaseInsensitive

`multiSearchAllPositionsCaseInsensitive(haystack, needle1[, needle2, ...])`

返回一个数组：如果找到子字符串，则为其起始位置 (以字节为单位，从 1 开始计数) ；如果未找到子字符串，则为 0。Array(UInt64)

示例 `SELECT multiSearchAllPositionsCaseInsensitive('ClickHouse',['c','h'])`

### multiSearchAllPositionsCaseInsensitiveUTF8

`multiSearchAllPositionsCaseInsensitiveUTF8(haystack, [needle1, needle2, ..., needleN])`

如果找到了子串，则返回一个以字节为单位、从 1 开始计数的起始位置数组。如果未找到子串，则返回 0。Array

示例 `SELECT multiSearchAllPositionsCaseInsensitiveUTF8('Здравствуй, мир!', ['здравствуй', 'МИР'])`

### multiSearchAllPositionsUTF8

`multiSearchAllPositionsUTF8(haystack, needle1[, needle2, ...])`

适用于 20.1.0 起。返回一个数组，其中每个元素为起始位置的字节偏移 (从 1 开始计数，如果找到子字符串) ，若未找到子字符串则为 0。Array

示例 `SELECT multiSearchAllPositionsUTF8('ClickHouse',['C','H'])`

### multiSearchAny

`multiSearchAny(haystack, needle1[, needle2, ...])`

适用于 20.1.0 起。如果至少存在一个匹配，则返回 1；否则返回 0。UInt8

示例 `SELECT multiSearchAny('ClickHouse',['C','H'])`

### multiSearchAnyCaseInsensitive

`multiSearchAnyCaseInsensitive(haystack, [needle1, needle2, ..., needleN])`

如果至少存在一个不区分大小写的匹配，则返回 1，否则 (不存在任何不区分大小写的匹配时) 返回 0。UInt8

示例 `SELECT multiSearchAnyCaseInsensitive('ClickHouse',['c','h'])`

### multiSearchAnyCaseInsensitiveUTF8

`multiSearchAnyCaseInsensitiveUTF8(haystack, [needle1, needle2, ..., needleN])`

适用于 20.1.0 起。如果至少存在一个不区分大小写的匹配，则返回 1；否则返回 0。UInt8

示例 `SELECT multiSearchAnyCaseInsensitiveUTF8('Здравствуйте',['з'])`

### multiSearchAnyUTF8

`multiSearchAnyUTF8(haystack, [needle1, needle2, ..., needleN])`

如果至少有一个匹配，则返回 1，否则返回 0。UInt8

示例 `SELECT multiSearchAnyUTF8('你好，世界', ['你', '界'])`

### multiSearchFirstIndex

`multiSearchFirstIndex(haystack, [needle1, needle2, ..., needleN])`

适用于 20.1.0 起。返回在 haystack 中找到的 needles 数组中第一个元素在该数组中的从 1 开始的索引 (位置) 。如果未找到任何元素，则返回 0。搜索区分大小写。UInt64

示例 `SELECT multiSearchFirstIndex('ClickHouse Database', ['Click', 'Database', 'Server'])`

### multiSearchFirstIndexCaseInsensitive

`multiSearchFirstIndexCaseInsensitive(haystack, [needle1, needle2, ..., needleN]`

适用于 20.1.0 起。返回最左边首次找到的 needle 的索引 (从 1 开始计数) 。如果没有匹配，则返回 0。UInt8

示例 `SELECT multiSearchFirstIndexCaseInsensitive('hElLo WoRlD', ['World', 'Hello'])`

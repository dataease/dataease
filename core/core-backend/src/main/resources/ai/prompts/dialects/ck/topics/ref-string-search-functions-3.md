# string-search-functions · multiSearchFirstIndexCaseInsensi 至 positionCaseInsensitive

> 在 ClickHouse 查 string-search-functions 的参数、写法或返回结果时读。

### multiSearchFirstIndexCaseInsensitiveUTF8

`multiSearchFirstIndexCaseInsensitiveUTF8(haystack, [needle1, needle2, ..., needleN])`

返回在 haystack 中找到的第一个 needle 在 needles 数组中的从 1 开始的索引 (位置) 。如果未找到任何 needle，则返回 0。搜索不区分大小写，并遵循 UTF-8 字符编码。UInt64

示例 `SELECT multiSearchFirstIndexCaseInsensitiveUTF8('ClickHouse Database', ['CLICK', 'data', 'server'])`

### multiSearchFirstIndexUTF8

`multiSearchFirstIndexUTF8(haystack, [needle1, needle2, ..., needleN])`

适用于 20.1.0 起。返回最左边匹配到的 needle 的索引 (从 1 开始) 。若无匹配，则返回 0。UInt8

示例 `SELECT multiSearchFirstIndexUTF8('Здравствуйте мир', ['мир', 'здравствуйте'])`

### multiSearchFirstPosition

`multiSearchFirstPosition(haystack, needle1[, needle2, ...])`

适用于 20.1.0 起。返回 haystack 字符串中，与多个 needle 字符串中任意一个匹配的、最左侧出现位置的偏移量；如果没有匹配，则返回 0。UInt64

示例 `SELECT multiSearchFirstPosition('Hello World',['llo', 'Wor', 'ld'])`

### multiSearchFirstPositionCaseInsensitive

`multiSearchFirstPositionCaseInsensitive(haystack, [needle1, needle2, ..., needleN])`

返回在 haystack 字符串中与多个 needle 字符串中任意一个匹配的最左侧偏移量。如果没有匹配则返回 0。UInt64

示例 `SELECT multiSearchFirstPositionCaseInsensitive('HELLO WORLD',['wor', 'ld', 'ello'])`

### multiSearchFirstPositionCaseInsensitiveUTF8

`multiSearchFirstPositionCaseInsensitiveUTF8(haystack, [needle1, needle2, ..., needleN])`

返回在 haystack 字符串中，与多个 needle 字符串中任意一个匹配的最左侧偏移量，忽略大小写。如果没有匹配，则返回 0。UInt64

示例 `SELECT multiSearchFirstPositionCaseInsensitiveUTF8('Здравствуй, мир', ['МИР', 'вст', 'Здра'])`

### multiSearchFirstPositionUTF8

`multiSearchFirstPositionUTF8(haystack, [needle1, needle2, ..., needleN])`

haystack 字符串中与多个 needle 字符串中任意一个匹配的最左侧偏移量。如果没有匹配则返回 0。UInt64

示例 `SELECT multiSearchFirstPositionUTF8('Здравствуй, мир',['мир', 'вст', 'авст'])`

### ngramDistance

`ngramDistance(haystack, needle)`

适用于 20.1.0 起。返回一个介于 0 和 1 之间的 Float32 类型数值。返回值越小，字符串越相似。Float32

示例 `SELECT ngramDistance('ClickHouse', 'ClickHouses')`

### ngramDistanceCaseInsensitive

`ngramDistanceCaseInsensitive(haystack, needle)`

适用于 20.1.0 起。返回介于 0 和 1 之间的 Float32 类型数值。Float32

示例 `SELECT ngramDistanceCaseInsensitive('ClickHouse','clickhouse')`

### ngramDistanceCaseInsensitiveUTF8

`ngramDistanceCaseInsensitiveUTF8(haystack, needle)`

适用于 20.1.0 起。返回一个介于 0 和 1 之间的 Float32 值。Float32

示例 `SELECT ngramDistanceCaseInsensitiveUTF8('abcde','CDE')`

### ngramDistanceUTF8

`ngramDistanceUTF8(haystack, needle)`

适用于 20.1.0 起。返回介于 0 和 1 之间的 Float32 类型数值。Float32

示例 `SELECT ngramDistanceUTF8('abcde','cde')`

### ngramSearch

`ngramSearch(haystack, needle)`

适用于 20.1.0 起。如果两个字符串之间的 4-gram 距离小于或等于阈值 (默认 1.0) ，则返回 1，否则返回 0。UInt8

示例 `SELECT ngramSearch('ClickHouse', 'Click')`

### ngramSearchCaseInsensitive

`ngramSearchCaseInsensitive(haystack, needle)`

适用于 20.1.0 起。如果字符串之间的 4-gram 距离小于或等于阈值 (默认值为 1.0) ，则返回 1，否则返回 0。UInt8

示例 `SELECT ngramSearchCaseInsensitive('Hello World','hello')`

### ngramSearchCaseInsensitiveUTF8

`ngramSearchCaseInsensitiveUTF8(haystack, needle)`

适用于 20.1.0 起。如果两个字符串的 3-gram 距离小于等于阈值 (默认 1.0) ，则返回 1，否则返回 0。UInt8

示例 `SELECT ngramSearchCaseInsensitiveUTF8('абвГДЕёжз', 'АбвгдЕЁжз')`

### ngramSearchUTF8

`ngramSearchUTF8(haystack, needle)`

如果字符串之间的 3-gram 距离小于或等于阈值 (默认 1.0) ，则返回 1，否则返回 0。UInt8

示例 `SELECT ngramSearchUTF8('абвгдеёжз', 'гдеёзд')`

### notILike

`notILike(haystack, pattern[, escape_character]) -- haystack NOT ILIKE pattern [ESCAPE 'escape_character']`

适用于 20.6.0 起。如果字符串与该模式不匹配 (不区分大小写) ，则返回 1，否则返回 0。UInt8

示例 `SELECT notILike('ClickHouse', '%house%')`

### notLike

`notLike(haystack, pattern[, escape_character]) -- haystack NOT LIKE pattern [ESCAPE 'escape_character']`

如果字符串不匹配 LIKE 模式则返回 1，否则返回 0。UInt8

示例 `SELECT notLike('ClickHouse', '%House%')`

### position

`position(haystack, needle[, start_pos])`

如果找到子字符串，则返回起始位置 (按字节计数，从 1 开始) ；如果未找到，则返回 0。UInt64

示例 `SELECT position('Hello, world!', '!')`

### positionCaseInsensitive

`positionCaseInsensitive(haystack, needle[, start_pos])`

别名 instr。如果找到子字符串，则返回起始位置 (按字节计，从 1 开始) ；如果未找到子字符串，则返回 0。UInt64

示例 `SELECT positionCaseInsensitive('Hello, world!', 'hello')`

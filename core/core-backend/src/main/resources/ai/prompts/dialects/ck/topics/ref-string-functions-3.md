# string-functions · removeDiacriticsUTF8 至 trimRight

> 在 ClickHouse 查 string-functions 的参数、写法或返回结果时读。

### removeDiacriticsUTF8

`removeDiacriticsUTF8(str)`

适用于 26.3.0 起。别名 removeAccentsUTF8。去除变音符号后的 UTF-8 字符串。String

示例 `SELECT removeDiacriticsUTF8('café résumé naïve')`

### repeat

`repeat(s, n)`

一个字符串，其内容为将字符串 s 重复 n 次后的结果。如果 n 为负数，函数返回空字符串。String

示例 `SELECT repeat('abc', 10)`

### reverseUTF8

`reverseUTF8(s)`

适用于 1.1.0 起。返回一个字符串，其中的 Unicode 码点序列被反转。String

示例 `SELECT reverseUTF8('ClickHouse')`

### right

`right(s, offset)`

适用于 22.1.0 起。返回：

示例 `SELECT right('Hello', 3)`

### rightPad

`rightPad(string, length[, pad_string])`

适用于 21.8.0 起。别名 rpad。返回指定长度的右侧填充后的字符串。String

示例 `SELECT rightPad('abc', 7, '*'), rightPad('abc', 7)`

### rightPadUTF8

`rightPadUTF8(string, length[, pad_string])`

返回指定长度的右侧填充后的字符串。String

示例 `SELECT rightPadUTF8('абвг', 7, '*'), rightPadUTF8('абвг', 7)`

### rightUTF8

`rightUTF8(s, offset)`

适用于 22.1.0 起。返回：

示例 `SELECT rightUTF8('Привет', 4)`

### soundex

`soundex(s)`

返回输入字符串的 Soundex 代码。String

示例 `SELECT soundex('aksel')`

### space

`space(n)`

返回一个由空格重复 n 次组成的字符串。如果 n <= 0，函数返回空字符串。String

示例 `SELECT space(3) AS res, length(res)`

### sparseGrams

`sparseGrams(s[, min_ngram_length[, max_ngram_length[, min_cutoff_length]]])`

返回选取子字符串的数组。Array(String)

示例 `SELECT sparseGrams('alice', 3)`

### sparseGramsHashes

`sparseGramsHashes(s[, min_ngram_length, max_ngram_length])`

适用于 25.5.0 起。返回所选子字符串的 CRC32 哈希值数组。Array(UInt32)

示例 `SELECT sparseGramsHashes('alice', 3)`

### sparseGramsHashesUTF8

`sparseGramsHashesUTF8(s[, min_ngram_length, max_ngram_length])`

适用于 25.5.0 起。返回选定 UTF-8 子字符串的 CRC32 哈希值数组。Array(UInt32)

示例 `SELECT sparseGramsHashesUTF8('алиса', 3)`

### sparseGramsUTF8

`sparseGramsUTF8(s[, min_ngram_length[, max_ngram_length[, min_cutoff_length]]])`

适用于 25.5.0 起。返回选取的 UTF-8 子字符串数组。Array(String)

示例 `SELECT sparseGramsUTF8('алиса', 3)`

### startsWith

`startsWith(s, prefix)`

如果 s 以 prefix 开头，则返回 1，否则返回 0。UInt8

示例 `SELECT startsWith('ClickHouse', 'Click')`

### startsWithCaseInsensitive

`startsWithCaseInsensitive(s, prefix)`

如果 s 以不区分大小写的 prefix 开头，则返回 1，否则返回 0。UInt8

示例 `SELECT startsWithCaseInsensitive('ClickHouse', 'CLICK')`

### startsWithCaseInsensitiveUTF8

`startsWithCaseInsensitiveUTF8(s, prefix)`

适用于 25.10.0 起。如果 s 以不区分大小写的 prefix 开头，则返回 1，否则返回 0。UInt8

示例 `SELECT startsWithCaseInsensitiveUTF8('приставка', 'при')`

### startsWithUTF8

`startsWithUTF8(s, prefix)`

如果 s 以 prefix 开头，则返回 1，否则返回 0。UInt8

示例 `SELECT startsWithUTF8('приставка', 'при')`

### stringBytesEntropy

`stringBytesEntropy(s)`

适用于 25.6.0 起。返回字符串中字节分布的 Shannon 熵值。Float64

示例 `SELECT stringBytesEntropy('Hello, world!')`

### stringBytesUniq

`stringBytesUniq(s)`

返回字符串中唯一字节的数量。UInt16

示例 `SELECT stringBytesUniq('Hello')`

### stringJaccardIndex

`stringJaccardIndex(s1, s2)`

返回两个字符串之间的 Jaccard 相似系数。Float64

示例 `SELECT stringJaccardIndex('clickhouse', 'mouse')`

### stringJaccardIndexUTF8

`stringJaccardIndexUTF8(s1, s2)`

返回两个 UTF-8 字符串之间的 Jaccard 相似系数。Float64

示例 `SELECT stringJaccardIndexUTF8('我爱你', '我也爱你')`

### substring

`substring(s, offset[, length])`

适用于 1.1.0 起。别名 byteSlice, mid, substr。返回从索引 offset 开始、长度最多为 length 个字节的 s 的子字符串。String

示例 `SELECT 'database' AS db, substr(db, 5), substr(db, 5, 1)`

### substringIndex

`substringIndex(s, delim, count)`

适用于 23.7.0 起。别名 SUBSTRING_INDEX。返回 s 中在第 count 次出现的 delim 之前的子串。String

示例 `SELECT substringIndex('www.clickhouse.com', '.', 2)`

### substringIndexUTF8

`substringIndexUTF8(s, delim, count)`

适用于 23.7.0 起。返回 s 中第 count 次出现 delim 之前的子字符串。String

示例 `SELECT substringIndexUTF8('www.straßen-in-europa.de', '.', 2)`

### substringUTF8

`substringUTF8(s, offset[, length])`

适用于 1.1.0 起。返回从码点索引 offset 开始，长度为 length 个码点的 s 的子串。String

示例 `SELECT 'Täglich grüßt das Murmeltier.' AS str, substringUTF8(str, 9), substringUTF8(str, 9, 5)`

### toValidUTF8

`toValidUTF8(s)`

返回一个有效的 UTF-8 字符串。String

示例 `SELECT toValidUTF8('\\x61\\xF0\\x80\\x80\\x80b')`

### trimBoth

`trimBoth(s[, trim_characters])`

别名 trim。返回在字符串两端移除指定字符后的结果。String

示例 `SELECT trimBoth('$$ClickHouse$$', '$')`

### trimLeft

`trimLeft(input[, trim_characters])`

别名 ltrim。返回从左侧去除了指定字符的字符串。String

示例 `SELECT trimLeft('ClickHouse', 'Click')`

### trimRight

`trimRight(s[, trim_characters])`

适用于 20.1.0 起。别名 rtrim。返回从右侧去除了指定字符的字符串。String

示例 `SELECT trimRight('ClickHouse','House')`

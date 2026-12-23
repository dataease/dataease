# string-functions · endsWithCaseInsensitive 至 regexpPosition

> 在 ClickHouse 查 string-functions 的参数、写法或返回结果时读。

### endsWithCaseInsensitive

`endsWithCaseInsensitive(s, suffix)`

适用于 25.10.0 起。如果 s 的结尾在不区分大小写的情况下等于 suffix，则返回 1，否则返回 0。UInt8

示例 `SELECT endsWithCaseInsensitive('ClickHouse', 'HOUSE')`

### endsWithCaseInsensitiveUTF8

`endsWithCaseInsensitiveUTF8(s, suffix)`

适用于 25.10.0 起。如果 s 以不区分大小写的 suffix 结尾，则返回 1，否则返回 0。UInt8

示例 `SELECT endsWithCaseInsensitiveUTF8('данных', 'ых')`

### endsWithUTF8

`endsWithUTF8(s, suffix)`

适用于 23.8.0 起。如果 s 以 suffix 结尾，则返回 1，否则返回 0。UInt8

示例 `SELECT endsWithUTF8('данных', 'ых')`

### extractTextFromHTML

`extractTextFromHTML(html)`

适用于 21.3.0 起。返回提取出的文本内容，其中空白字符已规范化处理。String

### firstLine

`firstLine(s)`

适用于 23.7.0 起。返回输入字符串的第一行；如果没有换行符，则返回整个字符串。String

示例 `SELECT firstLine('foo\\nbar\\nbaz')`

### idnaDecode

`idnaDecode(s)`

适用于 24.1.0 起。按照 IDNA 机制返回输入字符串的 Unicode（UTF-8）表示形式。String

示例 `SELECT idnaDecode('xn--strae-oqa.xn--mnchen-3ya.de')`

### idnaEncode

`idnaEncode(s)`

适用于 24.1.0 起。按照 IDNA 机制返回输入字符串的 ASCII 表示形式。String

示例 `SELECT idnaEncode('straße.münchen.de')`

### initcap

`initcap(s)`

返回对 s 中每个单词的首字母转换为大写后的结果。String

示例 `SELECT initcap('building for fast')`

### initcapUTF8

适用于 23.7.0 起。返回将 s 中每个单词首字母转换为大写后的字符串。String

示例 `SELECT initcapUTF8('не тормозит')`

### isValidASCII

`isValidASCII(str)`

适用于 25.9.0 起。别名 isASCII。**示例**

示例 `SELECT isValidASCII('hello') AS is_ascii, isValidASCII('你好') AS is_not_ascii`

### isValidUTF8

`isValidUTF8(s)`

适用于 20.1.0 起。如果这组字节构成有效的 UTF-8 编码文本，则返回 1，否则返回 0。UInt8

示例 `SELECT isValidUTF8('\\xc3\\xb1') AS valid, isValidUTF8('\\xc3\\x28') AS invalid`

### jaroSimilarity

`jaroSimilarity(s1, s2)`

返回两个字符串之间的 Jaro 相似度。Float64

示例 `SELECT jaroSimilarity('clickhouse', 'click')`

### jaroWinklerSimilarity

`jaroWinklerSimilarity(s1, s2)`

返回两个字符串之间的 Jaro-Winkler 相似度。Float64

示例 `SELECT jaroWinklerSimilarity('clickhouse', 'click')`

### left

`left(s, offset)`

适用于 22.1.0 起。返回：

示例 `SELECT left('Hello World', 5)`

### leftPad

`leftPad(string, length[, pad_string])`

适用于 21.8.0 起。别名 lpad。返回一个按指定长度左侧填充后的字符串。String

示例 `SELECT leftPad('abc', 7, '*'), leftPad('def', 7)`

### leftPadUTF8

`leftPadUTF8(string, length[, pad_string])`

适用于 21.8.0 起。返回指定长度的左侧填充字符串。String

示例 `SELECT leftPadUTF8('абвг', 7, '*'), leftPadUTF8('дежз', 7)`

### leftUTF8

`leftUTF8(s, offset)`

适用于 22.1.0 起。返回：

示例 `SELECT leftUTF8('Привет', 4)`

### lengthUTF8

`lengthUTF8(s)`

适用于 1.1.0 起。别名 CHARACTER_LENGTH, CHAR_LENGTH。字符串 s 的长度，以 Unicode 码点计。UInt64

示例 `SELECT lengthUTF8('Здравствуй, мир!')`

### lower

`lower(s)`

别名 lcase。返回由 s 转换得到的小写字符串。String

示例 `SELECT lower('CLICKHOUSE')`

### lowerUTF8

`lowerUTF8(input)`

适用于 1.1.0 起。返回一个小写形式的字符串。String

示例 `SELECT lowerUTF8('München') as Lowerutf8`

### naturalSortKey

`naturalSortKey(s)`

适用于 26.3.0 起。别名 NATURAL_SORT_KEY。返回从 s 生成的自然排序键字符串。String

示例 `SELECT s FROM t ORDER BY naturalSortKey(s)`

### normalizeUTF8NFC

`normalizeUTF8NFC(str)`

适用于 21.11.0 起。返回该 UTF-8 字符串的 NFC 归一化形式。String

示例 `SELECT 'é' AS original, -- e + combining acute accent (U+0065 + U+0301)`

### normalizeUTF8NFD

`normalizeUTF8NFD(str)`

适用于 21.11.0 起。返回该 UTF-8 字符串的 NFD 规范化形式。String

示例 `SELECT 'é' AS original, -- é (U+00E9)`

### normalizeUTF8NFKC

`normalizeUTF8NFKC(str)`

适用于 21.11.0 起。返回该 UTF-8 字符串的 NFKC 规范化形式。String

示例 `SELECT '① ② ③' AS original, -- Circled number characters`

### normalizeUTF8NFKCCasefold

`normalizeUTF8NFKCCasefold(str)`

适用于 26.3.0 起。返回 UTF-8 字符串经 NFKC&#95;Casefold 归一化后的结果。String

### normalizeUTF8NFKD

`normalizeUTF8NFKD(str)`

返回该 UTF-8 字符串的 NFKD 规范化形式。String

示例 `SELECT 'H₂O²' AS original, -- H + subscript 2 + O + superscript 2`

### punycodeDecode

`punycodeDecode(s)`

返回输入值对应的明文字符串。String

示例 `SELECT punycodeDecode('Mnchen-3ya')`

### punycodeEncode

`punycodeEncode(s)`

返回输入值的 Punycode 表示。String

示例 `SELECT punycodeEncode('München')`

### regexpExtract

`regexpExtract(haystack, pattern[, index])`

适用于 23.2.0 起。别名 REGEXP_EXTRACT。返回匹配的字符串 String

### regexpPosition

`regexpPosition(haystack, pattern[, position[, occurrence[, return_option[, flags[, subexpression]]]]])`

适用于 26.5.0 起。别名 regexpInstr, regexp_instr。返回匹配的字节位置；如果未找到，则返回 0。UInt64

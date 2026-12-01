# string-functions · CRC32 至 endsWith

> 在 ClickHouse 查 string-functions 的参数、写法或返回结果时读。

### CRC32

`CRC32(s)`

返回该字符串的 CRC32 校验和。UInt32

示例 `SELECT CRC32('ClickHouse')`

### CRC32IEEE

`CRC32IEEE(s)`

返回该字符串的 CRC32 校验和。UInt32

示例 `SELECT CRC32IEEE('ClickHouse')`

### CRC64

`CRC64(s)`

返回该字符串的 CRC64 校验和。UInt64

示例 `SELECT CRC64('ClickHouse')`

### appendTrailingCharIfAbsent

`appendTrailingCharIfAbsent(s, c)`

适用于 1.1.0 起。返回字符串 s：如果 s 不以字符 c 结尾，则在末尾追加字符 c。String

### ascii

`ascii(s)`

返回第一个字符的 ASCII 码点。如果 s 为空，结果为 0。如果第一个字符不是 ASCII 字符，或者不属于 UTF-16 的 Latin-1 补充区，则结果未定义。Int32

示例 `SELECT ascii('234')`

### base32Decode

`base32Decode(encoded)`

适用于 25.6.0 起。返回一个字符串，包含参数解码后的值。String

示例 `SELECT base32Decode('IVXGG33EMVSA====')`

### base32Encode

`base32Encode(plaintext)`

返回一个字符串，包含参数的编码结果。String 或 FixedString

示例 `SELECT base32Encode('Encoded')`

### base58Decode

`base58Decode(encoded[, expected_size])`

适用于 22.7.0 起。返回一个字符串，包含参数解码后的值。String

示例 `SELECT base58Decode('JxF12TrwUP45BMd')`

### base58Encode

`base58Encode(plaintext)`

返回一个包含该参数编码后值的字符串。String

示例 `SELECT base58Encode('ClickHouse')`

### base64Decode

`base64Decode(encoded)`

别名 FROM_BASE64。返回解码后的字符串。String

示例 `SELECT base64Decode('Y2xpY2tob3VzZQ==')`

### base64Encode

`base64Encode(plaintext)`

适用于 18.16.0 起。别名 TO_BASE64。返回一个包含参数编码值的字符串。String

示例 `SELECT base64Encode('clickhouse')`

### base64URLDecode

`base64URLDecode(encoded)`

适用于 24.6.0 起。返回一个包含该参数解码后值的字符串。String

示例 `SELECT base64URLDecode('aHR0cHM6Ly9jbGlja2hvdXNlLmNvbQ')`

### base64URLEncode

`base64URLEncode(plaintext)`

返回一个包含参数编码后值的字符串。String

### basename

`basename(expr)`

适用于 20.1.0 起。返回输入字符串中最后一个正斜杠或反斜杠之后的部分。如果输入字符串以斜杠或反斜杠结尾，则函数返回空字符串。如果没有斜杠或反斜杠，则返回原始字符串。String

示例 `SELECT 'some/long/path/to/file' AS a, basename(a)`

### byteHammingDistance

`byteHammingDistance(s1, s2)`

适用于 23.9.0 起。别名 mismatches。返回两个字符串的汉明距离。UInt64

示例 `SELECT byteHammingDistance('karolin', 'kathrin')`

### caseFoldUTF8

`caseFoldUTF8(str)`

适用于 26.3.0 起。经过大小写折叠的 UTF-8 字符串。String

示例 `SELECT caseFoldUTF8('Straße')`

### compareSubstrings

`compareSubstrings(s1, s2, s1_offset, s2_offset, num_bytes)`

返回：

示例 `SELECT compareSubstrings('Saxony', 'Anglo-Saxon', 0, 6, 5) AS result`

### concat

`concat([s1, s2, ...])`

适用于 1.1.0 起。返回由参数拼接得到的 String。如果任一参数为 NULL，则函数返回 NULL。如果没有参数，则返回空字符串。Nullable(String)

示例 `SELECT concat('Hello, ', 'World!')`

### concatAssumeInjective

`concatAssumeInjective([s1, s2, ...])`

适用于 1.1.0 起。返回通过连接各参数生成的字符串。如果任一参数值为 NULL，则函数返回 NULL。如果未传递任何参数，则返回空字符串。String

示例 `SELECT concat(key1, key2), sum(value) FROM key_val GROUP BY concatAssumeInjective(key1, key2)`

### concatWithSeparator

`concatWithSeparator(sep[, exp1, exp2, ...])`

别名 concat_ws。返回由参数连接生成的 String。如果任一参数值为 NULL，则函数返回 NULL。String

示例 `SELECT concatWithSeparator('a', '1', '2', '3', '4')`

### concatWithSeparatorAssumeInjective

`concatWithSeparatorAssumeInjective(sep[, exp1, exp2, ... ])`

适用于 22.12.0 起。返回由参数连接而成的字符串。如果任意参数值为 NULL，则函数返回 NULL。String

### conv

`conv(number, from_base, to_base)`

适用于 25.10.0 起。目标基数下该数值的字符串表示形式。

示例 `SELECT conv('10', 10, 2)`

### convertCharset

`convertCharset(s, from, to)`

适用于 1.1.0 起。返回将字符串 s 从编码 from 转换为编码 to 后的结果字符串。String

示例 `SELECT convertCharset('Café', 'UTF-8', 'ISO-8859-1')`

### damerauLevenshteinDistance

`damerauLevenshteinDistance(s1, s2)`

适用于 24.1.0 起。返回两个字符串的 Damerau-Levenshtein 距离。UInt64

示例 `SELECT damerauLevenshteinDistance('clickhouse', 'mouse')`

### decodeHTMLComponent

`decodeHTMLComponent(s)`

返回一个字符串，其中的 HTML 实体已被解码。String

### decodeXMLComponent

`decodeXMLComponent(s)`

适用于 21.2.0 起。返回对其中 XML 实体解码后的字符串。String

### editDistance

`editDistance(s1, s2)`

别名 levenshteinDistance。返回两个字符串之间的编辑距离。UInt64

示例 `SELECT editDistance('clickhouse', 'mouse')`

### editDistanceUTF8

`editDistanceUTF8(s1, s2)`

适用于 24.6.0 起。别名 levenshteinDistanceUTF8。返回两个 UTF-8 字符串之间的编辑距离。UInt64

示例 `SELECT editDistanceUTF8('我是谁', '我是我')`

### encodeXMLComponent

`encodeXMLComponent(s)`

返回转义后的字符串。String

### endsWith

`endsWith(s, suffix)`

如果 s 以 suffix 结尾，则返回 1，否则返回 0。UInt8

示例 `SELECT endsWith('ClickHouse', 'House')`

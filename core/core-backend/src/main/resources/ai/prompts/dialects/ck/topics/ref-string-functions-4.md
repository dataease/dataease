# string-functions · tryBase32Decode 至 upperUTF8

> 在 ClickHouse 查 string-functions 的参数、写法或返回结果时读。

### tryBase32Decode

`tryBase32Decode(encoded)`

返回一个包含参数解码后值的字符串。String

示例 `SELECT tryBase32Decode('IVXGG33EMVSA====')`

### tryBase58Decode

`tryBase58Decode(encoded[, expected_size])`

适用于 22.10.0 起。返回一个字符串，包含参数解码后的值。String

示例 `SELECT tryBase58Decode('3dc8KtHrwM') AS res, tryBase58Decode('invalid') AS res_invalid`

### tryBase64Decode

`tryBase64Decode(encoded)`

返回一个包含该参数解码结果的字符串。String

示例 `SELECT tryBase64Decode('Y2xpY2tob3VzZQ==')`

### tryBase64URLDecode

`tryBase64URLDecode(encoded)`

返回一个包含参数解码后值的字符串。String

示例 `SELECT tryBase64URLDecode('aHR0cHM6Ly9jbGlja2hvdXNlLmNvbQ')`

### tryIdnaEncode

`tryIdnaEncode(s)`

适用于 24.1.0 起。根据输入值的 IDNA 规则返回输入字符串的 ASCII 表示形式，如果输入无效则返回空字符串。String

示例 `SELECT tryIdnaEncode('straße.münchen.de')`

### tryPunycodeDecode

`tryPunycodeDecode(s)`

返回输入值解码后的字符串，如果输入无效则返回空字符串。String

示例 `SELECT tryPunycodeDecode('Mnchen-3ya')`

### upper

`upper(s)`

适用于 1.1.0 起。别名 ucase。返回由 s 转换得到的大写字符串。String

示例 `SELECT upper('clickhouse')`

### upperUTF8

`upperUTF8(s)`

适用于 1.1.0 起。返回一个 String 数据类型的值。String

示例 `SELECT upperUTF8('München') AS Upperutf8`

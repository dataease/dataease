# Impala 字符串处理与编码

> 在 Apache Impala 4.5.0 按字符或字节取长度、截取拼接字符串、处理 UTF-8 或清理空白时读。

## SUBSTR / SUBSTRING

从 1 开始取子串，省略长度读到结尾。

`(STRING, BIGINT)` / `(STRING, BIGINT, BIGINT)` → `STRING`

示例 `SUBSTR('abcdef', 2, 3)`

## UTF8_SUBSTR / UTF8_SUBSTRING

按 UTF-8 字符位置截取。

`(STRING, BIGINT)` / `(STRING, BIGINT, BIGINT)` → `STRING`

示例 `UTF8_SUBSTR('北京上海', 2, 2)`

## SPLIT_PART

按分隔符拆分，字段编号从 1 开始。

`(STRING, STRING, BIGINT)` → `STRING`

示例 `SPLIT_PART('a,b,c', ',', 2)`

## BASE64ENCODE

按 Base64 编码字符串字节。

`(STRING)` → `STRING`

示例 `BASE64ENCODE('AB')`

## BASE64DECODE

解码 Base64，结果是原始字节串。

`(STRING)` → `STRING`

示例 `BASE64DECODE('QUI=')`

## LEFT / STRLEFT

取左侧指定长度的子串。

`(STRING, BIGINT)` → `STRING`

示例 `LEFT('abcd', 2)`

## RIGHT / STRRIGHT

取右侧指定长度的子串。

`(STRING, BIGINT)` → `STRING`

示例 `RIGHT('abcd', 2)`

## SPACE

生成指定数目的空格。

`(BIGINT)` → `STRING`

示例 `SPACE(3)`

## REPEAT

重复字符串指定次数。

`(STRING, BIGINT)` → `STRING`

示例 `REPEAT('ab', 2)`

## LPAD

在左侧填充到目标长度，过长的输入会被截断。

`(STRING, BIGINT, STRING)` → `STRING`

示例 `LPAD('9', 3, '0')`

## RPAD

在右侧填充到目标长度，过长的输入会被截断。

`(STRING, BIGINT, STRING)` → `STRING`

示例 `RPAD('9', 3, '0')`

## BYTES

计算字节数，适合核对 UTF-8 存储长度。

`(STRING)` → `INT`

示例 `BYTES('中国')`

## LENGTH

求输入长度，语义与类型和 UTF8_MODE 有关。BINARY 的长度按字节计。

`(STRING)` / `(BINARY)` / `(CHAR)` → `INT`

示例 `LENGTH('abcd')`

## CHAR_LENGTH / CHARACTER_LENGTH

求字符串长度，核对 UTF8_MODE 对字符计数的影响。

`(STRING)` → `INT`

示例 `CHAR_LENGTH('abcd')`

## UTF8_LENGTH

按 UTF-8 字符计数。

`(STRING)` → `INT`

示例 `UTF8_LENGTH('中文')`

## LOWER / LCASE / UDF_LOWER

转换为小写。

`(STRING)` → `STRING`

示例 `LOWER('AbC')`

## LOWER_ASCII / LCASE_ASCII

按 ASCII 转换为小写。

`(STRING)` → `STRING`

示例 `LOWER_ASCII('AbC')`

## LOWER_UTF8 / LCASE_UTF8

按 UTF-8 转换为小写。

`(STRING)` → `STRING`

示例 `LOWER_UTF8('ÄBC')`

## UPPER / UCASE

转换为大写。

`(STRING)` → `STRING`

示例 `UPPER('Abc')`

## UPPER_ASCII / UCASE_ASCII

按 ASCII 转换为大写。

`(STRING)` → `STRING`

示例 `UPPER_ASCII('Abc')`

## UPPER_UTF8 / UCASE_UTF8

按 UTF-8 转换为大写。

`(STRING)` → `STRING`

示例 `UPPER_UTF8('übc')`

## INITCAP

每个词的首字母大写，其余转小写。

`(STRING)` → `STRING`

示例 `INITCAP('red apple')`

## INITCAP_ASCII

按 ASCII 规则处理词首大写。

`(STRING)` → `STRING`

示例 `INITCAP_ASCII('red apple')`

## INITCAP_UTF8

按 UTF-8 规则处理词首大写。

`(STRING)` → `STRING`

示例 `INITCAP_UTF8('école test')`

## REPLACE

替换所有匹配的字面子串。

`(STRING, STRING, STRING)` → `STRING`

示例 `REPLACE('a-b-a', 'a', 'x')`

## REVERSE

反转字符串。多字节文本优先选明确按字符反转的形式。

`(STRING)` → `STRING`

示例 `REVERSE('abc')`

## UTF8_REVERSE

按 UTF-8 字符反转。

`(STRING)` → `STRING`

示例 `UTF8_REVERSE('中文')`

## TRANSLATE

按映射逐字符替换。源字符无对应目标字符时删除。

`(STRING, STRING, STRING)` → `STRING`

示例 `TRANSLATE('abc', 'ac', 'xz')`

## TRIM / BTRIM

清理两端空格。BTRIM 可指定字符集。标准 TRIM 还支持 LEADING、TRAILING、BOTH 和 FROM。

TRIM `(STRING)` → `STRING`

BTRIM `(STRING)` / `(STRING, STRING)` → `STRING`

示例 `TRIM(' abc ')`

## LTRIM

移除左侧空格或指定字符集。

`(STRING)` / `(STRING, STRING)` → `STRING`

示例 `LTRIM('  abc')`

## RTRIM

移除右侧空格或指定字符集。

`(STRING)` / `(STRING, STRING)` → `STRING`

示例 `RTRIM('abc  ')`

## UTF8_TRIM / UTF8_BTRIM

按 UTF-8 清理两端空格。UTF8_BTRIM 可传待删除字符集。

UTF8_TRIM `(STRING)` → `STRING`

UTF8_BTRIM `(STRING)` / `(STRING, STRING)` → `STRING`

示例 `UTF8_TRIM(' 中文 ')`

## UTF8_LTRIM

按 UTF-8 清理左侧空格或指定字符集。

`(STRING)` / `(STRING, STRING)` → `STRING`

示例 `UTF8_LTRIM(' 中文')`

## UTF8_RTRIM

按 UTF-8 清理右侧空格或指定字符集。

`(STRING)` / `(STRING, STRING)` → `STRING`

示例 `UTF8_RTRIM('中文 ')`

## ASCII

返回首字符的 ASCII 数值。

`(STRING)` → `INT`

示例 `ASCII('A')`

## CHR

按数字编码生成字符。

`(INT)` → `STRING`

示例 `CHR(65)`

## CONCAT

按参数顺序拼接文本，也有全部为 BINARY 的重载。

`(STRING, ...)` → `STRING`。`(BINARY, ...)` → `BINARY`

示例 `CONCAT('a', 'b')`

## CONCAT_WS

以首参为分隔符连接后续参数。

`(STRING, STRING, ...)` → `STRING`

示例 `CONCAT_WS('/', 'a', 'b')`

## PRETTYPRINT_BYTES

将字节数格式化为带单位的易读文本。

`(BIGINT)` / `(INT)` / `(SMALLINT)` / `(TINYINT)` → `STRING`

示例 `PRETTYPRINT_BYTES(1024)`

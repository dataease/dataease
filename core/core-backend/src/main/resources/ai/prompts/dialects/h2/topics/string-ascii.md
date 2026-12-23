# 文本、编码、正则与 XML · ASCII 至 CONCAT

> 比较字符数和字节数、计算码值或拼接字符串时读。ASCII、BIT_LENGTH、CHAR_LENGTH、OCTET_LENGTH、CHAR、CONCAT。

## ASCII

`ASCII(string)`

取首字符的码值，空字符串返回 NULL。

示例 `ASCII('AB')`。本例返回 `INTEGER`，`65`。

## BIT_LENGTH

`BIT_LENGTH(bytes)`

按位统计二进制值长度。字符串按编码后的字节计。

示例 `BIT_LENGTH(X'A0B1')`。本例返回 `BIGINT`，`16`。

## CHAR_LENGTH

`{ CHAR_LENGTH | CHARACTER_LENGTH | { LENGTH } } ( string )`

统计字符序列长度。H2 按 UTF-16 代码单元计数，补充平面字符占两位。

示例 `CHAR_LENGTH('汉a')`。本例返回 `BIGINT`，`2`。

## OCTET_LENGTH

`OCTET_LENGTH(bytes)`

统计字节数，UTF-8 中汉字通常需三个字节。

示例 `OCTET_LENGTH('汉a')`。本例返回 `BIGINT`，`4`。

## CHAR

`{ CHAR | CHR } ( int )`

按整数码值构造字符。

示例 `CHAR(66)`。本例返回 `CHARACTER VARYING`，`B`。

## CONCAT

`CONCAT(string, string [,...])`

按参数顺序拼接文本，忽略 NULL。

示例 `CONCAT('AB',NULL,'C')`。本例返回 `CHARACTER VARYING`，`ABC`。

# 文本、编码、正则与 XML · STRINGENCODE 至 XMLATTR

> 转义、UTF-8 编解码、切片或引用物理标识符时读。STRINGENCODE、STRINGTOUTF8、SUBSTRING、UTF8TOSTRING、QUOTE_IDENT、XMLATTR。

## STRINGENCODE

`STRINGENCODE(string)`

将制表符等特殊字符转换成可见的转义串。

示例 `STRINGENCODE(CHAR(9))`。本例返回 `CHARACTER VARYING`，`\t`。

## STRINGTOUTF8

`STRINGTOUTF8(string)`

把字符编码为 UTF-8 字节。

示例 `STRINGTOUTF8('汉')`。本例返回 `BINARY VARYING`，`X'E6B189'`。

## SUBSTRING

`SUBSTRING ( {string|bytes} FROM startInt [ FOR lengthInt ] ) | { { SUBSTRING | SUBSTR } ( {string|bytes}, startInt [, lengthInt ] ) }`

从一开始计数，按可选长度取子串。二进制输入按字节切片。

示例 `SUBSTRING('ABCD' FROM 2 FOR 2)`。本例返回 `CHARACTER VARYING`，`BC`。

## UTF8TOSTRING

`UTF8TOSTRING(bytes)`

把 UTF-8 字节解码为文本。

示例 `UTF8TOSTRING(X'E6B189')`。本例返回 `CHARACTER VARYING`，`汉`。

## QUOTE_IDENT

`QUOTE_IDENT(string)`

生成可用作 SQL 标识符的文本，自动包裹并转义双引号。

示例 `QUOTE_IDENT('order detail')`。本例返回 `CHARACTER VARYING`，`"order detail"`。

## XMLATTR

`XMLATTR(nameString, valueString)`

生成单个 XML 属性，对属性值转义。

示例 `XMLATTR('k','a&b')`。本例返回 `CHARACTER VARYING`，` k="a&amp;b"`。

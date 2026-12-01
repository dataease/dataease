# 字符和二进制（CONVERT 至 FROM_BASE64）

> 字符串截取、字符或字节长度、匹配、编码或摘要计算；CONVERT、DIFFERENCE、ENDS_WITH、FORMAT_DATE、FORMAT_DATETIME、FORMAT_TIME、FORMAT_TIMESTAMP、FROM_BASE32、FROM_BASE64时读。

DataEase Calcite 1.35.40-de，JAVA 词法，fun=all，2026-12-01 核对。
[Apache Calcite 1.35.0 SQL 参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions)

## CONVERT

区分标准字符集转换、兼容库的目标类型转换以及 JDBC 形式 {fn CONVERT(value, SQL_type)}。跨源的类型转换优先 CAST。

形式：`CONVERT(string, charSet1, charSet2)`；
`CONVERT(value USING transcodingName)`；`CONVERT(type, expression [, style])`。

实测 `CONVERT(VARCHAR,'abc')` → `abc`（VARCHAR）。

实测 `CONVERT('abc' USING UTF8)` → `abc`（CHAR）。

## DIFFERENCE

比较两段文本的 SOUNDEX 编码相似程度，返回整数。

形式：`DIFFERENCE(string, string)`。

实测 `DIFFERENCE('abc', 'abc')` → `4`（INTEGER）。

## ENDS_WITH

判断第一个字符串是否以第二个字符串结尾，返回 BOOLEAN。

形式：`ENDS_WITH(string1, string2)`。

实测 `ENDS_WITH('abc', 'abc')` → `true`（BOOLEAN）。

## FORMAT_DATE

按相应库的格式字符串将日期时间表示成文本，格式符随函数变化。

形式：`FORMAT_DATE(string, date)`。

实测 `FORMAT_DATE('abc', DATE '2025-01-09')` → `abc`（VARCHAR）。

## FORMAT_DATETIME

按相应库的格式字符串将日期时间表示成文本，格式符随函数变化。

形式：`FORMAT_DATETIME(string, timestamp)`。

实测 `FORMAT_DATETIME('abc', TIMESTAMP '2025-01-09 12:30:00')` → `abc`（VARCHAR）。

## FORMAT_TIME

按相应库的格式字符串将日期时间表示成文本，格式符随函数变化。

形式：`FORMAT_TIME(string, time)`。

实测 `FORMAT_TIME('abc', TIME '12:30:00')` → `abc`（VARCHAR）。

## FORMAT_TIMESTAMP

按相应库的格式字符串将日期时间表示成文本，格式符随函数变化。

形式：`FORMAT_TIMESTAMP(string timestamp)`。

实测 `FORMAT_TIMESTAMP('%F',CAST(TIMESTAMP '2024-01-12 14:30:01' AS TIMESTAMP
WITH LOCAL TIME ZONE))` → `2024-01-12`（VARCHAR）。

## FROM_BASE32

把 Base32 编码文本解码为二进制。

形式：`FROM_BASE32(string)`。

实测 `FROM_BASE32('abc')` → `00`（VARBINARY）。

## FROM_BASE64

把 Base64 编码文本解码为二进制。

形式：`FROM_BASE64(string)`。

实测 `FROM_BASE64('abc')` → `69b7`（VARBINARY）。

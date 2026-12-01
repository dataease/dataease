# 字符和二进制（ASCII 至 CONCAT_WS）

> 字符串截取、字符或字节长度、匹配、编码或摘要计算；ASCII、BIT_LENGTH、CHAR、CHARACTER_LENGTH、CHAR_LENGTH、CHR、COMPRESS、CONCAT、CONCAT_WS时读。

DataEase Calcite 1.35.40-de，JAVA 词法，fun=all，2026-12-01 核对。
[Apache Calcite 1.35.0 SQL 参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions)

## ASCII

字符串首字符的编码数值。

形式：`ASCII(CHARACTER)`。

实测 `ASCII('abc')` → `97`（INTEGER）。

## BIT_LENGTH

返回输入值的位数，字节长度乘以 8。

形式：`BIT_LENGTH(binary)`；`BIT_LENGTH(string)`。

实测 `BIT_LENGTH('abc')` → `24`（INTEGER）。

## CHAR

从整数编码构建字符。

形式：`CHAR(integer)`。

实测 `CHAR(65)` → `A`（CHAR）。

## CHARACTER_LENGTH

字符数，按字符度量文本长度。

形式：`CHARACTER_LENGTH(string)`。

实测 `CHARACTER_LENGTH('abc')` → `3`（INTEGER）。

## CHAR_LENGTH

字符数，按字符度量文本长度。

形式：`CHAR_LENGTH(string)`。

实测 `CHAR_LENGTH('abc')` → `3`（INTEGER）。

## CHR

从整数编码构建字符。

形式：`CHR(integer)`。

实测 `CHR(65)` → `A`（CHAR）。

## COMPRESS

将文本压缩为二进制。

形式：`COMPRESS(string)`。

实测 `COMPRESS('abc')` → `03000000789c4b4c4a0600024d0127`（VARBINARY）。

## CONCAT

fun=all 下同名注册项的 NULL 规则不同。当前宿主对三个字符参数选中含 NULL 即返回 NULL 的实现。

形式：`CONCAT(string, string)`；`CONCAT(string [, string]*)`。

实测 `CONCAT('a', CAST(NULL AS VARCHAR),'c')` → `NULL`（VARCHAR）。

## CONCAT_WS

第一个参数是分隔符，后跟要连接的字符串。库定义对参数个数及 NULL 的处理有差异。

形式：`CONCAT_WS(separator, str1 [, string]*)`；
`CONCAT_WS(separator, str1, str2 [, string]*)`。

实测 `CONCAT_WS(',','a','b')` → `a,b`（VARCHAR）。

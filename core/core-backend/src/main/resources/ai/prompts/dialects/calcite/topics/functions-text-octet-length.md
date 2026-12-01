# 字符和二进制（OCTET_LENGTH 至 RPAD）

> 字符串截取、字符或字节长度、匹配、编码或摘要计算；OCTET_LENGTH、OVERLAY、POSITION、REGEXP_REPLACE、REPEAT、REPLACE、REVERSE、RIGHT、RPAD时读。

DataEase Calcite 1.35.40-de，JAVA 词法，fun=all，2026-12-01 核对。
[Apache Calcite 1.35.0 SQL 参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions)

## OCTET_LENGTH

返回二进制或受支持字符串值的字节数。

形式：`OCTET_LENGTH(binary)`。

实测 `OCTET_LENGTH(X'0102')` → `2`（INTEGER）。

## OVERLAY

在给定起点和长度处以替换串覆盖原文本。

形式：`OVERLAY(string1 PLACING string2 FROM integer [FOR integer2])`；
`OVERLAY(binary1 PLACING binary2 FROM integer [FOR integer2])`。

实测
`SELECT OVERLAY('abc' PLACING 'abc' FROM 2 FOR 2) FROM (VALUES (1)) AS t(x)` →
`aabc`（VARCHAR）。

## POSITION

求子串起始位置，常见形式从 1 计，未找到返回 0；形式不同会改变参数次序。

形式：`POSITION(substring IN string)`；
`POSITION(substring IN string FROM integer)`；`POSITION(binary1 IN binary2)`；
`POSITION(binary1 IN binary2 FROM integer)`。

实测 `POSITION('abc' IN 'abc')` → `1`（INTEGER）。

## REGEXP_REPLACE

按正则模式替换匹配子串。带起点、出现次数或标志的重载依库而异。

形式：`REGEXP_REPLACE(string, regexp, rep [, pos [, occurrence [, matchType]]])`。

实测 `REGEXP_REPLACE('abc','b','x')` → `axc`（VARCHAR）。

## REPEAT

重复字符串指定次数。

形式：`REPEAT(string, integer)`。

实测 `REPEAT('abc', 2)` → `abcabc`（VARCHAR）。

## REPLACE

将文本中匹配的字串替换为新串。

形式：`REPLACE(STRING, STRING, STRING)`。

实测 `REPLACE('abc', 'abc', 'abc')` → `abc`（VARCHAR）。

## REVERSE

反转文本字符顺序。

形式：`REVERSE(string)`。

实测 `REVERSE('abc')` → `cba`（VARCHAR）。

## RIGHT

截取字符串最右边指定数量的字符。

形式：`RIGHT(string, length)`。

实测 `RIGHT('abc', 2)` → `bc`（VARCHAR）。

实测 `RIGHT(X'0102', 2)` → `0102`（VARBINARY）。

## RPAD

从右侧填充文本至目标长度，可指定填充字符。

形式：`RPAD(string, length[, pattern])`。

实测 `RPAD('abc', 2, 'abc')` → `ab`（VARCHAR）。

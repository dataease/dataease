# 字符和二进制（STRPOS 至 TRANSLATE3）

> 字符串截取、字符或字节长度、匹配、编码或摘要计算；STRPOS、SUBSTR、SUBSTRING、SUBSTRING_INDEX、TO_BASE32、TO_BASE64、TO_HEX、TRANSLATE、TRANSLATE3时读。

DataEase Calcite 1.35.40-de，JAVA 词法，fun=all，2026-12-01 核对。
[Apache Calcite 1.35.0 SQL 参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions)

## STRPOS

求子串起始位置，常见形式从 1 计，未找到返回 0；形式不同会改变参数次序。

形式：`STRPOS(string, substring)`。

实测 `INSTR('abc', 'abc', 2, 2)` → `0`（INTEGER）。

## SUBSTR

从字符串给定位置取指定长度的子串，返回文本。当前 fun=all 的常量样本在多个同名重载之间解析失败，可用 SUBSTRING(text FROM pos
FOR len)。

形式：`SUBSTR(string, position [, substringLength])`。

例 `SUBSTRING('abc' FROM 2 FOR 1)` 返回字符 b，可在本宿主使用。

## SUBSTRING

按起点以及可选长度取子串；位置以调用库的索引约定为准。

形式：`SUBSTRING(string FROM integer)`；
`SUBSTRING(string FROM integer FOR integer)`；`SUBSTRING(binary FROM integer)`；
`SUBSTRING(binary FROM integer FOR integer)`。

实测 `SELECT SUBSTRING(X'0102' FROM 2) FROM (VALUES (1)) AS t(x)` → `02`（
VARBINARY）。

实测 `SELECT SUBSTRING('abc' FROM 2 FOR 1)` → `b`（VARCHAR）。

## SUBSTRING_INDEX

按分隔符出现次数取指定一侧的子串。

形式：`SUBSTRING_INDEX(STRING, STRING, INTEGER)`。

已校验 `SUBSTRING_INDEX('a/b/c','/',2)` 的类型为 `VARCHAR(5)`。当前本地常量计划未能执行；用于实际源时需核对适
配器能力。

## TO_BASE32

将二进制编码为 Base32 文本。

形式：`TO_BASE32(string)`。

实测 `TO_BASE32('abc')` → `MFRGG===`（VARCHAR）。

## TO_BASE64

将二进制编码为 Base64 文本。

形式：`TO_BASE64(string)`。

实测 `TO_BASE64('abc')` → `YWJj`（VARCHAR）。

## TO_HEX

将二进制编码为十六进制文本。

形式：`TO_HEX(binary)`。

实测 `TO_HEX(X'0102')` → `0102`（VARCHAR）。

## TRANSLATE

按字符映射逐个替换，自定义库与标准语法形式分别核对。

形式：`TRANSLATE(value USING transcodingName)`；
`TRANSLATE(expr, fromString, toString)`。

实测 `TRANSLATE('abc','a','x')` → `xbc`（VARCHAR）。

实测 `TRANSLATE('abc' USING UTF8)` → `abc`（CHAR）。

## TRANSLATE3

按字符映射逐个替换，自定义库与标准语法形式分别核对。

形式：`TRANSLATE3(STRING, STRING, STRING)`。

实测 `TRANSLATE3('abc', 'abc', 'abc')` → `abc`（VARCHAR）。

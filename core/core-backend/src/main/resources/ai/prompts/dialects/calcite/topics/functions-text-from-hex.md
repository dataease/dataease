# 字符和二进制（FROM_HEX 至 MD5）

> 字符串截取、字符或字节长度、匹配、编码或摘要计算；FROM_HEX、INITCAP、INSTR、LEFT、LENGTH、LOWER、LPAD、LTRIM、MD5时读。

DataEase Calcite 1.35.40-de，JAVA 词法，fun=all，2026-12-01 核对。
[Apache Calcite 1.35.0 SQL 参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions)

## FROM_HEX

把十六进制文本解码为二进制，两个十六进制字符表示一个字节。

形式：`FROM_HEX(varchar)`。

实测 `FROM_HEX('ABCD')` → `abcd`（VARBINARY）。

## INITCAP

按词将首字母大写，其余字母小写。

形式：`INITCAP(string)`。

实测 `INITCAP('abc')` → `Abc`（CHAR）。

## INSTR

求子串起始位置，常见形式从 1 计，未找到返回 0；形式不同会改变参数次序。

形式：`INSTR(string, substring [, from [, occurrence]])`；
`INSTR(string, substring)`。

实测 `INSTR('abc', 'abc', 2, 2)` → `0`（INTEGER）。

## LEFT

截取字符串最左边指定数量的字符。

形式：`LEFT(string, length)`。

实测 `LEFT('abc', 2)` → `ab`（VARCHAR）。

实测 `LEFT(X'0102', 2)` → `0102`（VARBINARY）。

## LENGTH

取当前字符串或二进制值长度，须核对选中的重载。

形式：`LENGTH(string)`。

实测 `LENGTH('abc')` → `3`（INTEGER）。

## LOWER

将字符转换为小写，返回字符串。

形式：`LOWER(string)`。

实测 `LOWER('abc')` → `abc`（CHAR）。

## LPAD

从左侧填充文本至目标长度，可指定填充字符。

形式：`LPAD(string, length [, pattern])`。

实测 `LPAD('abc', 2, 'abc')` → `ab`（VARCHAR）。

## LTRIM

从文本左端删除空格或相应重载指定的字符，返回文本。

形式：`LTRIM(string)`。

实测 `LTRIM('abc')` → `abc`（VARCHAR）。

## MD5

返回所选摘要算法的结果；结果表示形式取决于重载。

形式：`MD5(string)`。

实测 `MD5('abc')` → `900150983cd24fb0d6963f7d28e17f72`（VARCHAR）。

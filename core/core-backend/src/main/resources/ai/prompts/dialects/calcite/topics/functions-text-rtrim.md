# 字符和二进制（RTRIM 至 STRCMP）

> 字符串截取、字符或字节长度、匹配、编码或摘要计算；RTRIM、SHA1、SHA256、SHA512、SOUNDEX、SPACE、SPLIT、STARTS_WITH、STRCMP时读。

DataEase Calcite 1.35.40-de，JAVA 词法，fun=all，2026-12-01 核对。
[Apache Calcite 1.35.0 SQL 参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions)

## RTRIM

从文本右端删除空格或相应重载指定的字符，返回文本。

形式：`RTRIM(string)`。

实测 `RTRIM('abc')` → `abc`（VARCHAR）。

## SHA1

返回所选摘要算法的结果；结果表示形式取决于重载。

形式：`SHA1(string)`。

实测 `SHA1('abc')` → `a9993e364706816aba3e25717850c26c9cd0d89d`（VARCHAR）。

## SHA256

返回所选摘要算法的结果；结果表示形式取决于重载。

形式：`SHA256(string)`。

实测 `SHA256('abc')` →
`ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad`（VARCHAR）。

## SHA512

返回所选摘要算法的结果；结果表示形式取决于重载。

形式：`SHA512(string)`。

实测 `SHA512('abc')` →
`ddaf35a193617abacc417349ae20413112e6fa4e89a97ea20a9eeee64b55d39a2192992a274fc1a836ba3c23a3feebbd454d4423643ce80e2a9ac94fa54ca49f`
（VARCHAR）。

## SOUNDEX

将单词转为表示相似读音的编码字符串。

形式：`SOUNDEX(string)`。

实测 `SOUNDEX('abc')` → `A120`（VARCHAR）。

## SPACE

生成指定数量的空格。

形式：`SPACE(integer)`。

实测 `SPACE(3)` → `3 个空格`（VARCHAR）。

## SPLIT

按分隔符把文本或字节串切分为数组。

形式：`SPLIT(string [, delimiter])`。

实测 `SPLIT('abc', 'abc')` → `[, ]`（CHAR(3) ARRAY）。

实测 `SPLIT(X'0102', X'0102')` → `[, ]`（BINARY(2) ARRAY）。

## STARTS_WITH

判断第一个字符串是否以第二个字符串开头，返回 BOOLEAN。

形式：`STARTS_WITH(string1, string2)`。

实测 `STARTS_WITH('abc', 'abc')` → `true`（BOOLEAN）。

## STRCMP

按顺序比较两个字符串，返回负、零或正的比较值。

形式：`STRCMP(string, string)`。

实测 `STRCMP('abc', 'abc')` → `0`（INTEGER）。

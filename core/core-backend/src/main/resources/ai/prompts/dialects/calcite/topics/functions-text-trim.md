# 字符和二进制（TRIM 至 UPPER）

> 字符串截取、字符或字节长度、匹配、编码或摘要计算，或查询 TRIM、UPPER 时读。

DataEase Calcite 1.35.40-de，JAVA 词法，fun=all，2026-12-01 核对。
[Apache Calcite 1.35.0 SQL 参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions)

## TRIM

从文本开始、结尾或指定两侧去掉目标字符。

形式：`TRIM( { BOTH | LEADING | TRAILING } string1 FROM string2)`。

实测 `SELECT TRIM(BOTH 'a' FROM 'abcba')` → `bcb`（VARCHAR）。

## UPPER

将字符转换为大写，返回字符串。

形式：`UPPER(string)`。

实测 `UPPER('abc')` → `ABC`（CHAR）。

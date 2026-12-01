# 常量与字面量 · Int 至 Number

> 需要常量与字面量的签名、输入条件或返回值时读。Int、GEOMETRY、JSON、Long、Null、Number。

## Int

`[ + | - ] number`

范围允许时为整数类型，下划线分隔数字。

示例 `2_048`。本例返回 `INTEGER`，`2048`。

## GEOMETRY

`GEOMETRY { bytes | string }`

用空间文本或二进制构造几何值。

示例 `GEOMETRY 'POINT (2 4)'`。本例返回 `GEOMETRY`，`POINT (2 4)`。

## JSON

`JSON { bytes | string }`

解析文本或 UTF-8 字节作为 JSON 结构。

示例 `JSON '{"n":7}'`。本例返回 `JSON`，`{"n":7}`。

## Long

`[ + | - ] number`

超出 INTEGER 范围的整数字面量自动扩宽。

示例 `3_000_000_000`。本例返回 `BIGINT`，`3000000000`。

## Null

`NULL`

表示缺失值，显式类型可避免上下文歧义。

示例 `CAST(NULL AS INTEGER)`。本例返回 `INTEGER`，`NULL`。

## Number

`digit [ [_] digit [...] ] [...]`

十进制数字组合可读的整数字面量。

示例 `12_345`。本例返回 `INTEGER`，`12345`。

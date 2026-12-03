# 常量与字面量 · Date and time 至 Binary Number

> 需要常量与字面量的签名、输入条件或返回值时读。Date and time、Dollar Quoted String、Exact numeric、Hex Number、Octal Number、Binary Number。

## Date and time

`date | time | timeWithTimeZone | timestamp | timestampWithTimeZone`

日期时间族可明确选择是否有时区。

示例 `TIMESTAMP '2024-02-29 12:30:00'`。本例返回 `TIMESTAMP`，`2024-02-29 12:30:00`。

## Dollar Quoted String

`$$anythingExceptTwoDollarSigns$$`

双美元定界可原样包含单引号。

示例 `$$reader's choice$$`。本例返回 `CHARACTER VARYING`，`reader's choice`。

## Exact numeric

`[ + | - ] { { number [ . number ] } | { . number } }`

十进制字面量保留精确小数。

示例 `40.125`。本例返回 `NUMERIC`，`40.125`。

## Hex Number

`[+|-] {0x|0X} { [_] { digit | a-f | A-F } [...] } [...]`

常规模式按十六进制整数解释。桌面 MySQL 模式将 0x 前缀解释为二进制串。

示例 `0x2A`。本例返回 `BINARY VARYING`，`X'2A'`。

## Octal Number

`[+|-] {0o|0O} { [_] { 0-7 } [...] } [...]`

八进制整数字面量。

示例 `0o52`。本例返回 `INTEGER`，`42`。

## Binary Number

`[+|-] {0b|0B} { [_] { 0-1 } [...] } [...]`

二进制整数字面量。

示例 `0b101010`。本例返回 `INTEGER`，`42`。

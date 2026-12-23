# 常量与字面量 · Value 至 Date

> 需要常量与字面量的签名、输入条件或返回值时读。Value、Approximate numeric、Array、Boolean、Bytes、Date。

## Value

`string | { dollarQuotedString } | numeric | dateAndTime | boolean | bytes | interval | array | { geometry | json | uuid } | null`

带明确类型的常量或 NULL 可直接作为表达式投影。

示例 `17`。本例返回 `INTEGER`，`17`。

## Approximate numeric

`[ + | - ] { { number [ . [ number ] ] } | { . number } } E [ + | - ] expNumber`

科学计数法可表示十进制浮点值，近似二进制浮点需显式 CAST 到 REAL 或 DOUBLE PRECISION。

示例 `1.5E1`。本例返回 `DECFLOAT`，`15`。

## Array

`ARRAY '[' [ expression [,...] ] ']'`

数组构造器按位置保存表达式。

示例 `ARRAY[4,6]`。本例返回 `INTEGER ARRAY`，`[4, 6]`。

## Boolean

`TRUE | FALSE | UNKNOWN`

三值逻辑的 UNKNOWN 是布尔 NULL。

示例 `UNKNOWN`。本例返回 `BOOLEAN`，`NULL`。

## Bytes

`X'hex' [ 'hex' [...] ]`

十六进制字节串，每字节对应两位。

示例 `X'AB CD'`。本例返回 `BINARY VARYING`，`X'ABCD'`。

## Date

`DATE '[-]yyyy-MM-dd'`

日历日期字面量。

示例 `DATE '2024-02-29'`。本例返回 `DATE`，`2024-02-29`。

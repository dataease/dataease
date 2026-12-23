# 常量与字面量 · Numeric 至 Timestamp

> 需要常量与字面量的签名、输入条件或返回值时读。Numeric、String、UUID、Time、Time with time zone、Timestamp。

## Numeric

`exactNumeric | approximateNumeric | int | long | hexNumber | octalNumber | binaryNumber`

表达式可使用整数、精确小数和科学计数表示。

示例 `-7.25`。本例返回 `NUMERIC`，`-7.25`。

## String

`[N]'anythingExceptSingleQuote' [...] | U&{'anythingExceptSingleQuote' [...]} [ UESCAPE 'singleCharacter' ]`

单引号定界，用两个单引号表示内容中的单引号。U& 形式可嵌入 Unicode。

示例 `'buyer''s note'`。本例返回 `CHARACTER VARYING`，`buyer's note`。

## UUID

`UUID '{ digit | a-f | A-F | - } [...]'`

从十六进制分组文本构造类型化的唯一标识。

示例 `UUID '00000000-0000-0000-0000-000000000042'`。本例返回 `UUID`，`X'00000000000000000000000000000042'`。

## Time

`TIME [ WITHOUT TIME ZONE ] 'hh:mm:ss[.nnnnnnnnn]'`

本地时间，可附小数秒。

示例 `TIME '09:10:11'`。本例返回 `TIME`，`09:10:11`。

## Time with time zone

`TIME WITH TIME ZONE 'hh:mm:ss[.nnnnnnnnn]{ { Z } | { - | + } timeZoneOffsetString}'`

保留时间和 UTC 偏移。

示例 `TIME WITH TIME ZONE '09:10:11+08:00'`。本例返回 `TIME WITH TIME ZONE`，`09:10:11+08`。

## Timestamp

`TIMESTAMP [ WITHOUT TIME ZONE ] '[-]yyyy-MM-dd hh:mm:ss[.nnnnnnnnn]'`

明确无时区的本地日期时间。

示例 `TIMESTAMP '2025-02-03 09:10:11'`。本例返回 `TIMESTAMP`，`2025-02-03 09:10:11`。

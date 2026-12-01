# 日期时间字段与单位 · Second field 至 Century field

> 需要日期时间字段与单位的签名、输入条件或返回值时读。Second field、Timezone hour field、Timezone minute field、Timezone second field、Millennium field、Century field。

## Second field

`SECOND | { SS | S | SQL_TSI_SECOND }`

提取秒。

示例 `EXTRACT(SECOND FROM TIMESTAMP WITH TIME ZONE '2024-02-29 12:34:56.123456789+05:30')`。本例返回 `INTEGER`，`56`。

## Timezone hour field

`TIMEZONE_HOUR`

提取时区偏移小时。使用带 UTC 偏移的类型。

示例 `EXTRACT(TIMEZONE_HOUR FROM TIMESTAMP WITH TIME ZONE '2024-02-29 12:34:56.123456789+05:30')`。本例返回 `INTEGER`，`5`。

## Timezone minute field

`TIMEZONE_MINUTE`

提取时区偏移分钟。使用带 UTC 偏移的类型。

示例 `EXTRACT(TIMEZONE_MINUTE FROM TIMESTAMP WITH TIME ZONE '2024-02-29 12:34:56.123456789+05:30')`。本例返回 `INTEGER`，`30`。

## Timezone second field

`TIMEZONE_SECOND`

提取时区偏移秒。使用带 UTC 偏移的类型。

示例 `EXTRACT(TIMEZONE_SECOND FROM TIMESTAMP WITH TIME ZONE '2024-02-29 12:34:56.123456789+05:30')`。本例返回 `INTEGER`，`0`。

## Millennium field

`MILLENNIUM`

提取千年。

示例 `EXTRACT(MILLENNIUM FROM TIMESTAMP WITH TIME ZONE '2024-02-29 12:34:56.123456789+05:30')`。本例返回 `INTEGER`，`3`。

## Century field

`CENTURY`

提取世纪。

示例 `EXTRACT(CENTURY FROM TIMESTAMP WITH TIME ZONE '2024-02-29 12:34:56.123456789+05:30')`。本例返回 `INTEGER`，`21`。

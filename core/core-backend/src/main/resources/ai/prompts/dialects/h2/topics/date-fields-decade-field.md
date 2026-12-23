# 日期时间字段与单位 · Decade field 至 Day of year field

> 需要日期时间字段与单位的签名、输入条件或返回值时读。Decade field、Quarter field、Millisecond field、Microsecond field、Nanosecond field、Day of year field。

## Decade field

`DECADE`

提取十年。

示例 `EXTRACT(DECADE FROM TIMESTAMP WITH TIME ZONE '2024-02-29 12:34:56.123456789+05:30')`。本例返回 `INTEGER`，`202`。

## Quarter field

`QUARTER`

提取季度。

示例 `EXTRACT(QUARTER FROM TIMESTAMP WITH TIME ZONE '2024-02-29 12:34:56.123456789+05:30')`。本例返回 `INTEGER`，`1`。

## Millisecond field

`{ MILLISECOND } | { MS }`

提取毫秒。

示例 `EXTRACT(MILLISECOND FROM TIMESTAMP WITH TIME ZONE '2024-02-29 12:34:56.123456789+05:30')`。本例返回 `INTEGER`，`123`。

## Microsecond field

`{ MICROSECOND } | { MCS }`

提取微秒。

示例 `EXTRACT(MICROSECOND FROM TIMESTAMP WITH TIME ZONE '2024-02-29 12:34:56.123456789+05:30')`。本例返回 `INTEGER`，`123456`。

## Nanosecond field

`{ NANOSECOND } | { NS }`

提取纳秒。

示例 `EXTRACT(NANOSECOND FROM TIMESTAMP WITH TIME ZONE '2024-02-29 12:34:56.123456789+05:30')`。本例返回 `INTEGER`，`123456789`。

## Day of year field

`{ DAYOFYEAR | DAY_OF_YEAR } | { DOY | DY }`

提取年内日。

示例 `EXTRACT(DAYOFYEAR FROM TIMESTAMP WITH TIME ZONE '2024-02-29 12:34:56.123456789+05:30')`。本例返回 `INTEGER`，`60`。

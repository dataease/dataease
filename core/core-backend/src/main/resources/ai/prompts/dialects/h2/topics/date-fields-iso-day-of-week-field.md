# 日期时间字段与单位 · ISO day of week field 至 Week year field

> 需要日期时间字段与单位的签名、输入条件或返回值时读。ISO day of week field、ISO week field、ISO week year field、Day of week field、Week field、Week year field。

## ISO day of week field

`{ ISO_DAY_OF_WEEK } | { ISODOW }`

提取ISO周内日。按同一套 ISO 或区域规则配对周数和周年。

示例 `EXTRACT(ISO_DAY_OF_WEEK FROM TIMESTAMP WITH TIME ZONE '2024-02-29 12:34:56.123456789+05:30')`。本例返回 `INTEGER`，`4`。

## ISO week field

`ISO_WEEK`

提取ISO周。按同一套 ISO 或区域规则配对周数和周年。

示例 `EXTRACT(ISO_WEEK FROM TIMESTAMP WITH TIME ZONE '2024-02-29 12:34:56.123456789+05:30')`。本例返回 `INTEGER`，`9`。

## ISO week year field

`{ ISO_WEEK_YEAR } | { ISO_YEAR | ISOYEAR }`

提取ISO周年。按同一套 ISO 或区域规则配对周数和周年。

示例 `EXTRACT(ISO_WEEK_YEAR FROM TIMESTAMP WITH TIME ZONE '2024-02-29 12:34:56.123456789+05:30')`。本例返回 `INTEGER`，`2024`。

## Day of week field

`{ DAY_OF_WEEK | DAYOFWEEK } | { DOW }`

提取本地周内日。按同一套 ISO 或区域规则配对周数和周年。

示例 `EXTRACT(DAY_OF_WEEK FROM TIMESTAMP WITH TIME ZONE '2024-02-29 12:34:56.123456789+05:30')`。本例返回 `INTEGER`，依本地周首日计算。

## Week field

`{ WEEK } | { WW | W | SQL_TSI_WEEK }`

提取本地周。按同一套 ISO 或区域规则配对周数和周年。

示例 `EXTRACT(WEEK FROM TIMESTAMP WITH TIME ZONE '2024-02-29 12:34:56.123456789+05:30')`。本例返回 `INTEGER`，依本地周规则计算。

## Week year field

`{ WEEK_YEAR }`

提取本地周年。按同一套 ISO 或区域规则配对周数和周年。

示例 `EXTRACT(WEEK_YEAR FROM TIMESTAMP WITH TIME ZONE '2024-02-29 12:34:56.123456789+05:30')`。本例返回 `INTEGER`，依本地周年规则计算。

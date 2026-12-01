# 常量与字面量 · Timestamp with time zone 至 INTERVAL HOUR

> 需要常量与字面量的签名、输入条件或返回值时读。Timestamp with time zone、Interval、INTERVAL YEAR、INTERVAL MONTH、INTERVAL DAY、INTERVAL HOUR。

## Timestamp with time zone

`TIMESTAMP WITH TIME ZONE '[-]yyyy-MM-dd hh:mm:ss[.nnnnnnnnn] [ { Z } | { - | + } timeZoneOffsetString | { timeZoneNameString } ]'`

带偏移日期时间可以按同一瞬时比较。

示例 `TIMESTAMP WITH TIME ZONE '2025-02-03 09:10:11+08'`。本例返回 `TIMESTAMP WITH TIME ZONE`，`2025-02-03 09:10:11+08`。

## Interval

`intervalYear | intervalMonth | intervalDay | intervalHour | intervalMinute | intervalSecond | intervalYearToMonth | intervalDayToHour | intervalDayToMinute | intervalDayToSecond | intervalHourToMinute | intervalHourToSecond | intervalMinuteToSecond`

类型化的时间跨度，精度由起止单位决定。

示例 `INTERVAL '1-3' YEAR TO MONTH`。本例返回 `INTERVAL YEAR TO MONTH`，`INTERVAL '1-3' YEAR TO MONTH`。

## INTERVAL YEAR

`INTERVAL [-|+] '[-|+]yearInt' YEAR [ ( precisionInt ) ]`

按年/月记录日历跨度。首字段可有多位，次字段受单位范围约束。

示例 `INTERVAL '2' YEAR`。本例返回 `INTERVAL YEAR`，`INTERVAL '2' YEAR`。

## INTERVAL MONTH

`INTERVAL [-|+] '[-|+]monthInt' MONTH [ ( precisionInt ) ]`

按年/月记录日历跨度。首字段可有多位，次字段受单位范围约束。

示例 `INTERVAL '3' MONTH`。本例的值为 `INTERVAL MONTH`，`INTERVAL '3' MONTH`。

## INTERVAL DAY

`INTERVAL [-|+] '[-|+]dayInt' DAY [ ( precisionInt ) ]`

表示日到秒范围的时间差。首字段可有多位，次字段受单位范围约束。

示例 `INTERVAL '4' DAY`。本例返回 `INTERVAL DAY`，`INTERVAL '4' DAY`。

## INTERVAL HOUR

`INTERVAL [-|+] '[-|+]hourInt' HOUR [ ( precisionInt ) ]`

表示日到秒范围的时间差。首字段可有多位，次字段受单位范围约束。

示例 `INTERVAL '5' HOUR`。本例返回 `INTERVAL HOUR`，`INTERVAL '5' HOUR`。

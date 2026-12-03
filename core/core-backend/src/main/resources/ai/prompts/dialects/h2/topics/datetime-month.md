# 日期时间与格式化 · MONTH 至 WEEK

> 提取月份季度、读取星期数或按格式解析时间时读。MONTH、MONTHNAME、PARSEDATETIME、QUARTER、SECOND、WEEK。

## MONTH

`MONTH({dateAndTime|interval})`

提取月份数字，范围 1 至 12，按此值分组会合并不同年份。 该兼容函数已弃用，新查询可用 EXTRACT 取对应字段。

示例 `MONTH(DATE '2024-02-29')`。本例返回 `INTEGER`，`2`。

## MONTHNAME

`MONTHNAME(dateAndTime)`

返回英文月份名称。

示例 `MONTHNAME(DATE '2024-02-29')`。本例返回 `CHARACTER VARYING`，`February`。

## PARSEDATETIME

`PARSEDATETIME(string, formatString [, localeString [, timeZoneString]])`

用明确的时间格式、区域和时区解析日期时间。

示例 `PARSEDATETIME('2025-09-07 10:00','yyyy-MM-dd HH:mm','en','UTC')`。本例返回 `TIMESTAMP WITH TIME ZONE`，`2025-09-07 10:00:00+00`。

## QUARTER

`QUARTER(dateAndTime)`

返回季度序号 1 至 4。 该兼容函数已弃用，新查询可用 EXTRACT 取对应字段。

示例 `QUARTER(DATE '2025-07-01')`。本例返回 `INTEGER`，`3`。

## SECOND

`SECOND(dateAndTime)`

取秒分量，需小数秒时按精度选用合适的时间单位。 该兼容函数已弃用，新查询可用 EXTRACT 取对应字段。

示例 `SECOND(TIME '19:20:21')`。本例返回 `INTEGER`，`21`。

## WEEK

`WEEK(dateAndTime)`

返回本地区域定义的周数，年初年末可能属于相邻周年。 该兼容函数已弃用，新查询可用 EXTRACT 取对应字段。

示例 `WEEK(DATE '2024-01-01')`。本例返回 `INTEGER`，取决于区域周规则。

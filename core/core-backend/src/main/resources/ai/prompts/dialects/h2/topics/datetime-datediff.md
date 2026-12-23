# 日期时间与格式化 · DATEDIFF 至 DAY_OF_WEEK

> 数跨期边界、按粒度截断、取月末或星期名称时读。DATEDIFF、DATE_TRUNC、LAST_DAY、DAYNAME、DAY_OF_MONTH、DAY_OF_WEEK。

## DATEDIFF

`{ DATEDIFF | TIMESTAMPDIFF } (datetimeField, aDateAndTime, bDateAndTime)`

数起止之间跨过的单位边界，顺序是起点、终点。

示例 `DATEDIFF(DAY,TIMESTAMP '2024-01-01 23:59:00',TIMESTAMP '2024-01-02 00:01:00')`。本例返回 `BIGINT`，`1`。

## DATE_TRUNC

`DATE_TRUNC(datetimeField, dateAndTime)`

截到时间单位的起点，年和月一起保留。

示例 `DATE_TRUNC(MONTH,DATE '2025-02-13')`。本例返回 `DATE`，`2025-02-01`。

## LAST_DAY

`LAST_DAY(date | timestamp | timestampWithTimeZone | string)`

返回所在月的最后一个日历日。

示例 `LAST_DAY(DATE '2024-02-04')`。本例返回 `DATE`，`2024-02-29`。

## DAYNAME

`DAYNAME(dateAndTime)`

以英语输出星期名称。

示例 `DAYNAME(DATE '2024-01-01')`。本例返回 `CHARACTER VARYING`，`Monday`。

## DAY_OF_MONTH

`DAY_OF_MONTH({dateAndTime|interval})`

月内日期，范围 1 至 31。区间则提取对应成分。 兼容写法有 DAY(value)、DAYOFMONTH(value)。 该兼容函数已弃用，新查询可用 EXTRACT 取对应字段。

示例 `DAY_OF_MONTH(DATE '2024-02-29')`。本例返回 `INTEGER`，`29`。

## DAY_OF_WEEK

`DAY_OF_WEEK(dateAndTime)`

按本机区域设置的周首日计算周内序号。固定周一起算应选 ISO_DAY_OF_WEEK。 兼容写法有 DAYOFWEEK(value)。 该兼容函数已弃用，新查询可用 EXTRACT 取对应字段。

示例 `DAY_OF_WEEK(DATE '2024-01-01')`。本例返回 `INTEGER`，取决于周首日设置。

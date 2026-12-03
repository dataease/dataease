# 日期时间与格式化 · ISO_DAY_OF_WEEK 至 MINUTE

> 格式化时间、提取小时分钟、星期或年内天数时读。ISO_DAY_OF_WEEK、DAY_OF_YEAR、EXTRACT、FORMATDATETIME、HOUR、MINUTE。

## ISO_DAY_OF_WEEK

`ISO_DAY_OF_WEEK(dateAndTime)`

周一为 1，周日为 7。 该兼容函数已弃用，新查询可用 EXTRACT 取对应字段。

示例 `ISO_DAY_OF_WEEK(DATE '2024-01-01')`。本例返回 `INTEGER`，`1`。

## DAY_OF_YEAR

`DAY_OF_YEAR({dateAndTime|interval})`

返回年内天数，从 1 起算。 兼容写法有 DAYOFYEAR(value)。 该兼容函数已弃用，新查询可用 EXTRACT 取对应字段。

示例 `DAY_OF_YEAR(DATE '2024-02-29')`。本例返回 `INTEGER`，`60`。

## EXTRACT

`EXTRACT ( datetimeField FROM { dateAndTime | interval })`

提取日期时间或区间的指定部分。EPOCH 给出秒值。

示例 `EXTRACT(QUARTER FROM DATE '2025-07-01')`。本例返回 `INTEGER`，`3`。

## FORMATDATETIME

`FORMATDATETIME ( dateAndTime, formatString [ , localeString [ , timeZoneString ] ] )`

按 Java 日期时间模式输出文本，可指定区域和时区。

示例 `FORMATDATETIME(DATE '2025-09-07','yyyy-MM')`。本例返回 `CHARACTER VARYING`，`2025-09`。

## HOUR

`HOUR({dateAndTime|interval})`

提取小时分量。 该兼容函数已弃用，新查询可用 EXTRACT 取对应字段。

示例 `HOUR(TIME '19:20:21')`。本例返回 `INTEGER`，`19`。

## MINUTE

`MINUTE({dateAndTime|interval})`

提取分钟分量。 该兼容函数已弃用，新查询可用 EXTRACT 取对应字段。

示例 `MINUTE(TIME '19:20:21')`。本例返回 `INTEGER`，`20`。

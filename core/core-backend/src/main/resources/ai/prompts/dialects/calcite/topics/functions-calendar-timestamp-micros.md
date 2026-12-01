# 日期、时间与时区（TIMESTAMP_MICROS 至 TIME_TRUNC）

> 解析或格式化时间、按日历计算、换算纪元数值；TIMESTAMP_MICROS、TIMESTAMP_MILLIS、TIMESTAMP_SECONDS、TIMESTAMP_SUB、TIMESTAMP_TRUNC、TIME_ADD、TIME_DIFF、TIME_SUB、TIME_TRUNC时读。

DataEase Calcite 1.35.40-de，JAVA 词法，fun=all，2026-12-01 核对。
[Apache Calcite 1.35.0 SQL 参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions)

## TIMESTAMP_MICROS

把自纪元起的整数微秒换算为时间点。

形式：`TIMESTAMP_MICROS(integer)`。

实测 `TIMESTAMP_MICROS(2)` → `1970-01-01 00:00:00`（TIMESTAMP）。

## TIMESTAMP_MILLIS

把自纪元起的整数毫秒换算为时间点。

形式：`TIMESTAMP_MILLIS(integer)`。

实测 `TIMESTAMP_MILLIS(2)` → `1970-01-01 00:00:00`（TIMESTAMP）。

## TIMESTAMP_SECONDS

把自纪元起的整数秒换算为时间点。

形式：`TIMESTAMP_SECONDS(integer)`。

实测 `TIMESTAMP_SECONDS(2)` → `1970-01-01 00:00:02`（TIMESTAMP）。

## TIMESTAMP_SUB

按给定间隔减少日期或时间。兼容函数的单位写作 INTERVAL 1 DAY 等；本宿主对带引号的 INTERVAL 参数样本无法生成该函数的执行表达式。

形式：`TIMESTAMP_SUB(timestamp, interval)`。

实测 `TIMESTAMP_SUB(TIMESTAMP '2024-01-12 14:30:01',INTERVAL 1 DAY)` →
`2024-01-11 14:30:01`（TIMESTAMP）。

## TIMESTAMP_TRUNC

将日期、时间或时间戳截断到指定的日历边界。

形式：`TIMESTAMP_TRUNC(timestamp, timeUnit)`。

实测 `TIMESTAMP_TRUNC(TIMESTAMP '2024-01-12 14:30:01',DAY)` →
`2024-01-12 00:00:00`（TIMESTAMP）。

## TIME_ADD

按给定间隔增加日期或时间。兼容函数的单位写作 INTERVAL 1 DAY 等；本宿主对带引号的 INTERVAL 参数样本无法生成该函数的执行表达式。

形式：`TIME_ADD(time, interval)`。

实测 `TIME_ADD(TIME '14:30:01',INTERVAL 1 HOUR)` → `15:30:01`（TIME）。

## TIME_DIFF

以第三个参数指定的单位，计算第一个时间值减第二个时间值的有符号差。

形式：`TIME_DIFF(time, time2, timeUnit)`。

实测 `TIME_DIFF(TIME '15:30:00',TIME '13:30:00',HOUR)` → `2`（INTEGER）。

## TIME_SUB

按给定间隔减少日期或时间。兼容函数的单位写作 INTERVAL 1 DAY 等；本宿主对带引号的 INTERVAL 参数样本无法生成该函数的执行表达式。

形式：`TIME_SUB(time, interval)`。

实测 `TIME_SUB(TIME '14:30:01',INTERVAL 1 HOUR)` → `13:30:01`（TIME）。

## TIME_TRUNC

将日期、时间或时间戳截断到指定的日历边界。

形式：`TIME_TRUNC(time, timeUnit)`。

实测 `TIME_TRUNC(TIME '14:30:01',HOUR)` → `14:00:00`（TIME）。

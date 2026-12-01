# 日期、时间与时区（DATETIME 至 DATE_FROM_UNIX_DATE）

> 解析或格式化时间、按日历计算、换算纪元数值；DATETIME、DATETIME_ADD、DATETIME_DIFF、DATETIME_SUB、DATETIME_TRUNC、DATE_ADD、DATE_DIFF、DATE_FORMAT、DATE_FROM_UNIX_DATE时读。

DataEase Calcite 1.35.40-de，JAVA 词法，fun=all，2026-12-01 核对。
[Apache Calcite 1.35.0 SQL 参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions)

## DATETIME

按输入构造或转换到相应日期时间类型，检查源值与时区。

形式：`DATETIME(date, time)`；`DATETIME(date)`；`DATETIME(date, timeZone)`；
`DATETIME(year, month, day, hour, minute, second)`。

实测 `DATETIME(2, 2, 2, 2, 2, 2)` → `0002-02-02 02:02:02`（TIMESTAMP）。

## DATETIME_ADD

按给定间隔增加日期或时间。兼容函数的单位写作 INTERVAL 1 DAY 等；本宿主对带引号的 INTERVAL 参数样本无法生成该函数的执行表达式。

形式：`DATETIME_ADD(timestamp, interval)`。

实测 `DATETIME_ADD(TIMESTAMP '2024-01-12 14:30:01',INTERVAL 1 DAY)` →
`2024-01-13 14:30:01`（TIMESTAMP）。

## DATETIME_DIFF

以第三个参数指定的单位，计算第一个时间值减第二个时间值的有符号差。

形式：`DATETIME_DIFF(timestamp, timestamp2, timeUnit)`。

实测 `DATETIME_DIFF(TIMESTAMP '2024-02-11 00:00:00',TIMESTAMP '2024-02-09
00:00:00',DAY)` → `2`（INTEGER）。

## DATETIME_SUB

按给定间隔减少日期或时间。兼容函数的单位写作 INTERVAL 1 DAY 等；本宿主对带引号的 INTERVAL 参数样本无法生成该函数的执行表达式。

形式：`DATETIME_SUB(timestamp, interval)`。

实测 `DATETIME_SUB(TIMESTAMP '2024-01-12 14:30:01',INTERVAL 1 DAY)` →
`2024-01-11 14:30:01`（TIMESTAMP）。

## DATETIME_TRUNC

将日期、时间或时间戳截断到指定的日历边界。

形式：`DATETIME_TRUNC(timestamp, timeUnit)`。

实测 `DATETIME_TRUNC(TIMESTAMP '2024-01-12 14:30:01',MONTH)` →
`2024-01-01 00:00:00`（TIMESTAMP）。

## DATE_ADD

按给定间隔增加日期或时间。兼容函数的单位写作 INTERVAL 1 DAY 等；本宿主对带引号的 INTERVAL 参数样本无法生成该函数的执行表达式。

形式：`DATE_ADD(date, interval)`。

实测 `DATE_ADD(DATE '2024-01-12',INTERVAL 1 DAY)` → `2024-01-13`（DATE）。

## DATE_DIFF

以第三个参数指定的单位，计算第一个时间值减第二个时间值的有符号差。

形式：`DATE_DIFF(date, date2, timeUnit)`。

实测 `DATE_DIFF(DATE '2024-02-11',DATE '2024-02-09',DAY)` → `2`（INTEGER）。

## DATE_FORMAT

按相应库的格式字符串将日期时间表示成文本，格式符随函数变化。

形式：`DATE_FORMAT(ANY, STRING)`。

已校验 `DATE_FORMAT(TIMESTAMP '2024-01-12 14:30:01','%Y-%m-%d')` 的类型为 `VARCHAR`。
当前本地常量计划未能执行；用于实际源时需核对适配器能力。

## DATE_FROM_UNIX_DATE

将自 1970-01-01 起的天数转为日期。

形式：`DATE_FROM_UNIX_DATE(integer)`。

实测 `DATE_FROM_UNIX_DATE(2)` → `1970-01-03`（DATE）。

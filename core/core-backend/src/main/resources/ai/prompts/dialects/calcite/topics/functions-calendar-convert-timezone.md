# 日期、时间与时区（CONVERT_TIMEZONE 至 DATEPART）

> 解析或格式化时间、按日历计算、换算纪元数值；CONVERT_TIMEZONE、CURRENT_DATE、CURRENT_DATETIME、CURRENT_TIME、CURRENT_TIMESTAMP、DATE、DATEADD、DATEDIFF、DATEPART时读。

DataEase Calcite 1.35.40-de，JAVA 词法，fun=all，2026-12-01 核对。
[Apache Calcite 1.35.0 SQL 参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions)

## CONVERT_TIMEZONE

将时间值在给定时区间换算。

形式：`CONVERT_TIMEZONE(tz1, tz2, datetime)`。

已校验 `CONVERT_TIMEZONE('UTC','Asia/Tokyo',TIMESTAMP '2024-01-12 14:30:01')`
的类型为 `DATE`。当前本地常量计划未能执行；用于实际源时需核对适配器能力。

## CURRENT_DATE

读取引擎的当前日期或时间；类型、时区及重算时机依所用函数。

形式：`CURRENT_DATE`。

实测 `CURRENT_DATE()` → `随求值时刻、身份或会话而变`（DATE）。

## CURRENT_DATETIME

兼容库当前本地日期时间，校验为 TIMESTAMP；本地常量执行取当前时间建议 LOCALTIMESTAMP。

形式：`CURRENT_DATETIME([ timeZone])`。

已校验 `CURRENT_DATETIME()` 的类型为 `TIMESTAMP(0)`。当前本地常量计划未能执行；用于实际源时需核对适配器能力。

## CURRENT_TIME

读取引擎的当前日期或时间；类型、时区及重算时机依所用函数。

形式：`CURRENT_TIME`。

实测 `CURRENT_TIME(2)` → `随求值时刻、身份或会话而变`（TIME）。

## CURRENT_TIMESTAMP

读取引擎的当前日期或时间；类型、时区及重算时机依所用函数。

形式：`CURRENT_TIMESTAMP`。

实测 `CURRENT_TIMESTAMP(2)` → `随求值时刻、身份或会话而变`（TIMESTAMP）。

## DATE

按输入构造或转换到相应日期时间类型，检查源值与时区。

形式：`DATE(timestamp)`；`DATE(timestampLtz)`；`DATE(timestampLtz, timeZone)`；
`DATE(string)`；`DATE(year, month, day)`。

实测 `DATE(2, 2, 2)` → `0002-02-02`（DATE）。

## DATEADD

兼容库规定按单位向日期时间加整数，返回日期时间。当前解析器使用 TIMESTAMPADD。

形式：`DATEADD(timeUnit, integer, datetime)`。

上列兼容写法的时间单位在当前默认解析器或参数校验中失败。可执行替代见 TIMESTAMPADD、TIMESTAMPDIFF、EXTRACT。

## DATEDIFF

兼容库按单位对两个时间点求差，结果为整数。当前解析器使用 TIMESTAMPDIFF。

形式：`DATEDIFF(timeUnit, datetime, datetime2)`。

上列兼容写法的时间单位在当前默认解析器或参数校验中失败。可执行替代见 TIMESTAMPADD、TIMESTAMPDIFF、EXTRACT。

## DATEPART

提取一个日历字段，整数结果。当前解析器使用 EXTRACT(unit FROM datetime)。

形式：`DATEPART(timeUnit, datetime)`。

上列兼容写法的时间单位在当前默认解析器或参数校验中失败。可执行替代见 TIMESTAMPADD、TIMESTAMPDIFF、EXTRACT。

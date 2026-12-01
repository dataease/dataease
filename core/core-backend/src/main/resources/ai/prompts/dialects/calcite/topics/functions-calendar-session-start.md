# 日期、时间与时区（SESSION_START 至 TIMESTAMP_DIFF）

> 解析或格式化时间、按日历计算、换算纪元数值；SESSION_START、STR_TO_DATE、SYSDATE、TIME、TIMESTAMP、TIMESTAMPADD、TIMESTAMPDIFF、TIMESTAMP_ADD、TIMESTAMP_DIFF时读。

DataEase Calcite 1.35.40-de，JAVA 词法，fun=all，2026-12-01 核对。
[Apache Calcite 1.35.0 SQL 参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions)

## SESSION_START

建立滚动、滑动或会话时间窗口，或读取相应的开始、结束边界；要求匹配的分组或表函数上下文。

形式：`SESSION_START(expression, interval [, time])`。

已校验 `SELECT SESSION_START(ts,INTERVAL '1' HOUR) FROM (VALUES(TIMESTAMP
'2024-01-12 14:30:01')) AS t(ts) GROUP BY SESSION(ts,INTERVAL '1' HOUR)` 的类型为
`TIMESTAMP(0)`。当前本地常量计划未能执行；用于实际源时需核对适配器能力。

## STR_TO_DATE

根据对应库的格式模型解析文本为类型化日期时间；有些重载由纪元数值转换。

形式：`STR_TO_DATE(STRING, STRING)`。

已校验 `STR_TO_DATE('2024-01-12','%Y-%m-%d')` 的类型为 `TIMESTAMP(0)`。当前本地常量计划未能执行；
用于实际源时需核对适配器能力。

## SYSDATE

读取引擎的当前日期或时间；类型、时区及重算时机依所用函数。

形式：`SYSDATE`。

已校验 `SYSDATE` 的类型为 `TIMESTAMP(0)`。当前本地常量计划未能执行；用于实际源时需核对适配器能力。

## TIME

按输入构造或转换到相应日期时间类型，检查源值与时区。

形式：`TIME(hour, minute, second)`；`TIME(timestamp)`；`TIME(instant)`；
`TIME(instant, timeZone)`。

实测 `TIME(2, 2, 2)` → `02:02:02`（TIME）。

## TIMESTAMP

按输入构造或转换到相应日期时间类型，检查源值与时区。

形式：`TIMESTAMP(string)`；`TIMESTAMP(string, timeZone)`；`TIMESTAMP(date)`；
`TIMESTAMP(date, timeZone)`；`TIMESTAMP(timestamp)`；
`TIMESTAMP(timestamp, timeZone)`。

实测 `TIMESTAMP(DATE '2025-01-09')` → `2025-01-09 00:00:00`（
TIMESTAMP_WITH_LOCAL_TIME_ZONE）。

## TIMESTAMPADD

向日期或时间加指定间隔；各库的单位位置与参数顺序各异。

形式：`TIMESTAMPADD(timeUnit, integer, datetime)`。

实测 `TIMESTAMPADD(DAY,1,DATE '2024-01-12')` → `2024-01-13`（DATE）。

## TIMESTAMPDIFF

以指定单位计算第三个时间值减第二个时间值的有符号差。

形式：`TIMESTAMPDIFF(timeUnit, datetime, datetime2)`。

实测 `TIMESTAMPDIFF(DAY,DATE '2024-02-09',DATE '2024-02-11')` → `2`（INTEGER）。

## TIMESTAMP_ADD

按给定间隔增加日期或时间。兼容函数的单位写作 INTERVAL 1 DAY 等；本宿主对带引号的 INTERVAL 参数样本无法生成该函数的执行表达式。

形式：`TIMESTAMP_ADD(timestamp, interval)`。

实测 `TIMESTAMP_ADD(TIMESTAMP '2024-01-12 14:30:01',INTERVAL 1 DAY)` →
`2024-01-13 14:30:01`（TIMESTAMP）。

## TIMESTAMP_DIFF

以第三个参数指定的单位，计算第一个时间值减第二个时间值的有符号差。

形式：`TIMESTAMP_DIFF(timestamp, timestamp2, timeUnit)`。

实测 `TIMESTAMP_DIFF(TIMESTAMP '2024-02-11 00:00:00',TIMESTAMP '2024-02-09
00:00:00',DAY)` → `2`（INTEGER）。

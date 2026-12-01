# 日期、时间与时区（NOW 至 SESSION_END）

> 解析或格式化时间、按日历计算、换算纪元数值；NOW、PARSE_DATE、PARSE_DATETIME、PARSE_TIME、PARSE_TIMESTAMP、QUARTER、SECOND、SESSION、SESSION_END时读。

DataEase Calcite 1.35.40-de，JAVA 词法，fun=all，2026-12-01 核对。
[Apache Calcite 1.35.0 SQL 参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions)

## NOW

读取引擎的当前日期或时间；类型、时区及重算时机依所用函数。

形式：`NOW()`。

已校验 `NOW()` 的类型为 `TIMESTAMP(0)`。当前本地常量计划未能执行；用于实际源时需核对适配器能力。

## PARSE_DATE

根据对应库的格式模型解析文本为类型化日期时间；有些重载由纪元数值转换。

形式：`PARSE_DATE(format, string)`。

实测 `PARSE_DATE('%F','2024-01-12')` → `2024-01-12`（DATE）。

## PARSE_DATETIME

根据对应库的格式模型解析文本为类型化日期时间；有些重载由纪元数值转换。

形式：`PARSE_DATETIME(format, string)`。

实测 `PARSE_DATETIME('%F %T','2024-01-12 14:30:01')` → `2024-01-12 14:30:01`（
TIMESTAMP）。

## PARSE_TIME

根据对应库的格式模型解析文本为类型化日期时间；有些重载由纪元数值转换。

形式：`PARSE_TIME(format, string)`。

实测 `PARSE_TIME('%T','14:30:01')` → `14:30:01`（TIME）。

## PARSE_TIMESTAMP

根据对应库的格式模型解析文本为类型化日期时间；有些重载由纪元数值转换。

形式：`PARSE_TIMESTAMP(format, string[, timeZone])`。

实测 `PARSE_TIMESTAMP('%F %T','2024-01-12 14:30:01')` → `2024-01-12 14:30:01`（
TIMESTAMP_WITH_LOCAL_TIME_ZONE）。

## QUARTER

取季度号，范围为 1 至 4。

形式：`QUARTER(date)`。

实测 `QUARTER(DATE '2025-01-09')` → `1`（BIGINT）。

## SECOND

取秒字段。

形式：`SECOND(date)`。

实测 `SECOND(DATE '2025-01-09')` → `0`（BIGINT）。

## SESSION

建立滚动、滑动或会话时间窗口，或读取相应的开始、结束边界；要求匹配的分组或表函数上下文。

形式：`session(data, DESCRIPTOR(timecol), DESCRIPTOR(key), size)`；
`SESSION(datetime, interval [, time])`。

表函数实测：`WITH events(k,ts) AS (VALUES(1,TIMESTAMP '2024-01-12 14:30:01'))
SELECT * FROM TABLE(SESSION(TABLE events, DESCRIPTOR(ts), DESCRIPTOR(k),
INTERVAL '1' HOUR))`。输出保留输入列并增加 TIMESTAMP 的窗口起点、终点。

## SESSION_END

建立滚动、滑动或会话时间窗口，或读取相应的开始、结束边界；要求匹配的分组或表函数上下文。

形式：`SESSION_END(expression, interval [, time])`。

已校验 `SELECT SESSION_END(ts,INTERVAL '1' HOUR) FROM (VALUES(TIMESTAMP
'2024-01-12 14:30:01')) AS t(ts) GROUP BY SESSION(ts,INTERVAL '1' HOUR)` 的类型为
`TIMESTAMP(0)`。当前本地常量计划未能执行；用于实际源时需核对适配器能力。

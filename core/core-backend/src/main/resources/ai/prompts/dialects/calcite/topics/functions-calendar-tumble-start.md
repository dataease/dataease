# 日期、时间与时区（TUMBLE_START 至 YEAR）

> 解析或格式化时间、按日历计算、换算纪元数值；TUMBLE_START、UNIX_DATE、UNIX_MICROS、UNIX_MILLIS、UNIX_SECONDS、UNIX_TIMESTAMP、WEEK、YEAR时读。

DataEase Calcite 1.35.40-de，JAVA 词法，fun=all，2026-12-01 核对。
[Apache Calcite 1.35.0 SQL 参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions)

## TUMBLE_START

建立滚动、滑动或会话时间窗口，或读取相应的开始、结束边界；要求匹配的分组或表函数上下文。

形式：`TUMBLE_START(expression, interval [, time])`。

已校验 `SELECT TUMBLE_START(ts,INTERVAL '1' HOUR) FROM (VALUES(TIMESTAMP
'2024-01-12 14:30:01')) AS t(ts) GROUP BY TUMBLE(ts,INTERVAL '1' HOUR)` 的类型为
`TIMESTAMP(0)`。当前本地常量计划未能执行；用于实际源时需核对适配器能力。

## UNIX_DATE

把日期表示为自 1970-01-01 起的天数。

形式：`UNIX_DATE(date)`。

实测 `UNIX_DATE(DATE '2025-01-09')` → `20097`（INTEGER）。

## UNIX_MICROS

把时间点转为自 1970-01-01 起的微秒数。

形式：`UNIX_MICROS(timestamp)`。

实测 `UNIX_MICROS(TIMESTAMP '2025-01-09 12:30:00')` → `1736425800000000`（BIGINT）。

## UNIX_MILLIS

把时间点转为自 1970-01-01 起的毫秒数。

形式：`UNIX_MILLIS(timestamp)`。

实测 `UNIX_MILLIS(TIMESTAMP '2025-01-09 12:30:00')` → `1736425800000`（BIGINT）。

## UNIX_SECONDS

把时间点转为自 1970-01-01 起的秒数。

形式：`UNIX_SECONDS(timestamp)`。

实测 `UNIX_SECONDS(TIMESTAMP '2025-01-09 12:30:00')` → `1736425800`（BIGINT）。

## UNIX_TIMESTAMP

将时间戳换算为纪元时间；区分微秒、毫秒、秒与时区。

形式：`UNIX_TIMESTAMP(ANY)`。

已校验 `UNIX_TIMESTAMP(TIMESTAMP '2024-01-12 14:30:01')` 的类型为 `BIGINT`。当前本地常量计划未能
执行；用于实际源时需核对适配器能力。

## WEEK

取周编号，跨年时注意所用周历的边界。

形式：`WEEK(date)`。

实测 `WEEK(DATE '2025-01-09')` → `2`（BIGINT）。

## YEAR

取年份。

形式：`YEAR(date)`。

实测 `YEAR(DATE '2025-01-09')` → `2025`（BIGINT）。

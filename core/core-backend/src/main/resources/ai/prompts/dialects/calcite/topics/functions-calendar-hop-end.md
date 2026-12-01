# 日期、时间与时区（HOP_END 至 MONTHNAME）

> 解析或格式化时间、按日历计算、换算纪元数值；HOP_END、HOP_START、HOUR、LAST_DAY、LOCALTIME、LOCALTIMESTAMP、MINUTE、MONTH、MONTHNAME时读。

DataEase Calcite 1.35.40-de，JAVA 词法，fun=all，2026-12-01 核对。
[Apache Calcite 1.35.0 SQL 参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions)

## HOP_END

建立滚动、滑动或会话时间窗口，或读取相应的开始、结束边界；要求匹配的分组或表函数上下文。

形式：`HOP_END(expression, slide, size [, time])`。

已校验 `SELECT HOP_END(ts,INTERVAL '1' HOUR,INTERVAL '2' HOUR) FROM
(VALUES(TIMESTAMP '2024-01-12 14:30:01')) AS t(ts) GROUP BY HOP(ts,INTERVAL
'1' HOUR,INTERVAL '2' HOUR)` 的类型为 `TIMESTAMP(0)`。当前本地常量计划未能执行；用于实际源时需核对适配器能力。

## HOP_START

建立滚动、滑动或会话时间窗口，或读取相应的开始、结束边界；要求匹配的分组或表函数上下文。

形式：`HOP_START(expression, slide, size [, time])`。

已校验 `SELECT HOP_START(ts,INTERVAL '1' HOUR,INTERVAL '2' HOUR) FROM
(VALUES(TIMESTAMP '2024-01-12 14:30:01')) AS t(ts) GROUP BY HOP(ts,INTERVAL
'1' HOUR,INTERVAL '2' HOUR)` 的类型为 `TIMESTAMP(0)`。当前本地常量计划未能执行；用于实际源时需核对适配器能力。

## HOUR

取时间中的小时数，范围为 0 至 23。

形式：`HOUR(date)`。

实测 `HOUR(DATE '2025-01-09')` → `0`（BIGINT）。

## LAST_DAY

取得输入日期所在月的最后一天。

形式：`LAST_DAY(date)`。

实测 `LAST_DAY(DATE '2025-01-09')` → `2025-01-31`（DATE）。

## LOCALTIME

读取引擎的当前日期或时间；类型、时区及重算时机依所用函数。

形式：`LOCALTIME`；`LOCALTIME(precision)`。

实测 `LOCALTIME(2)` → `随求值时刻、身份或会话而变`（TIME）。

## LOCALTIMESTAMP

读取引擎的当前日期或时间；类型、时区及重算时机依所用函数。

形式：`LOCALTIMESTAMP`；`LOCALTIMESTAMP(precision)`。

实测 `LOCALTIMESTAMP(2)` → `随求值时刻、身份或会话而变`（TIMESTAMP）。

## MINUTE

取分钟数，范围为 0 至 59。

形式：`MINUTE(date)`。

实测 `MINUTE(DATE '2025-01-09')` → `0`（BIGINT）。

## MONTH

取月份数字，范围为 1 至 12。

形式：`MONTH(date)`。

实测 `MONTH(DATE '2025-01-09')` → `1`（BIGINT）。

## MONTHNAME

返回月份名称缩写。

形式：`MONTHNAME(date)`。

实测 `MONTHNAME(DATE '2025-01-09')` → `Jan`（VARCHAR）。

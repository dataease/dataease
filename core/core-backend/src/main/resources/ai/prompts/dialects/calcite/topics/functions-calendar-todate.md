# 日期、时间与时区（toDate 至 TUMBLE_END）

> 解析或格式化时间、按日历计算、换算纪元数值；toDate、toDateTime、TO_CHAR、TO_DATE、TO_DAYS、TO_TIMESTAMP、TRUNC、TUMBLE、TUMBLE_END时读。

DataEase Calcite 1.35.40-de，JAVA 词法，fun=all，2026-12-01 核对。
[Apache Calcite 1.35.0 SQL 参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions)

## toDate

按输入构造或转换到相应日期时间类型，检查源值与时区。

形式：`toDate(STRING)`。

已校验 `toDate('2024-01-12')` 的类型为 `DATE`。当前本地常量计划未能执行；用于实际源时需核对适配器能力。

## toDateTime

按输入构造或转换到相应日期时间类型，检查源值与时区。

形式：`toDateTime(STRING)`。

已校验 `toDateTime('2024-01-12 14:30:01')` 的类型为 `DATE`。当前本地常量计划未能执行；用于实际源时需核对适配器能力。

## TO_CHAR

按相应库的格式字符串将日期时间表示成文本，格式符随函数变化。

形式：`TO_CHAR(timestamp, format)`。

实测 `TO_CHAR(TIMESTAMP '2025-01-09 12:30:00', 'abc')` → `abc`（VARCHAR）。

## TO_DATE

根据对应库的格式模型解析文本为类型化日期时间；有些重载由纪元数值转换。

形式：`TO_DATE(string, format)`。

已校验 `TO_DATE('2024-01-12','YYYY-MM-DD')` 的类型为 `DATE`。当前本地常量计划未能执行；用于实际源时需核对适
配器能力。

## TO_DAYS

把日期映射为按该兼容库起点计算的日数。

形式：`TO_DAYS(ANY)`。

已校验 `TO_DAYS(DATE '2024-01-12')` 的类型为 `BIGINT`。当前本地常量计划未能执行；用于实际源时需核对适配器能力。

## TO_TIMESTAMP

上游格式化函数通过格式模型解析文本；本包对本页两文本参数的校验类型为 DATE，常量执行失败。

形式：`TO_TIMESTAMP(string, format)`。

已校验 `TO_TIMESTAMP('2024-01-12','YYYY-MM-DD')` 的类型为 `DATE`。当前本地常量计划未能执行；
用于实际源时需核对适配器能力。

## TRUNC

数值按位数截断；日期重载按指定日历单位截断。

形式：`TRUNC(numeric1 [, numeric2])`。

实测 `TRUNC(2)` → `2`（INTEGER）。

## TUMBLE

建立滚动、滑动或会话时间窗口，或读取相应的开始、结束边界；要求匹配的分组或表函数上下文。

形式：`TUMBLE(data, DESCRIPTOR(timecol), size [, offset])`；
`TUMBLE(datetime, interval [, time])`。

表函数实测：`WITH events(k,ts) AS (VALUES(1,TIMESTAMP '2024-01-12 14:30:01'))
SELECT * FROM TABLE(TUMBLE(TABLE events, DESCRIPTOR(ts), INTERVAL '1' HOUR))`。
输出保留输入列并增加 TIMESTAMP 的窗口起点、终点。

## TUMBLE_END

建立滚动、滑动或会话时间窗口，或读取相应的开始、结束边界；要求匹配的分组或表函数上下文。

形式：`TUMBLE_END(expression, interval [, time])`。

已校验 `SELECT TUMBLE_END(ts,INTERVAL '1' HOUR) FROM (VALUES(TIMESTAMP
'2024-01-12 14:30:01')) AS t(ts) GROUP BY TUMBLE(ts,INTERVAL '1' HOUR)` 的类型为
`TIMESTAMP(0)`。当前本地常量计划未能执行；用于实际源时需核对适配器能力。

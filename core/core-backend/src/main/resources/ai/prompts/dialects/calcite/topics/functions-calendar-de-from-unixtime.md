# 日期、时间与时区（DE_FROM_UNIXTIME 至 HOP）

> 解析或格式化时间、按日历计算、换算纪元数值；DE_FROM_UNIXTIME、DE_STR_TO_DATE、DE_STR_TO_DATE_T、DE_UNIX_TIMESTAMP、EXTRACT、formatDateTime、FROM_UNIXTIME、GETDATE、HOP时读。

DataEase Calcite 1.35.40-de，JAVA 词法，fun=all，2026-12-01 核对。
[Apache Calcite 1.35.0 SQL 参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions)

## DE_FROM_UNIXTIME

由纪元数值还原时间；输入单位取决于函数名和重载。

形式：`DE_FROM_UNIXTIME(NUMERIC, STRING)`。

实测 `DE_FROM_UNIXTIME(0,'yyyy-MM-dd')` → `1970-01-01 08:00:00`（TIMESTAMP）。

## DE_STR_TO_DATE

按宿主格式把字符串解析为 TIMESTAMP。实测 yyyy-MM-dd 能解析 2024-01-12。

形式：`DE_STR_TO_DATE(STRING, STRING)`。

实测 `DE_STR_TO_DATE('2024-01-12','yyyy-MM-dd')` → `2024-01-12 00:00:00`（
TIMESTAMP）。

## DE_STR_TO_DATE_T

根据对应库的格式模型解析文本为类型化日期时间；有些重载由纪元数值转换。

形式：`DE_STR_TO_DATE_T(STRING, STRING)`。

已校验 `DE_STR_TO_DATE_T('2024-01-12','%Y-%m-%d')` 的类型为 `TIMESTAMP(0)`。当前本地常量计划未能
执行；用于实际源时需核对适配器能力。

## DE_UNIX_TIMESTAMP

将时间戳换算为纪元时间；区分微秒、毫秒、秒与时区。

形式：`DE_UNIX_TIMESTAMP(ANY)`。

已校验 `DE_UNIX_TIMESTAMP(TIMESTAMP '2024-01-12 14:30:01')` 的类型为 `BIGINT`。
当前本地常量计划未能执行；用于实际源时需核对适配器能力。

## EXTRACT

从日期、时间或间隔中提取日历或时间字段并返回数值。Oracle 兼容库同名形式按 XPath 取 XML 片段文本，实际解析依输入写法。

形式：`EXTRACT(timeUnit FROM datetime)`；`EXTRACT(xml, xpath [, namespaces])`。

实测 `SELECT EXTRACT(DAY FROM DATE '2024-01-12')` → `12`（BIGINT）。

## formatDateTime

按相应库的格式字符串将日期时间表示成文本，格式符随函数变化。

形式：`formatDateTime(ANY, STRING)`。

已校验 `formatDateTime(TIMESTAMP '2024-01-12 14:30:01','%Y-%m-%d')` 的类型为
`VARCHAR`。当前本地常量计划未能执行；用于实际源时需核对适配器能力。

## FROM_UNIXTIME

由纪元数值还原时间；输入单位取决于函数名和重载。

形式：`FROM_UNIXTIME(NUMERIC, STRING)`。

已校验 `FROM_UNIXTIME(0,'%Y-%m-%d')` 的类型为 `VARCHAR`。当前本地常量计划未能执行；用于实际源时需核对适配器能力。

## GETDATE

读取引擎的当前日期或时间；类型、时区及重算时机依所用函数。

形式：`GETDATE()`。

已校验 `GETDATE()` 的类型为 `TIMESTAMP(0)`。当前本地常量计划未能执行；用于实际源时需核对适配器能力。

## HOP

建立滚动、滑动或会话时间窗口，或读取相应的开始、结束边界；要求匹配的分组或表函数上下文。

形式：`HOP(data, DESCRIPTOR(timecol), slide, size [, offset])`；
`HOP(datetime, slide, size [, time])`。

表函数实测：`WITH events(k,ts) AS (VALUES(1,TIMESTAMP '2024-01-12 14:30:01'))
SELECT * FROM TABLE(HOP(TABLE events, DESCRIPTOR(ts), INTERVAL '1' HOUR,
INTERVAL '2' HOUR))`。输出保留输入列并增加 TIMESTAMP 的窗口起点、终点。

# 日期、时间与时区（DATE_PART 至 DE_DATE_FORMAT）

> 解析或格式化时间、按日历计算、换算纪元数值；DATE_PART、DATE_SUB、DATE_TRUNC、DAYNAME、DAYOFMONTH、DAYOFWEEK、DAYOFYEAR、DE_CAST_DATE_FORMAT、DE_DATE_FORMAT时读。

DataEase Calcite 1.35.40-de，JAVA 词法，fun=all，2026-12-01 核对。
[Apache Calcite 1.35.0 SQL 参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions)

## DATE_PART

提取一个日历字段，整数结果。当前解析器使用 EXTRACT(unit FROM datetime)。

形式：`DATE_PART(timeUnit, datetime)`。

上列兼容写法的时间单位在当前默认解析器或参数校验中失败。可执行替代见 TIMESTAMPADD、TIMESTAMPDIFF、EXTRACT。

## DATE_SUB

按给定间隔减少日期或时间。兼容函数的单位写作 INTERVAL 1 DAY 等；本宿主对带引号的 INTERVAL 参数样本无法生成该函数的执行表达式。

形式：`DATE_SUB(date, interval)`。

实测 `DATE_SUB(DATE '2024-01-12',INTERVAL 1 DAY)` → `2024-01-11`（DATE）。

## DATE_TRUNC

将日期、时间或时间戳截断到指定的日历边界。

形式：`DATE_TRUNC(date, timeUnit)`。

实测 `DATE_TRUNC(DATE '2024-01-12',MONTH)` → `2024-01-01`（DATE）。

## DAYNAME

返回星期名称缩写。

形式：`DAYNAME(datetime)`。

实测 `DAYNAME(DATE '2025-01-09')` → `Thu`（VARCHAR）。

## DAYOFMONTH

取月内日号，范围为 1 至 31。

形式：`DAYOFMONTH(date)`。

实测 `DAYOFMONTH(DATE '2025-01-09')` → `9`（BIGINT）。

## DAYOFWEEK

取星期数字，星期日为 1，星期六为 7。

形式：`DAYOFWEEK(date)`。

实测 `DAYOFWEEK(DATE '2025-01-09')` → `5`（BIGINT）。

## DAYOFYEAR

取年内日号，范围为 1 至 366。

形式：`DAYOFYEAR(date)`。

实测 `DAYOFYEAR(DATE '2025-01-09')` → `9`（BIGINT）。

## DE_CAST_DATE_FORMAT

按相应库的格式字符串将日期时间表示成文本，格式符随函数变化。

形式：`DE_CAST_DATE_FORMAT(ANY, STRING, STRING)`。

实测
`DE_CAST_DATE_FORMAT(TIMESTAMP '2024-01-12 14:30:01','%Y-%m-%d','yyyy-MM-dd')`
→ `2024-01-12`（VARCHAR）。

## DE_DATE_FORMAT

按相应库的格式字符串将日期时间表示成文本，格式符随函数变化。

形式：`DE_DATE_FORMAT(ANY, STRING)`。

实测 `DE_DATE_FORMAT(TIMESTAMP '2024-01-12 14:30:01','yyyy-MM-dd')` →
`2024-01-12`（VARCHAR）。

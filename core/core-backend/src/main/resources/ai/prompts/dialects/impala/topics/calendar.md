# Impala 日期与时间戳

> 在 Apache Impala 4.5.0 提取日历分量、比较日期、定位月末或换算时区时读。

## MONTHNAME

返回英文月份名。

`(TIMESTAMP)` / `(DATE)` → `STRING`

示例 `MONTHNAME(DATE '2025-01-09')`

## DAYNAME

返回英文星期名。

`(TIMESTAMP)` / `(DATE)` → `STRING`

示例 `DAYNAME(DATE '2025-01-09')`

## NEXT_DAY

返回给定日期之后的下一个指定星期几。

`(TIMESTAMP, STRING)` → `TIMESTAMP`。`(DATE, STRING)` → `DATE`

示例 `NEXT_DAY(DATE '2025-01-09', 'MONDAY')`

## LAST_DAY

返回所在月的最后一天。

`(TIMESTAMP)` → `TIMESTAMP`。`(DATE)` → `DATE`

示例 `LAST_DAY(DATE '2024-02-15')`

## YEAR

返回年份。

`(TIMESTAMP)` / `(DATE)` → `INT`

示例 `YEAR(DATE '2025-01-09')`

## QUARTER

返回季度编号 1 至 4。

`(TIMESTAMP)` / `(DATE)` → `INT`

示例 `QUARTER(DATE '2025-01-09')`

## MONTH

返回月份数字 1 至 12，跨年汇总需保留年份。

`(TIMESTAMP)` / `(DATE)` → `INT`

示例 `MONTH(DATE '2025-01-09')`

## DAYOFWEEK

星期编号，星期日为 1、星期六为 7。

`(TIMESTAMP)` / `(DATE)` → `INT`

示例 `DAYOFWEEK(DATE '2025-01-09')`

## DAY / DAYOFMONTH

当月第几日。

`(TIMESTAMP)` / `(DATE)` → `INT`

示例 `DAY(DATE '2025-01-09')`

## DAYOFYEAR

返回年内日序（1 开始）。

`(TIMESTAMP)` / `(DATE)` → `INT`

示例 `DAYOFYEAR(DATE '2025-01-09')`

## WEEK / WEEKOFYEAR

返回所属周编号。年界附近核对周所属的年份。

`(TIMESTAMP)` / `(DATE)` → `INT`

示例 `WEEK(DATE '2025-01-09')`

## HOUR

提取小时。

`(TIMESTAMP)` / `(STRING)` → `INT`

示例 `HOUR(CAST('2025-01-09 16:42:03' AS TIMESTAMP))`

## MINUTE

提取分钟。

`(TIMESTAMP)` / `(STRING)` → `INT`

示例 `MINUTE(CAST('2025-01-09 16:42:03' AS TIMESTAMP))`

## SECOND

提取秒。

`(TIMESTAMP)` / `(STRING)` → `INT`

示例 `SECOND(CAST('2025-01-09 16:42:03' AS TIMESTAMP))`

## MILLISECOND

提取秒内的毫秒部分。

`(TIMESTAMP)` / `(STRING)` → `INT`

示例 `MILLISECOND(CAST('2025-01-09 16:42:03.125' AS TIMESTAMP))`

## DATE_PART

单位在首参，取给定的时间分量。

`(STRING, TIMESTAMP)` / `(STRING, DATE)` → `BIGINT`

示例 `DATE_PART('year', DATE '2025-02-01')`

## EXTRACT

标准写法为单位 FROM 日期。函数调用写法把单位字符串放第二位。

`(TIMESTAMP, STRING)` / `(DATE, STRING)` → `BIGINT`

示例 `EXTRACT(YEAR FROM DATE '2025-02-01')`

## DATE_TRUNC

按单位截断到期间起点。与 TRUNC 相比，单位在首参且单位拼写有所区别。

`(STRING, TIMESTAMP)` → `TIMESTAMP`。`(STRING, DATE)` → `DATE`

示例 `DATE_TRUNC('MONTH', DATE '2025-02-01')`

## DATEDIFF

第一日期减第二日期的天数。时间戳只取日期部分。

`(TIMESTAMP, TIMESTAMP)` / `(DATE, DATE)` → `INT`

示例 `DATEDIFF(DATE '2025-02-02', DATE '2025-01-31')`

## INT_MONTHS_BETWEEN

第一日期减第二日期的整月数。

`(TIMESTAMP, TIMESTAMP)` / `(DATE, DATE)` → `INT`

示例 `INT_MONTHS_BETWEEN(DATE '2025-03-01', DATE '2025-01-01')`

## MONTHS_BETWEEN

相差的月数，可含小数。月内天数不同时按 31 天折算，月末有特殊规则。

`(TIMESTAMP, TIMESTAMP)` / `(DATE, DATE)` → `DOUBLE`

示例 `MONTHS_BETWEEN(DATE '2025-03-01', DATE '2025-01-01')`

## DATE_CMP

比较日期，早于、相同、晚于分别为 -1、0、1。

`(DATE, DATE)` → `INT`

示例 `DATE_CMP(DATE '2025-03-01', DATE '2025-01-01')`

## TIMESTAMP_CMP

比较时间戳，返回 -1、0 或 1。

`(TIMESTAMP, TIMESTAMP)` → `INT`

示例 `TIMESTAMP_CMP(CAST('2025-01-01' AS TIMESTAMP), CAST('2025-01-02' AS TIMESTAMP))`

## CURRENT_DATE

当前查询的日期。

`()` → `DATE`

示例 `CURRENT_DATE()`

## NOW / CURRENT_TIMESTAMP

当前查询起始时间戳，同一查询中一致。

`()` → `TIMESTAMP`

示例 `NOW()`

## UTC_TIMESTAMP

当前 UTC 时间戳。

`()` → `TIMESTAMP`

示例 `UTC_TIMESTAMP()`

## TIMEOFDAY

当前日期时间及所在时区的文本。

`()` → `STRING`

示例 `TIMEOFDAY()`

## TO_DATE

提取 yyyy-MM-dd 文本。需 DATE 值时使用 CAST。

`(TIMESTAMP)` → `STRING`

示例 `TO_DATE(CAST('2025-01-09 16:42:03' AS TIMESTAMP))`

## FROM_UTC_TIMESTAMP

把 UTC 时间换算为指定时区的当地时间。

`(TIMESTAMP, STRING)` → `TIMESTAMP`

示例 `FROM_UTC_TIMESTAMP(CAST('2025-01-01 00:00:00' AS TIMESTAMP), 'Asia/Shanghai')`

## TO_UTC_TIMESTAMP

将给定时区当地时间解释为 UTC 时间戳。

`(TIMESTAMP, STRING)` → `TIMESTAMP`

示例 `TO_UTC_TIMESTAMP(CAST('2025-01-01 08:00:00' AS TIMESTAMP), 'Asia/Shanghai')`

## UNIX_TIMESTAMP

转换为 Unix 秒，省略实参可取当前秒数。检查集群是否启用本地时区转换。

`(STRING)` / `()` / `(TIMESTAMP)` / `(STRING, STRING)` → `BIGINT`

示例 `UNIX_TIMESTAMP('2025-01-09', 'yyyy-MM-dd')`

## FROM_UNIXTIME

将 Unix 秒格式化为字符串。时区依运行配置。

`(INT)` / `(INT, STRING)` / `(BIGINT)` / `(BIGINT, STRING)` → `STRING`

示例 `FROM_UNIXTIME(0, 'yyyy-MM-dd')`

## TO_TIMESTAMP

按格式解析为时间戳。整数重载接受 Unix 秒。

`(BIGINT)` / `(STRING, STRING)` → `TIMESTAMP`

示例 `TO_TIMESTAMP('2025-01-09', 'yyyy-MM-dd')`

## FROM_TIMESTAMP

按格式串生成文本，区分月份 M 和分钟 m。

`(TIMESTAMP, STRING)` → `STRING`

示例 `FROM_TIMESTAMP(CAST('2025-01-09' AS TIMESTAMP), 'yyyy-MM-dd')`

## UNIX_MICROS_TO_UTC_TIMESTAMP

把 Unix 微秒转为 UTC 时间戳。

`(BIGINT)` → `TIMESTAMP`

示例 `UNIX_MICROS_TO_UTC_TIMESTAMP(1000000)`

## UTC_TO_UNIX_MICROS

UTC 时间戳转换为 Unix 微秒数。

`(TIMESTAMP)` → `BIGINT`

示例 `UTC_TO_UNIX_MICROS(CAST('1970-01-01 00:00:01' AS TIMESTAMP))`

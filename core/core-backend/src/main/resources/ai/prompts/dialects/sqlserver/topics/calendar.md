# 日历计算、当前时间、时区和日期构造（CURRENT_TIMESTAMP 至 SYSUTCDATETIME）

> 计算日期边界、日期差、时间桶、年周日、偏移量或构建时间戳。

```sql
SELECT DATEDIFF(day, CAST('2024-12-31T23:59:59' AS datetime2), CAST('2025-01-01' AS datetime2)) AS day_boundaries,
       EOMONTH(CAST('20240210' AS date)) AS month_end
```

结果为 1 和 2024-02-29。DATEDIFF 数边界，未要求两个时间相隔完整一天。

## CURRENT_TIMESTAMP

`CURRENT_TIMESTAMP`

GETDATE、CURRENT_TIMESTAMP 取实例当前 datetime，GETUTCDATE 取 UTC datetime。 示例 `CURRENT_TIMESTAMP`。

## CURRENT_TIMEZONE_ID

`CURRENT_TIMEZONE_ID ( )`

返回实例观测的时区描述或时区标识符。2022 起支持。 示例 `CURRENT_TIMEZONE_ID()`。

## CURRENT_TIMEZONE

`CURRENT_TIMEZONE ( )`

返回实例观测的时区描述或时区标识符。2022 起支持。 示例 `CURRENT_TIMEZONE()`。

## DATE_BUCKET

`DATE_BUCKET (datepart , number , date [ , origin ] )`

2022 起分别按指定宽度与可选原点分桶、截断到指定日期部分，结果保留输入日期时间类型。DATE_BUCKET 的 date 和 origin 须同类型。 示例 `DATE_BUCKET(month, 3, CAST('20250517' AS date))`。

## DATEADD

`DATEADD ( datepart , number , date )`

16.x 的增量须在 int 范围。返回类型依 date。目标月没有给定日期时取该月末。 示例 `DATEADD(day, -1, CAST('20250301' AS date))`。

## DATEDIFF_BIG

`DATEDIFF_BIG ( datepart , startdate , enddate )`

计算跨越的 datepart 边界数，分别返回 int、bigint。较长的毫秒区间用 DATEDIFF_BIG。 示例 `DATEDIFF_BIG(day, CAST('20250101' AS date), CAST('20250201' AS date))`。

## DATEDIFF

`DATEDIFF ( datepart , startdate , enddate )`

计算跨越的 datepart 边界数，分别返回 int、bigint。较长的毫秒区间用 DATEDIFF_BIG。 示例 `DATEDIFF(day, CAST('20250101' AS date), CAST('20250201' AS date))`。

## DATEFROMPARTS

`DATEFROMPARTS ( year, month, day )`

各自用整数部分构造对应日期时间类型，非法日期会报错。显式 precision 的 fractions 以该精度为单位。 示例 `DATEFROMPARTS(2025, 3, 4)`。

## DATENAME

`DATENAME ( datepart , date )`

DAY/MONTH/YEAR 和 DATEPART 返回 int，DATENAME 返回 nvarchar 名称。周和星期依赖 DATEFIRST 或语言。 示例 `DATENAME(month, CAST('20250304' AS date))`。

## DATEPART

`DATEPART ( datepart , date )`

DAY/MONTH/YEAR 和 DATEPART 返回 int，DATENAME 返回 nvarchar 名称。周和星期依赖 DATEFIRST 或语言。 示例 `DATEPART(month, CAST('20250304' AS date))`。

## DATETIME2FROMPARTS

`DATETIME2FROMPARTS ( year, month, day, hour, minute, seconds, fractions, precision )`

各自用整数部分构造对应日期时间类型，非法日期会报错。显式 precision 的 fractions 以该精度为单位。 示例 `DATETIME2FROMPARTS(2025, 3, 4, 10, 12, 30, 0, 3)`。

## DATETIMEFROMPARTS

`DATETIMEFROMPARTS ( year , month , day , hour , minute , seconds , milliseconds )`

各自用整数部分构造对应日期时间类型，非法日期会报错。显式 precision 的 fractions 以该精度为单位。 示例 `DATETIMEFROMPARTS(2025, 3, 4, 10, 12, 30, 0)`。

## DATETIMEOFFSETFROMPARTS

`DATETIMEOFFSETFROMPARTS ( year, month, day, hour, minute, seconds, fractions, hour_offset, minute_offset, precision )`

各自用整数部分构造对应日期时间类型，非法日期会报错。显式 precision 的 fractions 以该精度为单位。 示例 `DATETIMEOFFSETFROMPARTS(2025, 3, 4, 10, 12, 30, 0, 8, 0, 3)`。

## DATETRUNC

`DATETRUNC ( datepart , date )`

2022 起分别按指定宽度与可选原点分桶、截断到指定日期部分，结果保留输入日期时间类型。DATE_BUCKET 的 date 和 origin 须同类型。 示例 `DATETRUNC(month, CAST('20250517' AS date))`。

## DAY

`DAY ( date )`

DAY/MONTH/YEAR 和 DATEPART 返回 int，DATENAME 返回 nvarchar 名称。周和星期依赖 DATEFIRST 或语言。 示例 `DAY(CAST('20240211' AS date))`。

## EOMONTH

`EOMONTH ( start_date [ , month_to_add ] )`

返回本月或从输入偏移若干月后的最后一天，类型为 date。 示例 `EOMONTH(CAST('20240211' AS date))`。

## GETDATE

`GETDATE()`

GETDATE、CURRENT_TIMESTAMP 取实例当前 datetime，GETUTCDATE 取 UTC datetime。 示例 `GETDATE()`。

## GETUTCDATE

`GETUTCDATE()`

GETDATE、CURRENT_TIMESTAMP 取实例当前 datetime，GETUTCDATE 取 UTC datetime。 示例 `GETUTCDATE()`。

## ISDATE

`ISDATE ( expression )`

返回 1 或 0，受目标 datetime 可解析格式和会话设置影响。检查 datetime2 可用 TRY_CONVERT。 示例 `ISDATE(N'20250110')`。

## MONTH

`MONTH ( date )`

DAY/MONTH/YEAR 和 DATEPART 返回 int，DATENAME 返回 nvarchar 名称。周和星期依赖 DATEFIRST 或语言。 示例 `MONTH(CAST('20240211' AS date))`。

## SMALLDATETIMEFROMPARTS

`SMALLDATETIMEFROMPARTS ( year, month, day, hour, minute )`

各自用整数部分构造对应日期时间类型，非法日期会报错。显式 precision 的 fractions 以该精度为单位。 示例 `SMALLDATETIMEFROMPARTS(2025, 3, 4, 10, 12)`。

## SWITCHOFFSET

`SWITCHOFFSET ( datetimeoffset_expression , timezoneoffset_expression )`

SWITCHOFFSET 改变偏移同时保留同一瞬间。TODATETIMEOFFSET 给本地日期时间指定偏移，两者均返回 datetimeoffset。 示例 `SWITCHOFFSET(CAST('2025-02-04T10:00:00+08:00' AS datetimeoffset), '+00:00')`。

## SYSDATETIME

`SYSDATETIME ( )`

依次返回实例 datetime2(7)、含时区偏移的 datetimeoffset(7) 和 UTC datetime2(7)。 示例 `SYSDATETIME()`。

## SYSDATETIMEOFFSET

`SYSDATETIMEOFFSET ( )`

依次返回实例 datetime2(7)、含时区偏移的 datetimeoffset(7) 和 UTC datetime2(7)。 示例 `SYSDATETIMEOFFSET()`。

## SYSUTCDATETIME

`SYSUTCDATETIME ( )`

依次返回实例 datetime2(7)、含时区偏移的 datetimeoffset(7) 和 UTC datetime2(7)。 示例 `SYSUTCDATETIME()`。

## AT TIME ZONE

日期时间 AT TIME ZONE 时区名返回 datetimeoffset。无偏移输入按该区本地时间解释；含偏移输入转换到目标区。夏令时的跳过、重复区间按时区规则处理。示例 `SELECT CAST('20250101' AS datetime2) AT TIME ZONE 'UTC' AS utc_time` 得到零偏移。

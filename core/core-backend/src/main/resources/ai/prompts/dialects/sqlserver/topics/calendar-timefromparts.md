# 日历计算、当前时间、时区和日期构造（TIMEFROMPARTS 至 YEAR）

> 计算日期边界、日期差、时间桶、年周日、偏移量或构建时间戳。

```sql
SELECT DATEDIFF(day, CAST('2024-12-31T23:59:59' AS datetime2), CAST('2025-01-01' AS datetime2)) AS day_boundaries,
       EOMONTH(CAST('20240210' AS date)) AS month_end
```

结果为 1 和 2024-02-29。DATEDIFF 数边界，未要求两个时间相隔完整一天。

## TIMEFROMPARTS

`TIMEFROMPARTS ( hour, minute, seconds, fractions, precision )`

各自用整数部分构造对应日期时间类型，非法日期会报错。显式 precision 的 fractions 以该精度为单位。 示例 `TIMEFROMPARTS(10, 12, 30, 0, 3)`。

## TODATETIMEOFFSET

`TODATETIMEOFFSET ( datetime_expression , timezoneoffset_expression )`

SWITCHOFFSET 改变偏移同时保留同一瞬间。TODATETIMEOFFSET 给本地日期时间指定偏移，两者均返回 datetimeoffset。 示例 `TODATETIMEOFFSET(CAST('2025-02-04T10:00:00' AS datetime2), '+08:00')`。

## YEAR

`YEAR ( date )`

DAY/MONTH/YEAR 和 DATEPART 返回 int，DATENAME 返回 nvarchar 名称。周和星期依赖 DATEFIRST 或语言。 示例 `YEAR(CAST('20240211' AS date))`。

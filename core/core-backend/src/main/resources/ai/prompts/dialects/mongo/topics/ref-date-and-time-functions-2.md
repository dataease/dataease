# Date and Time Functions · TIMESTAMPDIFF() 至 YEARWEEK()

> 在 MongoDB Connector for BI 的 SQL 接口计算日期差、查 UTC 时区的当前时间或跨年周次时读。函数范围以 2.2 支持清单为基线。

### TIMESTAMPDIFF()

`TIMESTAMPDIFF(unit,datetime_expr1,datetime_expr2)`

按指定单位返回第二个时间减去第一个时间的差。

示例 `TIMESTAMPDIFF(DAY,'2025-01-04','2025-01-06')`

### TIME_TO_SEC()

`TIME_TO_SEC(time)`

将时间转为秒数。

示例 `TIME_TO_SEC('01:01:01')`

### TO_DAYS()

`TO_DAYS(date)`

返回日期对应的日序号。

示例 `TO_DAYS('2025-01-04 12:30:45')`

### UTC_TIMESTAMP()

`UTC_TIMESTAMP`

`UTC_TIMESTAMP([fsp])`

返回 UTC 日期时间。

示例 `UTC_TIMESTAMP()`

### WEEK()

`WEEK(date[,mode])`

返回周次，跨年需注意周规则。

示例 `WEEK('2025-01-04 12:30:45')`

### WEEKDAY()

`WEEKDAY(date)`

返回星期序号，星期一为 0，星期日为 6。

示例 `WEEKDAY('2025-01-04 12:30:45')`

### WEEKOFYEAR()

`WEEKOFYEAR(date)`

返回周次，跨年需注意周规则。

示例 `WEEKOFYEAR('2025-01-04 12:30:45')`

### YEAR()

`YEAR(date)`

返回公历年。

示例 `YEAR('2025-01-04 12:30:45')`

### YEARWEEK()

`YEARWEEK(date)`

`YEARWEEK(date,mode)`

返回周所属年份及周次的组合值。

示例 `YEARWEEK('2025-01-04 12:30:45')`

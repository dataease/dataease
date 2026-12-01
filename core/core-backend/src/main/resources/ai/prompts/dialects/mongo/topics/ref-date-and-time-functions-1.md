# Date and Time Functions · ADDDATE() 至 TIMESTAMPADD()

> 在 MongoDB Connector for BI 2.x 查 Date and Time Functions 的参数、写法或返回结果时读。

### ADDDATE()

`ADDDATE(date,INTERVAL expr unit)`

`ADDDATE(date,days)`

把给定间隔加到日期上。

示例 `ADDDATE('2025-01-04', INTERVAL 1 DAY)`

### CURDATE()

`CURDATE()`

返回当前日期。

### CURRENT_DATE(), CURRENT_DATE

`CURRENT_DATE`

`CURRENT_DATE()`

返回当前日期。

### CURRENT_TIMESTAMP(), CURRENT_TIMESTAMP

`CURRENT_TIMESTAMP`

`CURRENT_TIMESTAMP([fsp])`

返回当前会话日期时间。

示例 `CURRENT_TIMESTAMP()`

### DATE()

`DATE(expr)`

去掉时间部分，返回日期。

示例 `DATE('2025-01-04 12:30:45')`

### DATEDIFF()

`DATEDIFF(expr1,expr2)`

返回前一日期减后一日期的整天数，忽略日内时间。

示例 `DATEDIFF('2025-01-04','2025-01-01')`

### DATE_ADD()

`DATE_ADD(date,INTERVAL expr unit)`

`DATE_SUB(date,INTERVAL expr unit)`

把给定间隔加到日期上。

示例 `DATE_ADD('2025-01-04', INTERVAL 1 DAY)`

### DATE_FORMAT()

`DATE_FORMAT('2025-01-04','%Y-%m')`

按格式把日期时间转为字符串。

### DATE_SUB()

`DATE_SUB(date,INTERVAL expr unit)`

从日期减去指定间隔。

示例 `DATE_SUB('2025-01-04', INTERVAL 1 DAY)`

### DAY()

`DAY(date)`

返回月内日序号。

示例 `DAY('2025-01-04 12:30:45')`

### DAYNAME()

`DAYNAME(date)`

返回星期名称。

示例 `DAYNAME('2025-01-04 12:30:45')`

### DAYOFMONTH()

`DAYOFMONTH(date)`

返回月内日序号。

示例 `DAYOFMONTH('2025-01-04 12:30:45')`

### DAYOFWEEK()

`DAYOFWEEK(date)`

返回星期序号，星期日为 1，星期六为 7。

示例 `DAYOFWEEK('2025-01-04 12:30:45')`

### DAYOFYEAR()

`DAYOFYEAR(date)`

返回年内日序号。

示例 `DAYOFYEAR('2025-01-04 12:30:45')`

### EXTRACT()

`EXTRACT(unit FROM date)`

按指定单位提取日期时间部件。

示例 `EXTRACT(MONTH FROM '2025-01-04')`

### FROM_DAYS()

`FROM_DAYS(N)`

将日序号转换为日期。

示例 `FROM_DAYS(739620)`

### HOUR()

`HOUR(time)`

从日期时间返回函数指定的时间部件。

示例 `HOUR('2025-01-04 12:30:45')`

### LAST_DAY

`LAST_DAY(date)`

返回所在月的最后一天。

示例 `LAST_DAY('2025-01-04 12:30:45')`

### MAKEDATE()

`MAKEDATE(year,dayofyear)`

按年份及年内日序号构造日期。

示例 `MAKEDATE(2025,4)`

### MICROSECOND()

`MICROSECOND(expr)`

从日期时间返回函数指定的时间部件。

示例 `MICROSECOND('2025-01-04 12:30:45')`

### MINUTE()

`MINUTE(time)`

从日期时间返回函数指定的时间部件。

示例 `MINUTE('2025-01-04 12:30:45')`

### MONTH()

`MONTH(date)`

返回月份序号 1 到 12。

示例 `MONTH('2025-01-04 12:30:45')`

### MONTHNAME()

`MONTHNAME(date)`

返回月份名称。

示例 `MONTHNAME('2025-01-04 12:30:45')`

### NOW()

`NOW([fsp])`

返回当前会话日期时间。

示例 `NOW()`

### QUARTER()

`QUARTER(date)`

返回季度序号 1 到 4。

示例 `QUARTER('2025-01-04 12:30:45')`

### SECOND()

`SECOND(time)`

从日期时间返回函数指定的时间部件。

示例 `SECOND('2025-01-04 12:30:45')`

### STR_TO_DATE()

`STR_TO_DATE(str,format)`

按指定格式解析字符串，结果由格式包含的日期与时间部分决定。

示例 `STR_TO_DATE('2025-01-04','%Y-%m-%d')`

### SUBDATE()

`SUBDATE(date,INTERVAL expr unit)`

`SUBDATE(expr,days)`

从日期减去指定间隔。

示例 `SUBDATE('2025-01-04', INTERVAL 1 DAY)`

### TIMEDIFF()

`TIMEDIFF(expr1,expr2)`

返回两个日期时间或时间值之差。

示例 `TIMEDIFF('12:30:00','11:00:00')`

### TIMESTAMP()

`TIMESTAMP('2025-01-04')`

将输入解释为日期时间。

### TIMESTAMPADD()

`TIMESTAMPADD(unit,interval,datetime_expr)`

按指定单位和数量调整日期时间。

示例 `TIMESTAMPADD(DAY,2,'2025-01-04')`

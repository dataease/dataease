# Date and Time Functions · TIMESTAMPADD 至 YEARWEEK

> 在 MariaDB 13.0.2 查 Date and Time Functions 的参数、写法或返回结果时读。

### TIMESTAMPADD

`TIMESTAMPADD(unit,interval,datetime_expr)`

该示例返回 `2003-01-02 00:01:00`。

示例 `SELECT TIMESTAMPADD(MINUTE,1,'2003-01-02')`

### TIMESTAMPDIFF

`TIMESTAMPDIFF(unit,datetime_expr1,datetime_expr2)`

该示例返回 `3`。

示例 `SELECT TIMESTAMPDIFF(MONTH,'2003-02-01','2003-05-01')`

### TIME_FORMAT

`TIME_FORMAT(time,format)`

该示例返回 `100 100 04 04 4`。

示例 `SELECT TIME_FORMAT('100:00:00', '%H %k %h %I %l')`

### TIME_TO_SEC

`TIME_TO_SEC(time)`

该示例返回 `80580`。

示例 `SELECT TIME_TO_SEC('22:23:00')`

### TO_DAYS

`TO_DAYS(date)`

该示例返回 `733321`。

示例 `SELECT TO_DAYS('2007-10-07')`

### TO_SECONDS

`TO_SECONDS(expr)`

该示例返回 `63538300800`。

示例 `SELECT TO_SECONDS('2013-06-13')`

### UNIX_TIMESTAMP

`UNIX_TIMESTAMP() UNIX_TIMESTAMP(date)`

该示例返回 `1269711082`。

示例 `SELECT UNIX_TIMESTAMP()`

### UTC_DATE

`UTC_DATE, UTC_DATE()`

示例 `SELECT UTC_DATE(), UTC_DATE() + 0`

### UTC_TIME

`UTC_TIME UTC_TIME([precision])`

示例 `SELECT UTC_TIME(), UTC_TIME() + 0`

### UTC_TIMESTAMP

`UTC_TIMESTAMP UTC_TIMESTAMP([precision])`

示例 `SELECT UTC_TIMESTAMP(), UTC_TIMESTAMP() + 0`

### WEEK

`WEEK(date[,mode])`

该示例返回 `7`。

示例 `SELECT WEEK('2008-02-20')`

### WEEKDAY

`WEEKDAY(date)`

该示例返回 `6`。

示例 `SELECT WEEKDAY('2008-02-03 22:23:00')`

### WEEKOFYEAR

`WEEKOFYEAR(date)`

该示例返回 `8`。

示例 `SELECT WEEKOFYEAR('2008-02-20')`

### YEAR

`YEAR(date)`

该示例返回 `2007-01-30 21:31:07`。

示例 `SELECT * FROM t1`

### YEARWEEK

`YEARWEEK(date), YEARWEEK(date,mode)`

该示例返回 `198652`。

示例 `SELECT YEARWEEK('1987-01-01')`

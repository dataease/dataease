# Date and Time Functions · ADDDATE 至 TIMESTAMP FUNCTION

> 在 MariaDB 13.0.2 查 Date and Time Functions 的参数、写法或返回结果时读。

### ADDDATE

`ADDDATE(date,INTERVAL expr unit), ADDDATE(expr,days)`

该示例返回 `2008-02-02`。

示例 `SELECT DATE_ADD('2008-01-02', INTERVAL 31 DAY)`

### ADDTIME

`ADDTIME(expr1,expr2)`

该示例返回 `2008-01-02 01:01:01.000001`。

示例 `SELECT ADDTIME('2007-12-31 23:59:59.999999', '1 1:1:1.000002')`

### ADD_MONTHS

`ADD_MONTHS(date, months)`

该示例返回 `2012-03-31`。

示例 `SELECT ADD_MONTHS('2012-01-31', 2)`

### CONVERT_TZ

`CONVERT_TZ(dt,from_tz,to_tz)`

该示例返回 `2016-01-01 22:00:00`。

示例 `SELECT CONVERT_TZ('2016-01-01 12:00:00','+00:00','+10:00')`

### CURDATE

`CURDATE() CURRENT_DATE CURRENT_DATE()`

该示例返回 `2019-03-05`。

示例 `SELECT CURDATE()`

### CURRENT_DATE

`CURRENT_DATE, CURRENT_DATE()`

### CURRENT_TIME

`CURRENT_TIME CURRENT_TIME([precision])`

### CURRENT_TIMESTAMP

`CURRENT_TIMESTAMP CURRENT_TIMESTAMP([precision])`

### CURTIME

`CURTIME([precision])`

该示例返回 `12:45:39`。

示例 `SELECT CURTIME()`

### DATE FUNCTION

`DATE(expr)`

该示例返回 `2013-07-18`。

示例 `SELECT DATE('2013-07-18 12:21:32')`

### DATEDIFF

`DATEDIFF(expr1,expr2)`

该示例返回 `1`。

示例 `SELECT DATEDIFF('2007-12-31 23:59:59','2007-12-30')`

### DATE_ADD

`DATE_ADD(date,INTERVAL expr unit)`

该示例返回 `2009-01-01 00:00:00`。

示例 `SELECT '2008-12-31 23:59:59' + INTERVAL 1 SECOND`

### DATE_FORMAT

`DATE_FORMAT(date, format[, locale])`

该示例返回 `Sunday October 2009`。

示例 `SELECT DATE_FORMAT('2009-10-04 22:23:00', '%W %M %Y')`

### DATE_SUB

`DATE_SUB(date,INTERVAL expr unit)`

该示例返回 `1997-12-02`。

示例 `SELECT DATE_SUB('1998-01-02', INTERVAL 31 DAY)`

### DAY

`DAY(date)`

### DAYNAME

`DAYNAME(date)`

该示例返回 `Saturday`。

示例 `SELECT DAYNAME('2007-02-03')`

### DAYOFMONTH

`DAYOFMONTH(date)`

该示例返回 `3`。

示例 `SELECT DAYOFMONTH('2007-02-03')`

### DAYOFWEEK

`DAYOFWEEK(date)`

该示例返回 `7`。

示例 `SELECT DAYOFWEEK('2007-02-03')`

### DAYOFYEAR

`DAYOFYEAR(date)`

该示例返回 `47`。

示例 `SELECT DAYOFYEAR('2018-02-16')`

### Date and Time Units

`Date and Time Units`

该示例返回 `2009-01-01 00:00:00`。

示例 `SELECT '2008-12-31 23:59:59' + INTERVAL 1 SECOND`

### EXTRACT

`EXTRACT(unit FROM date)`

该示例返回 `2009`。

示例 `SELECT EXTRACT(YEAR FROM '2009-07-02')`

### FORMAT_PICO_TIME

`FORMAT_PICO_TIME(time_val)`

### FROM_DAYS

`FROM_DAYS(N)`

该示例返回 `2000-07-03`。

示例 `SELECT FROM_DAYS(730669)`

### FROM_UNIXTIME

`FROM_UNIXTIME(unix_timestamp), FROM_UNIXTIME(unix_timestamp,format)`

该示例返回 `2007-11-30 11:30:19`。

示例 `SELECT FROM_UNIXTIME(1196440219)`

### GET_FORMAT

`GET_FORMAT({DATE|DATETIME|TIME}, {'EUR'|'USA'|'JIS'|'ISO'|'INTERNAL'})`

该示例返回 `%d.%m.%Y`。

示例 `SELECT GET_FORMAT(DATE, 'EUR')`

### HOUR

`HOUR(time)`

该示例返回 `10`。

示例 `SELECT HOUR('10:05:03')`

### LAST_DAY

`LAST_DAY(date)`

该示例返回 `2003-02-28`。

示例 `SELECT LAST_DAY('2003-02-05')`

### LOCALTIME

`LOCALTIME LOCALTIME([precision])`

### LOCALTIMESTAMP

`LOCALTIMESTAMP LOCALTIMESTAMP([precision])`

### MAKEDATE

`MAKEDATE(year,dayofyear)`

示例 `SELECT MAKEDATE(2011,31), MAKEDATE(2011,32)`

### MAKETIME

`MAKETIME(hour,minute,second)`

该示例返回 `13:57:33`。

示例 `SELECT MAKETIME(13,57,33)`

### MICROSECOND

`MICROSECOND(expr)`

该示例返回 `123456`。

示例 `SELECT MICROSECOND('12:00:00.123456')`

### MINUTE

`MINUTE(time)`

该示例返回 `4`。

示例 `SELECT MINUTE('2013-08-03 11:04:03')`

### MONTH

`MONTH(date)`

该示例返回 `1`。

示例 `SELECT MONTH('2019-01-03')`

### MONTHNAME

`MONTHNAME(date)`

该示例返回 `February`。

示例 `SELECT MONTHNAME('2019-02-03')`

### Microseconds in MariaDB

`Microseconds in MariaDB`

该示例返回 `2020-08-09 02:09:17.076000`。

示例 `SELECT STR_TO_DATE('20200809 020917076','%Y%m%d %H%i%s%f')`

### NOW

`NOW([precision]) CURRENT_TIMESTAMP CURRENT_TIMESTAMP([precision]) LOCALTIME, LOCALTIME([precision]) LOCALTIMESTAMP LOCALTIMESTAMP([precision])`

该示例返回 `2010-03-27 13:13:25`。

示例 `SELECT NOW()`

### PERIOD_ADD

`PERIOD_ADD(P,N)`

该示例返回 `200803`。

示例 `SELECT PERIOD_ADD(200801,2)`

### PERIOD_DIFF

`PERIOD_DIFF(P1,P2)`

该示例返回 `11`。

示例 `SELECT PERIOD_DIFF(200802,200703)`

### QUARTER

`QUARTER(date)`

该示例返回 `2`。

示例 `SELECT QUARTER('2008-04-01')`

### SECOND

`SECOND(time)`

该示例返回 `3`。

示例 `SELECT SECOND('10:05:03')`

### SEC_TO_TIME

`SEC_TO_TIME(seconds)`

该示例返回 `03:26:54`。

示例 `SELECT SEC_TO_TIME(12414)`

### STR_TO_DATE

`STR_TO_DATE(str,format)`

该示例返回 `2014-06-02`。

示例 `SELECT STR_TO_DATE('Wednesday, June 2, 2014', '%W, %M %e, %Y')`

### SUBDATE

`SUBDATE(date,INTERVAL expr unit), SUBDATE(expr,days)`

该示例返回 `2007-12-02`。

示例 `SELECT DATE_SUB('2008-01-02', INTERVAL 31 DAY)`

### SUBTIME

`SUBTIME(expr1,expr2)`

该示例返回 `2007-12-30 22:58:58.999997`。

示例 `SELECT SUBTIME('2007-12-31 23:59:59.999999','1 1:1:1.000002')`

### SYSDATE

`SYSDATE([precision])`

### TIME Function

`TIME(expr)`

该示例返回 `01:02:03`。

示例 `SELECT TIME('2003-12-31 01:02:03')`

### TIMEDIFF

`TIMEDIFF(expr1,expr2)`

该示例返回 `-00:00:00.000001`。

示例 `SELECT TIMEDIFF('2000:01:01 00:00:00', '2000:01:01 00:00:00.000001')`

### TIMESTAMP FUNCTION

`TIMESTAMP(expr), TIMESTAMP(expr1,expr2)`

该示例返回 `2003-12-31 00:00:00`。

示例 `SELECT TIMESTAMP('2003-12-31')`

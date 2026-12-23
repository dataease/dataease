# Date and time · + (Concatenation) operator 至 TRUNC

> 在 Amazon Redshift 查 Date and time 的参数、写法或返回结果时读。

### + (Concatenation) operator

`date + { time | timetz }`

### ADD_MONTHS

`ADD_MONTHS( { date | timestamp }, integer )`

返回 TIMESTAMP。

示例 `SELECT distinct trunc(add_months(caldate, 12)) as calplus12, trunc(caldate) as cal from date order by 1 asc`

### AT TIME ZONE

`AT TIME ZONE ' timezone '`

示例 `SELECT TIMESTAMP '2001-02-16 20:38:40' AT TIME ZONE 'MST'`

### CONVERT_TIMEZONE

`CONVERT_TIMEZONE( [' source_timezone ',] ' target_timezone ', ' timestamp ')`

返回 TIMESTAMP。

示例 `SELECT convert_timezone('PST', '2008-08-21 07:23:54')`

### CURRENT_DATE

`CURRENT_DATE`

返回 DATE。

示例 `SELECT current_date`

### DATEADD

`DATEADD( datepart , interval , { date | time | timetz | timestamp } )`

示例 `SELECT dateadd(day,30,caldate) as novplus30 from date where month='NOV' order by dateid`

### DATEDIFF

`DATEDIFF( datepart , { date | time | timetz | timestamp }, { date | time | timetz | timestamp } )`

返回 BIGINT。

示例 `SELECT datediff(week,'2009-01-01','2009-12-31') as numweeks`

### DATE_CMP

`DATE_CMP( date1, date2 )`

返回 INTEGER。

示例 `SELECT caldate, '2008-01-04', date_cmp(caldate,'2008-01-04') from date order by dateid limit 10`

### DATE_CMP_TIMESTAMP

`DATE_CMP_TIMESTAMP( date , timestamp )`

返回 INTEGER。

示例 `SELECT listid, '2008-06-18', listtime, date_cmp_timestamp('2008-06-18', listtime) from listing order by 1, 2, 3, 4 limit 10`

### DATE_CMP_TIMESTAMPTZ

`DATE_CMP_TIMESTAMPTZ( date , timestamptz )`

返回 INTEGER。

示例 `SELECT listid, '2008-06-18', CAST(listtime AS timestamptz), date_cmp_timestamptz('2008-06-18', CAST(listtime AS timestamptz)) from listing order by 1, 2, 3, 4 limit 10`

### DATE_PART

`DATE_PART( datepart , { date | timestamp })`

返回 DOUBLE。

示例 `SELECT DATE_PART(minute, timestamp '20230104 04:05:06.789')`

### DATE_PART_YEAR

`DATE_PART_YEAR( date )`

返回 INTEGER。

示例 `SELECT DATE_PART_YEAR(date '20220502 04:05:06.789')`

### DATE_TRUNC

`DATE_TRUNC( 'datepart' , timestamp )`

返回 TIMESTAMP。

示例 `SELECT DATE_TRUNC('second', TIMESTAMP '20200430 04:05:06.789')`

### EXTRACT

`EXTRACT( datepart FROM source )`

示例 `SELECT salesid, extract(week from saletime) as weeknum from sales where pricepaid > 9999 order by 2`

### GETDATE

`GETDATE()`

返回 TIMESTAMP。

示例 `SELECT getdate()`

### INTERVAL_CMP

`INTERVAL_CMP( interval1, interval2 )`

返回 INTEGER。

示例 `SELECT interval_cmp('3 days','1 year')`

### LAST_DAY

`LAST_DAY( { date | timestamp } )`

返回 DATE。

示例 `SELECT last_day(sysdate)`

### MONTHS_BETWEEN

`MONTHS_BETWEEN( date1 , date2 )`

示例 `SELECT months_between('1969-01-18', '1969-03-18') as months`

### NEXT_DAY

`NEXT_DAY( { date | timestamp }, day )`

返回 DATE。

示例 `SELECT next_day('2014-08-20','Tuesday')`

### SYSDATE

`SYSDATE`

返回 TIMESTAMP。

示例 `SELECT sysdate`

### TIMEOFDAY

`TIMEOFDAY()`

返回 VARCHAR。

示例 `SELECT timeofday()`

### TIMESTAMPTZ_CMP

`TIMESTAMPTZ_CMP( timestamptz1, timestamptz2 )`

返回 INTEGER。

示例 `SELECT TIMESTAMPTZ_CMP('2008-01-24 06:43:29+00', '2008-01-24 06:43:29+00'), TIMESTAMPTZ_CMP('2008-01-24 06:43:29+00', '2008-02-18 02:36:48+00'), TIMESTAMPTZ_CMP('2008-02-18 02:36:48+00', '2008-01-24 06:43:29+00')`

### TIMESTAMPTZ_CMP_DATE

`TIMESTAMPTZ_CMP_DATE( timestamptz, date )`

返回 INTEGER。

### TIMESTAMPTZ_CMP_TIMESTAMP

`TIMESTAMPTZ_CMP_TIMESTAMP( timestamptz , timestamp )`

返回 INTEGER。

示例 `SELECT TIMESTAMPTZ_CMP_TIMESTAMP('2008-01-24 06:43:29+00', '2008-01-24 06:43:29'), TIMESTAMPTZ_CMP_TIMESTAMP('2008-01-24 06:43:29+00', '2008-02-18 02:36:48'), TIMESTAMPTZ_CMP_TIMESTAMP('2008-02-18 02:36:48+00', '2008-01-24 06:43:29')`

### TIMESTAMP_CMP

`TIMESTAMP_CMP( timestamp1 , timestamp2 )`

返回 INTEGER。

示例 `SELECT TIMESTAMP_CMP('2008-01-24 06:43:29', '2008-01-24 06:43:29'), TIMESTAMP_CMP('2008-01-24 06:43:29', '2008-02-18 02:36:48'), TIMESTAMP_CMP('2008-02-18 02:36:48', '2008-01-24 06:43:29')`

### TIMESTAMP_CMP_DATE

`TIMESTAMP_CMP_DATE( timestamp , date )`

返回 INTEGER。

示例 `SELECT listid, listtime, timestamp_cmp_date(listtime, '2008-06-18') from listing order by 1, 2, 3 limit 10`

### TIMESTAMP_CMP_TIMESTAMPTZ

`TIMESTAMP_CMP_TIMESTAMPTZ( timestamp , timestamptz )`

返回 INTEGER。

示例 `SELECT TIMESTAMP_CMP_TIMESTAMPTZ('2008-01-24 06:43:29', '2008-01-24 06:43:29+00'), TIMESTAMP_CMP_TIMESTAMPTZ('2008-01-24 06:43:29', '2008-02-18 02:36:48+00'), TIMESTAMP_CMP_TIMESTAMPTZ('2008-02-18 02:36:48', '2008-01-24 06:43:29+00')`

### TIMEZONE

`TIMEZONE(' timezone ', { timestamp | timestamptz })`

示例 `SELECT TIMEZONE('PST', '2008-06-17 09:44:54')`

### TO_TIMESTAMP

`to_timestamp( timestamp , format )`

返回 TIMESTAMPTZ。

示例 `SELECT sysdate, to_timestamp(sysdate, 'YYYY-MM-DD HH24:MI:SS') as second`

### TRUNC

`TRUNC( timestamp )`

返回 DATE。

示例 `SELECT TRUNC(SYSDATE)`

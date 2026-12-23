# 日期部件、ISO 周与月初月末

> 需要取星期、季度、月份名称、月末、上周或下期第一天时读。

以下示例中 d 表示 DATE，ts 表示 TIMESTAMP。Db2 通常以星期日为周首；ISO 周从星期一开始，年的交界处周号可能属于相邻 ISO 年。

### EXTRACT

`EXTRACT(part FROM d)`。抽取指定日期或时间部件；part 为语法关键字。例如 `EXTRACT(YEAR FROM d)`。

### DATE_PART

`DATE_PART('part', d)`。按字符串指定的单位提取数值，可处理日期时间与持续时间。例如 `DATE_PART('year',d)`。

### DATE_TRUNC

`DATE_TRUNC('part', ts)`。截断到指定时间单位；例如月份起点。例如 `DATE_TRUNC('month',ts)`。

### YEAR

`YEAR(d)`。取得年份；连续跨年月份另需同时保留月份。例如 `YEAR(d)`。

### QUARTER

`QUARTER(d)`。返回 1 至 4 的季度号。例如 `QUARTER(d)`。

### MONTH

`MONTH(d)`。日历月份 1 至 12。例如 `MONTH(d)`。

### DAY / DAYOFMONTH

`DAY(d)`。月中第几日；DAY 还可提取日期持续时间的日部件。例如 `DAY(d)`。

### DAYOFWEEK

`DAYOFWEEK(d [, start_of_week])`。按指定周首返回 1 至 7，默认星期日为 1。例如 `DAYOFWEEK(d)`。

### DAYOFWEEK_ISO

`DAYOFWEEK_ISO(d)`。星期一为 1、星期日为 7。例如 `DAYOFWEEK_ISO(d)`。

### DAYOFYEAR

`DAYOFYEAR(d)`。年中第几日，从 1 开始。例如 `DAYOFYEAR(d)`。

### JULIAN_DAY

`JULIAN_DAY(d)`。返回日期的儒略日序号。例如 `JULIAN_DAY(d)`。

### WEEK

`WEEK(d)`。按星期日开始的周计算年内周号。例如 `WEEK(d)`。

### WEEK_ISO

`WEEK_ISO(d)`。ISO 周号；每年第一个星期四所在周是第 1 周。例如 `WEEK_ISO(d)`。

### DAYNAME

`DAYNAME(d [, locale])`。返回本地化星期名称。例如 `DAYNAME(d,'en_US')`。

### MONTHNAME

`MONTHNAME(d [, locale])`。返回本地化月份名称。例如 `MONTHNAME(d,'en_US')`。

### FIRST_DAY

`FIRST_DAY(d)`。返回该月第一日，时间戳输入保留时间部分。例如 `FIRST_DAY(d)`。

### LAST_DAY

`LAST_DAY(d)`。返回同月最后一天，能处理闰年。例如 `LAST_DAY(DATE('2024-02-10'))`。

### NEXT_DAY

`NEXT_DAY(d, weekday [, locale])`。返回严格晚于 d 的指定星期几。例如 `NEXT_DAY(d,'MONDAY','en_US')`。

### HOUR

`HOUR(ts)`。提取小时部分。例如 `HOUR(ts)`。

### MINUTE

`MINUTE(ts)`。提取分钟部分。例如 `MINUTE(ts)`。

### SECOND

`SECOND(ts [, scale])`。提取秒，可为带小数的秒。例如 `SECOND(ts,3)`。

### MICROSECOND

`MICROSECOND(ts)`。提取秒的小数部分并按微秒表示。例如 `MICROSECOND(ts)`。

### MIDNIGHT_SECONDS

`MIDNIGHT_SECONDS(ts)`。当天从午夜到 ts 的整秒数。例如 `MIDNIGHT_SECONDS(ts)`。

### NOW

`NOW([precision])`。服务器执行本语句时的时间戳。例如 `NOW(6)`。

### THIS_WEEK

`THIS_WEEK(d)`。取本周的首日，以星期日为周首。例如 `THIS_WEEK(d)`。

### THIS_MONTH

`THIS_MONTH(d)`。取本月的首日。例如 `THIS_MONTH(d)`。

### THIS_QUARTER

`THIS_QUARTER(d)`。取本季度的首日。例如 `THIS_QUARTER(d)`。

### THIS_YEAR

`THIS_YEAR(d)`。取本年的首日。例如 `THIS_YEAR(d)`。

### NEXT_WEEK

`NEXT_WEEK(d)`。取下一周的首日，以星期日为周首。例如 `NEXT_WEEK(d)`。

### NEXT_MONTH

`NEXT_MONTH(d)`。取下一月的首日。例如 `NEXT_MONTH(d)`。

### NEXT_QUARTER

`NEXT_QUARTER(d)`。取下一季度的首日。例如 `NEXT_QUARTER(d)`。

### NEXT_YEAR

`NEXT_YEAR(d)`。取下一年的首日。例如 `NEXT_YEAR(d)`。

### DAYS_TO_END_OF_MONTH

`DAYS_TO_END_OF_MONTH(d)`。从给定日期到本月底的剩余天数；月底为 0。例如 `DAYS_TO_END_OF_MONTH(DATE('2024-02-28'))`。

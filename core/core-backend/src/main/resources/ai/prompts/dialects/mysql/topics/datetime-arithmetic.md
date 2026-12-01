# 时间间隔、日期加减与当前时刻

> 计算两日差、月末偏移、时间段、UTC 当前时间或构造日期时间时读。

- `DATE_ADD(d,INTERVAL n unit)`、`DATE_SUB(d,INTERVAL n unit)` 返回加减后的日期/时间。
  `d + INTERVAL n unit`、`d - INTERVAL n unit` 和 `INTERVAL n unit + d` 是表达式形式。
  `ADDDATE(d,INTERVAL n unit)`、`SUBDATE(d,INTERVAL n unit)` 等价，对应
  `ADDDATE(d,days)`、`SUBDATE(d,days)` 的整数参数表示天。
  `DATE_ADD('2024-01-31',INTERVAL 1 MONTH)` 返回闰年 2 月 29 日。日期输入加日/月/年可返回 DATE，
  加入时分秒一般产生 DATETIME，字符串或动态参数还受类型推导影响。
- 间隔单位有 MICROSECOND、SECOND、MINUTE、HOUR、DAY、WEEK、MONTH、QUARTER、YEAR 以及
  SECOND_MICROSECOND、MINUTE_MICROSECOND、MINUTE_SECOND、HOUR_MICROSECOND、
  HOUR_SECOND、HOUR_MINUTE、DAY_MICROSECOND、DAY_SECOND、DAY_MINUTE、DAY_HOUR、
  YEAR_MONTH。复合数用字符串，如 `INTERVAL '1 02' DAY_HOUR`。
- `DATEDIFF(end,start)` 只比较日期，返回相差天数。`TIMESTAMPDIFF(unit,start,end)` 返回 end−start
  的完整指定单位数，如 `TIMESTAMPDIFF(MONTH,'2024-12-15','2025-01-14')` 得 0。
  `TIMESTAMPADD(unit,n,dt)` 以单一单位加整数，支持 MICROSECOND 及 SECOND 到 YEAR 的单项单位（含 WEEK、
  QUARTER）。TIMESTAMPADD/DIFF 也识别 SQL_TSI_DAY 等 ODBC 单位写法。
- `ADDTIME(dt_or_time,duration)`、`SUBTIME(dt_or_time,duration)` 加减时长，
  返回与首参相应的时间/日期时间。`TIMEDIFF(end,start)` 要求两端同类，返回 TIME 差，受 TIME 范围限制。
  `TIME_TO_SEC(t)` 返回秒数，`SEC_TO_TIME(n)` 返回 TIME。
  `TIME_TO_SEC(TIMEDIFF('12:03:00','12:01:00'))` 为 120。
- `TIMESTAMP(d)` 转 DATETIME。`TIMESTAMP(d,t)` 加上时长。`MAKEDATE(year,day_number)`
  构造该年第 N 天，`MAKETIME(hour,min,sec)` 构造 TIME。`PERIOD_ADD(yyyymm,n)` 返回整数年月，
  `PERIOD_DIFF(p1,p2)` 返回年月间隔的月数，如 `PERIOD_DIFF(202501,202412)` 得 1。参数是年月编码。
- `CURDATE()`、`CURRENT_DATE[()]` 为会话当前日期。`CURTIME([fsp])`、`CURRENT_TIME[(fsp)]`
  为本地时间。`NOW([fsp])`、`CURRENT_TIMESTAMP[(fsp)]`、`LOCALTIME[(fsp)]`、
  `LOCALTIMESTAMP[(fsp)]` 返回语句开始时的本地 DATETIME，标准关键字也可用空括号。`UTC_DATE[()]`、
  `UTC_TIME[(fsp)]`、`UTC_TIMESTAMP[(fsp)]` 为 UTC 的日期、TIME、DATETIME。
  `SYSDATE([fsp])` 一般在函数执行时取值，取决于 sysdate-is-now 配置。fsp=0..6，如
  `SELECT NOW(3), UTC_TIMESTAMP(3)` 得同一语句时刻在两个时区的毫秒表示。

MySQL 8.0.46 · 2026-12-01。
[date-and-time-functions](https://dev.mysql.com/doc/refman/8.0/en/date-and-time-functions.html)
[expressions](https://dev.mysql.com/doc/refman/8.0/en/expressions.html)

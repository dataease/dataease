# 年月日、周历、格式化与时间戳

> 提取年/月/周、把字符串解析为日期、转换 Unix 秒或按自然年月分组时读。

示例使用 `d=DATE '2025-01-05'`（周日），`t=TIME '12:34:56.123456'`。把 d 或 t 替换成该字面量即可
SELECT。遇零月/零日、缺失日期，部分函数返回 0，要求完整有效日期的函数会拒绝或返回 NULL。

- `YEAR(d)`=2025、`QUARTER(d)`=1、`MONTH(d)`=1、`DAY(d)` 与 `DAYOFMONTH(d)`=5、
  `DAYOFYEAR(d)`=5，均为整数。`DAYOFWEEK(d)` 周日=1，`WEEKDAY(d)` 周一=0（周日=6）。`DAYNAME(d)`、
  `MONTHNAME(d)` 返回受 lc_time_names 影响的本地化文本。
- `WEEK(d[,mode])` 取周号，模式 0–7 控制周首、编号 0/1 起以及第一周规则。模式 3 用周一、1–53 和 ISO 四日规则。
  `WEEKOFYEAR(d)` 等于 WEEK(d,3)。`YEARWEEK(d[,mode])` 同时编码周年与周号，省略 mode 总用 0。
  跨年周须连同周年处理，如 `YEARWEEK(d,3)` 得 202501。
- `DATE(dt)` 去掉时间，`TIME(dt)` 去掉日期。`HOUR(t)`=12、`MINUTE(t)`=34、`SECOND(t)`=56、
  `MICROSECOND(t)`=123456。HOUR 对时长可大于 23。`EXTRACT(unit FROM dt)` 返回整数字段或组合字段，
  `EXTRACT(YEAR_MONTH FROM d)` 得 202501。`LAST_DAY(d)` 给出 2025-01-31。
- `DATE_FORMAT(d,fmt)`、`TIME_FORMAT(t,fmt)` 返回文本。`DATE_FORMAT(d,'%Y-%m')` 为
  '2025-01'，可跨年按自然年月聚合。`TIME_FORMAT(t,'%H:%i:%s')` 为 '12:34:56'。%i 是分钟，%m 是月，%f
  是微秒，周年格式 %x 与 %v 成对、%X 与 %V 成对。
  `GET_FORMAT(DATE|DATETIME|TIME,'EUR'|'USA'|'JIS'|'ISO'|'INTERNAL')` 返回对应格式模板，
  也接受 TIMESTAMP 作为 DATETIME 的同义词。
- `STR_TO_DATE(s,fmt)` 按格式返回 DATE、TIME 或 DATETIME。
  `STR_TO_DATE('05/01/2025','%d/%m/%Y')` 为该日。8.0.35+ 增加对转换后日期合法范围的完整检查。零日期还受 SQL
  mode 影响。`FROM_DAYS(n)` 与 `TO_DAYS(d)` 在 MySQL 日序号和日期间转换，`TO_SECONDS(dt)`
  返回同一时间起点的秒序号。格里高利历实施前的数据要核对历法。
- `UNIX_TIMESTAMP([dt])` 返回 UTC 纪元以来的秒，给定 DATETIME 按会话时区解释。有小数秒可返回 DECIMAL。
  `FROM_UNIXTIME(seconds[,fmt])` 按会话时区返回 DATETIME 或指定格式的字符串。毫秒先除 1000，如
  `FROM_UNIXTIME(1704067200000/1000)` 在 UTC 为 2024-01-01 00:00:00。夏令时可能使反向换算不唯一。
  `CONVERT_TZ(dt,from_tz,to_tz)` 返回目标墙钟时间，固定偏移可用 '+00:00'。命名时区依赖已装载的系统时区表，无效参数可得
  NULL。

MySQL 8.0.46 · 2026-12-01。
[date-and-time-functions](https://dev.mysql.com/doc/refman/8.0/en/date-and-time-functions.html)
[time-zone-support](https://dev.mysql.com/doc/refman/8.0/en/time-zone-support.html)

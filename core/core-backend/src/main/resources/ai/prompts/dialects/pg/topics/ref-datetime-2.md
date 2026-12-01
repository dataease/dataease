# 日期、时间、时区与间隔 · justify_hours 至 运算符与谓词

> 处理自然日、业务时区、日历字段或时间桶时读。

timestamp 不含时区，timestamptz 按会话时区显示。AT TIME ZONE 对无时区时间附加来源时区，对带时区时间提取目标本地钟面。AT LOCAL 使用当前时区。日历桶 date_trunc 与固定步长 date_bin 不同。例如 `date_trunc('month', timestamp '2025-05-19 08:30')` 为 2025-05-01 00:00。

## justify_hours

依次按每月 30 天、每天 24 小时或两者共同规范化 interval，后者还协调正负分量。

- `justify_hours(interval) → interval`

目录重载（参数 → 返回）

- `justify_hours(interval) → interval`

例如 `justify_hours(interval '32 days 26 hours')`。该样例得到 `33 days 02:00:00`。

## justify_interval

依次按每月 30 天、每天 24 小时或两者共同规范化 interval，后者还协调正负分量。

- `justify_interval(interval) → interval`

目录重载（参数 → 返回）

- `justify_interval(interval) → interval`

例如 `justify_interval(interval '32 days 26 hours')`。该样例得到 `1 mon 3 days 02:00:00`。

## localtime

事务开始时的日期或时间。LOCALTIME/LOCALTIMESTAMP 不含时区，其余按对应 SQL 类型返回。

- `localtime → time`
- `localtime(integer) → time`

例如 `localtime`。该样例得到 `03:59:10.37126`。

## localtimestamp

事务开始时的日期或时间。LOCALTIME/LOCALTIMESTAMP 不含时区，其余按对应 SQL 类型返回。

- `localtimestamp → timestamp`
- `localtimestamp(integer) → timestamp`

例如 `localtimestamp`。该样例得到 `2026-12-01 03:59:10.371401`。

## make_date

按输入的年月日或时分秒构造日期、时间或时间戳。

- `make_date(year int, month int, day int) → date`

目录重载（参数 → 返回）

- `make_date(year integer, month integer, day integer) → date`

例如 `make_date(2025,3,17)`。该样例得到 `2025-03-17`。

## make_interval

按年、月、周、日、时、分、秒的命名分量构造时距。

- `make_interval([ years int [, months int [, weeks int [, days int [, hours int [, mins int [, secs double precision ]]]]]]]) → interval`

目录重载（参数 → 返回）

- `make_interval(years integer DEFAULT 0, months integer DEFAULT 0, weeks integer DEFAULT 0, days integer DEFAULT 0, hours integer DEFAULT 0, mins integer DEFAULT 0, secs float8 DEFAULT 0.0) → interval`

例如 `make_interval(weeks => 2, mins => 30)`。该样例得到 `14 days 00:30:00`。

## make_time

按输入的年月日或时分秒构造日期、时间或时间戳。

- `make_time(hour int, min int, sec double precision) → time`

目录重载（参数 → 返回）

- `make_time(hour integer, min integer, sec float8) → time`

例如 `make_time(10,23,0)`。该样例得到 `10:23:00`。

## make_timestamp

按输入的年月日或时分秒构造日期、时间或时间戳。

- `make_timestamp(year int, month int, mday int, hour int, min int, sec double precision) → timestamp`

目录重载（参数 → 返回）

- `make_timestamp(year integer, month integer, mday integer, hour integer, min integer, sec float8) → timestamp`

例如 `make_timestamp(2025,3,17,10,23,0)`。

## make_timestamptz

按输入的年月日或时分秒构造日期、时间或时间戳。

- `make_timestamptz(year int, month int, mday int, hour int, min int, sec double precision [, timezone text ]) → timestamp with time zone`

目录重载（参数 → 返回）

- `make_timestamptz(year integer, month integer, mday integer, hour integer, min integer, sec float8) → timestamptz`
- `make_timestamptz(year integer, month integer, mday integer, hour integer, min integer, sec float8, timezone text) → timestamptz`

例如 `make_timestamptz(2025,3,17,10,23,0,'UTC')`。

## now

返回当前事务起点，同一事务取值稳定。

- `now() → timestamp with time zone`

目录重载（参数 → 返回）

- `now() → timestamptz`

例如 `now()`。

## overlaps

- `(start1, end1) OVERLAPS(start2, end2)
  (start1, length1) OVERLAPS(start2, length2)`

例如 `SELECT (DATE '2025-01-01',DATE '2025-01-05') OVERLAPS (DATE '2025-01-03',DATE '2025-01-08')`。日期区间相交，得 true。

## statement_timestamp

取当前语句开始时间。

- `statement_timestamp() → timestamp with time zone`

目录重载（参数 → 返回）

- `statement_timestamp() → timestamptz`

例如 `statement_timestamp()`。

## timeofday

以 text 返回调用时刻。

- `timeofday() → text`

目录重载（参数 → 返回）

- `timeofday() → text`

例如 `timeofday()`。

## to_timestamp

Unix 纪元起经过的秒数转带时区时间戳。

- `to_timestamp(double precision) → timestamp with time zone`

目录重载（参数 → 返回）

- `to_timestamp(float8) → timestamptz`

例如 `to_timestamp(86400)`。

## transaction_timestamp

返回当前事务起点，同一事务取值稳定。

- `transaction_timestamp() → timestamp with time zone`
- `transaction_timestamp()
  statement_timestamp()
  clock_timestamp()
  timeofday()
  now()`

目录重载（参数 → 返回）

- `transaction_timestamp() → timestamptz`

例如 `transaction_timestamp()`。

## 运算符与谓词

- `date + integer → date`
- `date + interval → timestamp`
- `date + time → timestamp`
- `interval + interval → interval`
- `timestamp + interval → timestamp`
- `time + interval → time`
- `- interval → interval`
- `date - date → integer`
- `date - integer → date`
- `date - interval → timestamp`
- `time - time → interval`
- `time - interval → time`
- `timestamp - interval → timestamp`
- `interval - interval → interval`
- `timestamp - timestamp → interval`
- `interval * double precision → interval`
- `interval / double precision → interval`

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-datetime.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

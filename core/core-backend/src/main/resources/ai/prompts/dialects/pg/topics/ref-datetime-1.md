# 日期、时间、时区与间隔 · age 至 justify_days

> 处理自然日、业务时区、日历字段或时间桶时读。

timestamp 不含时区，timestamptz 按会话时区显示。AT TIME ZONE 对无时区时间附加来源时区，对带时区时间提取目标本地钟面。AT LOCAL 使用当前时区。日历桶 date_trunc 与固定步长 date_bin 不同。例如 `date_trunc('month', timestamp '2025-05-19 08:30')` 为 2025-05-01 00:00。

## age

用日历年、月、日表示两个时间点的间隔。单参数相对当前日期。

- `age(timestamp, timestamp) → interval`
- `age(timestamp) → interval`

目录重载（参数 → 返回）

- `age(timestamptz) → interval`
- `age(timestamptz, timestamptz) → interval`
- `age(timestamp) → interval`
- `age(timestamp, timestamp) → interval`

例如 `age(timestamp '2025-04-17',timestamp '2025-03-17')`。该样例得到 `1 mon`。

## at time zone / at local

- `timestamp without time zone AT TIME ZONE zone → timestamp with time zone`
- `timestamp without time zone AT LOCAL → timestamp with time zone`
- `timestamp with time zone AT TIME ZONE zone → timestamp without time zone`
- `timestamp with time zone AT LOCAL → timestamp without time zone`
- `time with time zone AT TIME ZONE zone → time with time zone`
- `time with time zone AT LOCAL → time with time zone`

## clock_timestamp

返回调用瞬间的实际时间，同一语句中也可改变。

- `clock_timestamp() → timestamp with time zone`

目录重载（参数 → 返回）

- `clock_timestamp() → timestamptz`

例如 `clock_timestamp()`。

## current_date

事务开始时的日期或时间。LOCALTIME/LOCALTIMESTAMP 不含时区，其余按对应 SQL 类型返回。

- `current_date → date`
- `CURRENT_DATE
  CURRENT_TIME
  CURRENT_TIMESTAMP
  CURRENT_TIME(precision)
  CURRENT_TIMESTAMP(precision)
  LOCALTIME
  LOCALTIMESTAMP
  LOCALTIME(precision)
  LOCALTIMESTAMP(precision)`

例如 `current_date`。

## current_time

事务开始时的日期或时间。LOCALTIME/LOCALTIMESTAMP 不含时区，其余按对应 SQL 类型返回。

- `current_time → time with time zone`
- `current_time(integer) → time with time zone`

例如 `current_time`。

## current_timestamp

事务开始时的日期或时间。LOCALTIME/LOCALTIMESTAMP 不含时区，其余按对应 SQL 类型返回。

- `current_timestamp → timestamp with time zone`
- `current_timestamp(integer) → timestamp with time zone`

例如 `current_timestamp`。

## date_add

在日历和指定或会话时区内给 timestamptz 增减 interval，跨夏令时的 1 天与 24 小时可不同。

- `date_add(timestamp with time zone, interval [, text ]) → timestamp with time zone`

目录重载（参数 → 返回）

- `date_add(timestamptz, interval) → timestamptz`
- `date_add(timestamptz, interval, text) → timestamptz`

例如 `date_add(timestamptz '2025-03-08 12:00-05',interval '1 day','America/New_York')`。

## date_bin

按固定宽度和原点切时间桶。stride 为正且不含月、年。

- `date_bin(interval, timestamp, timestamp) → timestamp`
- `date_bin(stride, source, origin)`

目录重载（参数 → 返回）

- `date_bin(interval, timestamptz, timestamptz) → timestamptz`
- `date_bin(interval, timestamp, timestamp) → timestamp`

例如 `date_bin(interval '15 min',timestamp '2025-03-17 10:23',timestamp '2000-01-01')`。该样例得到 `2025-03-17 10:15:00`。

## date_part

提取字段。EXTRACT 返回 numeric，date_part 返回 double precision。

- `date_part(text, timestamp) → double precision`
- `date_part(text, interval) → double precision`
- `date_part('field', source)`

目录重载（参数 → 返回）

- `date_part(text, date) → float8`
- `date_part(text, interval) → float8`
- `date_part(text, timetz) → float8`
- `date_part(text, time) → float8`
- `date_part(text, timestamptz) → float8`
- `date_part(text, timestamp) → float8`

例如 `date_part('isodow',date '2025-03-17')`。该样例得到 `1`。

## date_subtract

在日历和指定或会话时区内给 timestamptz 增减 interval，跨夏令时的 1 天与 24 小时可不同。

- `date_subtract(timestamp with time zone, interval [, text ]) → timestamp with time zone`

目录重载（参数 → 返回）

- `date_subtract(timestamptz, interval) → timestamptz`
- `date_subtract(timestamptz, interval, text) → timestamptz`

例如 `date_subtract(timestamptz '2025-03-08 12:00-05',interval '1 day','America/New_York')`。

## date_trunc

按单位截断 timestamp、timestamptz 或 interval。指定第三个时区实参可固定带时区时间戳的分桶界线。

- `date_trunc(text, timestamp) → timestamp`
- `date_trunc(text, timestamp with time zone, text) → timestamp with time zone`
- `date_trunc(text, interval) → interval`
- `date_trunc(field, source [, time_zone ])`

目录重载（参数 → 返回）

- `date_trunc(text, interval) → interval`
- `date_trunc(text, timestamptz) → timestamptz`
- `date_trunc(text, timestamptz, text) → timestamptz`
- `date_trunc(text, timestamp) → timestamp`

例如 `date_trunc('week',timestamp '2025-03-19 10:23')`。该样例得到 `2025-03-17 00:00:00`。

## extract

提取字段。EXTRACT 返回 numeric，date_part 返回 double precision。

- `extract(field from timestamp) → numeric`
- `extract(field from interval) → numeric`
- `EXTRACT(field FROM source)`

目录重载（参数 → 返回）

- `extract(text, date) → numeric`
- `extract(text, interval) → numeric`
- `extract(text, timetz) → numeric`
- `extract(text, time) → numeric`
- `extract(text, timestamptz) → numeric`
- `extract(text, timestamp) → numeric`

例如 `extract(isodow from date '2025-03-17')`。该样例得到 `1`。

## isfinite

检查日期、时间戳或 interval 是否有限。

- `isfinite(date) → boolean`
- `isfinite(timestamp) → boolean`
- `isfinite(interval) → boolean`

目录重载（参数 → 返回）

- `isfinite(date) → boolean`
- `isfinite(interval) → boolean`
- `isfinite(timestamptz) → boolean`
- `isfinite(timestamp) → boolean`

例如 `isfinite(date 'infinity')`。该样例得到 `f`。

## justify_days

依次按每月 30 天、每天 24 小时或两者共同规范化 interval，后者还协调正负分量。

- `justify_days(interval) → interval`

目录重载（参数 → 返回）

- `justify_days(interval) → interval`

例如 `justify_days(interval '32 days 26 hours')`。该样例得到 `1 mon 2 days 26:00:00`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-datetime.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

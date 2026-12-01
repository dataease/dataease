# 日期、时间、时区与间隔的运算符重载

> 按符号和左右操作数类型选择日期、时间、时区与间隔操作符时读。

timestamp 不含时区，timestamptz 按会话时区显示。AT TIME ZONE 对无时区时间附加来源时区，对带时区时间提取目标本地钟面。AT LOCAL 使用当前时区。日历桶 date_trunc 与固定步长 date_bin 不同。例如 `date_trunc('month', timestamp '2025-05-19 08:30')` 为 2025-05-01 00:00。

## *

- `interval * float8 → interval`　相乘。
- `float8 * interval → interval`　相乘。

例如 `SELECT interval '2 days' * 2.5::float8` 得到 `5 days`。

## +

- `date + interval → timestamp`　加法。
- `date + integer → date`　加法。
- `timestamptz + interval → timestamptz`　加法。
- `interval + interval → interval`　加法。
- `date + time → timestamp`　按日期和时间组合成对应时间戳。
- `date + timetz → timestamptz`　按日期和时间组合成对应时间戳。
- `time + date → timestamp`　按日期和时间组合成对应时间戳。
- `timetz + date → timestamptz`　按日期和时间组合成对应时间戳。
- `time + interval → time`　加法。
- `timetz + interval → timetz`　加法。
- `interval + time → time`　加法。
- `timestamp + interval → timestamp`　加法。
- `interval + date → timestamp`　加法。
- `interval + timetz → timetz`　加法。
- `interval + timestamp → timestamp`　加法。
- `interval + timestamptz → timestamptz`　加法。
- `integer + date → date`　加法。

例如 `SELECT date '2025-03-17' + interval '2 days'` 得到 `2025-03-19 00:00:00`。

例如 `SELECT date '2025-03-17' + 2, date '2025-03-17' + time '09:15'`。分别按天数平移得到 2025-03-19、合成时间戳得到 2025-03-17 09:15:00。

## -

- `date - interval → timestamp`　求差。
- `date - date → integer`　求差。
- `date - integer → date`　求差。
- `timestamptz - timestamptz → interval`　求差。
- `timestamptz - interval → timestamptz`　求差。
- `- interval → interval`　取负值。
- `interval - interval → interval`　求差。
- `time - time → interval`　求差。
- `time - interval → time`　求差。
- `timetz - interval → timetz`　求差。
- `timestamp - timestamp → interval`　求差。
- `timestamp - interval → timestamp`　求差。

例如 `SELECT date '2025-03-17' - interval '2 days'` 得到 `2025-03-15 00:00:00`。

例如 `SELECT date '2025-03-19' - date '2025-03-17', time '09:15' - time '08:00', - interval '2 hours'`。日期差为整数 2，时间差及一元取负分别得到间隔 01:15:00 与 -02:00:00。

## /

- `interval / float8 → interval`　相除。

例如 `SELECT interval '2 days' / 2.5::float8` 得到 `19:12:00`。

## <

- `date < date → boolean`　小于。
- `time < time → boolean`　小于。
- `timestamptz < timestamptz → boolean`　小于。
- `interval < interval → boolean`　小于。
- `timetz < timetz → boolean`　小于。
- `timestamp < timestamp → boolean`　小于。
- `date < timestamp → boolean`　小于。
- `date < timestamptz → boolean`　小于。
- `timestamp < date → boolean`　小于。
- `timestamptz < date → boolean`　小于。
- `timestamp < timestamptz → boolean`　小于。
- `timestamptz < timestamp → boolean`　小于。

例如 `SELECT date '2025-03-17' < date '2025-03-17'` 得到 `f`。

## <=

- `date <= date → boolean`　小于等于。
- `time <= time → boolean`　小于等于。
- `timestamptz <= timestamptz → boolean`　小于等于。
- `interval <= interval → boolean`　小于等于。
- `timetz <= timetz → boolean`　小于等于。
- `timestamp <= timestamp → boolean`　小于等于。
- `date <= timestamp → boolean`　小于等于。
- `date <= timestamptz → boolean`　小于等于。
- `timestamp <= date → boolean`　小于等于。
- `timestamptz <= date → boolean`　小于等于。
- `timestamp <= timestamptz → boolean`　小于等于。
- `timestamptz <= timestamp → boolean`　小于等于。

例如 `SELECT date '2025-03-17' <= date '2025-03-17'` 得到 `t`。

## <>

- `date <> date → boolean`　不相等。
- `time <> time → boolean`　不相等。
- `timestamptz <> timestamptz → boolean`　不相等。
- `interval <> interval → boolean`　不相等。
- `timetz <> timetz → boolean`　不相等。
- `timestamp <> timestamp → boolean`　不相等。
- `date <> timestamp → boolean`　不相等。
- `date <> timestamptz → boolean`　不相等。
- `timestamp <> date → boolean`　不相等。
- `timestamptz <> date → boolean`　不相等。
- `timestamp <> timestamptz → boolean`　不相等。
- `timestamptz <> timestamp → boolean`　不相等。

例如 `SELECT date '2025-03-17' <> date '2025-03-17'` 得到 `f`。

## =

- `date = date → boolean`　相等。
- `time = time → boolean`　相等。
- `timestamptz = timestamptz → boolean`　相等。
- `interval = interval → boolean`　相等。
- `timetz = timetz → boolean`　相等。
- `timestamp = timestamp → boolean`　相等。
- `date = timestamp → boolean`　相等。
- `date = timestamptz → boolean`　相等。
- `timestamp = date → boolean`　相等。
- `timestamptz = date → boolean`　相等。
- `timestamp = timestamptz → boolean`　相等。
- `timestamptz = timestamp → boolean`　相等。

例如 `SELECT date '2025-03-17' = date '2025-03-17'` 得到 `t`。

## >

- `date > date → boolean`　大于。
- `time > time → boolean`　大于。
- `timestamptz > timestamptz → boolean`　大于。
- `interval > interval → boolean`　大于。
- `timetz > timetz → boolean`　大于。
- `timestamp > timestamp → boolean`　大于。
- `date > timestamp → boolean`　大于。
- `date > timestamptz → boolean`　大于。
- `timestamp > date → boolean`　大于。
- `timestamptz > date → boolean`　大于。
- `timestamp > timestamptz → boolean`　大于。
- `timestamptz > timestamp → boolean`　大于。

例如 `SELECT date '2025-03-17' > date '2025-03-17'` 得到 `f`。

## >=

- `date >= date → boolean`　大于等于。
- `time >= time → boolean`　大于等于。
- `timestamptz >= timestamptz → boolean`　大于等于。
- `interval >= interval → boolean`　大于等于。
- `timetz >= timetz → boolean`　大于等于。
- `timestamp >= timestamp → boolean`　大于等于。
- `date >= timestamp → boolean`　大于等于。
- `date >= timestamptz → boolean`　大于等于。
- `timestamp >= date → boolean`　大于等于。
- `timestamptz >= date → boolean`　大于等于。
- `timestamp >= timestamptz → boolean`　大于等于。
- `timestamptz >= timestamp → boolean`　大于等于。

例如 `SELECT date '2025-03-17' >= date '2025-03-17'` 得到 `t`。

PostgreSQL 17.12，2026-12-01 核对。[运算符目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_operator.dat) · [表达式](https://www.postgresql.org/docs/17/sql-expressions.html)

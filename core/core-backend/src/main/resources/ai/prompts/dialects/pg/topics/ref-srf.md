# 生成序列与行集

> 生成时间序列、数列及数组下标时读。

在 FROM 中取多行。起止方向与步长相符才产出结果。WITH ORDINALITY 在返回列之外附加 1 基序号。

## generate_series

从起点按步长推进，恰好到达终点时包含终点。方向不符或任一参数为 NULL 时返回零行，步长为零会报错。PostgreSQL 16 起，timestamptz 重载可用第四个参数指定日历时区。版本未知时用三个参数，日历步进采用会话时区。

- `generate_series(start integer, stop integer [, step integer ]) → setof integer`
- `generate_series(start bigint, stop bigint [, step bigint ]) → setof bigint`
- `generate_series(start numeric, stop numeric [, step numeric ]) → setof numeric`
- `generate_series(start timestamp, stop timestamp, step interval) → setof timestamp`
- `generate_series(start timestamp with time zone, stop timestamp with time zone, step interval [, timezone text ]) → setof timestamp with time zone`

目录重载（参数 → 返回）

- `generate_series(bigint, bigint) → SETOF bigint`
- `generate_series(bigint, bigint, bigint) → SETOF bigint`
- `generate_series(integer, integer) → SETOF integer`
- `generate_series(integer, integer, integer) → SETOF integer`
- `generate_series(numeric, numeric) → SETOF numeric`
- `generate_series(numeric, numeric, numeric) → SETOF numeric`
- `generate_series(timestamptz, timestamptz, interval) → SETOF timestamptz`
- `generate_series(timestamptz, timestamptz, interval, text) → SETOF timestamptz`
- `generate_series(timestamp, timestamp, interval) → SETOF timestamp`

例如 `SELECT * FROM generate_series(2,8,3)`。该样例得到 `2、5、8`。

## generate_subscripts

列出数组指定维度的真实下标，可倒序，空数组返回零行。

- `generate_subscripts(array anyarray, dim integer) → setof integer`
- `generate_subscripts(array anyarray, dim integer, reverse boolean) → setof integer`

目录重载（参数 → 返回）

- `generate_subscripts(anyarray, integer) → SETOF integer`
- `generate_subscripts(anyarray, integer, boolean) → SETOF integer`

例如 `SELECT * FROM generate_subscripts(ARRAY[5,8],1,true)`。该样例得到 `2、1`。

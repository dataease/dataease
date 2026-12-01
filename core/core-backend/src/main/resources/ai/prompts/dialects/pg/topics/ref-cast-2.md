# 类型转换与范围构造 · money 至 xid

> 给未知字面量选定 SQL 类型及区间边界时读。

优先使用 CAST(expr AS type) 或 expr::type 说明转换意图。多参的类型实现也供 PostgreSQL 执行精度/长度约束。范围构造接受可选边界符，多范围可接受同族范围。

## money

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `money(bigint) → money`
- `money(integer) → money`
- `money(numeric) → money`

例如 `SELECT pg_catalog.money(2::bigint)`。

## name

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `name(character) → name`
- `name(varchar) → name`
- `name(text) → name`

例如 `SELECT pg_catalog.name('Q2'::text)`。

## numeric

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `numeric(bigint) → numeric`
- `numeric(float8) → numeric`
- `numeric(integer) → numeric`
- `numeric(jsonb) → numeric`
- `numeric(money) → numeric`
- `numeric(numeric, integer) → numeric`
- `numeric(real) → numeric`
- `numeric(smallint) → numeric`

例如 `SELECT pg_catalog.numeric(2.5::real)`。

## nummultirange

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `nummultirange() → nummultirange`
- `nummultirange(VARIADIC numrange[]) → nummultirange`
- `nummultirange(numrange) → nummultirange`

例如 `SELECT pg_catalog.nummultirange()`。

## numrange

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `numrange(numeric, numeric) → numrange`
- `numrange(numeric, numeric, text) → numrange`

例如 `SELECT pg_catalog.numrange(2.5::numeric,2.5::numeric)`。

## oid

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `oid(bigint) → oid`

例如 `SELECT pg_catalog.oid(2::bigint)`。

## pg_lsn

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `pg_lsn(numeric) → pg_lsn`

例如 `SELECT pg_catalog.pg_lsn(2.5::numeric)`。

## regclass

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `regclass(text) → regclass`

例如 `SELECT 'pg_catalog.pg_class'::regclass`。

## text

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `text("char") → text`
- `text(boolean) → text`
- `text(character) → text`
- `text(name) → text`
- `text(xml) → text`

例如 `SELECT pg_catalog.text(xml '<r><v>8</v></r>')`。

## time

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `time(interval) → time`
- `time(timetz) → time`
- `time(time, integer) → time`
- `time(timestamptz) → time`
- `time(timestamp) → time`

例如 `SELECT pg_catalog.time(interval '2 days')`。

## timestamp

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `timestamp(date) → timestamp`
- `timestamp(date, time) → timestamp`
- `timestamp(timestamptz) → timestamp`
- `timestamp(timestamp, integer) → timestamp`

例如 `SELECT pg_catalog.timestamp(date '2025-03-17')`。

## timestamptz

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `timestamptz(date) → timestamptz`
- `timestamptz(date, timetz) → timestamptz`
- `timestamptz(date, time) → timestamptz`
- `timestamptz(timestamptz, integer) → timestamptz`
- `timestamptz(timestamp) → timestamptz`

例如 `SELECT pg_catalog.timestamptz(date '2025-03-17')`。

## timetz

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `timetz(timetz, integer) → timetz`
- `timetz(time) → timetz`
- `timetz(timestamptz) → timetz`

例如 `SELECT pg_catalog.timetz(time '12:00')`。

## tsmultirange

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `tsmultirange() → tsmultirange`
- `tsmultirange(VARIADIC tsrange[]) → tsmultirange`
- `tsmultirange(tsrange) → tsmultirange`

例如 `SELECT pg_catalog.tsmultirange()`。

## tsrange

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `tsrange(timestamp, timestamp) → tsrange`
- `tsrange(timestamp, timestamp, text) → tsrange`

例如 `SELECT pg_catalog.tsrange(timestamp '2025-03-17 12:00',timestamp '2025-03-17 12:00')`。

## tstzmultirange

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `tstzmultirange() → tstzmultirange`
- `tstzmultirange(VARIADIC tstzrange[]) → tstzmultirange`
- `tstzmultirange(tstzrange) → tstzmultirange`

例如 `SELECT pg_catalog.tstzmultirange()`。

## tstzrange

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `tstzrange(timestamptz, timestamptz) → tstzrange`
- `tstzrange(timestamptz, timestamptz, text) → tstzrange`

例如 `SELECT pg_catalog.tstzrange(timestamptz '2025-03-17 12:00+00',timestamptz '2025-03-17 12:00+00')`。

## varbit

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `varbit(bit varying, integer, boolean) → bit varying`

例如 `SELECT pg_catalog.varbit(B'1010'::varbit,2,true)`。

## varchar

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `varchar(varchar, integer, boolean) → varchar`
- `varchar(name) → varchar`

例如 `SELECT pg_catalog.varchar('pg_catalog'::name)`。

## xid

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `xid(xid8) → xid`

例如 `SELECT pg_catalog.xid(pg_snapshot_xmin(pg_current_snapshot()))`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/datatype.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

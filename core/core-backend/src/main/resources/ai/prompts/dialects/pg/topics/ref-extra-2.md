# 兼容入口与专门函数 · pow 至 timezone

> 查找核心兼容名称或专门查询入口时读。

按当前输入类型选择重载。表达式由实际 SQL 执行，字段公式还受编辑器支持的函数和字段绑定限制。

## pow

与 power 同义，计算指定次方。

目录重载（参数 → 返回）

- `pow(float8, float8) → float8`
- `pow(numeric, numeric) → numeric`

例如 `SELECT pow(2.5::numeric,2.5::numeric)`。

## satisfies_hash_partition

判断给定键能否落在指定模数、余数的哈希分区。

目录重载（参数 → 返回）

- `satisfies_hash_partition(oid, integer, integer, VARIADIC "any") → boolean`

例如 `SELECT satisfies_hash_partition('hash_orders'::regclass,4,0,42)`。父表按单个整数键做 HASH 分区。检查键 42 对模数 4 是否落入余数 0。

## timezone

转换时间的时区，与 AT TIME ZONE 对应的重载依输入类型选择。

目录重载（参数 → 返回）

- `timezone(interval, timetz) → timetz`
- `timezone(interval, timestamptz) → timestamp`
- `timezone(interval, timestamp) → timestamptz`
- `timezone(text, timetz) → timetz`
- `timezone(text, timestamptz) → timestamp`
- `timezone(text, timestamp) → timestamptz`
- `timezone(timetz) → timetz`
- `timezone(timestamptz) → timestamp`
- `timezone(timestamp) → timestamptz`

例如 `SELECT timezone(timetz '12:00+00')`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

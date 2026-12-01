# 读取序列会话值

> 读取本会话已经使用过的序列值时读。

currval 指定序列，lastval 指上次使用的序列。当前连接尚无相应 nextval 调用时会报错。连接池下不适合推断业务记录的 ID。

## currval

本连接最近一次从指定序列分配的值。

- `currval(regclass) → bigint`

目录重载（参数 → 返回）

- `currval(regclass) → bigint`

例如 `currval('order_id_seq'::regclass)`。

## lastval

本连接最近一次序列分配所得值。

- `lastval() → bigint`

目录重载（参数 → 返回）

- `lastval() → bigint`

例如 `lastval()`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-sequence.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

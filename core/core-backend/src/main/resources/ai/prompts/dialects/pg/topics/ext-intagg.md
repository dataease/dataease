# intagg · 整型数组聚合

> 目标库启用了 intagg，需要整型数组聚合时读。

需要在本数据库启用 intagg 1.1，并可解析扩展所在模式。旧版兼容扩展。int_array_aggregate 收集值，int_array_enum 逐元素返回行。

例如 `SELECT int_array_aggregate(n ORDER BY n) FROM (VALUES (4),(2)) AS t(n)`。结果为{2,4}。

## int_array_aggregate

分别将整数行聚合为数组、把数组展开为行。

- `int_array_aggregate(integer) → integer[]`

例如 `SELECT int_array_aggregate(2)`，得到 `{2}`。

## int_array_enum

分别将整数行聚合为数组、把数组展开为行。

- `int_array_enum(integer[]) → SETOF integer`

例如 `SELECT int_array_enum(ARRAY[2]) LIMIT 1`，得到 `2`。

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/intagg.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/intagg)

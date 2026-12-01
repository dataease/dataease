# pg_freespacemap · 关系空闲空间估计

> 目标库启用了 pg_freespacemap，需要关系空闲空间估计时读。

需要在本数据库启用 pg_freespacemap 1.2，并可解析扩展所在模式。需要统计权限。空闲空间映射中的值为估计，不实时保证可以插入的字节数。

例如 `SELECT pg_freespace('pg_catalog.pg_class',0)`。结果为第 0 块登记的空闲字节。

## pg_freespace

读取指定页登记的空闲字节，单参重载逐页返回。

- `pg_freespace(regclass, bigint) → smallint`
- `pg_freespace(rel regclass, OUT blkno bigint, OUT avail smallint) → SETOF record`

例如 `SELECT pg_freespace('pg_catalog.pg_class'::regclass,2::bigint)`。

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/pgfreespacemap.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/pg_freespacemap)

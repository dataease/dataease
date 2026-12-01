# pgstattuple · 表膨胀和索引统计

> 目标库启用了 pgstattuple，需要表膨胀和索引统计时读。

需要在本数据库启用 pgstattuple 1.5，并可解析扩展所在模式。需要相应权限。精确版扫描关系，近似版可跳过部分页。GIN、HASH 等入口须匹配索引种类。

例如 `SELECT tuple_count FROM pgstattuple('pg_catalog.pg_class'::regclass)`。结果为扫描时发现的活元组数量。

## pg_relpages

计算关系页数、特定索引访问方法统计、精确或近似的元组空间统计。

- `pg_relpages(relname regclass) → bigint`
- `pg_relpages(relname text) → bigint`

例如 `SELECT pg_relpages('pg_catalog.pg_class'::regclass)`。

## pgstatginindex

计算关系页数、特定索引访问方法统计、精确或近似的元组空间统计。

- `pgstatginindex(relname regclass, OUT version integer, OUT pending_pages integer, OUT pending_tuples bigint) → record`

## pgstathashindex

计算关系页数、特定索引访问方法统计、精确或近似的元组空间统计。

- `pgstathashindex(relname regclass, OUT version integer, OUT bucket_pages bigint, OUT overflow_pages bigint, OUT bitmap_pages bigint, OUT unused_pages bigint, OUT live_items bigint, OUT dead_items bigint, OUT free_percent float8) → record`

## pgstatindex

计算关系页数、特定索引访问方法统计、精确或近似的元组空间统计。

- `pgstatindex(relname regclass, OUT version integer, OUT tree_level integer, OUT index_size bigint, OUT root_block_no bigint, OUT internal_pages bigint, OUT leaf_pages bigint, OUT empty_pages bigint, OUT deleted_pages bigint, OUT avg_leaf_density float8, OUT leaf_fragmentation float8) → record`
- `pgstatindex(relname text, OUT version integer, OUT tree_level integer, OUT index_size bigint, OUT root_block_no bigint, OUT internal_pages bigint, OUT leaf_pages bigint, OUT empty_pages bigint, OUT deleted_pages bigint, OUT avg_leaf_density float8, OUT leaf_fragmentation float8) → record`

例如 `SELECT pgstatindex('pg_catalog.pg_class_oid_index'::regclass)`。

## pgstattuple

计算关系页数、特定索引访问方法统计、精确或近似的元组空间统计。

- `pgstattuple(relname text, OUT table_len bigint, OUT tuple_count bigint, OUT tuple_len bigint, OUT tuple_percent float8, OUT dead_tuple_count bigint, OUT dead_tuple_len bigint, OUT dead_tuple_percent float8, OUT free_space bigint, OUT free_percent float8) → record`
- `pgstattuple(reloid regclass, OUT table_len bigint, OUT tuple_count bigint, OUT tuple_len bigint, OUT tuple_percent float8, OUT dead_tuple_count bigint, OUT dead_tuple_len bigint, OUT dead_tuple_percent float8, OUT free_space bigint, OUT free_percent float8) → record`

例如 `SELECT pgstattuple('pg_catalog.pg_class'::regclass)`。

## pgstattuple_approx

计算关系页数、特定索引访问方法统计、精确或近似的元组空间统计。

- `pgstattuple_approx(reloid regclass, OUT table_len bigint, OUT scanned_percent float8, OUT approx_tuple_count bigint, OUT approx_tuple_len bigint, OUT approx_tuple_percent float8, OUT dead_tuple_count bigint, OUT dead_tuple_len bigint, OUT dead_tuple_percent float8, OUT approx_free_space bigint, OUT approx_free_percent float8) → record`

例如 `SELECT pgstattuple_approx('pg_catalog.pg_class'::regclass)`。

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/pgstattuple.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/pgstattuple)

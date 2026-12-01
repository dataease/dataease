# pg_visibility · 可见性映射

> 目标库启用了 pg_visibility，需要可见性映射时读。

需要在本数据库启用 pg_visibility 1.2，并可解析扩展所在模式。检查表页的 all-visible/all-frozen 位和不一致记录。需要相应监控权限。

例如 `SELECT * FROM pg_visibility_map_summary('pg_catalog.pg_class')`。结果为返回可见与冻结的页计数。

## pg_check_frozen

验证冻结/可见位的一致性，或按页、关系读取可见性映射及汇总。

- `pg_check_frozen(regclass, OUT t_ctid tid) → SETOF tid`

例如 `SELECT pg_check_frozen('pg_catalog.pg_class'::regclass) LIMIT 1`。

## pg_check_visible

验证冻结/可见位的一致性，或按页、关系读取可见性映射及汇总。

- `pg_check_visible(regclass, OUT t_ctid tid) → SETOF tid`

例如 `SELECT pg_check_visible('pg_catalog.pg_class'::regclass) LIMIT 1`。

## pg_visibility

验证冻结/可见位的一致性，或按页、关系读取可见性映射及汇总。

- `pg_visibility(regclass, blkno bigint, OUT all_visible boolean, OUT all_frozen boolean, OUT pd_all_visible boolean) → record`
- `pg_visibility(regclass, OUT blkno bigint, OUT all_visible boolean, OUT all_frozen boolean, OUT pd_all_visible boolean) → SETOF record`

例如 `SELECT pg_visibility('pg_catalog.pg_class'::regclass,2::bigint)`。

## pg_visibility_map

验证冻结/可见位的一致性，或按页、关系读取可见性映射及汇总。

- `pg_visibility_map(regclass, blkno bigint, OUT all_visible boolean, OUT all_frozen boolean) → record`
- `pg_visibility_map(regclass, OUT blkno bigint, OUT all_visible boolean, OUT all_frozen boolean) → SETOF record`

例如 `SELECT pg_visibility_map('pg_catalog.pg_class'::regclass,2::bigint)`。

## pg_visibility_map_summary

验证冻结/可见位的一致性，或按页、关系读取可见性映射及汇总。

- `pg_visibility_map_summary(regclass, OUT all_visible bigint, OUT all_frozen bigint) → record`

例如 `SELECT pg_visibility_map_summary('pg_catalog.pg_class'::regclass)`。

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/pgvisibility.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/pg_visibility)

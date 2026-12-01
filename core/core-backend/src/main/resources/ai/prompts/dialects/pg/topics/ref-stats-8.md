# 统计视图与诊断 · pg_stat_get_xact_tuples_hot_updated 至 pg_timezone_names

> 核对统计计数、后端会话或系统视图的数据来源时读。

统计读数受统计快照、进程类型、权限和统计重置时间影响。函数名中的 db、xact、backend 分别指库、当前事务、后端。优先选择对应系统视图的公开列。

## pg_stat_get_xact_tuples_hot_updated

读取事务元组 hot 更新。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_xact_tuples_hot_updated(oid) → bigint`

例如 `SELECT pg_stat_get_xact_tuples_hot_updated('pg_catalog.pg_class'::regclass::oid)`。

## pg_stat_get_xact_tuples_inserted

读取事务元组插入。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_xact_tuples_inserted(oid) → bigint`

例如 `SELECT pg_stat_get_xact_tuples_inserted('pg_catalog.pg_class'::regclass::oid)`。

## pg_stat_get_xact_tuples_newpage_updated

读取事务元组 newpage 更新。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_xact_tuples_newpage_updated(oid) → bigint`

例如 `SELECT pg_stat_get_xact_tuples_newpage_updated('pg_catalog.pg_class'::regclass::oid)`。

## pg_stat_get_xact_tuples_returned

读取事务元组返回。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_xact_tuples_returned(oid) → bigint`

例如 `SELECT pg_stat_get_xact_tuples_returned('pg_catalog.pg_class'::regclass::oid)`。

## pg_stat_get_xact_tuples_updated

读取事务元组更新。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_xact_tuples_updated(oid) → bigint`

例如 `SELECT pg_stat_get_xact_tuples_updated('pg_catalog.pg_class'::regclass::oid)`。

## pg_stat_have_stats

返回 stat have stats 的服务器目录信息。结果列见签名，依赖可见性、连接与服务器配置。

目录重载（参数 → 返回）

- `pg_stat_have_stats(text, oid, oid) → boolean`

例如 `SELECT pg_stat_have_stats('relation',oid,'pg_class'::regclass) FROM pg_database WHERE datname=current_database()`。

## pg_timezone_abbrevs

返回 timezone abbrevs 的服务器目录信息。结果列见签名，依赖可见性、连接与服务器配置。

目录重载（参数 → 返回）

- `pg_timezone_abbrevs(OUT abbrev text, OUT utc_offset interval, OUT is_dst boolean) → SETOF record`

例如 `SELECT pg_timezone_abbrevs() LIMIT 1`。

## pg_timezone_names

返回 timezone names 的服务器目录信息。结果列见签名，依赖可见性、连接与服务器配置。

目录重载（参数 → 返回）

- `pg_timezone_names(OUT name text, OUT abbrev text, OUT utc_offset interval, OUT is_dst boolean) → SETOF record`

例如 `SELECT pg_timezone_names() LIMIT 1`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/monitoring-stats.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

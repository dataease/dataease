# pg_buffercache · 共享缓冲区观测

> 目标库启用了 pg_buffercache，需要共享缓冲区观测时读。

需要在本数据库启用 pg_buffercache 1.5，并可解析扩展所在模式。查询时各缓冲槽状态可变化。需要监控权限。驱逐缓存属于状态变更。

例如 `SELECT * FROM pg_buffercache_summary()`。结果为返回当前缓存摘要。

## pg_buffercache_pages

直接调用返回匿名 record，必须提供与版本匹配的列定义。

- `pg_buffercache_pages() → SETOF record`

例如 `SELECT bufferid FROM pg_buffercache_pages() AS p(bufferid int,relfilenode oid,reltablespace oid,reldatabase oid,relforknumber smallint,relblocknumber bigint,isdirty boolean,usagecount smallint,pinning_backends int) ORDER BY bufferid LIMIT 1`，得到 `1`。视图 pg_buffercache 已声明这些列，日常查询可直接读取。

## pg_buffercache_summary

分别返回各缓冲槽、汇总或按使用次数分布的统计行。

- `pg_buffercache_summary(OUT buffers_used integer, OUT buffers_unused integer, OUT buffers_dirty integer, OUT buffers_pinned integer, OUT usagecount_avg float8) → record`

例如 `SELECT pg_buffercache_summary()`。返回已用、未用、脏、固定的缓冲槽数和平均使用计数。

## pg_buffercache_usage_counts

分别返回各缓冲槽、汇总或按使用次数分布的统计行。

- `pg_buffercache_usage_counts(OUT usage_count integer, OUT buffers integer, OUT dirty integer, OUT pinned integer) → SETOF record`

例如 `SELECT pg_buffercache_usage_counts() LIMIT 1`。返回一组使用计数及其对应的缓冲槽数、脏槽数和固定槽数。

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/pgbuffercache.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/pg_buffercache)

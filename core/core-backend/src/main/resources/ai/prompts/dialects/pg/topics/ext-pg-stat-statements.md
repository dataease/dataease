# pg_stat_statements · 语句调用与耗时统计

> 目标库启用了 pg_stat_statements，需要语句调用与耗时统计时读。

需要在本数据库启用 pg_stat_statements 1.11，并可解析扩展所在模式。除数据库中安装扩展外还需 shared_preload_libraries 和有效查询 ID 计算配置。其他用户的查询内容受监控角色限制。

例如 `SELECT * FROM pg_stat_statements_info`。结果为模组统计重置时间等汇总信息。

## pg_stat_statements

读取聚合的 SQL 调用与耗时统计，或统计模块自身状态。

- `pg_stat_statements(showtext boolean, OUT userid oid, OUT dbid oid, OUT toplevel boolean, OUT queryid bigint, OUT query text, OUT plans bigint, OUT total_plan_time float8, OUT min_plan_time float8, OUT max_plan_time float8, OUT mean_plan_time float8, OUT stddev_plan_time float8, OUT calls bigint, OUT total_exec_time float8, OUT min_exec_time float8, OUT max_exec_time float8, OUT mean_exec_time float8, OUT stddev_exec_time float8, OUT rows bigint, OUT shared_blks_hit bigint, OUT shared_blks_read bigint, OUT shared_blks_dirtied bigint, OUT shared_blks_written bigint, OUT local_blks_hit bigint, OUT local_blks_read bigint, OUT local_blks_dirtied bigint, OUT local_blks_written bigint, OUT temp_blks_read bigint, OUT temp_blks_written bigint, OUT shared_blk_read_time float8, OUT shared_blk_write_time float8, OUT local_blk_read_time float8, OUT local_blk_write_time float8, OUT temp_blk_read_time float8, OUT temp_blk_write_time float8, OUT wal_records bigint, OUT wal_fpi bigint, OUT wal_bytes numeric, OUT jit_functions bigint, OUT jit_generation_time float8, OUT jit_inlining_count bigint, OUT jit_inlining_time float8, OUT jit_optimization_count bigint, OUT jit_optimization_time float8, OUT jit_emission_count bigint, OUT jit_emission_time float8, OUT jit_deform_count bigint, OUT jit_deform_time float8, OUT stats_since timestamptz, OUT minmax_stats_since timestamptz) → SETOF record`

例如 `SELECT calls,query IS NULL FROM pg_stat_statements(false) ORDER BY calls DESC LIMIT 1`。已收集记录时返回调用次数和 true。true 形式按权限返回查询文本。

## pg_stat_statements_info

读取聚合的 SQL 调用与耗时统计，或统计模块自身状态。

- `pg_stat_statements_info(OUT dealloc bigint, OUT stats_reset timestamptz) → record`

例如 `SELECT pg_stat_statements_info()`。返回统计项被淘汰的次数和最近重置时间。

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/pgstatstatements.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/pg_stat_statements)

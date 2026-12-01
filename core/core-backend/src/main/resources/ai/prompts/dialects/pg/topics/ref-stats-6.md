# 统计视图与诊断 · pg_stat_get_io 至 pg_stat_get_tuples_deleted

> 核对统计计数、后端会话或系统视图的数据来源时读。

统计读数受统计快照、进程类型、权限和统计重置时间影响。函数名中的 db、xact、backend 分别指库、当前事务、后端。优先选择对应系统视图的公开列。

## pg_stat_get_io

读取I/O。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_io(OUT backend_type text, OUT object text, OUT context text, OUT reads bigint, OUT read_time float8, OUT writes bigint, OUT write_time float8, OUT writebacks bigint, OUT writeback_time float8, OUT extends bigint, OUT extend_time float8, OUT op_bytes bigint, OUT hits bigint, OUT evictions bigint, OUT reuses bigint, OUT fsyncs bigint, OUT fsync_time float8, OUT stats_reset timestamptz) → SETOF record`

例如 `SELECT pg_stat_get_io() LIMIT 1`。

## pg_stat_get_last_analyze_time

读取最近分析时间。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_last_analyze_time(oid) → timestamptz`

例如 `SELECT pg_stat_get_last_analyze_time('pg_class'::regclass)`。以关系 OID 查询，时间可为 NULL。

## pg_stat_get_last_autoanalyze_time

读取最近自动分析时间。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_last_autoanalyze_time(oid) → timestamptz`

例如 `SELECT pg_stat_get_last_autoanalyze_time('pg_class'::regclass)`。以关系 OID 查询，时间可为 NULL。

## pg_stat_get_last_autovacuum_time

读取最近自动清理时间。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_last_autovacuum_time(oid) → timestamptz`

例如 `SELECT pg_stat_get_last_autovacuum_time('pg_class'::regclass)`。以关系 OID 查询，时间可为 NULL。

## pg_stat_get_last_vacuum_time

读取最近清理时间。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_last_vacuum_time(oid) → timestamptz`

例如 `SELECT pg_stat_get_last_vacuum_time('pg_class'::regclass)`。以关系 OID 查询，时间可为 NULL。

## pg_stat_get_lastscan

读取lastscan。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_lastscan(oid) → timestamptz`

例如 `SELECT pg_stat_get_lastscan('pg_catalog.pg_class'::regclass::oid)`。

## pg_stat_get_live_tuples

读取有效元组。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_live_tuples(oid) → bigint`

例如 `SELECT pg_stat_get_live_tuples('pg_catalog.pg_class'::regclass::oid)`。

## pg_stat_get_mod_since_analyze

读取mod  since 分析。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_mod_since_analyze(oid) → bigint`

例如 `SELECT pg_stat_get_mod_since_analyze('pg_catalog.pg_class'::regclass::oid)`。

## pg_stat_get_numscans

读取扫描次数。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_numscans(oid) → bigint`

例如 `SELECT pg_stat_get_numscans('pg_catalog.pg_class'::regclass::oid)`。

## pg_stat_get_progress_info

读取进度 info。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_progress_info(cmdtype text, OUT pid integer, OUT datid oid, OUT relid oid, OUT param1 bigint, OUT param2 bigint, OUT param3 bigint, OUT param4 bigint, OUT param5 bigint, OUT param6 bigint, OUT param7 bigint, OUT param8 bigint, OUT param9 bigint, OUT param10 bigint, OUT param11 bigint, OUT param12 bigint, OUT param13 bigint, OUT param14 bigint, OUT param15 bigint, OUT param16 bigint, OUT param17 bigint, OUT param18 bigint, OUT param19 bigint, OUT param20 bigint) → SETOF record`

例如 `SELECT * FROM pg_stat_get_progress_info('VACUUM') LIMIT 1`。

## pg_stat_get_recovery_prefetch

读取恢复 prefetch。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_recovery_prefetch(OUT stats_reset timestamptz, OUT prefetch bigint, OUT hit bigint, OUT skip_init bigint, OUT skip_new bigint, OUT skip_fpw bigint, OUT skip_rep bigint, OUT wal_distance integer, OUT block_distance integer, OUT io_depth integer) → SETOF record`

例如 `SELECT pg_stat_get_recovery_prefetch() LIMIT 1`。

## pg_stat_get_replication_slot

读取复制槽。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_replication_slot(slot_name text, OUT slot_name text, OUT spill_txns bigint, OUT spill_count bigint, OUT spill_bytes bigint, OUT stream_txns bigint, OUT stream_count bigint, OUT stream_bytes bigint, OUT total_txns bigint, OUT total_bytes bigint, OUT stats_reset timestamptz) → record`

例如 `SELECT pg_stat_get_replication_slot(slot_name) FROM pg_replication_slots`。

## pg_stat_get_slru

读取slru。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_slru(OUT name text, OUT blks_zeroed bigint, OUT blks_hit bigint, OUT blks_read bigint, OUT blks_written bigint, OUT blks_exists bigint, OUT flushes bigint, OUT truncates bigint, OUT stats_reset timestamptz) → SETOF record`

例如 `SELECT pg_stat_get_slru() LIMIT 1`。

## pg_stat_get_snapshot_timestamp

读取快照 timestamp。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_snapshot_timestamp() → timestamptz`

例如 `SELECT pg_stat_get_snapshot_timestamp()`。

## pg_stat_get_subscription

读取订阅。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_subscription(subid oid, OUT subid oid, OUT relid oid, OUT pid integer, OUT leader_pid integer, OUT received_lsn pg_lsn, OUT last_msg_send_time timestamptz, OUT last_msg_receipt_time timestamptz, OUT latest_end_lsn pg_lsn, OUT latest_end_time timestamptz, OUT worker_type text) → SETOF record`

例如 `SELECT pg_stat_get_subscription(oid) FROM pg_subscription`。需存在订阅并具备查看其统计的权限。

## pg_stat_get_subscription_stats

读取订阅统计。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_subscription_stats(subid oid, OUT subid oid, OUT apply_error_count bigint, OUT sync_error_count bigint, OUT stats_reset timestamptz) → record`

例如 `SELECT pg_stat_get_subscription_stats(oid) FROM pg_subscription`。需存在订阅并具备查看其统计的权限。

## pg_stat_get_tuples_deleted

读取元组删除。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_tuples_deleted(oid) → bigint`

例如 `SELECT pg_stat_get_tuples_deleted('pg_catalog.pg_class'::regclass::oid)`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/monitoring-stats.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

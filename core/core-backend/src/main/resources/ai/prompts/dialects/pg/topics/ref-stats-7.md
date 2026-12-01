# 统计视图与诊断 · pg_stat_get_tuples_fetched 至 pg_stat_get_xact_tuples_fetched

> 核对统计计数、后端会话或系统视图的数据来源时读。

统计读数受统计快照、进程类型、权限和统计重置时间影响。函数名中的 db、xact、backend 分别指库、当前事务、后端。优先选择对应系统视图的公开列。

## pg_stat_get_tuples_fetched

读取元组读取。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_tuples_fetched(oid) → bigint`

例如 `SELECT pg_stat_get_tuples_fetched('pg_catalog.pg_class'::regclass::oid)`。

## pg_stat_get_tuples_hot_updated

读取元组 hot 更新。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_tuples_hot_updated(oid) → bigint`

例如 `SELECT pg_stat_get_tuples_hot_updated('pg_catalog.pg_class'::regclass::oid)`。

## pg_stat_get_tuples_inserted

读取元组插入。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_tuples_inserted(oid) → bigint`

例如 `SELECT pg_stat_get_tuples_inserted('pg_catalog.pg_class'::regclass::oid)`。

## pg_stat_get_tuples_newpage_updated

读取元组 newpage 更新。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_tuples_newpage_updated(oid) → bigint`

例如 `SELECT pg_stat_get_tuples_newpage_updated('pg_catalog.pg_class'::regclass::oid)`。

## pg_stat_get_tuples_returned

读取元组返回。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_tuples_returned(oid) → bigint`

例如 `SELECT pg_stat_get_tuples_returned('pg_catalog.pg_class'::regclass::oid)`。

## pg_stat_get_tuples_updated

读取元组更新。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_tuples_updated(oid) → bigint`

例如 `SELECT pg_stat_get_tuples_updated('pg_catalog.pg_class'::regclass::oid)`。

## pg_stat_get_vacuum_count

读取清理次数。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_vacuum_count(oid) → bigint`

例如 `SELECT pg_stat_get_vacuum_count('pg_catalog.pg_class'::regclass::oid)`。

## pg_stat_get_wal

读取wal。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_wal(OUT wal_records bigint, OUT wal_fpi bigint, OUT wal_bytes numeric, OUT wal_buffers_full bigint, OUT wal_write bigint, OUT wal_sync bigint, OUT wal_write_time float8, OUT wal_sync_time float8, OUT stats_reset timestamptz) → record`

例如 `SELECT pg_stat_get_wal()`。

## pg_stat_get_wal_receiver

读取wal  receiver。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_wal_receiver(OUT pid integer, OUT status text, OUT receive_start_lsn pg_lsn, OUT receive_start_tli integer, OUT written_lsn pg_lsn, OUT flushed_lsn pg_lsn, OUT received_tli integer, OUT last_msg_send_time timestamptz, OUT last_msg_receipt_time timestamptz, OUT latest_end_lsn pg_lsn, OUT latest_end_time timestamptz, OUT slot_name text, OUT sender_host text, OUT sender_port integer, OUT conninfo text) → record`

例如 `SELECT pg_stat_get_wal_receiver()`。

## pg_stat_get_wal_senders

读取wal  senders。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_wal_senders(OUT pid integer, OUT state text, OUT sent_lsn pg_lsn, OUT write_lsn pg_lsn, OUT flush_lsn pg_lsn, OUT replay_lsn pg_lsn, OUT write_lag interval, OUT flush_lag interval, OUT replay_lag interval, OUT sync_priority integer, OUT sync_state text, OUT reply_time timestamptz) → SETOF record`

例如 `SELECT pg_stat_get_wal_senders() LIMIT 1`。

## pg_stat_get_xact_blocks_fetched

读取事务块读取。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_xact_blocks_fetched(oid) → bigint`

例如 `SELECT pg_stat_get_xact_blocks_fetched('pg_catalog.pg_class'::regclass::oid)`。

## pg_stat_get_xact_blocks_hit

读取事务块命中。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_xact_blocks_hit(oid) → bigint`

例如 `SELECT pg_stat_get_xact_blocks_hit('pg_catalog.pg_class'::regclass::oid)`。

## pg_stat_get_xact_function_calls

读取事务函数调用次数。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_xact_function_calls(oid) → bigint`

例如 `SELECT pg_stat_get_xact_function_calls(funcid) FROM pg_stat_user_functions LIMIT 1`。需开启相应函数统计。

## pg_stat_get_xact_function_self_time

读取事务函数本体时间。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_xact_function_self_time(oid) → float8`

例如 `SELECT pg_stat_get_xact_function_self_time(funcid) FROM pg_stat_user_functions LIMIT 1`。需开启相应函数统计。

## pg_stat_get_xact_function_total_time

读取事务函数总计时间。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_xact_function_total_time(oid) → float8`

例如 `SELECT pg_stat_get_xact_function_total_time(funcid) FROM pg_stat_user_functions LIMIT 1`。需开启相应函数统计。

## pg_stat_get_xact_numscans

读取事务扫描次数。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_xact_numscans(oid) → bigint`

例如 `SELECT pg_stat_get_xact_numscans('pg_catalog.pg_class'::regclass::oid)`。

## pg_stat_get_xact_tuples_deleted

读取事务元组删除。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_xact_tuples_deleted(oid) → bigint`

例如 `SELECT pg_stat_get_xact_tuples_deleted('pg_catalog.pg_class'::regclass::oid)`。

## pg_stat_get_xact_tuples_fetched

读取事务元组读取。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_xact_tuples_fetched(oid) → bigint`

例如 `SELECT pg_stat_get_xact_tuples_fetched('pg_catalog.pg_class'::regclass::oid)`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/monitoring-stats.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

# 统计视图与诊断 · pg_stat_get_checkpointer_write_time 至 pg_stat_get_db_session_time

> 核对统计计数、后端会话或系统视图的数据来源时读。

统计读数受统计快照、进程类型、权限和统计重置时间影响。函数名中的 db、xact、backend 分别指库、当前事务、后端。优先选择对应系统视图的公开列。

## pg_stat_get_checkpointer_write_time

读取checkpointer 写入时间。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_checkpointer_write_time() → float8`

例如 `SELECT pg_stat_get_checkpointer_write_time()`。

## pg_stat_get_db_active_time

读取数据库活跃时间。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_db_active_time(oid) → float8`

例如 `SELECT pg_stat_get_db_active_time(oid) FROM pg_database WHERE datname=current_database()`。

## pg_stat_get_db_blk_read_time

读取数据库块读取时间。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_db_blk_read_time(oid) → float8`

例如 `SELECT pg_stat_get_db_blk_read_time(oid) FROM pg_database WHERE datname=current_database()`。

## pg_stat_get_db_blk_write_time

读取数据库块写入时间。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_db_blk_write_time(oid) → float8`

例如 `SELECT pg_stat_get_db_blk_write_time(oid) FROM pg_database WHERE datname=current_database()`。

## pg_stat_get_db_blocks_fetched

读取数据库块读取。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_db_blocks_fetched(oid) → bigint`

例如 `SELECT pg_stat_get_db_blocks_fetched(oid) FROM pg_database WHERE datname=current_database()`。

## pg_stat_get_db_blocks_hit

读取数据库块命中。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_db_blocks_hit(oid) → bigint`

例如 `SELECT pg_stat_get_db_blocks_hit(oid) FROM pg_database WHERE datname=current_database()`。

## pg_stat_get_db_checksum_failures

读取数据库 checksum  failures。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_db_checksum_failures(oid) → bigint`

例如 `SELECT pg_stat_get_db_checksum_failures(oid) FROM pg_database WHERE datname=current_database()`。

## pg_stat_get_db_checksum_last_failure

读取数据库 checksum 最近 failure。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_db_checksum_last_failure(oid) → timestamptz`

例如 `SELECT pg_stat_get_db_checksum_last_failure(oid) FROM pg_database WHERE datname=current_database()`。

## pg_stat_get_db_conflict_all

读取数据库冲突 all。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_db_conflict_all(oid) → bigint`

例如 `SELECT pg_stat_get_db_conflict_all(oid) FROM pg_database WHERE datname=current_database()`。

## pg_stat_get_db_conflict_bufferpin

读取数据库冲突 bufferpin。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_db_conflict_bufferpin(oid) → bigint`

例如 `SELECT pg_stat_get_db_conflict_bufferpin(oid) FROM pg_database WHERE datname=current_database()`。

## pg_stat_get_db_conflict_lock

读取数据库冲突 lock。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_db_conflict_lock(oid) → bigint`

例如 `SELECT pg_stat_get_db_conflict_lock(oid) FROM pg_database WHERE datname=current_database()`。

## pg_stat_get_db_conflict_logicalslot

读取数据库冲突 logicalslot。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_db_conflict_logicalslot(oid) → bigint`

例如 `SELECT pg_stat_get_db_conflict_logicalslot(oid) FROM pg_database WHERE datname=current_database()`。

## pg_stat_get_db_conflict_snapshot

读取数据库冲突快照。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_db_conflict_snapshot(oid) → bigint`

例如 `SELECT pg_stat_get_db_conflict_snapshot(oid) FROM pg_database WHERE datname=current_database()`。

## pg_stat_get_db_conflict_startup_deadlock

读取数据库冲突 startup  deadlock。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_db_conflict_startup_deadlock(oid) → bigint`

例如 `SELECT pg_stat_get_db_conflict_startup_deadlock(oid) FROM pg_database WHERE datname=current_database()`。

## pg_stat_get_db_conflict_tablespace

读取数据库冲突 tablespace。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_db_conflict_tablespace(oid) → bigint`

例如 `SELECT pg_stat_get_db_conflict_tablespace(oid) FROM pg_database WHERE datname=current_database()`。

## pg_stat_get_db_deadlocks

读取数据库死锁。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_db_deadlocks(oid) → bigint`

例如 `SELECT pg_stat_get_db_deadlocks(oid) FROM pg_database WHERE datname=current_database()`。

## pg_stat_get_db_idle_in_transaction_time

读取数据库 idle  in  transaction 时间。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_db_idle_in_transaction_time(oid) → float8`

例如 `SELECT pg_stat_get_db_idle_in_transaction_time(oid) FROM pg_database WHERE datname=current_database()`。

## pg_stat_get_db_numbackends

读取数据库后端数。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_db_numbackends(oid) → integer`

例如 `SELECT pg_stat_get_db_numbackends(oid) FROM pg_database WHERE datname=current_database()`。

## pg_stat_get_db_session_time

读取数据库 session 时间。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_db_session_time(oid) → float8`

例如 `SELECT pg_stat_get_db_session_time(oid) FROM pg_database WHERE datname=current_database()`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/monitoring-stats.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

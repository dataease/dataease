# 统计视图与诊断 · pg_stat_get_backend_start 至 pg_stat_get_checkpointer_sync_time

> 核对统计计数、后端会话或系统视图的数据来源时读。

统计读数受统计快照、进程类型、权限和统计重置时间影响。函数名中的 db、xact、backend 分别指库、当前事务、后端。优先选择对应系统视图的公开列。

## pg_stat_get_backend_start

读取后端开始。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_backend_start(integer) → timestamptz`

例如 `SELECT pg_stat_get_backend_start(s) FROM pg_stat_get_backend_idset() AS t(s) LIMIT 1`。

## pg_stat_get_backend_subxact

读取后端 subxact。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_backend_subxact(bid integer, OUT subxact_count integer, OUT subxact_overflowed boolean) → record`

例如 `SELECT pg_stat_get_backend_subxact(s) FROM pg_stat_get_backend_idset() AS t(s) LIMIT 1`。

## pg_stat_get_backend_userid

读取后端用户 ID。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_backend_userid(integer) → oid`

例如 `SELECT pg_stat_get_backend_userid(s) FROM pg_stat_get_backend_idset() AS t(s) LIMIT 1`。

## pg_stat_get_backend_wait_event

读取后端等待事件。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_backend_wait_event(integer) → text`

例如 `SELECT pg_stat_get_backend_wait_event(id) FROM pg_stat_get_backend_idset() AS x(id) LIMIT 1`。权限或当前会话状态可使结果为空。

## pg_stat_get_backend_wait_event_type

读取后端等待事件类型。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_backend_wait_event_type(integer) → text`

例如 `SELECT pg_stat_get_backend_wait_event_type(id) FROM pg_stat_get_backend_idset() AS x(id) LIMIT 1`。权限或当前会话状态可使结果为空。

## pg_stat_get_backend_xact_start

读取后端事务开始。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_backend_xact_start(integer) → timestamptz`

例如 `SELECT pg_stat_get_backend_xact_start(s) FROM pg_stat_get_backend_idset() AS t(s) LIMIT 1`。

## pg_stat_get_bgwriter_buf_written_clean

读取bgwriter 缓冲区 written  clean。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_bgwriter_buf_written_clean() → bigint`

例如 `SELECT pg_stat_get_bgwriter_buf_written_clean()`。

## pg_stat_get_bgwriter_maxwritten_clean

读取bgwriter  maxwritten  clean。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_bgwriter_maxwritten_clean() → bigint`

例如 `SELECT pg_stat_get_bgwriter_maxwritten_clean()`。

## pg_stat_get_bgwriter_stat_reset_time

读取bgwriter 统计重置时间。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_bgwriter_stat_reset_time() → timestamptz`

例如 `SELECT pg_stat_get_bgwriter_stat_reset_time()`。

## pg_stat_get_blocks_fetched

读取块读取。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_blocks_fetched(oid) → bigint`

例如 `SELECT pg_stat_get_blocks_fetched('pg_catalog.pg_class'::regclass::oid)`。

## pg_stat_get_blocks_hit

读取块命中。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_blocks_hit(oid) → bigint`

例如 `SELECT pg_stat_get_blocks_hit('pg_catalog.pg_class'::regclass::oid)`。

## pg_stat_get_buf_alloc

读取缓冲区分配。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_buf_alloc() → bigint`

例如 `SELECT pg_stat_get_buf_alloc()`。

## pg_stat_get_checkpointer_buffers_written

读取checkpointer  buffers  written。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_checkpointer_buffers_written() → bigint`

例如 `SELECT pg_stat_get_checkpointer_buffers_written()`。

## pg_stat_get_checkpointer_num_requested

读取checkpointer  num  requested。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_checkpointer_num_requested() → bigint`

例如 `SELECT pg_stat_get_checkpointer_num_requested()`。

## pg_stat_get_checkpointer_num_timed

读取checkpointer  num  timed。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_checkpointer_num_timed() → bigint`

例如 `SELECT pg_stat_get_checkpointer_num_timed()`。

## pg_stat_get_checkpointer_restartpoints_performed

读取checkpointer  restartpoints  performed。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_checkpointer_restartpoints_performed() → bigint`

例如 `SELECT pg_stat_get_checkpointer_restartpoints_performed()`。

## pg_stat_get_checkpointer_restartpoints_requested

读取checkpointer  restartpoints  requested。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_checkpointer_restartpoints_requested() → bigint`

例如 `SELECT pg_stat_get_checkpointer_restartpoints_requested()`。

## pg_stat_get_checkpointer_restartpoints_timed

读取checkpointer  restartpoints  timed。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_checkpointer_restartpoints_timed() → bigint`

例如 `SELECT pg_stat_get_checkpointer_restartpoints_timed()`。

## pg_stat_get_checkpointer_stat_reset_time

读取checkpointer 统计重置时间。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_checkpointer_stat_reset_time() → timestamptz`

例如 `SELECT pg_stat_get_checkpointer_stat_reset_time()`。

## pg_stat_get_checkpointer_sync_time

读取checkpointer  sync 时间。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_checkpointer_sync_time() → float8`

例如 `SELECT pg_stat_get_checkpointer_sync_time()`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/monitoring-stats.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

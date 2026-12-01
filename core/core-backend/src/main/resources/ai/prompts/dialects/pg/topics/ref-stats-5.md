# 统计视图与诊断 · pg_stat_get_db_sessions 至 pg_stat_get_ins_since_vacuum

> 核对统计计数、后端会话或系统视图的数据来源时读。

统计读数受统计快照、进程类型、权限和统计重置时间影响。函数名中的 db、xact、backend 分别指库、当前事务、后端。优先选择对应系统视图的公开列。

## pg_stat_get_db_sessions

读取数据库 sessions。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_db_sessions(oid) → bigint`

例如 `SELECT pg_stat_get_db_sessions(oid) FROM pg_database WHERE datname=current_database()`。

## pg_stat_get_db_sessions_abandoned

读取数据库 sessions  abandoned。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_db_sessions_abandoned(oid) → bigint`

例如 `SELECT pg_stat_get_db_sessions_abandoned(oid) FROM pg_database WHERE datname=current_database()`。

## pg_stat_get_db_sessions_fatal

读取数据库 sessions  fatal。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_db_sessions_fatal(oid) → bigint`

例如 `SELECT pg_stat_get_db_sessions_fatal(oid) FROM pg_database WHERE datname=current_database()`。

## pg_stat_get_db_sessions_killed

读取数据库 sessions  killed。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_db_sessions_killed(oid) → bigint`

例如 `SELECT pg_stat_get_db_sessions_killed(oid) FROM pg_database WHERE datname=current_database()`。

## pg_stat_get_db_stat_reset_time

读取数据库统计重置时间。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_db_stat_reset_time(oid) → timestamptz`

例如 `SELECT pg_stat_get_db_stat_reset_time(oid) FROM pg_database WHERE datname=current_database()`。

## pg_stat_get_db_temp_bytes

读取数据库临时字节数。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_db_temp_bytes(oid) → bigint`

例如 `SELECT pg_stat_get_db_temp_bytes(oid) FROM pg_database WHERE datname=current_database()`。

## pg_stat_get_db_temp_files

读取数据库临时文件数。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_db_temp_files(oid) → bigint`

例如 `SELECT pg_stat_get_db_temp_files(oid) FROM pg_database WHERE datname=current_database()`。

## pg_stat_get_db_tuples_deleted

读取数据库元组删除。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_db_tuples_deleted(oid) → bigint`

例如 `SELECT pg_stat_get_db_tuples_deleted(oid) FROM pg_database WHERE datname=current_database()`。

## pg_stat_get_db_tuples_fetched

读取数据库元组读取。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_db_tuples_fetched(oid) → bigint`

例如 `SELECT pg_stat_get_db_tuples_fetched(oid) FROM pg_database WHERE datname=current_database()`。

## pg_stat_get_db_tuples_inserted

读取数据库元组插入。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_db_tuples_inserted(oid) → bigint`

例如 `SELECT pg_stat_get_db_tuples_inserted(oid) FROM pg_database WHERE datname=current_database()`。

## pg_stat_get_db_tuples_returned

读取数据库元组返回。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_db_tuples_returned(oid) → bigint`

例如 `SELECT pg_stat_get_db_tuples_returned(oid) FROM pg_database WHERE datname=current_database()`。

## pg_stat_get_db_tuples_updated

读取数据库元组更新。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_db_tuples_updated(oid) → bigint`

例如 `SELECT pg_stat_get_db_tuples_updated(oid) FROM pg_database WHERE datname=current_database()`。

## pg_stat_get_db_xact_commit

读取数据库事务提交。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_db_xact_commit(oid) → bigint`

例如 `SELECT pg_stat_get_db_xact_commit(oid) FROM pg_database WHERE datname=current_database()`。

## pg_stat_get_db_xact_rollback

读取数据库事务回滚。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_db_xact_rollback(oid) → bigint`

例如 `SELECT pg_stat_get_db_xact_rollback(oid) FROM pg_database WHERE datname=current_database()`。

## pg_stat_get_dead_tuples

读取失效元组。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_dead_tuples(oid) → bigint`

例如 `SELECT pg_stat_get_dead_tuples('pg_catalog.pg_class'::regclass::oid)`。

## pg_stat_get_function_calls

读取函数调用次数。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_function_calls(oid) → bigint`

例如 `SELECT pg_stat_get_function_calls(funcid) FROM pg_stat_user_functions LIMIT 1`。需开启相应函数统计。

## pg_stat_get_function_self_time

读取函数本体时间。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_function_self_time(oid) → float8`

例如 `SELECT pg_stat_get_function_self_time(funcid) FROM pg_stat_user_functions LIMIT 1`。需开启相应函数统计。

## pg_stat_get_function_total_time

读取函数总计时间。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_function_total_time(oid) → float8`

例如 `SELECT pg_stat_get_function_total_time(funcid) FROM pg_stat_user_functions LIMIT 1`。需开启相应函数统计。

## pg_stat_get_ins_since_vacuum

读取ins  since 清理。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_ins_since_vacuum(oid) → bigint`

例如 `SELECT pg_stat_get_ins_since_vacuum('pg_catalog.pg_class'::regclass::oid)`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/monitoring-stats.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

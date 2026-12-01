# GaussDB 数据库统计量（DBE_PERF.get_summary_statio_all_tables 至 pg_stat_get_live_tuples）

> 按用户权限查数据库、表、索引上的计数和 I/O 统计时读。

需核对实例功能和当前用户权限。

### DBE_PERF.get_summary_statio_all_tables

- `DBE_PERF.get_summary_statio_all_tables()` → record。

### DBE_PERF.get_summary_statio_sys_indexes

- `DBE_PERF.get_summary_statio_sys_indexes()` → record。

### DBE_PERF.get_summary_statio_sys_tables

- `DBE_PERF.get_summary_statio_sys_tables()` → record。

### DBE_PERF.get_summary_statio_user_indexes

- `DBE_PERF.get_summary_statio_user_indexes()` → record。

### DBE_PERF.get_summary_statio_user_tables

- `DBE_PERF.get_summary_statio_user_tables()` → record。

### DBE_PERF.get_summary_transactions_prepared_xacts

- `DBE_PERF.get_summary_transactions_prepared_xacts()` → record。

### DBE_PERF.get_summary_transactions_running_xacts

- `DBE_PERF.get_summary_transactions_running_xacts()` → record。

### DBE_PERF.get_summary_user_login

- `DBE_PERF.get_summary_user_login()` → record。

### DBE_PERF.get_summary_workload_sql_count

- `DBE_PERF.get_summary_workload_sql_count()` → record。

### DBE_PERF.get_summary_workload_sql_elapse_time

- `DBE_PERF.get_summary_workload_sql_elapse_time()` → record。

### gs_stat_get_db_conflict_all

- `gs_stat_get_db_conflict_all(oid)` → setof record。

### pg_stat_get_activity

- `pg_stat_get_activity(integer)` → setof record。

### pg_stat_get_activity_with_conninfo

- `pg_stat_get_activity_with_conninfo(integer)` → setof record。

### pg_stat_get_analyze_count

- `pg_stat_get_analyze_count(oid)` → bigint。

### pg_stat_get_autoanalyze_count

- `pg_stat_get_autoanalyze_count(oid)` → bigint。

### pg_stat_get_autovacuum_count

- `pg_stat_get_autovacuum_count(oid)` → bigint。

### pg_stat_get_backend_activity

- `pg_stat_get_backend_activity(integer)` → text。

### pg_stat_get_backend_activity_start

- `pg_stat_get_backend_activity_start(integer)` → timestampwithtimezone。

### pg_stat_get_backend_client_addr

- `pg_stat_get_backend_client_addr(integer)` → inet。

### pg_stat_get_backend_client_port

- `pg_stat_get_backend_client_port(integer)` → integer。

### pg_stat_get_backend_dbid

- `pg_stat_get_backend_dbid(integer)` → oid。

### pg_stat_get_backend_idset

- `pg_stat_get_backend_idset()` → setofinteger。

### pg_stat_get_backend_pid

- `pg_stat_get_backend_pid(integer)` → bigint。

### pg_stat_get_backend_start

- `pg_stat_get_backend_start(integer)` → timestampwithtimezone。

### pg_stat_get_backend_userid

- `pg_stat_get_backend_userid(integer)` → oid。

### pg_stat_get_backend_waiting

- `pg_stat_get_backend_waiting(integer)` → Boolean。

### pg_stat_get_backend_xact_start

- `pg_stat_get_backend_xact_start(integer)` → timestampwithtimezone。

### pg_stat_get_bgwriter_buf_written_checkpoints

- `pg_stat_get_bgwriter_buf_written_checkpoints()` → bigint。

### pg_stat_get_bgwriter_buf_written_clean

- `pg_stat_get_bgwriter_buf_written_clean()` → bigint。

### pg_stat_get_bgwriter_maxwritten_clean

- `pg_stat_get_bgwriter_maxwritten_clean()` → bigint。

### pg_stat_get_bgwriter_requested_checkpoints

- `pg_stat_get_bgwriter_requested_checkpoints()` → bigint。

### pg_stat_get_bgwriter_timed_checkpoints

- `pg_stat_get_bgwriter_timed_checkpoints()` → bigint。

### pg_stat_get_blocks_fetched

- `pg_stat_get_blocks_fetched(oid)` → bigint。

### pg_stat_get_blocks_hit

- `pg_stat_get_blocks_hit(oid)` → bigint。

### pg_stat_get_buf_alloc

- `pg_stat_get_buf_alloc()` → bigint。

### pg_stat_get_buf_written_backend

- `pg_stat_get_buf_written_backend()` → bigint。

### pg_stat_get_db_blk_read_time

- `pg_stat_get_db_blk_read_time(oid)` → double。

### pg_stat_get_db_blk_write_time

- `pg_stat_get_db_blk_write_time(oid)` → double。

### pg_stat_get_db_blocks_fetched

- `pg_stat_get_db_blocks_fetched(oid)` → bigint。

### pg_stat_get_db_blocks_hit

- `pg_stat_get_db_blocks_hit(oid)` → bigint。

### pg_stat_get_db_conflict_all

- `pg_stat_get_db_conflict_all(oid)` → bigint。

### pg_stat_get_db_conflict_bufferpin

- `pg_stat_get_db_conflict_bufferpin(oid)` → bigint。

### pg_stat_get_db_conflict_force_recycle

- `pg_stat_get_db_conflict_force_recycle(oid)` → bigint。

### pg_stat_get_db_conflict_lock

- `pg_stat_get_db_conflict_lock(oid)` → bigint。

### pg_stat_get_db_conflict_snapshot

- `pg_stat_get_db_conflict_snapshot(oid)` → bigint。

### pg_stat_get_db_conflict_standby_query_timeout

- `pg_stat_get_db_conflict_standby_query_timeout(oid)` → bigint。

### pg_stat_get_db_conflict_startup_deadlock

- `pg_stat_get_db_conflict_startup_deadlock(oid)` → bigint。

### pg_stat_get_db_conflict_tablespace

- `pg_stat_get_db_conflict_tablespace(oid)` → bigint。

### pg_stat_get_db_conflict_truncate

- `pg_stat_get_db_conflict_truncate(oid)` → bigint。

### pg_stat_get_db_deadlocks

- `pg_stat_get_db_deadlocks(oid)` → bigint。

### pg_stat_get_db_numbackends

- `pg_stat_get_db_numbackends(oid)` → integer。

### pg_stat_get_db_stat_reset_time

- `pg_stat_get_db_stat_reset_time(oid)` → timestamptz。

### pg_stat_get_db_temp_bytes

- `pg_stat_get_db_temp_bytes()` → bigint。

### pg_stat_get_db_temp_files

- `pg_stat_get_db_temp_files()` → bigint。

### pg_stat_get_db_tuples_deleted

- `pg_stat_get_db_tuples_deleted(oid)` → bigint。

### pg_stat_get_db_tuples_fetched

- `pg_stat_get_db_tuples_fetched(oid)` → bigint。

### pg_stat_get_db_tuples_inserted

- `pg_stat_get_db_tuples_inserted(oid)` → bigint。

### pg_stat_get_db_tuples_returned

- `pg_stat_get_db_tuples_returned(oid)` → bigint。

### pg_stat_get_db_tuples_updated

- `pg_stat_get_db_tuples_updated(oid)` → bigint。

### pg_stat_get_db_xact_commit

- `pg_stat_get_db_xact_commit(oid)` → bigint。

### pg_stat_get_db_xact_rollback

- `pg_stat_get_db_xact_rollback(oid)` → bigint。

### pg_stat_get_dead_tuples

- `pg_stat_get_dead_tuples(oid)` → bigint。

### pg_stat_get_file_stat

- `pg_stat_get_file_stat()` → record。

### pg_stat_get_function_calls

- `pg_stat_get_function_calls(oid)` → bigint。

### pg_stat_get_function_self_time

- `pg_stat_get_function_self_time(oid)` → bigint。

### pg_stat_get_function_total_time

- `pg_stat_get_function_total_time(oid)` → bigint。

### pg_stat_get_last_analyze_time

- `pg_stat_get_last_analyze_time(oid)` → timestamptz。

### pg_stat_get_last_autoanalyze_time

- `pg_stat_get_last_autoanalyze_time(oid)` → timestamptz。

### pg_stat_get_last_autovacuum_time

- `pg_stat_get_last_autovacuum_time(oid)` → timestamptz。

### pg_stat_get_last_data_changed_time

- `pg_stat_get_last_data_changed_time(oid)` → timestamptz。

### pg_stat_get_last_updated

- `pg_stat_get_last_updated(oid, text)` → timestamptz。

### pg_stat_get_last_vacuum_time

- `pg_stat_get_last_vacuum_time(oid)` → timestamptz。

### pg_stat_get_live_tuples

- `pg_stat_get_live_tuples(oid)` → bigint。

[华为云 GaussDB 集中式 V2.0-8.x · 统计信息函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2062.html)

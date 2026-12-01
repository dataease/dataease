# GaussDB 数据库统计量（DBE_PERF.get_global_bgwriter_stat 至 DBE_PERF.get_summary_statio_all_indexes）

> 按用户权限查数据库、表、索引上的计数和 I/O 统计时读。

需核对实例功能和当前用户权限。

例如 `SELECT pg_stat_get_numscans('orders'::regclass)` 在有权限的环境中查询既有表的扫描次数。

### DBE_PERF.get_global_bgwriter_stat

- `DBE_PERF.get_global_bgwriter_stat()` → record。

### DBE_PERF.get_global_config_settings

- `DBE_PERF.get_global_config_settings()` → record。

### DBE_PERF.get_global_file_iostat

- `DBE_PERF.get_global_file_iostat()` → record。

### DBE_PERF.get_global_file_redo_iostat

- `DBE_PERF.get_global_file_redo_iostat()` → record。

### DBE_PERF.get_global_instance_time

- `DBE_PERF.get_global_instance_time()` → record。

### DBE_PERF.get_global_locks

- `DBE_PERF.get_global_locks()` → record。

### DBE_PERF.get_global_memory_node_detail

- `DBE_PERF.get_global_memory_node_detail()` → record。

### DBE_PERF.get_global_operator_history

- `DBE_PERF.get_global_operator_history()` → record。

### DBE_PERF.get_global_operator_history_table

- `DBE_PERF.get_global_operator_history_table()` → record。

### DBE_PERF.get_global_operator_runtime

- `DBE_PERF.get_global_operator_runtime()` → record。

### DBE_PERF.get_global_os_runtime

- `DBE_PERF.get_global_os_runtime()` → record。

### DBE_PERF.get_global_os_threads

- `DBE_PERF.get_global_os_threads()` → record。

### DBE_PERF.GET_GLOBAL_PARALLEL_DECODE_STATUS

- `DBE_PERF.GET_GLOBAL_PARALLEL_DECODE_STATUS()` → record。

### DBE_PERF.GET_GLOBAL_PARALLEL_DECODE_THREAD_INFO

- `DBE_PERF.GET_GLOBAL_PARALLEL_DECODE_THREAD_INFO()` → record。

### DBE_PERF.get_global_record_reset_time

- `DBE_PERF.get_global_record_reset_time()` → record。

### DBE_PERF.get_global_rel_iostat

- `DBE_PERF.get_global_rel_iostat()` → record。

### DBE_PERF.get_global_replication_slots

- `DBE_PERF.get_global_replication_slots()` → record。

### DBE_PERF.get_global_replication_stat

- `DBE_PERF.get_global_replication_stat()` → record。

### DBE_PERF.get_global_session_memory

- `DBE_PERF.get_global_session_memory()` → record。

### DBE_PERF.get_global_session_memory_detail

- `DBE_PERF.get_global_session_memory_detail()` → record。

### DBE_PERF.get_global_session_stat

- `DBE_PERF.get_global_session_stat()` → record。

### DBE_PERF.get_global_session_stat_activity

- `DBE_PERF.get_global_session_stat_activity()` → record。

### DBE_PERF.get_global_session_time

- `DBE_PERF.get_global_session_time()` → record。

### DBE_PERF.get_global_shared_memory_detail

- `DBE_PERF.get_global_shared_memory_detail()` → record。

### DBE_PERF.get_global_stat_all_indexes

- `DBE_PERF.get_global_stat_all_indexes()` → record。

### DBE_PERF.get_global_stat_all_tables

- `DBE_PERF.get_global_stat_all_tables()` → record。

### DBE_PERF.get_global_stat_bad_block

- `DBE_PERF.get_global_stat_bad_block()` → record。

### DBE_PERF.get_global_stat_database

- `DBE_PERF.get_global_stat_database()` → record。

### DBE_PERF.get_global_stat_database_conflicts

- `DBE_PERF.get_global_stat_database_conflicts()` → record。

### DBE_PERF.get_global_stat_sys_indexes

- `DBE_PERF.get_global_stat_sys_indexes()` → record。

### DBE_PERF.get_global_stat_sys_tables

- `DBE_PERF.get_global_stat_sys_tables()` → record。

### DBE_PERF.get_global_stat_user_functions

- `DBE_PERF.get_global_stat_user_functions()` → record。

### DBE_PERF.get_global_stat_user_indexes

- `DBE_PERF.get_global_stat_user_indexes()` → record。

### DBE_PERF.get_global_stat_user_tables

- `DBE_PERF.get_global_stat_user_tables()` → record。

### DBE_PERF.get_global_stat_xact_all_tables

- `DBE_PERF.get_global_stat_xact_all_tables()` → record。

### DBE_PERF.get_global_stat_xact_sys_tables

- `DBE_PERF.get_global_stat_xact_sys_tables()` → record。

### DBE_PERF.get_global_stat_xact_user_functions

- `DBE_PERF.get_global_stat_xact_user_functions()` → record。

### DBE_PERF.get_global_stat_xact_user_tables

- `DBE_PERF.get_global_stat_xact_user_tables()` → record。

### DBE_PERF.get_global_statement_complex_history

- `DBE_PERF.get_global_statement_complex_history()` → record。

### DBE_PERF.get_global_statement_complex_history_table

- `DBE_PERF.get_global_statement_complex_history_table()` → record。

### DBE_PERF.get_global_statement_complex_runtime

- `DBE_PERF.get_global_statement_complex_runtime()` → record。

### DBE_PERF.get_global_statement_count

- `DBE_PERF.get_global_statement_count()` → record。

### DBE_PERF.get_global_statio_all_indexes

- `DBE_PERF.get_global_statio_all_indexes()` → record。

### DBE_PERF.get_global_statio_all_sequences

- `DBE_PERF.get_global_statio_all_sequences()` → record。

### DBE_PERF.get_global_statio_all_tables

- `DBE_PERF.get_global_statio_all_tables()` → record。

### DBE_PERF.get_global_statio_sys_indexes

- `DBE_PERF.get_global_statio_sys_indexes()` → record。

### DBE_PERF.get_global_statio_sys_sequences

- `DBE_PERF.get_global_statio_sys_sequences()` → record。

### DBE_PERF.get_global_statio_sys_tables

- `DBE_PERF.get_global_statio_sys_tables()` → record。

### DBE_PERF.get_global_statio_user_indexes

- `DBE_PERF.get_global_statio_user_indexes()` → record。

### DBE_PERF.get_global_statio_user_sequences

- `DBE_PERF.get_global_statio_user_sequences()` → record。

### DBE_PERF.get_global_statio_user_tables

- `DBE_PERF.get_global_statio_user_tables()` → record。

### DBE_PERF.get_global_thread_wait_status

- `DBE_PERF.get_global_thread_wait_status()` → record。

### DBE_PERF.get_global_transactions_prepared_xacts

- `DBE_PERF.get_global_transactions_prepared_xacts()` → record。

### DBE_PERF.get_global_transactions_running_xacts

- `DBE_PERF.get_global_transactions_running_xacts()` → record。

### DBE_PERF.get_global_wait_events

- `DBE_PERF.get_global_wait_events()` → record。

### DBE_PERF.get_global_workload_transaction

- `DBE_PERF.get_global_workload_transaction()` → record。

### DBE_PERF.get_local_toast_relation

- `DBE_PERF.get_local_toast_relation()` → record。

### DBE_PERF.get_local_toastname_and_toastindexname

- `DBE_PERF.get_local_toastname_and_toastindexname()` → record。

### DBE_PERF.get_statement_responsetime_percentile

- `DBE_PERF.get_statement_responsetime_percentile()` → record。

### DBE_PERF.get_summary_stat_all_indexes

- `DBE_PERF.get_summary_stat_all_indexes()` → record。

### DBE_PERF.get_summary_stat_all_tables

- `DBE_PERF.get_summary_stat_all_tables()` → record。

### DBE_PERF.get_summary_stat_sys_indexes

- `DBE_PERF.get_summary_stat_sys_indexes()` → record。

### DBE_PERF.get_summary_stat_sys_tables

- `DBE_PERF.get_summary_stat_sys_tables()` → record。

### DBE_PERF.get_summary_stat_user_indexes

- `DBE_PERF.get_summary_stat_user_indexes()` → record。

### DBE_PERF.get_summary_stat_user_tables

- `DBE_PERF.get_summary_stat_user_tables()` → record。

### DBE_PERF.get_summary_stat_xact_all_tables

- `DBE_PERF.get_summary_stat_xact_all_tables()` → record。

### DBE_PERF.get_summary_stat_xact_sys_tables

- `DBE_PERF.get_summary_stat_xact_sys_tables()` → record。

### DBE_PERF.get_summary_stat_xact_user_tables

- `DBE_PERF.get_summary_stat_xact_user_tables()` → record。

### DBE_PERF.get_summary_statement

- `DBE_PERF.get_summary_statement()` → record。

### DBE_PERF.get_summary_statio_all_indexes

- `DBE_PERF.get_summary_statio_all_indexes()` → record。

[华为云 GaussDB 集中式 V2.0-8.x · 统计信息函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2062.html)

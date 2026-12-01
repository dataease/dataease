# GaussDB 数据库统计量（pg_stat_get_mem_mbytes_reserved 至 pg_stat_get_xact_tuples_updated）

> 按用户权限查数据库、表、索引上的计数和 I/O 统计时读。

需核对实例功能和当前用户权限。

### pg_stat_get_mem_mbytes_reserved

- `pg_stat_get_mem_mbytes_reserved(tid)` → text。

### pg_stat_get_numscans

- `pg_stat_get_numscans(oid)` → bigint。

### pg_stat_get_redo_stat

- `pg_stat_get_redo_stat()` → record。

### pg_stat_get_role_name

- `pg_stat_get_role_name(oid)` → text。需 SYSADMIN 权限。

### pg_stat_get_status

- `pg_stat_get_status(int8)` → record。

### pg_stat_get_stream_replications

- `pg_stat_get_stream_replications()` → setof record。

### pg_stat_get_tuples_changed

- `pg_stat_get_tuples_changed(oid)` → bigint。

### pg_stat_get_tuples_deleted

- `pg_stat_get_tuples_deleted(oid)` → bigint。

### pg_stat_get_tuples_fetched

- `pg_stat_get_tuples_fetched(oid)` → bigint。

### pg_stat_get_tuples_hot_updated

- `pg_stat_get_tuples_hot_updated(oid)` → bigint。

### pg_stat_get_tuples_inserted

- `pg_stat_get_tuples_inserted(oid)` → bigint。

### pg_stat_get_tuples_returned

- `pg_stat_get_tuples_returned(oid)` → bigint。

### pg_stat_get_tuples_updated

- `pg_stat_get_tuples_updated(oid)` → bigint。

### pg_stat_get_vacuum_count

- `pg_stat_get_vacuum_count(oid)` → bigint。

### pg_stat_get_wal_senders

- `pg_stat_get_wal_senders()` → setof record。

### pg_stat_get_xact_blocks_fetched

- `pg_stat_get_xact_blocks_fetched(oid)` → bigint。

### pg_stat_get_xact_blocks_hit

- `pg_stat_get_xact_blocks_hit(oid)` → bigint。

### pg_stat_get_xact_function_calls

- `pg_stat_get_xact_function_calls(oid)` → bigint。

### pg_stat_get_xact_function_self_time

- `pg_stat_get_xact_function_self_time(oid)` → bigint。

### pg_stat_get_xact_function_total_time

- `pg_stat_get_xact_function_total_time(oid)` → bigint。

### pg_stat_get_xact_numscans

- `pg_stat_get_xact_numscans(oid)` → bigint。

### pg_stat_get_xact_tuples_deleted

- `pg_stat_get_xact_tuples_deleted(oid)` → bigint。

### pg_stat_get_xact_tuples_fetched

- `pg_stat_get_xact_tuples_fetched(oid)` → bigint。

### pg_stat_get_xact_tuples_hot_updated

- `pg_stat_get_xact_tuples_hot_updated(oid)` → bigint。

### pg_stat_get_xact_tuples_inserted

- `pg_stat_get_xact_tuples_inserted(oid)` → bigint。

### pg_stat_get_xact_tuples_returned

- `pg_stat_get_xact_tuples_returned(oid)` → bigint。

### pg_stat_get_xact_tuples_updated

- `pg_stat_get_xact_tuples_updated(oid)` → bigint。

[华为云 GaussDB 集中式 V2.0-8.x · 统计信息函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2062.html)

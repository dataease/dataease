# GaussDB 分区统计

> 按 OID 或当前事务查看分区的访问统计时读。

需核对实例功能和当前用户权限。

例如 `SELECT * FROM gs_stat_get_partition_stats(part_oid)` 中的 part_oid 为已有分区对象的 OID，结果随统计采集变化。

### gs_stat_get_all_partitions_stats

- `gs_stat_get_all_partitions_stats()` → setof record。

### gs_stat_get_partition_analyze_count

- `gs_stat_get_partition_analyze_count(oid)` → bigint。

### gs_stat_get_partition_autoanalyze_count

- `gs_stat_get_partition_autoanalyze_count(oid)` → bigint。

### gs_stat_get_partition_autovacuum_count

- `gs_stat_get_partition_autovacuum_count(oid)` → bigint。

### gs_stat_get_partition_blocks_fetched

- `gs_stat_get_partition_blocks_fetched(oid)` → bigint。

### gs_stat_get_partition_blocks_hit

- `gs_stat_get_partition_blocks_hit(oid)` → bigint。

### gs_stat_get_partition_last_analyze_time

- `gs_stat_get_partition_last_analyze_time(oid)` → timestamptz。

### gs_stat_get_partition_last_autoanalyze_time

- `gs_stat_get_partition_last_autoanalyze_time(oid)` → timestamptz。

### gs_stat_get_partition_last_autovacuum_time

- `gs_stat_get_partition_last_autovacuum_time(oid)` → timestamptz。

### gs_stat_get_partition_last_data_changed_time

- `gs_stat_get_partition_last_data_changed_time(oid)` → timestamptz。

### gs_stat_get_partition_last_vacuum_time

- `gs_stat_get_partition_last_vacuum_time(oid)` → timestamptz。

### gs_stat_get_partition_numscans

- `gs_stat_get_partition_numscans(oid)` → bigint。

### gs_stat_get_partition_stats

- `gs_stat_get_partition_stats(oid)` → record。

### gs_stat_get_partition_tuples_fetched

- `gs_stat_get_partition_tuples_fetched(oid)` → bigint。

### gs_stat_get_partition_tuples_returned

- `gs_stat_get_partition_tuples_returned(oid)` → bigint。

### gs_stat_get_partition_vacuum_count

- `gs_stat_get_partition_vacuum_count(oid)` → bigint。

### gs_stat_get_xact_all_partitions_stats

- `gs_stat_get_xact_all_partitions_stats()` → setof record。

### gs_stat_get_xact_partition_numscans

- `gs_stat_get_xact_partition_numscans(oid)` → bigint。

### gs_stat_get_xact_partition_stats

- `gs_stat_get_xact_partition_stats(oid)` → record。

### gs_stat_get_xact_partition_tuples_fetched

- `gs_stat_get_xact_partition_tuples_fetched(oid)` → bigint。

### gs_stat_get_xact_partition_tuples_returned

- `gs_stat_get_xact_partition_tuples_returned(oid)` → bigint。

### pg_stat_get_partition_dead_tuples

- `pg_stat_get_partition_dead_tuples(oid)` → bigint。

### pg_stat_get_partition_live_tuples

- `pg_stat_get_partition_live_tuples(oid)` → bigint。

### pg_stat_get_partition_tuples_changed

- `pg_stat_get_partition_tuples_changed(oid)` → bigint。

### pg_stat_get_partition_tuples_deleted

- `pg_stat_get_partition_tuples_deleted(oid)` → bigint。

### pg_stat_get_partition_tuples_hot_updated

- `pg_stat_get_partition_tuples_hot_updated(oid)` → bigint。

### pg_stat_get_partition_tuples_inserted

- `pg_stat_get_partition_tuples_inserted(oid)` → bigint。

### pg_stat_get_partition_tuples_updated

- `pg_stat_get_partition_tuples_updated(oid)` → bigint。

### pg_stat_get_xact_partition_tuples_deleted

- `pg_stat_get_xact_partition_tuples_deleted(oid)` → bigint。

### pg_stat_get_xact_partition_tuples_hot_updated

- `pg_stat_get_xact_partition_tuples_hot_updated(oid)` → bigint。

### pg_stat_get_xact_partition_tuples_inserted

- `pg_stat_get_xact_partition_tuples_inserted(oid)` → bigint。

### pg_stat_get_xact_partition_tuples_updated

- `pg_stat_get_xact_partition_tuples_updated(oid)` → bigint。

[华为云 GaussDB 集中式 V2.0-8.x · 分区表统计信息函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2063.html)

# pg_walinspect · WAL 记录与区块统计

> 目标库启用了 pg_walinspect，需要WAL 记录与区块统计时读。

需要在本数据库启用 pg_walinspect 1.1，并可解析扩展所在模式。需要有效 LSN 区间、仍在本机的 WAL 和监控读取权限。已回收日志无法查询。

例如 `SELECT * FROM pg_get_wal_record_info(pg_current_wal_lsn() - 100000) LIMIT 1`。结果为在可读 WAL 范围内返回一条记录的信息。

## pg_get_wal_block_info

解析可读 WAL 中的块引用、单条或多条记录，或聚合记录类别和大小。

- `pg_get_wal_block_info(start_lsn pg_lsn, end_lsn pg_lsn, show_data boolean DEFAULT true, OUT start_lsn pg_lsn, OUT end_lsn pg_lsn, OUT prev_lsn pg_lsn, OUT block_id smallint, OUT reltablespace oid, OUT reldatabase oid, OUT relfilenode oid, OUT relforknumber smallint, OUT relblocknumber bigint, OUT xid xid, OUT resource_manager text, OUT record_type text, OUT record_length integer, OUT main_data_length integer, OUT block_data_length integer, OUT block_fpi_length integer, OUT block_fpi_info text[], OUT description text, OUT block_data bytea, OUT block_fpi_data bytea) → SETOF record`

## pg_get_wal_record_info

解析可读 WAL 中的块引用、单条或多条记录，或聚合记录类别和大小。

- `pg_get_wal_record_info(in_lsn pg_lsn, OUT start_lsn pg_lsn, OUT end_lsn pg_lsn, OUT prev_lsn pg_lsn, OUT xid xid, OUT resource_manager text, OUT record_type text, OUT record_length integer, OUT main_data_length integer, OUT fpi_length integer, OUT description text, OUT block_ref text) → record`

## pg_get_wal_records_info

解析可读 WAL 中的块引用、单条或多条记录，或聚合记录类别和大小。

- `pg_get_wal_records_info(start_lsn pg_lsn, end_lsn pg_lsn, OUT start_lsn pg_lsn, OUT end_lsn pg_lsn, OUT prev_lsn pg_lsn, OUT xid xid, OUT resource_manager text, OUT record_type text, OUT record_length integer, OUT main_data_length integer, OUT fpi_length integer, OUT description text, OUT block_ref text) → SETOF record`

## pg_get_wal_stats

解析可读 WAL 中的块引用、单条或多条记录，或聚合记录类别和大小。

- `pg_get_wal_stats(start_lsn pg_lsn, end_lsn pg_lsn, per_record boolean DEFAULT false, OUT "resource_manager/record_type" text, OUT count bigint, OUT count_percentage float8, OUT record_size bigint, OUT record_size_percentage float8, OUT fpi_size bigint, OUT fpi_size_percentage float8, OUT combined_size bigint, OUT combined_size_percentage float8) → SETOF record`

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/pgwalinspect.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/pg_walinspect)

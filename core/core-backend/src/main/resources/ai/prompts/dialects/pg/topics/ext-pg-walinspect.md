# pg_walinspect · WAL 记录与区块统计

> 目标库启用了 pg_walinspect，需要WAL 记录与区块统计时读。

需要在本数据库启用 pg_walinspect 1.1，并可解析扩展所在模式。需要有效 LSN 区间、仍在本机的 WAL 和监控读取权限。已回收日志无法查询。


示例使用一行已授权的观察区间 demo_wal_window(lo pg_lsn,hi pg_lsn)，其中 lo < hi，区间内的日志仍在本机。可在观察开始和结束时分别读取 pg_current_wal_lsn() 作为边界。

## pg_get_wal_block_info

每条 WAL 记录按块引用展开。show_data=false 时两个原始数据字段均为 NULL，省略时默认为 true。

- `pg_get_wal_block_info(start_lsn pg_lsn, end_lsn pg_lsn, show_data boolean DEFAULT true, OUT start_lsn pg_lsn, OUT end_lsn pg_lsn, OUT prev_lsn pg_lsn, OUT block_id smallint, OUT reltablespace oid, OUT reldatabase oid, OUT relfilenode oid, OUT relforknumber smallint, OUT relblocknumber bigint, OUT xid xid, OUT resource_manager text, OUT record_type text, OUT record_length integer, OUT main_data_length integer, OUT block_data_length integer, OUT block_fpi_length integer, OUT block_fpi_info text[], OUT description text, OUT block_data bytea, OUT block_fpi_data bytea) → SETOF record`

例如 `SELECT b.start_lsn,b.block_id,b.relblocknumber FROM demo_wal_window w CROSS JOIN LATERAL pg_get_wal_block_info(w.lo,w.hi,false) b LIMIT 1`。区间中有块引用时返回一行，只有事务提交等无引用记录时为零行。

## pg_get_wal_record_info

从 lo 本身或其后第一条有效记录开始读取。

- `pg_get_wal_record_info(in_lsn pg_lsn, OUT start_lsn pg_lsn, OUT end_lsn pg_lsn, OUT prev_lsn pg_lsn, OUT xid xid, OUT resource_manager text, OUT record_type text, OUT record_length integer, OUT main_data_length integer, OUT fpi_length integer, OUT description text, OUT block_ref text) → record`

例如 `SELECT r.start_lsn,r.resource_manager FROM demo_wal_window w CROSS JOIN LATERAL pg_get_wal_record_info(w.lo) r`。首条有效记录的起点和资源管理器名称。

## pg_get_wal_records_info

按起止 LSN 枚举区间内的完整记录。

- `pg_get_wal_records_info(start_lsn pg_lsn, end_lsn pg_lsn, OUT start_lsn pg_lsn, OUT end_lsn pg_lsn, OUT prev_lsn pg_lsn, OUT xid xid, OUT resource_manager text, OUT record_type text, OUT record_length integer, OUT main_data_length integer, OUT fpi_length integer, OUT description text, OUT block_ref text) → SETOF record`

例如 `SELECT r.start_lsn,r.record_type FROM demo_wal_window w CROSS JOIN LATERAL pg_get_wal_records_info(w.lo,w.hi) r ORDER BY r.start_lsn`。每条完整记录一行，按 LSN 排序。

## pg_get_wal_stats

per_record 默认为 false，按资源管理器聚合。true 细分到记录类型。

- `pg_get_wal_stats(start_lsn pg_lsn, end_lsn pg_lsn, per_record boolean DEFAULT false, OUT "resource_manager/record_type" text, OUT count bigint, OUT count_percentage float8, OUT record_size bigint, OUT record_size_percentage float8, OUT fpi_size bigint, OUT fpi_size_percentage float8, OUT combined_size bigint, OUT combined_size_percentage float8) → SETOF record`

例如 `SELECT s."resource_manager/record_type",s.count FROM demo_wal_window w CROSS JOIN LATERAL pg_get_wal_stats(w.lo,w.hi,true) s WHERE s.count>0`。按资源管理器及记录类型返回非零计数。

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/pgwalinspect.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/pg_walinspect)

# 存储、复制与配置诊断 · pg_total_relation_size 至 pg_walfile_name_offset

> 核对数据库存储、文件或复制状态的可见元数据时读。

仅当用户请求有关服务器元数据的诊断且有权限时选用。备库、主库、WAL 和监控角色提供的结果不同。普通业务查询优先使用已授权业务表。

## pg_total_relation_size

pg_database_size / pg_indexes_size / pg_relation_size / pg_table_size / pg_tablespace_size / pg_total_relation_size，返回对象使用的磁盘字节数。可分别按数据库、所有索引、关系分支、表（含 TOAST）、表空间或表加索引统计。需相应对象读取或统计权限。

- `pg_total_relation_size(regclass) → bigint`

目录重载（参数 → 返回）

- `pg_total_relation_size(regclass) → bigint`

例如 `SELECT pg_total_relation_size('pg_catalog.pg_class'::regclass)`。

## pg_wal_lsn_diff

换算 WAL 字节距离、日志段文件名、段内偏移或时间线与段号。需核对主备角色及权限。

- `pg_wal_lsn_diff(lsn1 pg_lsn, lsn2 pg_lsn) → numeric`

目录重载（参数 → 返回）

- `pg_wal_lsn_diff(pg_lsn, pg_lsn) → numeric`

例如 `SELECT pg_wal_lsn_diff('0/8000000'::pg_lsn,'0/8000000'::pg_lsn)`。

## pg_walfile_name

换算 WAL 字节距离、日志段文件名、段内偏移或时间线与段号。需核对主备角色及权限。

- `pg_walfile_name(lsn pg_lsn) → text`

目录重载（参数 → 返回）

- `pg_walfile_name(pg_lsn) → text`

例如 `SELECT pg_walfile_name('0/8000000'::pg_lsn)`。

## pg_walfile_name_offset

换算 WAL 字节距离、日志段文件名、段内偏移或时间线与段号。需核对主备角色及权限。

- `pg_walfile_name_offset(lsn pg_lsn)(file_name text, file_offset integer) → record`

目录重载（参数 → 返回）

- `pg_walfile_name_offset(lsn pg_lsn, OUT file_name text, OUT file_offset integer) → record`

例如 `SELECT pg_walfile_name_offset('0/8000000'::pg_lsn)`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-admin.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

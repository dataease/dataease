# 存储、复制与配置诊断 · pg_read_file 至 pg_tablespace_size

> 核对数据库存储、文件或复制状态的可见元数据时读。

仅当用户请求有关服务器元数据的诊断且有权限时选用。备库、主库、WAL 和监控角色提供的结果不同。普通业务查询优先使用已授权业务表。

## pg_read_file

管理诊断中，按服务器文件访问权限读取指定文件、目录元信息或日志路径。只接受经过授权的服务器诊断范围。

- `pg_read_file(filename text [, offset bigint, length bigint ] [, missing_ok boolean ]) → text`

目录重载（参数 → 返回）

- `pg_read_file(text) → text`
- `pg_read_file(text, bigint, bigint) → text`
- `pg_read_file(text, bigint, bigint, boolean) → text`
- `pg_read_file(text, boolean) → text`

例如 `SELECT pg_read_file('dialect_demo/sample.txt',0,12,true)`。示例文件需采用库编码，缺失返回 NULL。

## pg_relation_filenode

在关系、文件节点编号及相对路径之间查询映射。映射可随重写改变。

- `pg_relation_filenode(relation regclass) → oid`

目录重载（参数 → 返回）

- `pg_relation_filenode(regclass) → oid`

例如 `SELECT pg_relation_filenode('pg_catalog.pg_class'::regclass)`。

## pg_relation_filepath

在关系、文件节点编号及相对路径之间查询映射。映射可随重写改变。

- `pg_relation_filepath(relation regclass) → text`

目录重载（参数 → 返回）

- `pg_relation_filepath(regclass) → text`

例如 `SELECT pg_relation_filepath('pg_catalog.pg_class'::regclass)`。

## pg_relation_size

pg_database_size / pg_indexes_size / pg_relation_size / pg_table_size / pg_tablespace_size / pg_total_relation_size，返回对象使用的磁盘字节数。可分别按数据库、所有索引、关系分支、表（含 TOAST）、表空间或表加索引统计。需相应对象读取或统计权限。

- `pg_relation_size(relation regclass [, fork text ]) → bigint`

目录重载（参数 → 返回）

- `pg_relation_size(regclass) → bigint`
- `pg_relation_size(regclass, text) → bigint`

例如 `SELECT pg_relation_size('pg_catalog.pg_class'::regclass)`。

## pg_replication_origin_oid

检查复制来源标识、应用位置或会话是否关联来源。依赖相应复制配置和权限。

- `pg_replication_origin_oid(node_name text) → oid`

目录重载（参数 → 返回）

- `pg_replication_origin_oid(text) → oid`

例如 `SELECT pg_replication_origin_oid(roname) FROM pg_replication_origin`。已有复制源且有相应权限时逐源读取。

## pg_replication_origin_progress

检查复制来源标识、应用位置或会话是否关联来源。依赖相应复制配置和权限。

- `pg_replication_origin_progress(node_name text, flush boolean) → pg_lsn`

目录重载（参数 → 返回）

- `pg_replication_origin_progress(text, boolean) → pg_lsn`

例如 `SELECT pg_replication_origin_progress(roname,false) FROM pg_replication_origin`。已有复制源且有相应权限时逐源读取。

## pg_replication_origin_session_is_setup

检查复制来源标识、应用位置或会话是否关联来源。依赖相应复制配置和权限。

- `pg_replication_origin_session_is_setup() → boolean`

目录重载（参数 → 返回）

- `pg_replication_origin_session_is_setup() → boolean`

例如 `SELECT pg_replication_origin_session_is_setup()`。

## pg_replication_origin_session_progress

检查复制来源标识、应用位置或会话是否关联来源。依赖相应复制配置和权限。

- `pg_replication_origin_session_progress(flush boolean) → pg_lsn`

目录重载（参数 → 返回）

- `pg_replication_origin_session_progress(boolean) → pg_lsn`

例如 `SELECT pg_replication_origin_session_progress(false)`。需当前会话已关联复制源。false 读取进度而无需等待同步刷盘。

## pg_size_bytes

在人读大小与字节数间转换。格式化的字节单位采用 1024 进制。

- `pg_size_bytes(text) → bigint`

目录重载（参数 → 返回）

- `pg_size_bytes(text) → bigint`

例如 `SELECT pg_size_bytes('2 MB')`。

## pg_size_pretty

在人读大小与字节数间转换。格式化的字节单位采用 1024 进制。

- `pg_size_pretty(bigint) → text`
- `pg_size_pretty(numeric) → text`

目录重载（参数 → 返回）

- `pg_size_pretty(bigint) → text`
- `pg_size_pretty(numeric) → text`

例如 `SELECT pg_size_pretty(2097152::bigint)`。

## pg_split_walfile_name

换算 WAL 字节距离、日志段文件名、段内偏移或时间线与段号。需核对主备角色及权限。

- `pg_split_walfile_name(file_name text)(segment_number numeric, timeline_id bigint) → record`

目录重载（参数 → 返回）

- `pg_split_walfile_name(file_name text, OUT segment_number numeric, OUT timeline_id bigint) → record`

例如 `SELECT pg_split_walfile_name(pg_walfile_name(pg_current_wal_lsn()))`。

## pg_stat_file

管理诊断中，按服务器文件访问权限读取指定文件、目录元信息或日志路径。只接受经过授权的服务器诊断范围。

- `pg_stat_file(filename text [, missing_ok boolean ])(size bigint, access timestamp with time zone, modification timestamp with time zone, change timestamp with time zone, creation timestamp with time zone, isdir boolean) → record`

目录重载（参数 → 返回）

- `pg_stat_file(filename text, OUT size bigint, OUT access timestamptz, OUT modification timestamptz, OUT change timestamptz, OUT creation timestamptz, OUT isdir boolean) → record`
- `pg_stat_file(filename text, missing_ok boolean, OUT size bigint, OUT access timestamptz, OUT modification timestamptz, OUT change timestamptz, OUT creation timestamptz, OUT isdir boolean) → record`

例如 `SELECT pg_stat_file('dialect_demo/sample.txt',true)`。返回文件元数据，缺失返回 NULL。

## pg_table_size

pg_database_size / pg_indexes_size / pg_relation_size / pg_table_size / pg_tablespace_size / pg_total_relation_size，返回对象使用的磁盘字节数。可分别按数据库、所有索引、关系分支、表（含 TOAST）、表空间或表加索引统计。需相应对象读取或统计权限。

- `pg_table_size(regclass) → bigint`

目录重载（参数 → 返回）

- `pg_table_size(regclass) → bigint`

例如 `SELECT pg_table_size('pg_catalog.pg_class'::regclass)`。

## pg_tablespace_size

pg_database_size / pg_indexes_size / pg_relation_size / pg_table_size / pg_tablespace_size / pg_total_relation_size，返回对象使用的磁盘字节数。可分别按数据库、所有索引、关系分支、表（含 TOAST）、表空间或表加索引统计。需相应对象读取或统计权限。

- `pg_tablespace_size(name) → bigint`
- `pg_tablespace_size(oid) → bigint`

目录重载（参数 → 返回）

- `pg_tablespace_size(name) → bigint`
- `pg_tablespace_size(oid) → bigint`

例如 `SELECT pg_tablespace_size('pg_default'::name)`。得到字节数，依实例而变。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-admin.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

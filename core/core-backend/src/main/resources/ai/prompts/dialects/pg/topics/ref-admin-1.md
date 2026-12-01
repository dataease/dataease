# 存储、复制与配置诊断 · current_setting 至 pg_last_xact_replay_timestamp

> 核对数据库存储、文件或复制状态的可见元数据时读。

仅当用户请求有关服务器元数据的诊断且有权限时选用。备库、主库、WAL 和监控角色提供的结果不同。普通业务查询优先使用已授权业务表。

## current_setting

读取配置项当前值。可指定 missing_ok，让未知项返回 NULL。

- `current_setting(setting_name text [, missing_ok boolean ]) → text`

目录重载（参数 → 返回）

- `current_setting(text) → text`
- `current_setting(text, boolean) → text`

例如 `current_setting('TimeZone')`。

## pg_collation_actual_version

读取排序规则提供者或数据库默认排序的实际版本，以便发现在库外发生的变更。

- `pg_collation_actual_version(oid) → text`

目录重载（参数 → 返回）

- `pg_collation_actual_version(oid) → text`

例如 `SELECT pg_collation_actual_version(oid) FROM pg_collation WHERE collname='C' LIMIT 1`。不提供版本的排序规则可返回 NULL。

## pg_column_compression

查询值的物理字节数、压缩算法或外部 TOAST 值的 chunk ID。

- `pg_column_compression("any") → text`

目录重载（参数 → 返回）

- `pg_column_compression("any") → text`

例如 `pg_column_compression(repeat('a',48))`。

## pg_column_size

查询值的物理字节数、压缩算法或外部 TOAST 值的 chunk ID。

- `pg_column_size("any") → integer`

目录重载（参数 → 返回）

- `pg_column_size("any") → integer`

例如 `pg_column_size(repeat('a',48))`。

## pg_column_toast_chunk_id

查询值的物理字节数、压缩算法或外部 TOAST 值的 chunk ID。

- `pg_column_toast_chunk_id("any") → oid`

目录重载（参数 → 返回）

- `pg_column_toast_chunk_id("any") → oid`

例如 `pg_column_toast_chunk_id(repeat('a',48))`。

## pg_current_wal_flush_lsn

查询主库当前写入、插入或已刷盘的 WAL 位置。

- `pg_current_wal_flush_lsn() → pg_lsn`

目录重载（参数 → 返回）

- `pg_current_wal_flush_lsn() → pg_lsn`

例如 `pg_current_wal_flush_lsn()`。

## pg_current_wal_insert_lsn

查询主库当前写入、插入或已刷盘的 WAL 位置。

- `pg_current_wal_insert_lsn() → pg_lsn`

目录重载（参数 → 返回）

- `pg_current_wal_insert_lsn() → pg_lsn`

例如 `pg_current_wal_insert_lsn()`。

## pg_current_wal_lsn

查询主库当前写入、插入或已刷盘的 WAL 位置。

- `pg_current_wal_lsn() → pg_lsn`

目录重载（参数 → 返回）

- `pg_current_wal_lsn() → pg_lsn`

例如 `pg_current_wal_lsn()`。

## pg_database_collation_actual_version

读取排序规则提供者或数据库默认排序的实际版本，以便发现在库外发生的变更。

- `pg_database_collation_actual_version(oid) → text`

目录重载（参数 → 返回）

- `pg_database_collation_actual_version(oid) → text`

例如 `SELECT pg_database_collation_actual_version((SELECT oid FROM pg_database WHERE datname=current_database()))`。

## pg_database_size

pg_database_size / pg_indexes_size / pg_relation_size / pg_table_size / pg_tablespace_size / pg_total_relation_size，返回对象使用的磁盘字节数。可分别按数据库、所有索引、关系分支、表（含 TOAST）、表空间或表加索引统计。需相应对象读取或统计权限。

- `pg_database_size(name) → bigint`
- `pg_database_size(oid) → bigint`

目录重载（参数 → 返回）

- `pg_database_size(name) → bigint`
- `pg_database_size(oid) → bigint`

例如 `SELECT pg_database_size(current_database())`。

## pg_filenode_relation

在关系、文件节点编号及相对路径之间查询映射。映射可随重写改变。

- `pg_filenode_relation(tablespace oid, filenode oid) → regclass`

目录重载（参数 → 返回）

- `pg_filenode_relation(oid, oid) → regclass`

例如 `SELECT pg_filenode_relation('pg_catalog.pg_class'::regclass::oid,'pg_catalog.pg_class'::regclass::oid)`。

## pg_get_wal_replay_pause_state

检查是否处在恢复中，以及 WAL 回放是否暂停。回放状态依赖服务器角色。

- `pg_get_wal_replay_pause_state() → text`

目录重载（参数 → 返回）

- `pg_get_wal_replay_pause_state() → text`

例如 `SELECT CASE WHEN pg_is_in_recovery() THEN pg_get_wal_replay_pause_state() END`。在物理备库检查重放状态，主库示例返回 NULL。

## pg_get_wal_resource_managers

列出已注册 WAL 资源管理器及其 ID。

- `pg_get_wal_resource_managers()(rm_id integer, rm_name text, rm_builtin boolean) → setof record`

目录重载（参数 → 返回）

- `pg_get_wal_resource_managers(OUT rm_id integer, OUT rm_name text, OUT rm_builtin boolean) → SETOF record`

例如 `pg_get_wal_resource_managers()`。

## pg_indexes_size

pg_database_size / pg_indexes_size / pg_relation_size / pg_table_size / pg_tablespace_size / pg_total_relation_size，返回对象使用的磁盘字节数。可分别按数据库、所有索引、关系分支、表（含 TOAST）、表空间或表加索引统计。需相应对象读取或统计权限。

- `pg_indexes_size(regclass) → bigint`

目录重载（参数 → 返回）

- `pg_indexes_size(regclass) → bigint`

例如 `SELECT pg_indexes_size('pg_catalog.pg_class'::regclass)`。

## pg_is_in_recovery

检查是否处在恢复中，以及 WAL 回放是否暂停。回放状态依赖服务器角色。

- `pg_is_in_recovery() → boolean`

目录重载（参数 → 返回）

- `pg_is_in_recovery() → boolean`

例如 `SELECT pg_is_in_recovery()`。

## pg_is_wal_replay_paused

检查是否处在恢复中，以及 WAL 回放是否暂停。回放状态依赖服务器角色。

- `pg_is_wal_replay_paused() → boolean`

目录重载（参数 → 返回）

- `pg_is_wal_replay_paused() → boolean`

例如 `SELECT CASE WHEN pg_is_in_recovery() THEN pg_is_wal_replay_paused() END`。在物理备库检查重放状态，主库示例返回 NULL。

## pg_last_wal_receive_lsn

备库最后接收、回放位置或最后回放事务时间。没有对应活动时可为空。

- `pg_last_wal_receive_lsn() → pg_lsn`

目录重载（参数 → 返回）

- `pg_last_wal_receive_lsn() → pg_lsn`

例如 `pg_last_wal_receive_lsn()`。

## pg_last_wal_replay_lsn

备库最后接收、回放位置或最后回放事务时间。没有对应活动时可为空。

- `pg_last_wal_replay_lsn() → pg_lsn`

目录重载（参数 → 返回）

- `pg_last_wal_replay_lsn() → pg_lsn`

例如 `pg_last_wal_replay_lsn()`。

## pg_last_xact_replay_timestamp

备库最后接收、回放位置或最后回放事务时间。没有对应活动时可为空。

- `pg_last_xact_replay_timestamp() → timestamp with time zone`

目录重载（参数 → 返回）

- `pg_last_xact_replay_timestamp() → timestamptz`

例如 `pg_last_xact_replay_timestamp()`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-admin.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

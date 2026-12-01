# 角色、可见性与系统目录 · pg_snapshot_xmin 至 row_security_active

> 查询数据库对象、权限、会话或服务器状态时读。

按当前连接角色解释可见性。对象参数优先显式转 regclass/regtype 等。获取源定义、统计或监控数据可能需要额外角色，记录也可能已被清除。

## pg_snapshot_xmin

pg_snapshot_xip / txid_snapshot_xip / pg_snapshot_xmin / txid_snapshot_xmin / pg_snapshot_xmax / txid_snapshot_xmax，分别取快照中的进行中事务集合、下界或上界。旧 txid 接口接受 txid_snapshot。

- `pg_snapshot_xmin(pg_snapshot) → xid8`

目录重载（参数 → 返回）

- `pg_snapshot_xmin(pg_snapshot) → xid8`

例如 `SELECT pg_snapshot_xmin(pg_current_snapshot())`。

## pg_statistics_obj_is_visible

判断此类目录对象是否在当前 search_path 中可用未限定名称解析。

- `pg_statistics_obj_is_visible(stat oid) → boolean`

目录重载（参数 → 返回）

- `pg_statistics_obj_is_visible(oid) → boolean`

例如 `SELECT pg_statistics_obj_is_visible(oid) FROM pg_statistic_ext LIMIT 1`。

## pg_table_is_visible

判断此类目录对象是否在当前 search_path 中可用未限定名称解析。

- `pg_table_is_visible(table oid) → boolean`

目录重载（参数 → 返回）

- `pg_table_is_visible(oid) → boolean`

例如 `SELECT pg_table_is_visible(oid) FROM pg_class ORDER BY oid LIMIT 1`。

## pg_tablespace_databases

列出表空间中有对象的数据库 OID，或查询表空间文件位置，须遵守访问权。

- `pg_tablespace_databases(tablespace oid) → setof oid`

目录重载（参数 → 返回）

- `pg_tablespace_databases(oid) → SETOF oid`

例如 `SELECT pg_tablespace_databases(oid) FROM pg_tablespace WHERE spcname='pg_default'`。

## pg_tablespace_location

列出表空间中有对象的数据库 OID，或查询表空间文件位置，须遵守访问权。

- `pg_tablespace_location(tablespace oid) → text`

目录重载（参数 → 返回）

- `pg_tablespace_location(oid) → text`

例如 `SELECT pg_tablespace_location(oid) FROM pg_tablespace WHERE spcname='pg_default'`。内置表空间可返回空字符串。

## pg_trigger_depth

获取当前触发器嵌套层数。普通查询中为零。

- `pg_trigger_depth() → integer`

目录重载（参数 → 返回）

- `pg_trigger_depth() → integer`

例如 `pg_trigger_depth()`。

## pg_ts_config_is_visible

判断此类目录对象是否在当前 search_path 中可用未限定名称解析。

- `pg_ts_config_is_visible(config oid) → boolean`

目录重载（参数 → 返回）

- `pg_ts_config_is_visible(oid) → boolean`

例如 `SELECT pg_ts_config_is_visible(oid) FROM pg_ts_config ORDER BY oid LIMIT 1`。

## pg_ts_dict_is_visible

判断此类目录对象是否在当前 search_path 中可用未限定名称解析。

- `pg_ts_dict_is_visible(dict oid) → boolean`

目录重载（参数 → 返回）

- `pg_ts_dict_is_visible(oid) → boolean`

例如 `SELECT pg_ts_dict_is_visible(oid) FROM pg_ts_dict ORDER BY oid LIMIT 1`。

## pg_ts_parser_is_visible

判断此类目录对象是否在当前 search_path 中可用未限定名称解析。

- `pg_ts_parser_is_visible(parser oid) → boolean`

目录重载（参数 → 返回）

- `pg_ts_parser_is_visible(oid) → boolean`

例如 `SELECT pg_ts_parser_is_visible(oid) FROM pg_ts_parser ORDER BY oid LIMIT 1`。

## pg_ts_template_is_visible

判断此类目录对象是否在当前 search_path 中可用未限定名称解析。

- `pg_ts_template_is_visible(template oid) → boolean`

目录重载（参数 → 返回）

- `pg_ts_template_is_visible(oid) → boolean`

例如 `SELECT pg_ts_template_is_visible(oid) FROM pg_ts_template ORDER BY oid LIMIT 1`。

## pg_type_is_visible

判断此类目录对象是否在当前 search_path 中可用未限定名称解析。

- `pg_type_is_visible(type oid) → boolean`

目录重载（参数 → 返回）

- `pg_type_is_visible(oid) → boolean`

例如 `SELECT pg_type_is_visible(oid) FROM pg_type ORDER BY oid LIMIT 1`。

## pg_typeof

检查表达式的解析结果类型。

- `pg_typeof("any") → regtype`

目录重载（参数 → 返回）

- `pg_typeof("any") → regtype`

例如 `pg_typeof(2.5::numeric)`。

## pg_visible_in_snapshot

判断普通事务 ID 是否对指定快照可见，子事务 ID 有使用限制。

- `pg_visible_in_snapshot(xid8, pg_snapshot) → boolean`

目录重载（参数 → 返回）

- `pg_visible_in_snapshot(xid8, pg_snapshot) → boolean`

例如 `SELECT pg_visible_in_snapshot(pg_snapshot_xmin(pg_current_snapshot()),pg_current_snapshot())`。

## pg_wal_summary_contents

读取 WAL 汇总的区间、区块内容或汇总器进度。要求支持的服务配置及权限。

- `pg_wal_summary_contents(tli bigint, start_lsn pg_lsn, end_lsn pg_lsn)(relfilenode oid, reltablespace oid, reldatabase oid, relforknumber smallint, relblocknumber bigint, is_limit_block boolean) → setof record`

目录重载（参数 → 返回）

- `pg_wal_summary_contents(tli bigint, start_lsn pg_lsn, end_lsn pg_lsn, OUT relfilenode oid, OUT reltablespace oid, OUT reldatabase oid, OUT relforknumber smallint, OUT relblocknumber bigint, OUT is_limit_block boolean) → SETOF record`

例如 `SELECT b.relfilenode FROM pg_available_wal_summaries() s, LATERAL pg_wal_summary_contents(s.tli,s.start_lsn,s.end_lsn) b LIMIT 1`。需启用 WAL 摘要并留有对应文件。

## pg_xact_commit_timestamp

查询提交时间或来源。服务器需启用 track_commit_timestamp 并仍保有相应记录。

- `pg_xact_commit_timestamp(xid) → timestamp with time zone`

目录重载（参数 → 返回）

- `pg_xact_commit_timestamp(xid) → timestamptz`

例如 `SELECT pg_xact_commit_timestamp('3'::xid)`。

## pg_xact_commit_timestamp_origin

查询提交时间或来源。服务器需启用 track_commit_timestamp 并仍保有相应记录。

- `pg_xact_commit_timestamp_origin(xid)(timestamp timestamp with time zone, roident oid) → record`

目录重载（参数 → 返回）

- `pg_xact_commit_timestamp_origin(xid xid, OUT "timestamp" timestamptz, OUT roident oid) → record`

例如 `SELECT pg_xact_commit_timestamp_origin('3'::xid)`。

## pg_xact_status

查询可追踪事务是否正在运行、已提交或已中止。记录过旧时可返回 NULL。

- `pg_xact_status(xid8) → text`

目录重载（参数 → 返回）

- `pg_xact_status(xid8) → text`

例如 `SELECT pg_xact_status('3'::xid8)`。

## row_security_active

检查当前或指定角色的成员/使用权，或当前上下文是否对某表启用行级安全。

- `row_security_active(table text or oid) → boolean`

目录重载（参数 → 返回）

- `row_security_active(oid) → boolean`
- `row_security_active(text) → boolean`

例如 `SELECT row_security_active('pg_catalog.pg_class'::regclass)`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-info.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

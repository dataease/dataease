# 统计视图与诊断 · pg_prepared_xact 至 pg_stat_get_backend_pid

> 核对统计计数、后端会话或系统视图的数据来源时读。

统计读数受统计快照、进程类型、权限和统计重置时间影响。函数名中的 db、xact、backend 分别指库、当前事务、后端。优先选择对应系统视图的公开列。

## pg_prepared_xact

返回 prepared xact 的服务器目录信息。结果列见签名，依赖可见性、连接与服务器配置。

目录重载（参数 → 返回）

- `pg_prepared_xact(OUT transaction xid, OUT gid text, OUT prepared timestamptz, OUT ownerid oid, OUT dbid oid) → SETOF record`

例如 `SELECT pg_prepared_xact() LIMIT 1`。

## pg_show_all_file_settings

返回 show all file settings 的服务器目录信息。结果列见签名，依赖可见性、连接与服务器配置。

目录重载（参数 → 返回）

- `pg_show_all_file_settings(OUT sourcefile text, OUT sourceline integer, OUT seqno integer, OUT name text, OUT setting text, OUT applied boolean, OUT error text) → SETOF record`

例如 `SELECT pg_show_all_file_settings() LIMIT 1`。

## pg_show_all_settings

返回 show all settings 的服务器目录信息。结果列见签名，依赖可见性、连接与服务器配置。

目录重载（参数 → 返回）

- `pg_show_all_settings(OUT name text, OUT setting text, OUT unit text, OUT category text, OUT short_desc text, OUT extra_desc text, OUT context text, OUT vartype text, OUT source text, OUT min_val text, OUT max_val text, OUT enumvals text[], OUT boot_val text, OUT reset_val text, OUT sourcefile text, OUT sourceline integer, OUT pending_restart boolean) → SETOF record`

例如 `SELECT pg_show_all_settings() LIMIT 1`。

## pg_show_replication_origin_status

返回 show replication origin status 的服务器目录信息。结果列见签名，依赖可见性、连接与服务器配置。

目录重载（参数 → 返回）

- `pg_show_replication_origin_status(OUT local_id oid, OUT external_id text, OUT remote_lsn pg_lsn, OUT local_lsn pg_lsn) → SETOF record`

例如 `SELECT pg_show_replication_origin_status() LIMIT 1`。

## pg_stat_get_activity

读取活动。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_activity(pid integer, OUT datid oid, OUT pid integer, OUT usesysid oid, OUT application_name text, OUT state text, OUT query text, OUT wait_event_type text, OUT wait_event text, OUT xact_start timestamptz, OUT query_start timestamptz, OUT backend_start timestamptz, OUT state_change timestamptz, OUT client_addr inet, OUT client_hostname text, OUT client_port integer, OUT backend_xid xid, OUT backend_xmin xid, OUT backend_type text, OUT ssl boolean, OUT sslversion text, OUT sslcipher text, OUT sslbits integer, OUT ssl_client_dn text, OUT ssl_client_serial numeric, OUT ssl_issuer_dn text, OUT gss_auth boolean, OUT gss_princ text, OUT gss_enc boolean, OUT gss_delegation boolean, OUT leader_pid integer, OUT query_id bigint) → SETOF record`

例如 `SELECT pg_stat_get_activity(2) LIMIT 1`。

## pg_stat_get_analyze_count

读取分析次数。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_analyze_count(oid) → bigint`

例如 `SELECT pg_stat_get_analyze_count('pg_catalog.pg_class'::regclass::oid)`。

## pg_stat_get_archiver

读取archiver。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_archiver(OUT archived_count bigint, OUT last_archived_wal text, OUT last_archived_time timestamptz, OUT failed_count bigint, OUT last_failed_wal text, OUT last_failed_time timestamptz, OUT stats_reset timestamptz) → record`

例如 `SELECT pg_stat_get_archiver()`。

## pg_stat_get_autoanalyze_count

读取自动分析次数。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_autoanalyze_count(oid) → bigint`

例如 `SELECT pg_stat_get_autoanalyze_count('pg_class'::regclass)`。以关系 OID 取得累计次数。

## pg_stat_get_autovacuum_count

读取自动清理次数。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_autovacuum_count(oid) → bigint`

例如 `SELECT pg_stat_get_autovacuum_count('pg_class'::regclass)`。以关系 OID 取得累计次数。

## pg_stat_get_backend_activity

读取后端活动。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_backend_activity(integer) → text`

例如 `SELECT pg_stat_get_backend_activity(s) FROM pg_stat_get_backend_idset() AS t(s) LIMIT 1`。

## pg_stat_get_backend_activity_start

读取后端活动开始。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_backend_activity_start(integer) → timestamptz`

例如 `SELECT pg_stat_get_backend_activity_start(s) FROM pg_stat_get_backend_idset() AS t(s) LIMIT 1`。

## pg_stat_get_backend_client_addr

读取后端客户端地址。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_backend_client_addr(integer) → inet`

例如 `SELECT pg_stat_get_backend_client_addr(id) FROM pg_stat_get_backend_idset() AS x(id) LIMIT 1`。权限或当前会话状态可使结果为空。

## pg_stat_get_backend_client_port

读取后端客户端端口。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_backend_client_port(integer) → integer`

例如 `SELECT pg_stat_get_backend_client_port(s) FROM pg_stat_get_backend_idset() AS t(s) LIMIT 1`。

## pg_stat_get_backend_dbid

读取后端数据库 ID。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_backend_dbid(integer) → oid`

例如 `SELECT pg_stat_get_backend_dbid(s) FROM pg_stat_get_backend_idset() AS t(s) LIMIT 1`。

## pg_stat_get_backend_idset

读取后端编号集合。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_backend_idset() → SETOF integer`

例如 `SELECT pg_stat_get_backend_idset() LIMIT 1`。

## pg_stat_get_backend_pid

读取后端进程 ID。计数单位与所选数据库、对象或事务范围相对应。

目录重载（参数 → 返回）

- `pg_stat_get_backend_pid(integer) → integer`

例如 `SELECT pg_stat_get_backend_pid(s) FROM pg_stat_get_backend_idset() AS t(s) LIMIT 1`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/monitoring-stats.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

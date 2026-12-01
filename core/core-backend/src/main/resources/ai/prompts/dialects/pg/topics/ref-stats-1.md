# 统计视图与诊断 · pg_available_extension_versions 至 pg_prepared_statement

> 核对统计计数、后端会话或系统视图的数据来源时读。

统计读数受统计快照、进程类型、权限和统计重置时间影响。函数名中的 db、xact、backend 分别指库、当前事务、后端。优先选择对应系统视图的公开列。

## pg_available_extension_versions

返回 available extension versions 的服务器目录信息。结果列见签名，依赖可见性、连接与服务器配置。

目录重载（参数 → 返回）

- `pg_available_extension_versions(OUT name name, OUT version text, OUT superuser boolean, OUT trusted boolean, OUT relocatable boolean, OUT schema name, OUT requires name[], OUT comment text) → SETOF record`

例如 `SELECT pg_available_extension_versions() LIMIT 1`。

## pg_available_extensions

返回 available extensions 的服务器目录信息。结果列见签名，依赖可见性、连接与服务器配置。

目录重载（参数 → 返回）

- `pg_available_extensions(OUT name name, OUT default_version text, OUT comment text) → SETOF record`

例如 `SELECT pg_available_extensions() LIMIT 1`。

## pg_config

返回 config 的服务器目录信息。结果列见签名，依赖可见性、连接与服务器配置。

目录重载（参数 → 返回）

- `pg_config(OUT name text, OUT setting text) → SETOF record`

例如 `SELECT pg_config() LIMIT 1`。

## pg_cursor

返回 cursor 的服务器目录信息。结果列见签名，依赖可见性、连接与服务器配置。

目录重载（参数 → 返回）

- `pg_cursor(OUT name text, OUT statement text, OUT is_holdable boolean, OUT is_binary boolean, OUT is_scrollable boolean, OUT creation_time timestamptz) → SETOF record`

例如 `SELECT pg_cursor() LIMIT 1`。

## pg_extension_update_paths

返回 extension update paths 的服务器目录信息。结果列见签名，依赖可见性、连接与服务器配置。

目录重载（参数 → 返回）

- `pg_extension_update_paths(name name, OUT source text, OUT target text, OUT path text) → SETOF record`

例如 `SELECT * FROM pg_extension_update_paths('hstore') LIMIT 1`。

## pg_get_backend_memory_contexts

返回 get backend memory contexts 的服务器目录信息。结果列见签名，依赖可见性、连接与服务器配置。

目录重载（参数 → 返回）

- `pg_get_backend_memory_contexts(OUT name text, OUT ident text, OUT parent text, OUT level integer, OUT total_bytes bigint, OUT total_nblocks bigint, OUT free_bytes bigint, OUT free_chunks bigint, OUT used_bytes bigint) → SETOF record`

例如 `SELECT pg_get_backend_memory_contexts() LIMIT 1`。

## pg_get_replication_slots

返回 get replication slots 的服务器目录信息。结果列见签名，依赖可见性、连接与服务器配置。

目录重载（参数 → 返回）

- `pg_get_replication_slots(OUT slot_name name, OUT plugin name, OUT slot_type text, OUT datoid oid, OUT temporary boolean, OUT active boolean, OUT active_pid integer, OUT xmin xid, OUT catalog_xmin xid, OUT restart_lsn pg_lsn, OUT confirmed_flush_lsn pg_lsn, OUT wal_status text, OUT safe_wal_size bigint, OUT two_phase boolean, OUT inactive_since timestamptz, OUT conflicting boolean, OUT invalidation_reason text, OUT failover boolean, OUT synced boolean) → SETOF record`

例如 `SELECT pg_get_replication_slots() LIMIT 1`。

## pg_get_shmem_allocations

返回 get shmem allocations 的服务器目录信息。结果列见签名，依赖可见性、连接与服务器配置。

目录重载（参数 → 返回）

- `pg_get_shmem_allocations(OUT name text, OUT off bigint, OUT size bigint, OUT allocated_size bigint) → SETOF record`

例如 `SELECT pg_get_shmem_allocations() LIMIT 1`。

## pg_get_wait_events

返回 get wait events 的服务器目录信息。结果列见签名，依赖可见性、连接与服务器配置。

目录重载（参数 → 返回）

- `pg_get_wait_events(OUT type text, OUT name text, OUT description text) → SETOF record`

例如 `SELECT pg_get_wait_events() LIMIT 1`。

## pg_hba_file_rules

返回 hba file rules 的服务器目录信息。结果列见签名，依赖可见性、连接与服务器配置。

目录重载（参数 → 返回）

- `pg_hba_file_rules(OUT rule_number integer, OUT file_name text, OUT line_number integer, OUT type text, OUT database text[], OUT user_name text[], OUT address text, OUT netmask text, OUT auth_method text, OUT options text[], OUT error text) → SETOF record`

例如 `SELECT pg_hba_file_rules() LIMIT 1`。

## pg_ident_file_mappings

返回 ident file mappings 的服务器目录信息。结果列见签名，依赖可见性、连接与服务器配置。

目录重载（参数 → 返回）

- `pg_ident_file_mappings(OUT map_number integer, OUT file_name text, OUT line_number integer, OUT map_name text, OUT sys_name text, OUT pg_username text, OUT error text) → SETOF record`

例如 `SELECT pg_ident_file_mappings() LIMIT 1`。

## pg_indexam_progress_phasename

返回 indexam progress phasename 的服务器目录信息。结果列见签名，依赖可见性、连接与服务器配置。

目录重载（参数 → 返回）

- `pg_indexam_progress_phasename(oid, bigint) → text`

例如 `SELECT pg_indexam_progress_phasename(oid,2) FROM pg_am WHERE amname='btree'`。阶段号由具体索引访问方法定义。

## pg_lock_status

返回 lock status 的服务器目录信息。结果列见签名，依赖可见性、连接与服务器配置。

目录重载（参数 → 返回）

- `pg_lock_status(OUT locktype text, OUT database oid, OUT relation oid, OUT page integer, OUT tuple smallint, OUT virtualxid text, OUT transactionid xid, OUT classid oid, OUT objid oid, OUT objsubid smallint, OUT virtualtransaction text, OUT pid integer, OUT mode text, OUT granted boolean, OUT fastpath boolean, OUT waitstart timestamptz) → SETOF record`

例如 `SELECT pg_lock_status() LIMIT 1`。

## pg_prepared_statement

返回 prepared statement 的服务器目录信息。结果列见签名，依赖可见性、连接与服务器配置。

目录重载（参数 → 返回）

- `pg_prepared_statement(OUT name text, OUT statement text, OUT prepare_time timestamptz, OUT parameter_types regtype[], OUT result_types regtype[], OUT from_sql boolean, OUT generic_plans bigint, OUT custom_plans bigint) → SETOF record`

例如 `SELECT pg_prepared_statement() LIMIT 1`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/monitoring-stats.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

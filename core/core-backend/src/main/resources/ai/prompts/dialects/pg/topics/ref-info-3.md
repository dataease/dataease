# 角色、可见性与系统目录 · has_type_privilege 至 pg_control_checkpoint

> 查询数据库对象、权限、会话或服务器状态时读。

按当前连接角色解释可见性。对象参数优先显式转 regclass/regtype 等。获取源定义、统计或监控数据可能需要额外角色，记录也可能已被清除。

## has_type_privilege

测试当前或指定角色对 type 的请求权限，返回布尔值。

- `has_type_privilege([ user name or oid, ] type text or oid, privilege text) → boolean`

目录重载（参数 → 返回）

- `has_type_privilege(name, oid, text) → boolean`
- `has_type_privilege(name, text, text) → boolean`
- `has_type_privilege(oid, oid, text) → boolean`
- `has_type_privilege(oid, text) → boolean`
- `has_type_privilege(oid, text, text) → boolean`
- `has_type_privilege(text, text) → boolean`

例如 `SELECT has_type_privilege('integer','USAGE')`。

## icu_unicode_version

返回内置 Unicode 或 ICU 提供的 Unicode 版本。后者要求构建时带 ICU。

- `icu_unicode_version() → text`

目录重载（参数 → 返回）

- `icu_unicode_version() → text`

例如 `icu_unicode_version()`。

## inet_client_addr

返回连接客户端或服务器的地址或端口。本地域套接字连接可为 NULL。

- `inet_client_addr() → inet`

目录重载（参数 → 返回）

- `inet_client_addr() → inet`

例如 `inet_client_addr()`。

## inet_client_port

返回连接客户端或服务器的地址或端口。本地域套接字连接可为 NULL。

- `inet_client_port() → integer`

目录重载（参数 → 返回）

- `inet_client_port() → integer`

例如 `inet_client_port()`。

## inet_server_addr

返回连接客户端或服务器的地址或端口。本地域套接字连接可为 NULL。

- `inet_server_addr() → inet`

目录重载（参数 → 返回）

- `inet_server_addr() → inet`

例如 `inet_server_addr()`。

## inet_server_port

返回连接客户端或服务器的地址或端口。本地域套接字连接可为 NULL。

- `inet_server_port() → integer`

目录重载（参数 → 返回）

- `inet_server_port() → integer`

例如 `inet_server_port()`。

## makeaclitem

生成默认对象 ACL、将 ACL 数组展开为授权行，或构造单条 ACL 授权值。

- `makeaclitem(grantee oid, grantor oid, privileges text, is_grantable boolean) → aclitem`

目录重载（参数 → 返回）

- `makeaclitem(oid, oid, text, boolean) → aclitem`

例如 `SELECT makeaclitem(current_user::regrole,current_user::regrole,'SELECT',false)`。

## mxid_age

age / mxid_age，分别估算距离当前事务分配计数的 XID 年龄或 MultiXact 年龄，受回卷规则影响。

- `mxid_age(xid) → integer`

目录重载（参数 → 返回）

- `mxid_age(xid) → integer`

例如 `SELECT mxid_age('3'::xid)`。

## obj_description

读取目录对象、表列或共享对象上的注释。未设置可返回 NULL。

- `obj_description(object oid, catalog name) → text`
- `obj_description(object oid) → text`

目录重载（参数 → 返回）

- `obj_description(oid) → text`
- `obj_description(oid, name) → text`

例如 `SELECT obj_description('pg_class'::regclass,'pg_class')`。返回表的注释或 NULL。

## pg_available_wal_summaries

读取 WAL 汇总的区间、区块内容或汇总器进度。要求支持的服务配置及权限。

- `pg_available_wal_summaries()(tli bigint, start_lsn pg_lsn, end_lsn pg_lsn) → setof record`

目录重载（参数 → 返回）

- `pg_available_wal_summaries(OUT tli bigint, OUT start_lsn pg_lsn, OUT end_lsn pg_lsn) → SETOF record`

例如 `SELECT pg_available_wal_summaries() LIMIT 1`。

## pg_backend_pid

当前后端的进程 ID。

- `pg_backend_pid() → integer`

目录重载（参数 → 返回）

- `pg_backend_pid() → integer`

例如 `pg_backend_pid()`。

## pg_basetype

沿域类型解析至基础类型。

- `pg_basetype(regtype) → regtype`

目录重载（参数 → 返回）

- `pg_basetype(regtype) → regtype`

例如 `pg_basetype('integer'::regtype)`。

## pg_blocking_pids

列出阻塞目标后端取得锁或安全快照的进程 ID。

- `pg_blocking_pids(integer) → integer[]`

目录重载（参数 → 返回）

- `pg_blocking_pids(integer) → integer[]`

例如 `pg_blocking_pids(pg_backend_pid())`。

## pg_char_to_encoding

在 PostgreSQL 内部编码编号与标准名字间转换。

- `pg_char_to_encoding(encoding name) → integer`

目录重载（参数 → 返回）

- `pg_char_to_encoding(name) → integer`

例如 `pg_encoding_to_char(pg_char_to_encoding('UTF8'))`。

## pg_collation_is_visible

判断此类目录对象是否在当前 search_path 中可用未限定名称解析。

- `pg_collation_is_visible(collation oid) → boolean`

目录重载（参数 → 返回）

- `pg_collation_is_visible(oid) → boolean`

例如 `SELECT pg_collation_is_visible(oid) FROM pg_collation ORDER BY oid LIMIT 1`。

## pg_conf_load_time

pg_conf_load_time / pg_postmaster_start_time，分别返回配置最近加载时间、数据库主进程启动时间。

- `pg_conf_load_time() → timestamp with time zone`

目录重载（参数 → 返回）

- `pg_conf_load_time() → timestamptz`

例如 `pg_conf_load_time()`。

## pg_control_checkpoint

读取集群控制文件的 checkpoint 信息。限有相应权限的诊断。

- `pg_control_checkpoint() → record`

目录重载（参数 → 返回）

- `pg_control_checkpoint(OUT checkpoint_lsn pg_lsn, OUT redo_lsn pg_lsn, OUT redo_wal_file text, OUT timeline_id integer, OUT prev_timeline_id integer, OUT full_page_writes boolean, OUT next_xid text, OUT next_oid oid, OUT next_multixact_id xid, OUT next_multi_offset xid, OUT oldest_xid xid, OUT oldest_xid_dbid oid, OUT oldest_active_xid xid, OUT oldest_multi_xid xid, OUT oldest_multi_dbid oid, OUT oldest_commit_ts_xid xid, OUT newest_commit_ts_xid xid, OUT checkpoint_time timestamptz) → record`

例如 `SELECT pg_control_checkpoint()`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-info.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

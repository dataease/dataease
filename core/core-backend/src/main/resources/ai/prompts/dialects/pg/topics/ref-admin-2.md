# 存储、复制与配置诊断 · pg_logical_slot_peek_binary_changes 至 pg_read_binary_file

> 核对数据库存储、文件或复制状态的可见元数据时读。

仅当用户请求有关服务器元数据的诊断且有权限时选用。备库、主库、WAL 和监控角色提供的结果不同。普通业务查询优先使用已授权业务表。

## pg_logical_slot_peek_binary_changes

查看逻辑槽中的待解码变更而不消费，取决于复制权限、输出插件及可用日志。

- `pg_logical_slot_peek_binary_changes(slot_name name, upto_lsn pg_lsn, upto_nchanges integer, VARIADIC options text[])(lsn pg_lsn, xid xid, data bytea) → setof record`

目录重载（参数 → 返回）

- `pg_logical_slot_peek_binary_changes(slot_name name, upto_lsn pg_lsn, upto_nchanges integer, VARIADIC options text[] DEFAULT '{}'::text[], OUT lsn pg_lsn, OUT xid xid, OUT data bytea) → SETOF record`

## pg_logical_slot_peek_changes

查看逻辑槽中的待解码变更而不消费，取决于复制权限、输出插件及可用日志。

- `pg_logical_slot_peek_changes(slot_name name, upto_lsn pg_lsn, upto_nchanges integer, VARIADIC options text[])(lsn pg_lsn, xid xid, data text) → setof record`

目录重载（参数 → 返回）

- `pg_logical_slot_peek_changes(slot_name name, upto_lsn pg_lsn, upto_nchanges integer, VARIADIC options text[] DEFAULT '{}'::text[], OUT lsn pg_lsn, OUT xid xid, OUT data text) → SETOF record`

## pg_ls_archive_statusdir

管理诊断中，按服务器文件访问权限读取指定文件、目录元信息或日志路径。只接受经过授权的服务器诊断范围。

- `pg_ls_archive_statusdir()(name text, size bigint, modification timestamp with time zone) → setof record`

目录重载（参数 → 返回）

- `pg_ls_archive_statusdir(OUT name text, OUT size bigint, OUT modification timestamptz) → SETOF record`

## pg_ls_dir

管理诊断中，按服务器文件访问权限读取指定文件、目录元信息或日志路径。只接受经过授权的服务器诊断范围。

- `pg_ls_dir(dirname text [, missing_ok boolean, include_dot_dirs boolean ]) → setof text`

目录重载（参数 → 返回）

- `pg_ls_dir(text) → SETOF text`
- `pg_ls_dir(text, boolean, boolean) → SETOF text`

## pg_ls_logdir

管理诊断中，按服务器文件访问权限读取指定文件、目录元信息或日志路径。只接受经过授权的服务器诊断范围。

- `pg_ls_logdir()(name text, size bigint, modification timestamp with time zone) → setof record`

目录重载（参数 → 返回）

- `pg_ls_logdir(OUT name text, OUT size bigint, OUT modification timestamptz) → SETOF record`

## pg_ls_logicalmapdir

管理诊断中，按服务器文件访问权限读取指定文件、目录元信息或日志路径。只接受经过授权的服务器诊断范围。

- `pg_ls_logicalmapdir()(name text, size bigint, modification timestamp with time zone) → setof record`

目录重载（参数 → 返回）

- `pg_ls_logicalmapdir(OUT name text, OUT size bigint, OUT modification timestamptz) → SETOF record`

## pg_ls_logicalsnapdir

管理诊断中，按服务器文件访问权限读取指定文件、目录元信息或日志路径。只接受经过授权的服务器诊断范围。

- `pg_ls_logicalsnapdir()(name text, size bigint, modification timestamp with time zone) → setof record`

目录重载（参数 → 返回）

- `pg_ls_logicalsnapdir(OUT name text, OUT size bigint, OUT modification timestamptz) → SETOF record`

## pg_ls_replslotdir

管理诊断中，按服务器文件访问权限读取指定文件、目录元信息或日志路径。只接受经过授权的服务器诊断范围。

- `pg_ls_replslotdir(slot_name text)(name text, size bigint, modification timestamp with time zone) → setof record`

目录重载（参数 → 返回）

- `pg_ls_replslotdir(slot_name text, OUT name text, OUT size bigint, OUT modification timestamptz) → SETOF record`

## pg_ls_tmpdir

管理诊断中，按服务器文件访问权限读取指定文件、目录元信息或日志路径。只接受经过授权的服务器诊断范围。

- `pg_ls_tmpdir([ tablespace oid ])(name text, size bigint, modification timestamp with time zone) → setof record`

目录重载（参数 → 返回）

- `pg_ls_tmpdir(OUT name text, OUT size bigint, OUT modification timestamptz) → SETOF record`
- `pg_ls_tmpdir(tablespace oid, OUT name text, OUT size bigint, OUT modification timestamptz) → SETOF record`

## pg_ls_waldir

管理诊断中，按服务器文件访问权限读取指定文件、目录元信息或日志路径。只接受经过授权的服务器诊断范围。

- `pg_ls_waldir()(name text, size bigint, modification timestamp with time zone) → setof record`

目录重载（参数 → 返回）

- `pg_ls_waldir(OUT name text, OUT size bigint, OUT modification timestamptz) → SETOF record`

## pg_partition_ancestors

给出分区树根、所有上级或整棵树。输入须为已知分区关系。

- `pg_partition_ancestors(regclass) → setof regclass`

目录重载（参数 → 返回）

- `pg_partition_ancestors(partitionid regclass, OUT relid regclass) → SETOF regclass`

## pg_partition_root

给出分区树根、所有上级或整棵树。输入须为已知分区关系。

- `pg_partition_root(regclass) → regclass`

目录重载（参数 → 返回）

- `pg_partition_root(regclass) → regclass`

## pg_partition_tree

给出分区树根、所有上级或整棵树。输入须为已知分区关系。

- `pg_partition_tree(regclass)(relid regclass, parentrelid regclass, isleaf boolean, level integer) → setof record`

目录重载（参数 → 返回）

- `pg_partition_tree(rootrelid regclass, OUT relid regclass, OUT parentrelid regclass, OUT isleaf boolean, OUT level integer) → SETOF record`

## pg_read_binary_file

管理诊断中，按服务器文件访问权限读取指定文件、目录元信息或日志路径。只接受经过授权的服务器诊断范围。

- `pg_read_binary_file(filename text [, offset bigint, length bigint ] [, missing_ok boolean ]) → bytea`

目录重载（参数 → 返回）

- `pg_read_binary_file(text) → bytea`
- `pg_read_binary_file(text, bigint, bigint) → bytea`
- `pg_read_binary_file(text, bigint, bigint, boolean) → bytea`
- `pg_read_binary_file(text, boolean) → bytea`

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-admin.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

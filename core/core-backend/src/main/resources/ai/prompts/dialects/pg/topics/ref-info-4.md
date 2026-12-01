# 角色、可见性与系统目录 · pg_control_init 至 pg_get_functiondef

> 查询数据库对象、权限、会话或服务器状态时读。

按当前连接角色解释可见性。对象参数优先显式转 regclass/regtype 等。获取源定义、统计或监控数据可能需要额外角色，记录也可能已被清除。

## pg_control_init

读取集群控制文件的 init 信息。限有相应权限的诊断。

- `pg_control_init() → record`

目录重载（参数 → 返回）

- `pg_control_init(OUT max_data_alignment integer, OUT database_block_size integer, OUT blocks_per_segment integer, OUT wal_block_size integer, OUT bytes_per_wal_segment integer, OUT max_identifier_length integer, OUT max_index_columns integer, OUT max_toast_chunk_size integer, OUT large_object_chunk_size integer, OUT float8_pass_by_value boolean, OUT data_page_checksum_version integer) → record`

例如 `SELECT pg_control_init()`。

## pg_control_recovery

读取集群控制文件的 recovery 信息。限有相应权限的诊断。

- `pg_control_recovery() → record`

目录重载（参数 → 返回）

- `pg_control_recovery(OUT min_recovery_end_lsn pg_lsn, OUT min_recovery_end_timeline integer, OUT backup_start_lsn pg_lsn, OUT backup_end_lsn pg_lsn, OUT end_of_backup_record_required boolean) → record`

例如 `SELECT pg_control_recovery()`。

## pg_control_system

读取集群控制文件的 system 信息。限有相应权限的诊断。

- `pg_control_system() → record`

目录重载（参数 → 返回）

- `pg_control_system(OUT pg_control_version integer, OUT catalog_version_no integer, OUT system_identifier bigint, OUT pg_control_last_modified timestamptz) → record`

例如 `SELECT pg_control_system()`。

## pg_conversion_is_visible

判断此类目录对象是否在当前 search_path 中可用未限定名称解析。

- `pg_conversion_is_visible(conversion oid) → boolean`

目录重载（参数 → 返回）

- `pg_conversion_is_visible(oid) → boolean`

例如 `SELECT pg_conversion_is_visible(oid) FROM pg_conversion ORDER BY oid LIMIT 1`。

## pg_current_logfile

管理诊断中，按服务器文件访问权限读取指定文件、目录元信息或日志路径。只接受经过授权的服务器诊断范围。

- `pg_current_logfile([ text ]) → text`

目录重载（参数 → 返回）

- `pg_current_logfile() → text`
- `pg_current_logfile(text) → text`

例如 `SELECT pg_current_logfile()`。

## pg_current_snapshot

取得当前快照，txid 系列为早期兼容接口。

- `pg_current_snapshot() → pg_snapshot`

目录重载（参数 → 返回）

- `pg_current_snapshot() → pg_snapshot`

例如 `pg_current_snapshot()`。

## pg_current_xact_id_if_assigned

获取本事务已分配的 ID，尚未分配则返回 NULL。

- `pg_current_xact_id_if_assigned() → xid8`

目录重载（参数 → 返回）

- `pg_current_xact_id_if_assigned() → xid8`

例如 `pg_current_xact_id_if_assigned()`。

## pg_describe_object

在人读名称、结构化标识与目录对象地址（类 OID、对象 OID、子 ID）间转换。

- `pg_describe_object(classid oid, objid oid, objsubid integer) → text`

目录重载（参数 → 返回）

- `pg_describe_object(oid, oid, integer) → text`

例如 `SELECT * FROM pg_describe_object('pg_class'::regclass,'pg_class'::regclass,0)`。最后一个 0 指整张表，非列。

## pg_encoding_to_char

在 PostgreSQL 内部编码编号与标准名字间转换。

- `pg_encoding_to_char(encoding integer) → name`

目录重载（参数 → 返回）

- `pg_encoding_to_char(integer) → name`

例如 `pg_encoding_to_char(pg_char_to_encoding('UTF8'))`。

## pg_function_is_visible

判断此类目录对象是否在当前 search_path 中可用未限定名称解析。

- `pg_function_is_visible(function oid) → boolean`

目录重载（参数 → 返回）

- `pg_function_is_visible(oid) → boolean`

例如 `SELECT pg_function_is_visible(oid) FROM pg_proc ORDER BY oid LIMIT 1`。

## pg_get_catalog_foreign_keys

列出系统目录间的外键式参照元数据。

- `pg_get_catalog_foreign_keys()(fktable regclass, fkcols text[], pktable regclass, pkcols text[], is_array boolean, is_opt boolean) → setof record`

目录重载（参数 → 返回）

- `pg_get_catalog_foreign_keys(OUT fktable regclass, OUT fkcols text[], OUT pktable regclass, OUT pkcols text[], OUT is_array boolean, OUT is_opt boolean) → SETOF record`

例如 `SELECT * FROM pg_get_catalog_foreign_keys() LIMIT 1`。

## pg_get_constraintdef

根据对象 OID 反编译目录定义，返回可读的 SQL constraintdef。

- `pg_get_constraintdef(constraint oid [, pretty boolean ]) → text`

目录重载（参数 → 返回）

- `pg_get_constraintdef(oid) → text`
- `pg_get_constraintdef(oid, boolean) → text`

例如 `SELECT pg_get_constraintdef(oid) FROM pg_constraint LIMIT 1`。返回该对象定义的 SQL 文本。

## pg_get_expr

根据上下文关系反编译目录里已解析的表达式。输入来自相应系统目录。

- `pg_get_expr(expr pg_node_tree, relation oid [, pretty boolean ]) → text`

目录重载（参数 → 返回）

- `pg_get_expr(pg_node_tree, oid) → text`
- `pg_get_expr(pg_node_tree, oid, boolean) → text`

例如 `SELECT pg_get_expr(adbin,adrelid) FROM pg_attrdef LIMIT 1`。读取列默认值的表达式文本。

## pg_get_function_arguments

根据对象 OID 反编译目录定义，返回可读的 SQL function arguments。

- `pg_get_function_arguments(func oid) → text`

目录重载（参数 → 返回）

- `pg_get_function_arguments(oid) → text`

例如 `SELECT pg_get_function_arguments('lower(text)'::regprocedure)`。

## pg_get_function_identity_arguments

根据对象 OID 反编译目录定义，返回可读的 SQL function identity arguments。

- `pg_get_function_identity_arguments(func oid) → text`

目录重载（参数 → 返回）

- `pg_get_function_identity_arguments(oid) → text`

例如 `SELECT pg_get_function_identity_arguments('lower(text)'::regprocedure)`。

## pg_get_function_result

根据对象 OID 反编译目录定义，返回可读的 SQL function result。

- `pg_get_function_result(func oid) → text`

目录重载（参数 → 返回）

- `pg_get_function_result(oid) → text`

例如 `SELECT pg_get_function_result('lower(text)'::regprocedure)`。

## pg_get_functiondef

根据对象 OID 反编译目录定义，返回可读的 SQL functiondef。

- `pg_get_functiondef(func oid) → text`

目录重载（参数 → 返回）

- `pg_get_functiondef(oid) → text`

例如 `SELECT pg_get_functiondef('lower(text)'::regprocedure)`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-info.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

# 角色、可见性与系统目录 · has_foreign_data_wrapper_privilege 至 has_tablespace_privilege

> 查询数据库对象、权限、会话或服务器状态时读。

按当前连接角色解释可见性。对象参数优先显式转 regclass/regtype 等。获取源定义、统计或监控数据可能需要额外角色，记录也可能已被清除。

## has_foreign_data_wrapper_privilege

测试当前或指定角色对 foreign data wrapper 的请求权限，返回布尔值。

- `has_foreign_data_wrapper_privilege([ user name or oid, ] fdw text or oid, privilege text) → boolean`

目录重载（参数 → 返回）

- `has_foreign_data_wrapper_privilege(name, oid, text) → boolean`
- `has_foreign_data_wrapper_privilege(name, text, text) → boolean`
- `has_foreign_data_wrapper_privilege(oid, oid, text) → boolean`
- `has_foreign_data_wrapper_privilege(oid, text) → boolean`
- `has_foreign_data_wrapper_privilege(oid, text, text) → boolean`
- `has_foreign_data_wrapper_privilege(text, text) → boolean`

例如 `SELECT has_foreign_data_wrapper_privilege(oid,'USAGE') FROM pg_foreign_data_wrapper LIMIT 1`。

## has_function_privilege

测试当前或指定角色对 function 的请求权限，返回布尔值。

- `has_function_privilege([ user name or oid, ] function text or oid, privilege text) → boolean`

目录重载（参数 → 返回）

- `has_function_privilege(name, oid, text) → boolean`
- `has_function_privilege(name, text, text) → boolean`
- `has_function_privilege(oid, oid, text) → boolean`
- `has_function_privilege(oid, text) → boolean`
- `has_function_privilege(oid, text, text) → boolean`
- `has_function_privilege(text, text) → boolean`

例如 `SELECT has_function_privilege('abs(integer)', 'EXECUTE')`。

## has_language_privilege

测试当前或指定角色对 language 的请求权限，返回布尔值。

- `has_language_privilege([ user name or oid, ] language text or oid, privilege text) → boolean`

目录重载（参数 → 返回）

- `has_language_privilege(name, oid, text) → boolean`
- `has_language_privilege(name, text, text) → boolean`
- `has_language_privilege(oid, oid, text) → boolean`
- `has_language_privilege(oid, text) → boolean`
- `has_language_privilege(oid, text, text) → boolean`
- `has_language_privilege(text, text) → boolean`

例如 `SELECT has_language_privilege('sql','USAGE')`。

## has_parameter_privilege

测试当前或指定角色对 parameter 的请求权限，返回布尔值。

- `has_parameter_privilege([ user name or oid, ] parameter text, privilege text) → boolean`

目录重载（参数 → 返回）

- `has_parameter_privilege(name, text, text) → boolean`
- `has_parameter_privilege(oid, text, text) → boolean`
- `has_parameter_privilege(text, text) → boolean`

例如 `SELECT has_parameter_privilege('TimeZone','SET')`。

## has_schema_privilege

测试当前或指定角色对 schema 的请求权限，返回布尔值。

- `has_schema_privilege([ user name or oid, ] schema text or oid, privilege text) → boolean`

目录重载（参数 → 返回）

- `has_schema_privilege(name, oid, text) → boolean`
- `has_schema_privilege(name, text, text) → boolean`
- `has_schema_privilege(oid, oid, text) → boolean`
- `has_schema_privilege(oid, text) → boolean`
- `has_schema_privilege(oid, text, text) → boolean`
- `has_schema_privilege(text, text) → boolean`

例如 `SELECT has_schema_privilege('pg_catalog','USAGE')`。

## has_sequence_privilege

测试当前或指定角色对 sequence 的请求权限，返回布尔值。

- `has_sequence_privilege([ user name or oid, ] sequence text or oid, privilege text) → boolean`

目录重载（参数 → 返回）

- `has_sequence_privilege(name, oid, text) → boolean`
- `has_sequence_privilege(name, text, text) → boolean`
- `has_sequence_privilege(oid, oid, text) → boolean`
- `has_sequence_privilege(oid, text) → boolean`
- `has_sequence_privilege(oid, text, text) → boolean`
- `has_sequence_privilege(text, text) → boolean`

例如 `SELECT has_sequence_privilege('order_id_seq','USAGE')`。

## has_server_privilege

测试当前或指定角色对 server 的请求权限，返回布尔值。

- `has_server_privilege([ user name or oid, ] server text or oid, privilege text) → boolean`

目录重载（参数 → 返回）

- `has_server_privilege(name, oid, text) → boolean`
- `has_server_privilege(name, text, text) → boolean`
- `has_server_privilege(oid, oid, text) → boolean`
- `has_server_privilege(oid, text) → boolean`
- `has_server_privilege(oid, text, text) → boolean`
- `has_server_privilege(text, text) → boolean`

例如 `SELECT has_server_privilege(oid,'USAGE') FROM pg_foreign_server`。对已登记的外部服务器逐个判断本用户权限。

## has_table_privilege

测试当前或指定角色对 table 的请求权限，返回布尔值。

- `has_table_privilege([ user name or oid, ] table text or oid, privilege text) → boolean`

目录重载（参数 → 返回）

- `has_table_privilege(name, oid, text) → boolean`
- `has_table_privilege(name, text, text) → boolean`
- `has_table_privilege(oid, oid, text) → boolean`
- `has_table_privilege(oid, text) → boolean`
- `has_table_privilege(oid, text, text) → boolean`
- `has_table_privilege(text, text) → boolean`

例如 `SELECT has_table_privilege('pg_class'::regclass::oid, 'SELECT')`。

## has_tablespace_privilege

测试当前或指定角色对 tablespace 的请求权限，返回布尔值。

- `has_tablespace_privilege([ user name or oid, ] tablespace text or oid, privilege text) → boolean`

目录重载（参数 → 返回）

- `has_tablespace_privilege(name, oid, text) → boolean`
- `has_tablespace_privilege(name, text, text) → boolean`
- `has_tablespace_privilege(oid, oid, text) → boolean`
- `has_tablespace_privilege(oid, text) → boolean`
- `has_tablespace_privilege(oid, text, text) → boolean`
- `has_tablespace_privilege(text, text) → boolean`

例如 `SELECT has_tablespace_privilege('pg_default','CREATE')`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-info.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

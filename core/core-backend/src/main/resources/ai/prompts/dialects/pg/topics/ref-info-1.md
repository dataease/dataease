# 角色、可见性与系统目录 · acldefault 至 has_database_privilege

> 查询数据库对象、权限、会话或服务器状态时读。

按当前连接角色解释可见性。对象参数优先显式转 regclass/regtype 等。获取源定义、统计或监控数据可能需要额外角色，记录也可能已被清除。

## acldefault

生成默认对象 ACL、将 ACL 数组展开为授权行，或构造单条 ACL 授权值。

- `acldefault(type "char", ownerId oid) → aclitem[]`

目录重载（参数 → 返回）

- `acldefault("char", oid) → aclitem[]`

例如 `SELECT acldefault('r',current_user::regrole)`。

## aclexplode

生成默认对象 ACL、将 ACL 数组展开为授权行，或构造单条 ACL 授权值。

- `aclexplode(aclitem[])(grantor oid, grantee oid, privilege_type text, is_grantable boolean) → setof record`

目录重载（参数 → 返回）

- `aclexplode(acl aclitem[], OUT grantor oid, OUT grantee oid, OUT privilege_type text, OUT is_grantable boolean) → SETOF record`

例如 `SELECT aclexplode(acldefault('r',current_user::regrole)) LIMIT 1`。

## age

age / mxid_age，分别估算距离当前事务分配计数的 XID 年龄或 MultiXact 年龄，受回卷规则影响。

- `age(xid) → integer`

目录重载（参数 → 返回）

- `age(xid) → integer`

例如 `SELECT age('3'::xid)`。

## col_description

读取目录对象、表列或共享对象上的注释。未设置可返回 NULL。

- `col_description(table oid, column integer) → text`

目录重载（参数 → 返回）

- `col_description(oid, integer) → text`

例如 `SELECT col_description('pg_class'::regclass,1)`。没有列注释时返回 NULL。

## collation for

返回表达式实际使用的排序规则。

- `COLLATION FOR("any") → text`

## current_catalog

当前数据库名。

- `current_catalog → name`

例如 `current_database()`。

## current_database

当前数据库名。

- `current_database() → name`

目录重载（参数 → 返回）

- `current_database() → name`

例如 `current_database()`。

## current_query

取客户端发来的当前查询文本。

- `current_query() → text`

目录重载（参数 → 返回）

- `current_query() → text`

例如 `current_query()`。

## current_role

返回当前有效角色、会话发起角色或认证身份。CURRENT_ROLE 和 USER 同 CURRENT_USER。SYSTEM_USER 可因认证方式返回 NULL。

- `current_role → name`

例如 `current_role`。

## current_schema

取搜索路径中首个有效模式，或列出有效模式（可含隐式模式）。

- `current_schema → name`
- `current_schema() → name`

目录重载（参数 → 返回）

- `current_schema() → name`

例如 `SELECT current_schema`。

## current_schemas

取搜索路径中首个有效模式，或列出有效模式（可含隐式模式）。

- `current_schemas(include_implicit boolean) → name[]`

目录重载（参数 → 返回）

- `current_schemas(boolean) → name[]`

例如 `SELECT current_schemas(true)`。

## current_user

返回当前有效角色、会话发起角色或认证身份。CURRENT_ROLE 和 USER 同 CURRENT_USER。SYSTEM_USER 可因认证方式返回 NULL。

- `current_user → name`

目录重载（参数 → 返回）

- `current_user() → name`

例如 `current_user`。

## format_type

将类型 OID 和 typmod 转为 SQL 类型名。

- `format_type(type oid, typemod integer) → text`

目录重载（参数 → 返回）

- `format_type(oid, integer) → text`

例如 `format_type('integer'::regtype,NULL)`。

## has_any_column_privilege

测试当前或指定角色对 any column 的请求权限，返回布尔值。

- `has_any_column_privilege([ user name or oid, ] table text or oid, privilege text) → boolean`

目录重载（参数 → 返回）

- `has_any_column_privilege(name, oid, text) → boolean`
- `has_any_column_privilege(name, text, text) → boolean`
- `has_any_column_privilege(oid, oid, text) → boolean`
- `has_any_column_privilege(oid, text) → boolean`
- `has_any_column_privilege(oid, text, text) → boolean`
- `has_any_column_privilege(text, text) → boolean`

例如 `SELECT has_any_column_privilege('pg_class'::regclass::oid, 'SELECT')`。

## has_column_privilege

测试当前或指定角色对 column 的请求权限，返回布尔值。

- `has_column_privilege([ user name or oid, ] table text or oid, column text or smallint, privilege text) → boolean`

目录重载（参数 → 返回）

- `has_column_privilege(name, oid, smallint, text) → boolean`
- `has_column_privilege(name, oid, text, text) → boolean`
- `has_column_privilege(name, text, smallint, text) → boolean`
- `has_column_privilege(name, text, text, text) → boolean`
- `has_column_privilege(oid, oid, smallint, text) → boolean`
- `has_column_privilege(oid, oid, text, text) → boolean`
- `has_column_privilege(oid, smallint, text) → boolean`
- `has_column_privilege(oid, text, smallint, text) → boolean`
- `has_column_privilege(oid, text, text) → boolean`
- `has_column_privilege(oid, text, text, text) → boolean`
- `has_column_privilege(text, smallint, text) → boolean`
- `has_column_privilege(text, text, text) → boolean`

例如 `SELECT has_column_privilege('pg_class'::regclass::oid, 'oid', 'SELECT')`。

## has_database_privilege

测试当前或指定角色对 database 的请求权限，返回布尔值。

- `has_database_privilege([ user name or oid, ] database text or oid, privilege text) → boolean`

目录重载（参数 → 返回）

- `has_database_privilege(name, oid, text) → boolean`
- `has_database_privilege(name, text, text) → boolean`
- `has_database_privilege(oid, oid, text) → boolean`
- `has_database_privilege(oid, text) → boolean`
- `has_database_privilege(oid, text, text) → boolean`
- `has_database_privilege(text, text) → boolean`

例如 `SELECT has_database_privilege(current_database(), 'CONNECT')`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-info.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

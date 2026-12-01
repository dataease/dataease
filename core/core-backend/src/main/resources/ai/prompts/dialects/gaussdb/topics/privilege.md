# GaussDB 对象权限

> 确认当前用户或指定角色的对象读取权限时读。

例如 `has_table_privilege('pg_catalog.pg_class','SELECT')` 查询当前身份对该系统关系的 SELECT 权限。

### has_any_column_privilege

- `has_any_column_privilege(user, table, privilege)` → Boolean。按对象和权限种类返回判断，省略用户参数时检查当前用户。
- `has_any_column_privilege(table, privilege)` → Boolean。按对象和权限种类返回判断，省略用户参数时检查当前用户。

### has_any_privilege

- `has_any_privilege(user, privilege)` → Boolean。按对象和权限种类返回判断，省略用户参数时检查当前用户。

### has_cek_privilege

- `has_cek_privilege(user, cek, privilege)` → Boolean。按对象和权限种类返回判断，省略用户参数时检查当前用户。

### has_cmk_privilege

- `has_cmk_privilege(user, cmk, privilege)` → Boolean。按对象和权限种类返回判断，省略用户参数时检查当前用户。

### has_column_privilege

- `has_column_privilege(user, table, column, privilege)` → Boolean。按对象和权限种类返回判断，省略用户参数时检查当前用户。
- `has_column_privilege(table, column, privilege)` → Boolean。按对象和权限种类返回判断，省略用户参数时检查当前用户。

### has_database_privilege

- `has_database_privilege(user, database, privilege)` → Boolean。按对象和权限种类返回判断，省略用户参数时检查当前用户。
- `has_database_privilege(database, privilege)` → Boolean。按对象和权限种类返回判断，省略用户参数时检查当前用户。

### has_directory_privilege

- `has_directory_privilege(user, directory, privilege)` → Boolean。按对象和权限种类返回判断，省略用户参数时检查当前用户。
- `has_directory_privilege(directory, privilege)` → Boolean。按对象和权限种类返回判断，省略用户参数时检查当前用户。

### has_foreign_data_wrapper_privilege

- `has_foreign_data_wrapper_privilege(user, fdw, privilege)` → Boolean。按对象和权限种类返回判断，省略用户参数时检查当前用户。
- `has_foreign_data_wrapper_privilege(fdw, privilege)` → Boolean。按对象和权限种类返回判断，省略用户参数时检查当前用户。

### has_function_privilege

- `has_function_privilege(user, function, privilege)` → Boolean。按对象和权限种类返回判断，省略用户参数时检查当前用户。
- `has_function_privilege(function, privilege)` → Boolean。按对象和权限种类返回判断，省略用户参数时检查当前用户。

### has_language_privilege

- `has_language_privilege(user, language, privilege)` → Boolean。按对象和权限种类返回判断，省略用户参数时检查当前用户。
- `has_language_privilege(language, privilege)` → Boolean。按对象和权限种类返回判断，省略用户参数时检查当前用户。

### has_nodegroup_privilege

- `has_nodegroup_privilege(user, nodegroup, privilege)` → Boolean。按对象和权限种类返回判断，省略用户参数时检查当前用户。
- `has_nodegroup_privilege(nodegroup, privilege)` → Boolean。按对象和权限种类返回判断，省略用户参数时检查当前用户。

### has_schema_privilege

- `has_schema_privilege(user, schema, privilege)` → Boolean。按对象和权限种类返回判断，省略用户参数时检查当前用户。
- `has_schema_privilege(schema, privilege)` → Boolean。按对象和权限种类返回判断，省略用户参数时检查当前用户。

### has_server_privilege

- `has_server_privilege(user, server, privilege)` → Boolean。按对象和权限种类返回判断，省略用户参数时检查当前用户。
- `has_server_privilege(server, privilege)` → Boolean。按对象和权限种类返回判断，省略用户参数时检查当前用户。

### has_table_privilege

- `has_table_privilege(user, table, privilege)` → Boolean。按对象和权限种类返回判断，省略用户参数时检查当前用户。
- `has_table_privilege(table, privilege)` → Boolean。按对象和权限种类返回判断，省略用户参数时检查当前用户。

### has_tablespace_privilege

- `has_tablespace_privilege(user, tablespace, privilege)` → Boolean。按对象和权限种类返回判断，省略用户参数时检查当前用户。
- `has_tablespace_privilege(tablespace, privilege)` → Boolean。按对象和权限种类返回判断，省略用户参数时检查当前用户。

### pg_has_role

- `pg_has_role(user, role, privilege)` → Boolean。按对象和权限种类返回判断，省略用户参数时检查当前用户。
- `pg_has_role(role, privilege)` → Boolean。按对象和权限种类返回判断，省略用户参数时检查当前用户。

[华为云 GaussDB 集中式 V2.0-8.x · 访问权限查询函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2052.html)

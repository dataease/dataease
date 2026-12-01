# GaussDB 对象定义

> 查看对象类型、约束、索引和表定义时读。

例如 `pg_typeof(7::bigint)` 可验证类型转换后表达式的结果类型。

### collation

- `collation for (any)` → text。

### format_type

- `format_type(type_oid, typemod)` → text。

### getdistributekey

- `getdistributekey(table_name)`

### pg_check_authid

- `pg_check_authid(role_oid)` → Boolean。
- `pg_check_authid(role_id)` → text。

### pg_describe_object

- `pg_describe_object(catalog_id, object_id, object_sub_id)` → text。

### pg_extension_update_paths

- `pg_extension_update_paths(name)`

### pg_get_constraintdef

- `pg_get_constraintdef(constraint_oid)` → text。
- `pg_get_constraintdef(constraint_oid, pretty_bool)` → text。

### pg_get_expr

- `pg_get_expr(pg_node_tree, relation_oid)` → text。
- `pg_get_expr(pg_node_tree, relation_oid, pretty_bool)` → text。

### pg_get_function_arguments

- `pg_get_function_arguments(func_oid)` → text。

### pg_get_function_identity_arguments

- `pg_get_function_identity_arguments(func_oid)` → text。

### pg_get_function_result

- `pg_get_function_result(func_oid)` → text。

### pg_get_functiondef

- `pg_get_functiondef(func_oid)` → text。

### pg_get_indexdef

- `pg_get_indexdef(index_oid)` → text。
- `pg_get_indexdef(index_oid, dump_schema_only)` → text。
- `pg_get_indexdef(index_oid, column_no, pretty_bool)` → text。

### pg_get_keywords

- `pg_get_keywords()` → setof record。

### pg_get_serial_sequence

- `pg_get_serial_sequence(tablename, colname)` → text。

### pg_get_tabledef

- `pg_get_tabledef(table_oid)` → text。
- `pg_get_tabledef(table_name)` → text。

### pg_get_userbyid

- `pg_get_userbyid(role_oid)` → name。

### pg_get_viewdef

- `pg_get_viewdef(view_name)` → text。
- `pg_get_viewdef(view_name, pretty_bool)` → text。
- `pg_get_viewdef(view_oid)` → text。
- `pg_get_viewdef(view_oid, pretty_bool)` → text。
- `pg_get_viewdef(view_oid, wrap_column_int)` → text。

### pg_options_to_table

- `pg_options_to_table(reloptions)` → setof record。

### pg_sequence_parameters

- `pg_sequence_parameters(sequence_oid)` → int16, int16, int16, int16, Boolean。

### pg_tablespace_databases

- `pg_tablespace_databases(tablespace_oid)` → setof oid。

### pg_tablespace_location

- `pg_tablespace_location(tablespace_oid)` → text。

### pg_typeof

- `pg_typeof(any)` → regtype。读取解析后的表达式类型。 例如 `pg_typeof(42::bigint)`。

[华为云 GaussDB 集中式 V2.0-8.x · 系统表信息函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2054.html)

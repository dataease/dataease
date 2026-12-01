# GaussDB 模式可见性

> 检查搜索路径是否能解析指定对象时读。

例如 `pg_table_is_visible('pg_catalog.pg_class'::regclass)` 查询该表在当前搜索路径中的可见性。

### pg_collation_is_visible

- `pg_collation_is_visible(collation_oid)` → Boolean。按当前搜索路径检查对象 OID 的可见性；可见性与访问权限分别判断。

### pg_conversion_is_visible

- `pg_conversion_is_visible(conversion_oid)` → Boolean。按当前搜索路径检查对象 OID 的可见性；可见性与访问权限分别判断。

### pg_function_is_visible

- `pg_function_is_visible(function_oid)` → Boolean。按当前搜索路径检查对象 OID 的可见性；可见性与访问权限分别判断。

### pg_opclass_is_visible

- `pg_opclass_is_visible(opclass_oid)` → Boolean。按当前搜索路径检查对象 OID 的可见性；可见性与访问权限分别判断。

### pg_operator_is_visible

- `pg_operator_is_visible(operator_oid)` → Boolean。按当前搜索路径检查对象 OID 的可见性；可见性与访问权限分别判断。

### pg_opfamily_is_visible

- `pg_opfamily_is_visible(opclass_oid)` → Boolean。按当前搜索路径检查对象 OID 的可见性；可见性与访问权限分别判断。

### pg_table_is_visible

- `pg_table_is_visible(table_oid)` → Boolean。按当前搜索路径检查对象 OID 的可见性；可见性与访问权限分别判断。

### pg_ts_config_is_visible

- `pg_ts_config_is_visible(config_oid)` → Boolean。按当前搜索路径检查对象 OID 的可见性；可见性与访问权限分别判断。

### pg_ts_dict_is_visible

- `pg_ts_dict_is_visible(dict_oid)` → Boolean。按当前搜索路径检查对象 OID 的可见性；可见性与访问权限分别判断。

### pg_ts_parser_is_visible

- `pg_ts_parser_is_visible(parser_oid)` → Boolean。按当前搜索路径检查对象 OID 的可见性；可见性与访问权限分别判断。

### pg_ts_template_is_visible

- `pg_ts_template_is_visible(template_oid)` → Boolean。按当前搜索路径检查对象 OID 的可见性；可见性与访问权限分别判断。

### pg_type_is_visible

- `pg_type_is_visible(type_oid)` → Boolean。按当前搜索路径检查对象 OID 的可见性；可见性与访问权限分别判断。

[华为云 GaussDB 集中式 V2.0-8.x · 模式可见性查询函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2053.html)

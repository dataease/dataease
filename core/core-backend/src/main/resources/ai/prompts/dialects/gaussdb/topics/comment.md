# GaussDB 对象注释

> 通过对象标识符查列或表的说明时读。

例如 `col_description('pg_catalog.pg_class'::regclass,1)` 查第一列的注释，未写注释时可为 NULL。

### col_description

- `col_description(table_oid, column_number)` → text。

### obj_description

- `obj_description(object_oid, catalog_name)` → text。
- `obj_description(object_oid)` → text。

### shobj_description

- `shobj_description(object_oid, catalog_name)` → text。

[华为云 GaussDB 集中式 V2.0-8.x · 注释信息函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2055.html)

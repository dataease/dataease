# GaussDB 对象大小

> 按对象计算字节数或显示可读大小时读。

例如 `pg_size_pretty(pg_total_relation_size('orders'::regclass))` 展示含索引在内的表占用空间。

### datalength

- `datalength(any)` → int。

### get_db_source_datasize

- `get_db_source_datasize()` → bigint。

### pg_column_size

- `pg_column_size(any)` → int。

### pg_database_size

- `pg_database_size(oid)` → bigint。
- `pg_database_size(name)` → bigint。

### pg_indexes_size

- `pg_indexes_size(regclass)` → bigint。

### pg_partition_indexes_size

- `pg_partition_indexes_size(oid, oid)` → bigint。
- `pg_partition_indexes_size(text, text)` → bigint。

### pg_partition_size

- `pg_partition_size(oid, oid)` → bigint。
- `pg_partition_size(text, text)` → bigint。

### pg_relation_size

- `pg_relation_size(oid)` → bigint。
- `pg_relation_size(text)` → bigint。
- `pg_relation_size(relation regclass, fork text)` → bigint。
- `pg_relation_size(relation regclass)` → bigint。

### pg_size_pretty

- `pg_size_pretty(bigint)` → text。
- `pg_size_pretty(numeric)` → text。

### pg_table_size

- `pg_table_size(regclass)` → bigint。

### pg_tablespace_size

- `pg_tablespace_size(oid)` → bigint。
- `pg_tablespace_size(name)` → bigint。

### pg_total_relation_size

- `pg_total_relation_size(oid)` → bigint。
- `pg_total_relation_size(regclass)` → bigint。
- `pg_total_relation_size(text)` → bigint。

[华为云 GaussDB 集中式 V2.0-8.x · 数据库对象尺寸函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2059.html)

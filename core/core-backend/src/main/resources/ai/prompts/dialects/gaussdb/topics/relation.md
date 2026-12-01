# GaussDB 对象位置

> 核对数据库对象和文件节点的对应关系时读。

例如 `SELECT pg_relation_filenode('orders'::regclass)` 取得本库现有表的文件节点 OID。

### pg_filenode_relation

- `pg_filenode_relation(tablespace oid, filenode oid)` → regclass。

### pg_partition_filenode

- `pg_partition_filenode(partition_oid)` → oid。

### pg_partition_filepath

- `pg_partition_filepath(partition_oid)` → text。

### pg_relation_filenode

- `pg_relation_filenode(relation regclass)` → oid。

### pg_relation_filepath

- `pg_relation_filepath(relation regclass)` → text。

[华为云 GaussDB 集中式 V2.0-8.x · 数据库对象位置函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2060.html)

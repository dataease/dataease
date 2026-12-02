# 表值函数 table · catalogs 至 partitions

> 在 Apache Doris 3.x 查询 表值函数 table 的参数、写法或返回值时读。

### catalogs

`CATALOGS()`

读取当前连接有权查看的 Catalog 元数据。

### hudi-meta

`HUDI_META("table" = "catalog.database.table", "query_type" = "timeline")`

通过已配置的 Hudi Catalog 读取指定表的时间线。

### iceberg-meta

`ICEBERG_META("table" = "catalog.database.table", "query_type" = "snapshots")`

通过已配置的 Iceberg Catalog 枚举指定表的快照。

### mv_infos

`MV_INFOS("database" = "db_name")`

读取指定库中异步物化视图的元数据。

### numbers

`NUMBERS("number" = "row_count" [, "const_value" = "value"])`

返回 number 列，不指定常量时从 0 开始。示例生成 0、1、2。

示例 `SELECT number FROM NUMBERS("number" = "3") ORDER BY number`

### partition-values

`PARTITION_VALUES("catalog" = "catalog_name", "database" = "db_name", "table" = "table_name")`

读取支持该表值函数的外表的分区列取值。

### partitions

`PARTITIONS("catalog" = "catalog_name", "database" = "db_name", "table" = "table_name")`

读取授权表的分区元数据。

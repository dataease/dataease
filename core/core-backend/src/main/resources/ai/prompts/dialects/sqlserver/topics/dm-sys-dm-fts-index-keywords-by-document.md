# 动态管理函数与诊断行集（sys.dm_fts_index_keywords_by_document 至 sys.dm_sql_referencing_entities）

> 查看数据库范围内的执行、索引、存储或性能诊断行集时读。

```sql
SELECT name, system_type_name
FROM sys.dm_exec_describe_first_result_set(N'SELECT CAST(7 AS int) AS n', NULL, 0)
```

预期返回列名 n、类型 int。动态管理函数位于 sys 架构，权限随函数和版本变化。2022 对部分实例诊断要求 VIEW SERVER PERFORMANCE STATE，数据库级函数另有相应权限。传入经核对的数据库、对象或计划标识，避免将未找到的 NULL 当作通配符。

## sys.dm_fts_index_keywords_by_document

`sys.dm_fts_index_keywords_by_document ( DB_ID('database_name') , OBJECT_ID('table_name') )`

表值函数。Returns information about the document-level content of a full-text index associated with the specified table.

## sys.dm_fts_index_keywords_by_property

`sys.dm_fts_index_keywords_by_property ( DB_ID('database_name') , OBJECT_ID('table_name') )`

表值函数。Returns all property-related content in the full-text index of a given table.

## sys.dm_fts_index_keywords_position_by_document

`sys.dm_fts_index_keywords_position_by_document ( DB_ID('database_name') , OBJECT_ID('table_name') )`

表值函数。Returns keyword positional information in the indexed documents.

## sys.dm_fts_index_keywords

`sys.dm_fts_index_keywords ( DB_ID('database_name') , OBJECT_ID('table_name') )`

表值函数。Returns information about the content of a full-text index for the specified table.

## sys.dm_fts_parser

`sys.dm_fts_parser ( 'query_string' , lcid , stoplist_id , accent_sensitivity )`

表值函数。Returns the final tokenization result after applying a given word breaker, thesaurus, and stoplist combination to a query string input.

## sys.dm_io_virtual_file_stats

`sys.dm_io_virtual_file_stats ( { database_id | NULL } , { file_id | NULL } )`

表值函数。Returns I/O statistics for data and log files.

## sys.dm_os_volume_stats

`sys.dm_os_volume_stats (database_id , file_id)`

表值函数。Returns information about the operating system volume (directory) on which the specified databases and files are stored in SQL Server.

## sys.dm_sql_referenced_entities

`sys.dm_sql_referenced_entities ( ' [ schema_name. ] referencing_entity_name ' , ' <referencing_class> ' ) <referencing_class> ::= { OBJECT | DATABASE_DDL_TRIGGER | SERVER_DDL_TRIGGER }`

表值函数。Returns one row for each user-defined entity that is referenced by name in the definition of the specified referencing entity in SQL Server.

## sys.dm_sql_referencing_entities

`sys.dm_sql_referencing_entities ( ' schema_name.referenced_entity_name ' , ' <referenced_class> ' ) <referenced_class> ::= { OBJECT | TYPE | XML_SCHEMA_COLLECTION | PARTITION_FUNCTION }`

表值函数。Returns one row for each entity in the current database that references another user-defined entity by name.

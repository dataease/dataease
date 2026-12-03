# 动态管理函数与诊断行集（sys.dm_db_objects_disabled_on_compatibility_level_change 至 sys.dm_exec_xml_handles）

> 查看数据库范围内的执行、索引、存储或性能诊断行集时读。

```sql
SELECT name, system_type_name
FROM sys.dm_exec_describe_first_result_set(N'SELECT CAST(7 AS int) AS n', NULL, 0)
```

预期返回列名 n、类型 int。动态管理函数位于 sys 架构，权限随函数和版本变化。2022 对部分实例诊断要求 VIEW SERVER PERFORMANCE STATE，数据库级函数另有相应权限。传入经核对的数据库、对象或计划标识，避免将未找到的 NULL 当作通配符。

## sys.dm_db_objects_disabled_on_compatibility_level_change

`sys.dm_db_objects_disabled_on_compatibility_level_change ( compatibility_level )`

表值函数。Lists the indexes and constraints that will be disabled as a result of changing compatibility level in SQL Server.

## sys.dm_cryptographic_provider_algorithms

`sys.dm_cryptographic_provider_algorithms ( provider_id )`

表值函数。Returns the algorithms supported by an Extensible Key Management (EKM) provider.

## sys.dm_cryptographic_provider_keys

`sys.dm_cryptographic_provider_keys(provider_id)`

表值函数。Returns information about the keys provided by a Extensible Key Management (EKM) provider.

## sys.dm_cryptographic_provider_sessions

`sys.dm_cryptographic_provider_sessions(session_identifier)`

表值函数。Returns information about open sessions for a cryptographic provider.

## sys.dm_db_incremental_stats_properties

`sys.dm_db_incremental_stats_properties (object_id, stats_id)`

表值函数。Returns properties of incremental statistics for the specified database object (table) in the current SQL Server database.

## sys.dm_db_index_operational_stats

`sys.dm_db_index_operational_stats ( { database_id | NULL | 0 | DEFAULT } , { object_id | NULL | 0 | DEFAULT } , { index_id | 0 | NULL | -1 | DEFAULT } , { partition_number | NULL | 0 | DEFAULT } )`

表值函数。Returns the lower level data access, locking, and latching statistics for each partition of a table or index in a database.

## sys.dm_db_index_physical_stats

`sys.dm_db_index_physical_stats ( { database_id | NULL | 0 | DEFAULT } , { object_id | NULL | 0 | DEFAULT } , { index_id | NULL | 0 | -1 | DEFAULT } , { partition_number | NULL | 0 | DEFAULT } , { mode | NULL | DEFAULT } )`

表值函数。Returns size and fragmentation information for the data and indexes of the specified table or view in the SQL Server.

## sys.dm_db_log_info

`sys.dm_db_log_info ( database_id )`

表值函数。Returns virtual log file (VLF) information of the transaction log.

## sys.dm_db_log_stats

`sys.dm_db_log_stats ( database_id )`

表值函数。The sys.dm_db_log_stats dynamic management function returns summary level attributes and information on transaction log files of databases.

## sys.dm_db_missing_index_columns

`sys.dm_db_missing_index_columns(index_handle)`

表值函数。Returns information about database table columns that are missing an index.

## sys.dm_db_page_info

`sys.dm_db_page_info ( DatabaseId , FileId , PageId , Mode )`

表值函数。Returns information about a page in a database.

## sys.dm_db_stats_histogram

`sys.dm_db_stats_histogram (object_id , stats_id)`

表值函数。Returns the statistics histogram for the specified database object (table or indexed view) in the current SQL Server database.

## sys.dm_db_stats_properties

`sys.dm_db_stats_properties (object_id, stats_id)`

表值函数。The sys.dm_db_stats_properties dynamic management function returns statistics for the specified database object in the current database.

## sys.dm_exec_cached_plan_dependent_objects

`sys.dm_exec_cached_plan_dependent_objects(plan_handle)`

表值函数。Returns a row for each SQL Server execution plan, common language runtime (CLR) execution plan, and cursor associated with a plan.

## sys.dm_exec_cursors

`sys.dm_exec_cursors(session_id)`

表值函数。Returns information about the cursors that are open in various databases.

## sys.dm_exec_describe_first_result_set_for_object

`sys.dm_exec_describe_first_result_set_for_object ( @object_id , @include_browse_information )`

表值函数。This dynamic management function takes an @object_id as a parameter and describes the first result metadata for the module with that ID.

## sys.dm_exec_describe_first_result_set

`sys.dm_exec_describe_first_result_set(@tsql , @params , @include_browse_information)`

表值函数。This dynamic management function takes a SQL Server statement as a parameter and returns the metadata for the first result set of the statement.

## sys.dm_exec_input_buffer

`sys.dm_exec_input_buffer ( session_id , request_id )`

表值函数。Returns information about statements submitted to an instance of SQL Server.

## sys.dm_exec_plan_attributes

`sys.dm_exec_plan_attributes ( plan_handle )`

表值函数。Returns one row per plan attribute for the plan specified by the plan handle.

## sys.dm_exec_query_plan_stats

`sys.dm_exec_query_plan_stats ( plan_handle )`

表值函数。Returns the equivalent of the last known actual execution plan for a previously cached query plan.

## sys.dm_exec_query_plan

`sys.dm_exec_query_plan(plan_handle)`

表值函数。The sys.dm_exec_query_plan dynamic management function returns the Showplan in XML format for the batch specified by the plan handle.

## sys.dm_exec_query_statistics_xml

`sys.dm_exec_query_statistics_xml(session_id)`

表值函数。Returns query execution plan for in-flight requests.

## sys.dm_exec_sql_text

`sys.dm_exec_sql_text(sql_handle | plan_handle)`

表值函数。Returns the text of the SQL batch that is identified by the specified sql_handle.

## sys.dm_exec_text_query_plan

`sys.dm_exec_text_query_plan ( plan_handle , { statement_start_offset | 0 | DEFAULT } , { statement_end_offset | -1 | DEFAULT } )`

表值函数。Returns the Showplan in text format for a SQL Server batch or for a specific statement within the batch.

## sys.dm_exec_xml_handles

`sys.dm_exec_xml_handles(session_id)`

表值函数。Returns information about active handles that have been opened by sp_xml_preparedocument.

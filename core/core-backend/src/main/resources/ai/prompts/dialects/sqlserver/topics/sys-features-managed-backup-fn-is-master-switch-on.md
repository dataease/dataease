# 组件函数与系统行集（managed_backup.fn_is_master_switch_on 至 sys.fn_hadr_distributed_ag_database_replica）

> 查询已启用的全文、语义、CDC、变更跟踪、可用性组、托管备份或系统目录时读。

```sql
SELECT permission_name FROM sys.fn_builtin_permissions('DATABASE')
WHERE permission_name = 'CONNECT'
```

返回数据库权限词汇中的 CONNECT。CDC、变更跟踪、全文/语义索引、FILESTREAM、托管备份、跟踪、扩展事件和可用性组均以实际部署的组件、已授权对象与读取权限为前提。表值函数放在 FROM/APPLY。

## managed_backup.fn_is_master_switch_on

`managed_backup.fn_is_master_switch_on ()`

Returns the state of the SQL Server operations on the instance of SQL Server. 返回类型 bit。

## PathName

`column_name.PathName ( @option [ , use_replica_computer_name ] )`

Returns the path of a FILESTREAM binary large object (BLOB). 返回类型 nvarchar(max)。

## semantickeyphrasetable

`SEMANTICKEYPHRASETABLE ( table, { column | (column_list) | * } [ , source_key ] )`

Returns a table with zero, one, or more rows for key phrases associated with the specified columns in the specified table.

## semanticsimilaritydetailstable

`SEMANTICSIMILARITYDETAILSTABLE ( table, source_column, source_key, matched_column, matched_key )`

Returns a table of zero, one, or more rows of key phrases that are common across two documents (a source document and a matched document) whose content is semantically similar.

## semanticsimilaritytable

`SEMANTICSIMILARITYTABLE ( table , { column | (column_list) | * } , source_key )`

Returns a table of zero, one, or more rows for documents whose content in the specified columns is semantically similar to a specified document.

## snapshots.fn_trace_getdata

`snapshots.fn_trace_gettable ( trace_info_id, start_time, end_time )`

This function returns all the events captured for the specified trace.

## sys.fn_all_changes_<capture_instance>

`fn_all_changes_<capture_instance> ('start_time' ,'end_time', '<row_filter_option>' ) <capture_instance> ::= The name of the capture instance. <row_filter_option> ::= { all | all update old }`

Wrappers for the all changes query functions.

## sys.fn_builtin_permissions

`sys.fn_builtin_permissions ( [ DEFAULT | NULL ] | empty_string | '<securable_class>' } ) <securable_class> ::= APPLICATION ROLE | ASSEMBLY | ASYMMETRIC KEY | AVAILABILITY GROUP | CERTIFICATE | CONTRACT | DATABASE | DATABASE SCOPED CREDENTIAL | ENDPOINT | FULLTEXT CATALOG | FULLTEXT STOPLIST | LOGIN | MESSAGE TYPE | OBJECT | REMOTE SERVICE BINDING | ROLE | ROUTE | SCHEMA | SEARCH PROPERTY LIST | SERVER | SERVER ROLE | SERVICE | SYMMETRIC KEY | TYPE | USER | XML SCHEMA COLLECTION`

Returns a description of the built in permissions hierarchy of the server.

## sys.fn_cdc_decrement_lsn

`sys.fn_cdc_decrement_lsn ( lsn_value )`

Returns the previous log sequence number (LSN) in the sequence based upon the specified LSN. 返回类型 binary(10)。

## sys.fn_cdc_get_column_ordinal

`sys.fn_cdc_get_column_ordinal ( 'capture_instance','column_name')`

Returns the column ordinal of the specified column as it appears in the change table associated with the specified capture instance. 返回类型 int。

## sys.fn_cdc_get_max_lsn

`sys.fn_cdc_get_max_lsn ()`

Returns the maximum log sequence number (LSN) from the start_lsn column in the cdc.lsn_time_mapping system table. 返回类型 binary(10)。

## sys.fn_cdc_get_min_lsn

`sys.fn_cdc_get_min_lsn ( 'capture_instance_name' )`

Returns the start_lsn column value for the specified capture instance from the cdc.change_tables system table. 返回类型 binary(10)。

## sys.fn_cdc_has_column_changed

`sys.fn_cdc_has_column_changed ( 'capture_instance','column_name' , update_mask )`

Identifies whether the specified update mask indicates that the specified column has been updated in the associated change row. 返回类型 bit。

## sys.fn_cdc_increment_lsn

`sys.fn_cdc_increment_lsn ( lsn_value )`

Returns the next log sequence number (LSN) in the sequence based upon the specified LSN. 返回类型 binary(10)。

## sys.fn_cdc_is_bit_set

`sys.fn_cdc_is_bit_set ( position , update_mask )`

Indicates whether a captured column has been updated by checking whether its ordinal position is set within a provided bitmask. 返回类型 bit。

## sys.fn_cdc_map_lsn_to_time

`sys.fn_cdc_map_lsn_to_time ( lsn_value )`

Returns the date and time value from the tran_end_time column in the cdc.lsn_time_mapping system table for the specified log sequence number (LSN). 返回类型 datetime。

## sys.fn_cdc_map_time_to_lsn

`sys.fn_cdc_map_time_to_lsn ( '<relational_operator>', tracking_time ) <relational_operator> ::= { largest less than | largest less than or equal | smallest greater than | smallest greater than or equal }`

Returns the log sequence number (LSN) value from the start_lsn column in the cdc.lsn_time_mapping system table for the specified time. 返回类型 binary(10)。

## sys.fn_check_object_signatures

`fn_ check_object_signatures ( { '@class' } , { @thumbprint } )`

Returns a list of all signable objects and indicates whether an object is signed by a specified certificate or asymmetric key.

## sys.fn_db_backup_file_snapshots

`sys.fn_db_backup_file_snapshots [ ( database_name ) ]`

Returns Azure snapshots associated with the database files.

## sys.fn_get_audit_file

`fn_get_audit_file ( file_pattern , { default | initial_file_name | NULL } , { default | audit_record_offset | NULL } )`

Returns information from an audit file created by a server audit in SQL Server.

## sys.fn_get_sql

`sys.fn_get_sql ( SqlHandle )`

Returns the text of the SQL statement for the specified SQL handle.

## sys.fn_hadr_backup_is_preferred_replica

`sys.fn_hadr_backup_is_preferred_replica ( 'dbname' )`

Used to determine if the current replica is the preferred backup replica. 返回类型 bit。

## sys.fn_hadr_distributed_ag_database_replica

`sys.fn_hadr_distributed_ag_database_replica( lag_Id, database_id )`

Used to map a database in a distributed availability group to the database in the local availability group.

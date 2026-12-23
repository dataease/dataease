# 组件函数与系统行集（sys.fn_hadr_distributed_ag_replica 至 sys.fn_xe_file_target_read_file）

> 查询已启用的全文、语义、CDC、变更跟踪、可用性组、托管备份或系统目录时读。

```sql
SELECT permission_name FROM sys.fn_builtin_permissions('DATABASE')
WHERE permission_name = 'CONNECT'
```

返回数据库权限词汇中的 CONNECT。CDC、变更跟踪、全文/语义索引、FILESTREAM、托管备份、跟踪、扩展事件和可用性组均以实际部署的组件、已授权对象与读取权限为前提。表值函数放在 FROM/APPLY。

## sys.fn_hadr_distributed_ag_replica

`sys.fn_hadr_distributed_ag_replica( lag_Id, replica_id )`

Used to map a replica in a distributed availability group to the local availability group.

## sys.fn_hadr_is_primary_replica

`sys.fn_hadr_is_primary_replica ( 'dbname' )`

Used to determine if the current replica is the primary replica. 返回类型 bit。

## sys.fn_helpcollations

`fn_helpcollations ()`

Returns a list of all supported collations.

## sys.fn_listextendedproperty

`fn_listextendedproperty ( { default | 'property_name' | NULL } , { default | 'level0_object_type' | NULL } , { default | 'level0_object_name' | NULL } , { default | 'level1_object_type' | NULL } , { default | 'level1_object_name' | NULL } , { default | 'level2_object_type' | NULL } , { default | 'level2_object_name' | NULL } )`

Returns extended property values of database objects.

## sys.fn_MSxe_read_event_stream

`sys.fn_MSxe_read_event_stream ( source , source_option )`

sys.fn_MSxe_read_event_stream returns binary data for internal use by the QueryableXEventData .NET class.

## sys.fn_my_permissions

`fn_my_permissions ( securable , 'securable_class' )`

Returns a list of the permissions effectively granted to the principal on a securable.

## sys.fn_net_changes_<capture_instance>

`fn_net_changes_<capture_instance> ('start_time', 'end_time', '<row_filter_option>' ) <capture_instance> ::= The name of the capture instance. <row_filter_option> ::= { all | all with mask | all with merge }`

Wrappers for the net changes query functions.

## sys.fn_PageResCracker

`sys.fn_PageResCracker ( page_resource )`

Returns the db_id, file_id, and page_id for the given page_resource value.

## sys.fn_servershareddrives

`fn_servershareddrives()`

Returns the names of shared drives used by the clustered server.

## sys.fn_stmt_sql_handle_from_sql_stmt

`sys.fn_stmt_sql_handle_from_sql_stmt ( N'query_sql_text' , [ query_param_type ] ) [ ; ]`

Gets the stmt_sql_handle for a SQL Server statement under the given parameterization type (simple or forced).

## sys.fn_trace_geteventinfo

`fn_trace_geteventinfo ( trace_id )`

Returns information about an event being traced.

## sys.fn_trace_getfilterinfo

`fn_trace_getfilterinfo ( trace_id )`

Returns information about the filters applied to a specified trace.

## sys.fn_trace_getinfo

`sys.fn_trace_getinfo ( { trace_id | NULL | 0 | DEFAULT } )`

Returns information about a specified trace or all existing traces.

## sys.fn_trace_gettable

`fn_trace_gettable ( 'filename' , number_files )`

Returns the content of one or more trace files in tabular form.

## sys.fn_translate_permissions

`sys.fn_translate_permissions ( level , perms )`

Translates the permissions bitmask returned by SQL Trace into a table of permissions names. 返回类型 table。

## sys.fn_validate_plan_guide

`sys.fn_validate_plan_guide ( plan_guide_id )`

Verifies the validity of the specified plan guide.

## sys.fn_virtualfilestats

`fn_virtualfilestats ( { database_id | NULL } , { file_id | NULL } )`

Returns I/O statistics for database files, including log files.

## sys.fn_virtualservernodes

`fn_virtualservernodes()`

Returns a list of failover clustered instance nodes on which an instance of SQL Server can run.

## sys.fn_xe_file_target_read_file

`sys.fn_xe_file_target_read_file ( path , mdpath , initial_file_name , initial_offset )`

Reads the event log XEL files created by the Extended Events event_file target.

# 组件函数与系统行集（cdc.fn_cdc_get_all_changes_<capture_instance> 至 managed_backup.fn_get_parameter）

> 查询已启用的全文、语义、CDC、变更跟踪、可用性组、托管备份或系统目录时读。

```sql
SELECT permission_name FROM sys.fn_builtin_permissions('DATABASE')
WHERE permission_name = 'CONNECT'
```

返回数据库权限词汇中的 CONNECT。CDC、变更跟踪、全文/语义索引、FILESTREAM、托管备份、跟踪、扩展事件和可用性组均以实际部署的组件、已授权对象与读取权限为前提。表值函数放在 FROM/APPLY。

## cdc.fn_cdc_get_all_changes_<capture_instance>

`cdc.fn_cdc_get_all_changes_<capture_instance> ( from_lsn , to_lsn , '<row_filter_option>' ) <row_filter_option> ::= { all | all update old }`

Returns one row for each change applied to the source table within the specified log sequence number (LSN) range.

## cdc.fn_cdc_get_net_changes_<capture_instance>

`cdc.fn_cdc_get_net_changes_capture_instance ( from_lsn , to_lsn , '<row_filter_option>' ) <row_filter_option> ::= { all | all with mask | all with merge }`

Returns one net change row for each source row changed within the specified Log Sequence Numbers (LSN) range.

## CHANGE_TRACKING_CURRENT_VERSION

`CHANGE_TRACKING_CURRENT_VERSION ( )`

Returns a version that is associated with the last committed transaction. 返回类型 bigint。

## CHANGE_TRACKING_IS_COLUMN_IN_MASK

`CHANGE_TRACKING_IS_COLUMN_IN_MASK ( column_id , change_columns )`

Interprets the SYS_CHANGE_COLUMNS value that is returned by the CHANGETABLE(CHANGES ...) function. 返回类型 bit。

## CHANGE_TRACKING_MIN_VALID_VERSION

`CHANGE_TRACKING_MIN_VALID_VERSION ( table_object_id )`

Returns the minimum version on the client that is valid for use in obtaining change tracking information from the specified table, when you're using the CHANGETABLE function. 返回类型 bigint。

## CHANGETABLE

`CHANGETABLE ( { CHANGES <table_name> , <last_sync_version> | VERSION <table_name> , <primary_key_values> } , [ FORCESEEK ] ) [AS] <table_alias> [ ( <column_alias> [ ,...n ] ) <primary_key_values> ::= ( <column_name> [ , ...n ] ) , ( <value> [ , ...n ] )`

Returns change tracking information for a table. 返回类型 table。

## CONTAINSTABLE

`CONTAINSTABLE ( table , { column_name | ( column_list ) | * } , ' <contains_search_condition> ' [ , LANGUAGE language_term ] [ , top_n_by_rank ] ) <contains_search_condition> ::= { <simple_term> | <prefix_term> | <generation_term> | <generic_proximity_term> | <custom_proximity_term> |  <weighted_term> } | { ( <contains_search_condition> ) { { AND | & } | { AND NOT | &! } | { OR | | } } <contains_search_condition> [ ...n ] } <simple_term> ::= { word | "phrase" } <prefix term> ::= { "word*" | "phrase*" } <generation_term> ::= FORMSOF ( { INFLECTIONAL | THESAURUS } , <simple_term> [ , ...n ] ) <generic_proximity_term> ::= { <simple_term> | <prefix_term> } { { { NEAR | ~ } { <simple_term> | <prefix_term> } } [ ...n ] } <custom_proximity_term> ::= NEAR ( { { <simple_term> | <prefix_term> } [ , ...n ] | ( { <simple_term> | <prefix_term> } [ , ...n ] ) [ , <maximum_distance> [ , <match_order> ] ] } ) <maximum_distance> ::= { integer | MAX } <match_order> ::= { TRUE | FALSE } <weighted_term> ::= ISABOUT ( { { <simple_term> | <prefix_term> | <generation_term> | <proximity_term> } [ WEIGHT ( weight_value ) ] } [ , ...n ] )`

Returns a table of zero, one, or more rows for those columns containing precise or fuzzy (less precise) matches to single words and phrases, the proximity of words within a certain distance of one another, or weighted matches.

## FileTableRootPath

`FileTableRootPath ( [ '[schema_name.]FileTable_name' ], @option )`

Returns the root-level UNC path for a specific FileTable or for the current database. 返回类型 nvarchar(4000)。

## sys.fn_has_change_feed_permissions

`sys.fn_has_change_feed_permissions (@destination_type int);`

Internal procedure that checks for permissions when enabling change feed publishing.

## fn_syscollector_get_execution_details

`fn_syscollector_get_execution_details ( log_id )`

Returns a portion of the SQL Server log (sysssislog) matching the package_execution_id for the given package.

## fn_syscollector_get_execution_stats

`fn_syscollector_get_execution_stats ( log_id )`

Returns detailed statistics about the collection set or package, including the number of error rows that are logged by a package data flow task.

## FREETEXTTABLE

`FREETEXTTABLE (table , { column_name | (column_list) | * } , 'freetext_string' [ , LANGUAGE language_term ] [ , top_n_by_rank ] )`

Is a function used in the FROM clause of a SQL Server SELECT statement to perform a SQL Server full-text search on full-text indexed columns containing character-based data types.

## GetFileNamespacePath

`<column-name>.GetFileNamespacePath(is_full_path, @option)`

Returns the UNC path for a file or directory in a FileTable. 返回类型 nvarchar(max)。

## GetPathLocator

`GetPathLocator ( filenamespace_path )`

Returns the path locator ID value for the specified file or directory in a FileTable. 返回类型 hierarchyid。

## managed_backup.fn_available_backups

`managed_backup.fn_available_backups ([@database_name = ] 'database name')`

Returns a table of 0, one or more rows of the available backup files for the specified database.

## managed_backup.fn_backup_db_config

`managed_backup.fn_backup_db_config ('database_name' | '' | NULL)`

Returns 0, 1 or more rows with SQL Server configuration settings.

## managed_backup.fn_backup_instance_config

`managed_backup.fn_backup_db_config ()`

Returns 1 row with the SQL Server default configuration settings for the instance of SQL Server.

## managed_backup.fn_get_current_xevent_settings

`smart_admin.fn_get_current_xevent_settings ()`

Returns 1 row for each Extended Event type supported by Smart Admin.

## managed_backup.fn_get_health_status

`managed_backup.fn_get_health_status([@begin_time = ] 'time_1' , [ @end_time = ] 'time_2')`

Returns a table of 0, one or more rows of aggregated count of the errors reported by Extended Events for a specified period of time.

## managed_backup.fn_get_parameter

`managed_backup.fn_get_parameter ('parameter_name' | '' | NULL )`

Returns a table of 0, 1, or more rows of parameter and value pairs.

# System information · CURRENT_AWS_ACCOUNT 至 VERSION

> 在 Amazon Redshift 查 System information 的参数、写法或返回结果时读。

### CURRENT_AWS_ACCOUNT

`current_aws_account`

返回 INTEGER。

示例 `SELECT user, current_aws_account`

### CURRENT_DATABASE

`current_database()`

返回类型随输入或重载变化（CHAR, VARCHAR）。

示例 `SELECT current_database()`

### CURRENT_NAMESPACE

`current_namespace`

返回类型随输入或重载变化（CHAR, VARCHAR）。

示例 `SELECT user, current_namespace`

### CURRENT_SCHEMA

`current_schema()`

返回类型随输入或重载变化（CHAR, VARCHAR）。

示例 `SELECT current_schema()`

### CURRENT_SCHEMAS

`current_schemas( include_implicit )`

返回类型随输入或重载变化（CHAR, VARCHAR）。

示例 `SELECT current_schemas(false)`

### CURRENT_SESSION_ARN

`current_session_arn()`

返回 VARCHAR。

示例 `SELECT current_session_arn()`

### CURRENT_USER

`current_user`

示例 `SELECT current_user`

### CURRENT_USER_ID

`CURRENT_USER_ID`

返回 INTEGER。

示例 `SELECT user, current_user_id`

### DB_COLLATION

`db_collation()`

返回 VARCHAR。

示例 `SELECT db_collation()`

### DEFAULT_IAM_ROLE

`select default_iam_role();`

返回 VARCHAR。

示例 `SELECT default_iam_role()`

### GET_MOUNTED_ROLE

`get_mounted_role()`

返回 VARCHAR。

示例 `SELECT mycol, get_mounted_role() FROM external_schema.remote_table`

### HAS_ASSUMEROLE_PRIVILEGE

`has_assumerole_privilege( [ user , ] iam_role_arn , cmd_type )`

返回 BOOLEAN。

示例 `SELECT has_assumerole_privilege('reg_user1', 'arn:aws:iam::123456789012:role/Redshift-S3-Read', 'copy')`

### HAS_DATABASE_PRIVILEGE

`has_database_privilege( [ user , ] database , privilege )`

返回类型随输入或重载变化（CHAR, VARCHAR）。

示例 `SELECT has_database_privilege('guest', 'tickit', 'temp')`

### HAS_SCHEMA_PRIVILEGE

`has_schema_privilege( [ user , ] schema , privilege )`

返回类型随输入或重载变化（CHAR, VARCHAR）。

示例 `SELECT has_schema_privilege('guest', 'public', 'create')`

### HAS_TABLE_PRIVILEGE

`has_table_privilege( [ user , ] table , privilege )`

返回 BOOLEAN。

示例 `SELECT has_table_privilege('guest', 'listing', 'select')`

### LAST_USER_QUERY_ID

`last_user_query_id()`

返回 INTEGER。

示例 `SELECT last_user_query_id()`

### PG_BACKEND_PID

`pg_backend_pid()`

返回 INTEGER。

示例 `SELECT query, substring(text,1,40) from stl_querytext where pid = PG_BACKEND_PID() order by query desc`

### PG_GET_COLS

`pg_get_cols(' name ')`

返回 VARCHAR。

示例 `SELECT pg_get_cols('sales_vw')`

### PG_GET_GRANTEE_BY_IAM_ROLE

`pg_get_grantee_by_iam_role(' iam_role_arn ')`

返回 VARCHAR。

示例 `SELECT pg_get_grantee_by_iam_role('arn:aws:iam::123456789012:role/Redshift-S3-Write')`

### PG_GET_IAM_ROLE_BY_USER

`pg_get_iam_role_by_user(' name ')`

返回 VARCHAR。

示例 `SELECT pg_get_iam_role_by_user('reg_user1')`

### PG_GET_LATE_BINDING_VIEW_COLS

`pg_get_late_binding_view_cols()`

返回 VARCHAR。

示例 `SELECT pg_get_late_binding_view_cols()`

### PG_GET_SESSION_ROLES

`pg_get_session_roles()`

示例 `SELECT * FROM pg_get_session_roles() AS t(rolname name, rolid integer)`

### PG_LAST_COPY_COUNT

`pg_last_copy_count()`

返回 BIGINT。

示例 `SELECT pg_last_copy_count()`

### PG_LAST_COPY_ID

`pg_last_copy_id()`

返回 INTEGER。

示例 `SELECT pg_last_copy_id()`

### PG_LAST_QUERY_ID

`pg_last_query_id()`

返回 INTEGER。

示例 `SELECT pg_last_query_id()`

### PG_LAST_UNLOAD_COUNT

`pg_last_unload_count()`

返回 BIGINT。

示例 `SELECT pg_last_unload_count()`

### PG_LAST_UNLOAD_ID

`PG_LAST_UNLOAD_ID()`

返回 INTEGER。

示例 `SELECT PG_LAST_UNLOAD_ID()`

### ROLE_IS_MEMBER_OF

`role_is_member_of( role_name , granted_role_name )`

返回 BOOLEAN。

示例 `SELECT role_is_member_of('role1', 'role2')`

### SLICE_NUM Function

`SLICE_NUM()`

返回 INTEGER。

示例 `SELECT distinct eventid, slice_num() from event order by eventid limit 10`

### USER_IS_MEMBER_OF

`user_is_member_of( user_name , role_name | group_name )`

返回 BOOLEAN。

示例 `SELECT user_is_member_of('reguser', 'role1')`

### VERSION

`VERSION()`

返回类型随输入或重载变化（CHAR, VARCHAR）。

示例 `SELECT version()`

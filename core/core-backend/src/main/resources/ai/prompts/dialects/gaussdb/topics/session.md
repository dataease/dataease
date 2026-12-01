# GaussDB 会话信息

> 读取当前模式、数据库、身份、编码和部署形态时读。

例如 `SELECT current_database(), current_schema, version()` 核对当前数据库、模式及版本。

### current_catalog

- `current_catalog` → name。

### current_database

- `current_database()` → name。

### current_query

- `current_query()` → text。

### current_schema

- `current_schema[()]` → name。

### current_schemas

- `current_schemas(Boolean)` → name[]。返回搜索路径的模式名数组，布尔实参控制是否包含隐式加入的系统模式。

### current_user

- `current_user` → name。

### database

- `database()` → name。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。

### definer_current_user

- `definer_current_user` → name。

### get_client_info

- `get_client_info()` → record。

### get_hostname

- `get_hostname()` → text。

### get_nodeinfo

- `get_nodeinfo(text)` → text。

### get_nodename

- `get_nodename()` → text。

### getdatabaseencoding

- `getdatabaseencoding()` → name。

### getpgusername

- `getpgusername()` → name。

### gs_deployment

- `gs_deployment()` → text。读取部署形态。配合 VERSION() 核对是否适用集中式指南。

### inet_client_addr

- `inet_client_addr()` → inet。

### inet_client_port

- `inet_client_port()` → int。

### inet_server_addr

- `inet_server_addr()` → inet。

### inet_server_port

- `inet_server_port()` → int。

### opengauss_version

- `opengauss_version()` → text。

### pg_backend_pid

- `pg_backend_pid()` → int。

### pg_conf_load_time

- `pg_conf_load_time()` → timestamp with time zone。

### pg_current_sessid

- `pg_current_sessid` → text。

### pg_current_sessionid

- `pg_current_sessionid()` → text。

### pg_current_userid

- `pg_current_userid` → text。

### pg_get_ruledef

- `pg_get_ruledef(rule_oid)` → text。

### pg_is_other_temp_schema

- `pg_is_other_temp_schema(oid)` → Boolean。

### pg_listening_channels

- `pg_listening_channels()` → setof text。

### pg_my_temp_schema

- `pg_my_temp_schema()` → oid。

### pg_postmaster_start_time

- `pg_postmaster_start_time()` → timestamp with time zone。

### pg_trigger_depth

- `pg_trigger_depth()` → int。

### pv_session_memory_detail

- `pv_session_memory_detail()` → record。

### session_context

- `session_context( 'namespace' , 'parameter')` → VARCHAR。

### session_user

- `session_user` → name。

### SYS_CONTEXT

- `SYS_CONTEXT(namespace, parameter)` → text。读指定命名空间中的上下文参数，例如 SYS_CONTEXT('userenv','current_schema')。

### tablespace_oid_name

- `tablespace_oid_name(oid)` → text。

### user

- `user` → name。

### USERENV

- `USERENV(parameter)` → text。取当前会话指定的环境属性，如 USERENV('LANG')。

### version

- `version()` → text。返回当前服务端版本信息，核对连接实际产品及维护版本时读。

### working_version_num

- `working_version_num()` → int。

[华为云 GaussDB 集中式 V2.0-8.x · 会话信息函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2051.html)

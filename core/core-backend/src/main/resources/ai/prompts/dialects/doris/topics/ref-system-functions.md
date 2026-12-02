# system functions · CONNECTION_ID 至 VERSION

> 在 Apache Doris 3.x 查询 system functions 的参数、写法或返回值时读。

### CONNECTION_ID

`CONNECTION_ID()`

获取当前 sql 客户端的连接编号。

### CURRENT_CATALOG

`CURRENT_CATALOG()`

获取当前 sql 客户端的连接的 catalog。

示例 `select current_catalog()`

### CURRENT_USER

`CURRENT_USER()`

获取当前的用户名及其 IP 白名单规则。

### DATABASE

`DATABASE()`

`SCHEMA()`

获取当前 sql 客户端的连接的 database。

示例 `select database(),schema()`

### LAST_QUERY_ID

`LAST_QUERY_ID()`

获取当前用户上一次查询的 query id。

示例 `select last_query_id()`

### SESSION_USER

`SESSION_USER()`

获取 Doris 连接的当前用户名和 IP，兼容 MySQL 协议。

示例 `select session_user()`

### USER

`USER()`

获取 Doris 连接的当前用户名和 IP。

示例 `select user()`

### VERSION

`VERSION()`

无实际意义，兼容 MySQL 协议。

示例 `select version()`

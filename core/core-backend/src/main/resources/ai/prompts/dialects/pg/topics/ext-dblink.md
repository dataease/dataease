# dblink · 远端连接状态

> 目标库启用了 dblink，需要远端连接状态时读。

需要在本数据库启用 dblink 1.2，并可解析扩展所在模式。远程查询另有连接、凭据、权限及副作用边界。现有连接状态可按权限读取。业务数据集只访问已授权数据源。

例如 `SELECT dblink_get_connections()`。结果为返回当前会话已建立的命名连接数组，无连接时可为 NULL。

## dblink_build_sql_delete

生成描述变更的 SQL 文本，仅返回文本。此工具用于数据同步，不用于执行业务数据查询。

- `dblink_build_sql_delete(text, int2vector, integer, text[]) → text`

## dblink_build_sql_insert

生成描述变更的 SQL 文本，仅返回文本。此工具用于数据同步，不用于执行业务数据查询。

- `dblink_build_sql_insert(text, int2vector, integer, text[], text[]) → text`

## dblink_build_sql_update

生成描述变更的 SQL 文本，仅返回文本。此工具用于数据同步，不用于执行业务数据查询。

- `dblink_build_sql_update(text, int2vector, integer, text[], text[]) → text`

## dblink_current_query

读取连接名、异步状态、最近错误、当前查询或目标表主键元信息，依赖对应连接/表的授权。

- `dblink_current_query() → text`

## dblink_error_message

读取连接名、异步状态、最近错误、当前查询或目标表主键元信息，依赖对应连接/表的授权。

- `dblink_error_message(text) → text`

## dblink_get_connections

读取连接名、异步状态、最近错误、当前查询或目标表主键元信息，依赖对应连接/表的授权。

- `dblink_get_connections() → text[]`

## dblink_get_pkey

读取连接名、异步状态、最近错误、当前查询或目标表主键元信息，依赖对应连接/表的授权。

- `dblink_get_pkey(text) → SETOF dblink_pkey_results`

## dblink_is_busy

读取连接名、异步状态、最近错误、当前查询或目标表主键元信息，依赖对应连接/表的授权。

- `dblink_is_busy(text) → integer`

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/dblink.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/dblink)

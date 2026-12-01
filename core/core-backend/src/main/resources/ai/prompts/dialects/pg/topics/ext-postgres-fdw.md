# postgres_fdw · 已配置的外部表

> 目标库启用了 postgres_fdw，需要已配置的外部表时读。

需要在本数据库启用 postgres_fdw 1.1，并可解析扩展所在模式。需要预先配置外部服务器、映射和可读外部表。本地查询可读取已授权外部表，权限还受远端约束。

例如 `SELECT * FROM postgres_fdw_get_connections()`。结果为返回当前会话缓存的连接信息。

## postgres_fdw_get_connections

检查当前会话对已配置外部服务器缓存的连接及有效性。

- `postgres_fdw_get_connections(OUT server_name text, OUT valid boolean) → SETOF record`

例如 `SELECT postgres_fdw_get_connections() LIMIT 1`。已有缓存连接时返回服务器名和有效标志，否则返回零行。

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/postgres-fdw.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/postgres_fdw)

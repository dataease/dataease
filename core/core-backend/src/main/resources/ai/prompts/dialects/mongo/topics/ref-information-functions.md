# Information Functions · 连接信息与 BI Connector 产品版本

> 查询 BI Connector 产品版本、mongosqld 版本、MySQL 协议兼容号，或查 VERSION()、@@version_comment 和连接信息函数时读。

### CONNECTION_ID()

`CONNECTION_ID()`

返回当前连接的标识。

### CURRENT_USER(), CURRENT_USER

`CURRENT_USER`

`CURRENT_USER()`

返回当前连接的认证用户。

### DATABASE()

`DATABASE()`

返回当前连接选择的数据库名。

### EXPLAIN

连接器清单将本项列作 EXPLAIN()。在数据库客户端诊断已授权的查询时使用 EXPLAIN 语句，
例如 `EXPLAIN SELECT amount FROM orders`。

### SCHEMA()

`SCHEMA()`

返回当前连接选择的数据库名。

### SESSION_USER()

`SESSION_USER()`

返回当前会话的用户。

### SYSTEM_USER()

`SYSTEM_USER()`

返回当前会话的用户。

### USER()

`USER()`

返回当前会话的用户。

### VERSION() 与 @@version_comment

通过 mongosqld 建立的 SQL 连接中，`VERSION()` 返回连接器对 MySQL 客户端声明的兼容版本。查询 BI Connector 产品版本时，同时读取 `@@version_comment`，查看其中的 mongosqld 版本标识。

```sql
SELECT VERSION() AS mysql_compat_version,
       @@version_comment AS connector_info
```

在 mongosqld 2.14.28 上，第一列实测为 `5.7.12`，第二列为 `mongosqld v2.14.28`。若第二列缺少产品版本，连接器版本仍待核实。两列均来自 SQL 连接器，无法据此确定后端 MongoDB Server 版本。要确认后端版本，可在 mongosh 中连接目标实例并执行 `db.version()`。

计算字段表达式用于派生每行的业务值。版本诊断应作为独立的 SQL 查询；计算字段抽屉按绑定字段和支持的公式校验。

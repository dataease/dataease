# GaussDB 配置读取

> 只读核对当前连接的兼容模式、时区或配置项时读。

- `current_setting(setting_name)` → text。只读取得本连接的有效参数。例如 `current_setting('sql_compatibility')`。修改配置属于管理操作。

会话参数在 SQL 编辑器核对。

{{shared:pg/postgresql-first}}

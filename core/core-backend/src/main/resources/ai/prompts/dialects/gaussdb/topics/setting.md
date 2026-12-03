# GaussDB 配置读取

> 只读核对当前连接的兼容模式、时区或配置项时读。

- `current_setting(setting_name)` → text。只读取得本连接的有效参数。例如 `current_setting('sql_compatibility')`。修改配置属于管理操作。

会话参数在 SQL 编辑器核对。计算字段应使用公式编辑器列出的函数和已绑定字段。兼容模式影响函数执行条件，两个助手仍优先使用 PostgreSQL 语法；
当前写法失败时先尝试等价的 PostgreSQL 表达式，仅当 PostgreSQL 写法无法满足需求时再按已确认的实际模式尝试专用语法。

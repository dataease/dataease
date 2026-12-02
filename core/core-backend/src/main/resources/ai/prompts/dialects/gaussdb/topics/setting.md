# GaussDB 配置读取

> 读取当前连接的兼容模式、时间区域或配置项时读。

- `current_setting(setting_name)` → text。查看本连接的有效参数。 例如 `current_setting('sql_compatibility')`。

# GaussDB 查询使用的模式、用户和字符集

> 确认业务表所在的数据库、当前模式、执行身份或编码时读。

同名表的解析依赖模式搜索顺序。用 `SELECT current_database(), current_schema, current_user` 核对当前查询环境。服务端版本、部署形态和兼容设置见版本专题。

### current_catalog

- `current_catalog` → name。

### current_database

- `current_database()` → name。

### current_schema

- `current_schema[()]` → name。

### current_schemas

- `current_schemas(Boolean)` → name[]。返回搜索路径的模式名数组，布尔实参控制是否包含隐式加入的系统模式。

### current_user

- `current_user` → name。

### database

- `database()` → name。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。

### getdatabaseencoding

- `getdatabaseencoding()` → name。

### gs_deployment

- `gs_deployment()` → text。读取部署形态。配合 VERSION() 核对是否适用集中式指南。

### session_user

- `session_user` → name。

### user

- `user` → name。

### version

- `version()` → text。返回当前服务端版本信息，核对连接实际产品及维护版本时读。

[华为云 GaussDB 集中式 V2.0-8.x · 会话信息函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2051.html)

# 注册表 Other · pgTableIsVisible 至 user

> 在 ClickHouse 26.11 查 注册表 Other 的参数、写法或返回结果时读。

### pgTableIsVisible

`pgTableIsVisible(oid)`

起始版本 26.8.0。参数类型 oid UInt32。返回 UInt8。

示例 `SELECT pg_table_is_visible(0)`

### pg_get_userbyid

`pg_get_userbyid(oid)`

等价名称 pgGetUserById。起始版本 26.8.0。参数类型 oid UInt32。返回 String。

示例 `SELECT pg_get_userbyid(10)`

### pg_table_is_visible

`pg_table_is_visible(oid)`

等价名称 pgTableIsVisible。起始版本 26.8.0。参数类型 oid UInt32。返回 UInt8。

示例 `SELECT pg_table_is_visible(0)`

### query_id

`query_id()`

等价名称 queryID。起始版本 21.9.0。返回 String。

### session_user

`session_user()`

等价名称 currentUser。起始版本 20.1.0。返回 String。

示例 `SELECT currentUser()`

### user

`user()`

等价名称 currentUser。起始版本 20.1.0。返回 String。

示例 `SELECT currentUser()`

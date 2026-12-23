# 注册表 Dictionary · dictGetRoot

> 在 ClickHouse 26.11 查 注册表 Dictionary 的参数、写法或返回结果时读。

### dictGetRoot

`dictGetRoot(dict_name, key)`

起始版本 26.7.0。参数类型 dict_name String；key UInt64。返回 UInt64。

示例 `SELECT dictGetRoot('hierarchical_dictionary', 5)`

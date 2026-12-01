# 注册表 UUID · uuid

> 在 ClickHouse 26.11 查 注册表 UUID 的参数、写法或返回结果时读。

### uuid

`uuid([expr])`

等价名称 generateUUIDv4。起始版本 1.1.0。返回 UUID。

示例 `SELECT generateUUIDv4(number) FROM numbers(3)`

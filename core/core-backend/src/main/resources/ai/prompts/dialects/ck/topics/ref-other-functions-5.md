# other-functions · uniqThetaNot 至 zookeeperSessionUptime

> 在 ClickHouse 查 other-functions 的参数、写法或返回结果时读。

### uniqThetaNot

`uniqThetaNot(uniqThetaSketch,uniqThetaSketch)`

适用于 22.9.0 起。返回一个新的 uniqThetaSketch，其中包含 a&#95;not&#95;b 结果。UInt64

示例 `SELECT finalizeAggregation(uniqThetaNot(a, b)) AS a_not_b, finalizeAggregation(a) AS a_cardinality, finalizeAggregation(b) AS b_cardinality`

### uniqThetaUnion

`uniqThetaUnion(uniqThetaSketch,uniqThetaSketch)`

返回一个包含并集结果的新的 uniqThetaSketch 对象。UInt64

示例 `SELECT finalizeAggregation(uniqThetaUnion(a, b)) AS a_union_b, finalizeAggregation(a) AS a_cardinality, finalizeAggregation(b) AS b_cardinality`

### uptime

`uptime()`

适用于 1.1.0 起。返回服务器的运行时间，单位为秒。UInt32

示例 `SELECT uptime() AS Uptime`

### variantElement

`variantElement(variant, type_name[, default_value])`

适用于 25.2.0 起。返回一个列，其中包含从 Variant 列中提取出的指定 Variant 类型值。Any

示例 `SELECT v, variantElement(v, 'String'), variantElement(v, 'UInt64'), variantElement(v, 'Array(UInt64)') FROM test`

### variantType

`variantType(variant)`

适用于 24.2.0 起。返回一个 Enum 列，其中每一行包含对应的 Variant 类型名称。Enum

示例 `SELECT variantType(v) FROM test`

### version

`version()`

适用于 1.1.0 起。返回当前 ClickHouse 的版本。String

示例 `SELECT version()`

### visibleWidth

`visibleWidth(x)`

适用于 1.1.0 起。返回该值以文本格式输出时的大致宽度。UInt64

示例 `SELECT visibleWidth(NULL)`

### zookeeperSessionUptime

`zookeeperSessionUptime()`

返回当前 ZooKeeper 会话已运行的时间 (单位：秒) 。UInt32

示例 `SELECT zookeeperSessionUptime()`

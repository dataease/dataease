# type-conversion-functions · toUUID 至 toUnixTimestamp64Second

> 在 ClickHouse 查 type-conversion-functions 的参数、写法或返回结果时读。

### toUUID

`toUUID(string)`

根据 UUID 的字符串表示返回一个 UUID 值。UUID

示例 `SELECT toUUID('61f0c404-5cb3-11e7-907b-a6006ad3dba0') AS uuid`

### toUUIDOrZero

`toUUIDOrZero(x)`

成功时返回一个 UUID 值，否则返回零 UUID（00000000-0000-0000-0000-000000000000）。UUID

### toUnixTimestamp64Micro

`toUnixTimestamp64Micro(value)`

返回以微秒为单位的 Unix 时间戳。Int64

示例 `SELECT toUnixTimestamp64Micro(dt64)`

### toUnixTimestamp64Milli

返回以毫秒为单位的 Unix 时间戳。Int64

示例 `SELECT toUnixTimestamp64Milli(dt64)`

### toUnixTimestamp64Nano

`toUnixTimestamp64Nano(value)`

适用于 20.5.0 起。返回以纳秒为单位的 Unix 时间戳。Int64

示例 `SELECT toUnixTimestamp64Nano(dt64)`

### toUnixTimestamp64Second

`toUnixTimestamp64Second(value)`

返回以秒为单位的 Unix 时间戳。Int64

示例 `SELECT toUnixTimestamp64Second(dt64)`

# logical-functions · and 至 xor

> 在 ClickHouse 查 logical-functions 的参数、写法或返回结果时读。

### and

`and(val1, val2[, ...])`

适用于 1.1.0 起。返回：

示例 `SELECT and(0, 1, -2)`

### not

`not(val)`

适用于 1.1.0 起。返回：

示例 `SELECT NOT(1)`

### or

`or(val1, val2[, ...])`

适用于 1.1.0 起。返回：

示例 `SELECT or(1, 0, 0, 2, NULL)`

### xor

`xor(val1, val2[, ...])`

返回：

示例 `SELECT xor(0, 1, 1)`

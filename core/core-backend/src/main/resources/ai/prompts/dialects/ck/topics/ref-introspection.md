# introspection · demangle 至 tid

> 在 ClickHouse 查 introspection 的参数、写法或返回结果时读。

### demangle

`demangle(symbol)`

返回 C++ 函数的名称，如果符号无效则返回空字符串。String

示例 `SELECT demangle(addressToSymbol(94138803686098)) \G`

### isMergeTreePartCoveredBy

`isMergeTreePartCoveredBy(nested_part, covering_part)`

如果满足覆盖关系则返回 1，否则返回 0。UInt8

示例 `SELECT isMergeTreePartCoveredBy(rhs, lhs), isMergeTreePartCoveredBy(lhs, rhs)`

### logTrace

`logTrace(message)`

始终返回 0。UInt8

示例 `SELECT logTrace('logTrace message')`

### mergeTreePartInfo

`mergeTreePartInfo(part_name)`

适用于 25.6.0 起。返回一个 Tuple，其中包含以下子列：partition_id、min_block、max_block、level、mutation。Tuple

示例 `SELECT info.partition_id, info.min_block, info.max_block, info.level, info.mutation`

### tid

`tid()`

适用于 20.12.0 起。返回当前线程 ID。UInt64

示例 `SELECT tid()`

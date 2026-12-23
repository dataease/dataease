# numeric-indexed-vector-functions · groupNumericIndexedVector 至 numericIndexedVectorToMap

> 在 ClickHouse 查 numeric-indexed-vector-functions 的参数、写法或返回结果时读。

### groupNumericIndexedVector

`groupNumericIndexedVectorState(col1, col2) groupNumericIndexedVectorState(type, integer_bit_num, fraction_bit_num)(col1, col2)`

一个 Float64 值，表示所有数值的和。

示例 `SELECT groupNumericIndexedVector(UserID, PlayTime) AS num FROM t`

### numericIndexedVectorAllValueSum

`numericIndexedVectorAllValueSum(v)`

返回总和。Float64

示例 `SELECT numericIndexedVectorAllValueSum(numericIndexedVectorBuild(mapFromArrays([1, 2, 3], [10, 20, 30]))) AS res`

### numericIndexedVectorBuild

`numericIndexedVectorBuild(map)`

适用于 25.7.0 起。返回一个 NumericIndexedVector 对象。AggregateFunction

示例 `SELECT numericIndexedVectorBuild(mapFromArrays([1, 2, 3], [10, 20, 30])) AS res, toTypeName(res)`

### numericIndexedVectorCardinality

`numericIndexedVectorCardinality(v)`

适用于 25.7.0 起。返回唯一索引的个数。UInt64

示例 `SELECT numericIndexedVectorCardinality(numericIndexedVectorBuild(mapFromArrays([1, 2, 3], [10, 20, 30]))) AS res`

### numericIndexedVectorGetValue

`numericIndexedVectorGetValue(v, i)`

返回一个数值，其类型与 NumericIndexedVector 的值类型相同。(U)Int* 或 Float*

示例 `SELECT numericIndexedVectorGetValue(numericIndexedVectorBuild(mapFromArrays([1, 2, 3], [10, 20, 30])), 3) AS res`

### numericIndexedVectorPointwiseAdd

`numericIndexedVectorPointwiseAdd(v1, v2)`

适用于 25.7.0 起。返回一个新的 numericIndexedVector 对象。numericIndexedVector

### numericIndexedVectorPointwiseDivide

`numericIndexedVectorPointwiseDivide(v1, v2)`

适用于 25.7.0 起。返回一个新的 numericIndexedVector 对象。numericIndexedVector

### numericIndexedVectorPointwiseEqual

`numericIndexedVectorPointwiseEqual(v1, v2)`

适用于 25.7.0 起。返回一个新的 numericIndexedVector 对象。numericIndexedVector

### numericIndexedVectorPointwiseGreater

`numericIndexedVectorPointwiseGreater(v1, v2)`

适用于 25.7.0 起。返回一个新的 numericIndexedVector 对象。numericIndexedVector

### numericIndexedVectorPointwiseGreaterEqual

`numericIndexedVectorPointwiseGreaterEqual(v1, v2)`

适用于 25.7.0 起。返回一个新的 numericIndexedVector 对象。numericIndexedVector

### numericIndexedVectorPointwiseLess

`numericIndexedVectorPointwiseLess(v1, v2)`

适用于 25.7.0 起。返回一个新的 numericIndexedVector 对象。numericIndexedVector

### numericIndexedVectorPointwiseLessEqual

`numericIndexedVectorPointwiseLessEqual(v1, v2)`

适用于 25.7.0 起。返回一个新的 numericIndexedVector 对象。

### numericIndexedVectorPointwiseMultiply

`numericIndexedVectorPointwiseMultiply(v1, v2)`

适用于 25.7.0 起。返回一个新的 numericIndexedVector 对象。numericIndexedVector

### numericIndexedVectorPointwiseNotEqual

`numericIndexedVectorPointwiseNotEqual(v1, v2)`

适用于 25.7.0 起。返回一个新的 numericIndexedVector 对象。numericIndexedVector

### numericIndexedVectorPointwiseSubtract

`numericIndexedVectorPointwiseSubtract(v1, v2)`

适用于 25.7.0 起。返回一个新的 numericIndexedVector 对象。numericIndexedVector

### numericIndexedVectorShortDebugString

`numericIndexedVectorShortDebugString(v)`

返回包含调试信息的 JSON 字符串。String

示例 `SELECT numericIndexedVectorShortDebugString(numericIndexedVectorBuild(mapFromArrays([1, 2, 3], [10, 20, 30]))) AS res\G`

### numericIndexedVectorToMap

`numericIndexedVectorToMap(v)`

适用于 25.7.0 起。返回一个包含索引-值对的 Map 映射。Map

示例 `SELECT numericIndexedVectorToMap(numericIndexedVectorBuild(mapFromArrays([1, 2, 3], [10, 20, 30]))) AS res`

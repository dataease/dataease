# other-functions · highlightQuery 至 parseReadableSize

> 在 ClickHouse 查 other-functions 的参数、写法或返回结果时读。

### highlightQuery

`highlightQuery(query)`

适用于 26.5.0 起。表示高亮范围的命名元组数组 (begin UInt64, end UInt64, type Enum8(...))。Array(Tuple(begin UInt64, end UInt64, type Enum8(...)))

示例 `SELECT highlightQuery('SELECT 1')`

### icebergBucket

`icebergBucket(N, value)`

返回源值的 32 位哈希值。Int32

示例 `SELECT icebergBucket(5, 1.0 :: Float32)`

### icebergTruncate

`icebergTruncate(N, value)`

与参数类型相同

示例 `SELECT icebergTruncate(3, 'iceberg')`

### identity

`identity(x)`

返回保持不变的输入值。Any

示例 `SELECT identity(42)`

### ignore

`ignore(x)`

始终返回 0。UInt8

示例 `SELECT ignore(0, 'ClickHouse', NULL)`

### indexHint

`indexHint(expression)`

适用于 1.1.0 起。在所有情况下都返回 1。UInt8

示例 `SELECT FlightDate AS k, count() FROM ontime WHERE indexHint(k = '2025-09-15') GROUP BY k ORDER BY k ASC`

### initialQueryID

`initialQueryID()`

适用于 1.1.0 起。别名 initial_query_id。返回当前初始查询的 ID。String

### initialQueryStartTime

`initialQueryStartTime()`

适用于 25.4.0 起。别名 initial_query_start_time。返回当前初始查询的开始时间，类型为 DateTime

### initializeAggregation

`initializeAggregation(aggregate_function, arg1[, arg2, ...])`

适用于 20.6.0 起。针对传递给该函数的每一行返回聚合结果。返回类型与 initializeAggregation 所接收的第一个参数 (该函数) 的返回类型相同。Any

示例 `SELECT uniqMerge(state) FROM (SELECT initializeAggregation('uniqState', number % 3) AS state FROM numbers(10000))`

### isConstant

`isConstant(x)`

如果 x 是常量，返回 1；如果 x 不是常量，返回 0。UInt8

示例 `SELECT isConstant(x + 1)`

### isDecimalOverflow

`isDecimalOverflow(value[, precision])`

适用于 20.8.0 起。如果该 Decimal 值的数字位数超过其精度允许的范围，则返回 1；如果该 Decimal 值满足指定精度，则返回 0。UInt8

### joinGet

`joinGet(join_storage_table_name, value_column, join_keys)`

适用于 18.16.0 起。返回与键列表相对应的值列表。Any

示例 `SELECT joinGet(db_test.id_val, 'val', toUInt32(1))`

### joinGetOrNull

`joinGetOrNull(join_storage_table_name, value_column, join_keys)`

适用于 20.4.0 起。返回与键列表相对应的值列表，如果某个键未找到，则返回 NULL。Any

示例 `SELECT joinGetOrNull(db_test.id_val, 'val', toUInt32(1)), joinGetOrNull(db_test.id_val, 'val', toUInt32(999))`

### lowCardinalityIndices

`lowCardinalityIndices(col)`

适用于 18.12.0 起。该值在当前数据部分的字典中的位置。UInt64

示例 `SELECT s, lowCardinalityIndices(s) FROM test`

### lowCardinalityKeys

`lowCardinalityKeys(col)`

适用于 18.12.0 起。返回字典的键。UInt64

示例 `SELECT s, lowCardinalityKeys(s) FROM test`

### materialize

`materialize(x)`

适用于 1.1.0 起。返回一个包含该常量值的整列。Any

示例 `SELECT countMatches('foobarfoo', 'foo')`

### minSampleSizeContinuous

`minSampleSizeContinuous(baseline, sigma, mde, power, alpha)`

适用于 23.10.0 起。别名 minSampleSizeContinous。

示例 `SELECT minSampleSizeContinuous(112.25, 21.1, 0.03, 0.80, 0.05) AS sample_size`

### minSampleSizeConversion

`minSampleSizeConversion(baseline, mde, power, alpha)`

适用于 22.6.0 起。

示例 `SELECT minSampleSizeConversion(0.25, 0.03, 0.80, 0.05) AS sample_size`

### neighbor

`neighbor(column, offset[, default_value])`

适用于 20.1.0 起。从指定偏移位置返回一个值，若越界则返回默认值。Any

### normalizeQuery

`normalizeQuery(x)`

适用于 20.8.0 起。返回带有占位符的给定字符序列。String

示例 `SELECT normalizeQuery('[1, 2, 3, x]') AS query`

### normalizeQueryKeepNames

`normalizeQueryKeepNames(x)`

适用于 21.2.0 起。返回包含占位符的指定字符序列。String

示例 `SELECT normalizeQuery('SELECT 1 AS aComplexName123'), normalizeQueryKeepNames('SELECT 1 AS aComplexName123')`

### normalizedQueryHash

`normalizedQueryHash(x)`

适用于 20.8.0 起。返回一个 64 位的哈希值。UInt64

示例 `` SELECT normalizedQueryHash('SELECT 1 AS `xyz`') != normalizedQueryHash('SELECT 1 AS `abc`') AS res ``

### normalizedQueryHashKeepNames

`normalizedQueryHashKeepNames(x)`

适用于 21.2.0 起。返回 64 位哈希值。UInt64

示例 `` SELECT normalizedQueryHash('SELECT 1 AS `xyz123`') != normalizedQueryHash('SELECT 1 AS `abc123`') AS normalizedQueryHash ``

### obfuscateQuery

`obfuscateQuery(query[, tag])`

适用于 26.4.0 起。混淆后的查询，其中标识符和字面量会被替换，同时保留原始查询结构。String

示例 `SELECT obfuscateQuery('SELECT name, age FROM users WHERE age > 30')`

### obfuscateQueryWithSeed

`obfuscateQueryWithSeed(query, seed)`

适用于 26.4.0 起。根据提供的种子以确定性方式生成的混淆查询。 String

示例 `SELECT obfuscateQueryWithSeed('SELECT name FROM users', 42)`

### parseReadableSize

`parseReadableSize(x)`

适用于 24.6.0 起。返回以字节为单位的字节数，向上取整到最接近的整数。UInt64

示例 `SELECT arrayJoin(['1 B', '1 KiB', '3 MB', '5.314 KiB']) AS readable_sizes, parseReadableSize(readable_sizes) AS sizes`

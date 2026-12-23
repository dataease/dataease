# other-functions · parseReadableSizeOrNull 至 uniqThetaIntersect

> 在 ClickHouse 查 other-functions 的参数、写法或返回结果时读。

### parseReadableSizeOrNull

`parseReadableSizeOrNull(x)`

适用于 24.6.0 起。返回按字节计的数值，向上取整到最接近的整数；如果无法解析输入，则返回 NULL。Nullable(UInt64)

示例 `SELECT arrayJoin(['1 B', '1 KiB', '3 MB', '5.314 KiB', 'invalid']) AS readable_sizes, parseReadableSizeOrNull(readable_sizes) AS sizes`

### parseReadableSizeOrZero

适用于 24.6.0 起。返回字节数，向上取整为最接近的整数；如果无法解析输入，则返回 0。UInt64

示例 `SELECT arrayJoin(['1 B', '1 KiB', '3 MB', '5.314 KiB', 'invalid']) AS readable_sizes, parseReadableSizeOrZero(readable_sizes) AS sizes`

### parseTimeDelta

`parseTimeDelta(timestr)`

适用于 22.7.0 起。以秒为单位的数值。Float64

示例 `SELECT parseTimeDelta('11s+22min')`

### partitionId

`partitionId(column1[, column2, ...])`

适用于 21.4.0 起。别名 partitionID。返回该行所属的分区 ID。String

示例 `SELECT i, j, partitionId(i), _partition_id FROM tab ORDER BY i, j`

### queryID

`queryID()`

适用于 21.9.0 起。别名 query_id。返回当前查询的 ID。String

### revision

`revision()`

返回当前 ClickHouse 服务器的版本号。UInt32

示例 `SELECT revision()`

### rowNumberInAllBlocks

`rowNumberInAllBlocks()`

返回数据块中行的序号，从 0 开始计数。UInt64

示例 `SELECT rowNumberInAllBlocks()`

### rowNumberInBlock

`rowNumberInBlock()`

适用于 1.1.0 起。返回数据块中行的序号，从 0 开始。UInt64

示例 `SELECT rowNumberInBlock()`

### runningAccumulate

`runningAccumulate(agg_state[, grouping])`

为每行返回累计结果。Any

### runningConcurrency

`runningConcurrency(start, end)`

适用于 21.3.0 起。返回在每个事件开始时的并发事件数量。UInt32

示例 `SELECT start, runningConcurrency(start, end) FROM example_table`

### runningDifference

`runningDifference(x)`

适用于 1.1.0 起。返回相邻行值之间的差值，首行的结果为 0。

### runningDifferenceStartingWithFirstValue

`runningDifferenceStartingWithFirstValue(x)`

适用于 1.1.0 起。返回相邻值之间的差值，第一行返回自身的值。Any

### serverUUID

`serverUUID()`

返回该服务器的随机 UUID。UUID

示例 `SELECT serverUUID()`

### shardCount

`shardCount()`

返回分片总数，或 0。UInt32

示例 `SELECT shardCount() FROM shard_count_example`

### shardNum

`shardNum()`

返回分片索引或常量 0，类型为 UInt32。

示例 `SELECT dummy, shardNum(), shardCount() FROM shard_num_example`

### showCertificate

`showCertificate()`

适用于 22.6.0 起。返回一个包含已配置 SSL 证书相关键值对的映射。Map(String, String)

示例 `SELECT showCertificate() FORMAT LineAsString`

### structureToCapnProtoSchema

`structureToCapnProtoSchema(table_structure, message)`

适用于 23.8.0 起。**示例**

示例 `SELECT structureToCapnProtoSchema('s String, x UInt32', 'MessageName') format TSVRaw`

### structureToProtobufSchema

`structureToProtobufSchema(structure, message_name)`

适用于 23.8.0 起。返回与输入的 ClickHouse 结构相对应、采用 proto3 语法的 Protobuf schema 定义。String

示例 `SELECT structureToProtobufSchema('s String, x UInt32', 'MessageName') FORMAT TSVRaw`

### tcpPort

`tcpPort()`

适用于 20.12.0 起。返回 TCP 端口号。UInt16

示例 `SELECT tcpPort()`

### toColumnTypeName

`toColumnTypeName(value)`

返回用于表示该值的内部数据类型名称。String

示例 `SELECT toColumnTypeName(CAST('2025-01-01 01:02:03' AS DateTime))`

### toTypeName

`toTypeName(x)`

返回输入值的数据类型名称。String

示例 `SELECT toTypeName(123)`

### tokenizeQuery

`tokenizeQuery(query)`

适用于 26.5.0 起。一个由命名元组 (begin UInt64, end UInt64, type Enum8(...)) 组成的数组，表示该查询的标记。Array(Tuple(begin UInt64, end UInt64, type Enum8(...)))

示例 `SELECT tokenizeQuery('SELECT 1')`

### transactionID

`transactionID()`

适用于 22.6.0 起。返回一个由 start_csn、local_tid 和 host_id 组成的元组。

示例 `SELECT transactionID()`

### transactionLatestSnapshot

`transactionLatestSnapshot()`

适用于 22.6.0 起。返回事务的最新快照 (CSN) 。UInt64

示例 `SELECT transactionLatestSnapshot()`

### transactionOldestSnapshot

`transactionOldestSnapshot()`

适用于 22.6.0 起。返回事务的最早快照 (CSN) 。UInt64

示例 `SELECT transactionOldestSnapshot()`

### transform

`transform(x, array_from, array_to[, default])`

适用于 1.1.0 起。如果 x 与 array_from 中的某个元素匹配，则返回 array_to 中对应的值；否则返回 default (如果提供) 或 x (如果未提供 default) 。Any

示例 `SELECT transform(domain(Referer), ['yandex.ru', 'google.ru', 'vkontakte.ru'], ['www.yandex', 'example.com', 'vk.com']) AS s, count() AS c`

### uniqThetaIntersect

`uniqThetaIntersect(uniqThetaSketch,uniqThetaSketch)`

适用于 22.9.0 起。包含交集结果的新 uniqThetaSketch。UInt64

示例 `SELECT finalizeAggregation(uniqThetaIntersect(a, b)) AS a_intersect_b, finalizeAggregation(a) AS a_cardinality, finalizeAggregation(b) AS b_cardinality`

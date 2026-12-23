# bitmap-functions · bitmapAnd 至 subBitmap

> 在 ClickHouse 查 bitmap-functions 的参数、写法或返回结果时读。

### bitmapAnd

`bitmapAnd(bitmap1, bitmap2)`

适用于 20.1.0 起。返回一个 bitmap，其中包含同时出现在两个输入 bitmap AggregateFunction(groupBitmap, T) 中的位。

示例 `SELECT bitmapToArray(bitmapAnd(bitmapBuild([1, 2, 3]), bitmapBuild([3, 4, 5]))) AS res`

### bitmapAndCardinality

`bitmapAndCardinality(bitmap1, bitmap2)`

返回两个 bitmap 交集中被设置为 1 的位数。UInt64

示例 `SELECT bitmapAndCardinality(bitmapBuild([1,2,3]), bitmapBuild([3,4,5])) AS res`

### bitmapAndnot

`bitmapAndnot(bitmap1, bitmap2)`

适用于 20.1.0 起。返回一个 bitmap (AggregateFunction(groupBitmap, T)) ，其中包含在第一个 bitmap 中存在但在第二个 bitmap 中不存在的已置位位 (bit) 。

示例 `SELECT bitmapToArray(bitmapAndnot(bitmapBuild([1, 2, 3]), bitmapBuild([3, 4, 5]))) AS res`

### bitmapAndnotCardinality

`bitmapAndnotCardinality(bitmap1, bitmap2)`

适用于 20.1.0 起。返回 bitmap1 AND-NOT bitmap2 结果中被设置为 1 的位数。UInt64

示例 `SELECT bitmapAndnotCardinality(bitmapBuild([1,2,3]), bitmapBuild([3,4,5])) AS res`

### bitmapBuild

`bitmapBuild(array)`

适用于 20.1.0 起。返回由给定数组构建的 bitmap AggregateFunction(groupBitmap, T)

示例 `SELECT bitmapBuild([1, 2, 3, 4, 5]) AS res, toTypeName(res)`

### bitmapCardinality

`bitmapCardinality(bitmap)`

适用于 20.1.0 起。返回 bitmap 中被置位的 bit 数量，类型为 UInt64。

示例 `SELECT bitmapCardinality(bitmapBuild([1, 3, 3, 5, 7, 7])) AS res`

### bitmapContains

`bitmapContains(bitmap, value)`

若 bitmap 包含指定值，则返回 1，否则返回 0，类型为 UInt8

示例 `SELECT bitmapContains(bitmapBuild([1, 2, 3]), 2) AS res`

### bitmapHasAll

`bitmapHasAll(bitmap1, bitmap2)`

如果第二个 bitmap 中所有被设置为 1 的位都存在于第一个 bitmap 中，则返回 1，否则返回 0，类型为 UInt8

示例 `SELECT bitmapHasAll(bitmapBuild([1, 2, 3]), bitmapBuild([2, 3])) AS res`

### bitmapHasAny

`bitmapHasAny(bitmap1, bitmap2)`

如果第二个 bitmap 中的任意位在第一个 bitmap 中存在，则返回 1，否则返回 0，类型为 UInt8

示例 `SELECT bitmapHasAny(bitmapBuild([1, 2, 3]), bitmapBuild([3, 4, 5])) AS res`

### bitmapMax

`bitmapMax(bitmap)`

返回 bitmap 中最高置位比特的位置，否则返回 0 UInt64

示例 `SELECT bitmapMax(bitmapBuild([1, 2, 3, 4, 5])) AS res`

### bitmapMin

`bitmapMin(bitmap)`

返回 bitmap 中被设置为 1 的最小位的位置，如果不存在则返回 UINT32_MAX/UINT64_MAX UInt64。

示例 `SELECT bitmapMin(bitmapBuild([3, 5, 2, 6])) AS res`

### bitmapOr

`bitmapOr(bitmap1, bitmap2)`

适用于 20.1.0 起。返回一个位图对象，其中包含在任一输入位图中已置位的 bit AggregateFunction(groupBitmap, T)

示例 `SELECT bitmapToArray(bitmapOr(bitmapBuild([1, 2, 3]), bitmapBuild([3, 4, 5]))) AS res`

### bitmapOrCardinality

`bitmapOrCardinality(bitmap1, bitmap2)`

适用于 20.1.0 起。返回两个 bitmap 并集中的置位位数 UInt64。

示例 `SELECT bitmapOrCardinality(bitmapBuild([1,2,3]), bitmapBuild([3,4,5])) AS res`

### bitmapSubsetInRange

`bitmapSubsetInRange(bitmap, start, end)`

返回一个 bitmap，仅包含指定范围内已置位的比特位。AggregateFunction(groupBitmap, T)

示例 `SELECT bitmapToArray(bitmapSubsetInRange(bitmapBuild([1, 2, 3, 4, 5]), 2, 5)) AS res`

### bitmapSubsetLimit

`bitmapSubsetLimit(bitmap, range_start, cardinality_limit)`

返回一个 bitmap，其中包含从 range_start 开始、至多 cardinality_limit 个已置位的位。AggregateFunction(groupBitmap, T)

示例 `SELECT bitmapToArray(bitmapSubsetLimit(bitmapBuild([1, 5, 3, 2, 8]), 3, 2)) AS res`

### bitmapToArray

`bitmapToArray(bitmap)`

返回位图中包含的无符号整数的数组 Array(UInt*)。

示例 `SELECT bitmapToArray(bitmapBuild([1, 2, 3, 4, 5])) AS res`

### bitmapTransform

`bitmapTransform(bitmap, from_array, to_array)`

返回一个根据给定映射完成元素转换的位图对象 AggregateFunction(groupBitmap, T)

示例 `SELECT bitmapToArray(bitmapTransform(bitmapBuild([1, 2, 3, 4, 5]), [2, 4], [20, 40])) AS res`

### bitmapXor

`bitmapXor(bitmap1, bitmap2)`

返回一个 bitmap，其中包含仅存在于任一输入 bitmap 中、但不同时存在于两个 bitmap 中的已置位位，比特类型为 AggregateFunction(groupBitmap, T)。

示例 `SELECT bitmapToArray(bitmapXor(bitmapBuild([1, 2, 3]), bitmapBuild([3, 4, 5]))) AS res`

### bitmapXorCardinality

`bitmapXorCardinality(bitmap1, bitmap2)`

适用于 20.1.0 起。返回两个 bitmap 的对称差中位为 1 的数量 UInt64

示例 `SELECT bitmapXorCardinality(bitmapBuild([1,2,3]), bitmapBuild([3,4,5])) AS res`

### subBitmap

`subBitmap(bitmap, offset, cardinality_limit)`

返回一个 bitmap，该 bitmap 自跳过 offset 个置位位之后起按升序选择，至多包含 limit 个置位位。AggregateFunction(groupBitmap, T)

示例 `SELECT bitmapToArray(subBitmap(bitmapBuild([1, 2, 3, 4, 5]), 2, 2)) AS res`

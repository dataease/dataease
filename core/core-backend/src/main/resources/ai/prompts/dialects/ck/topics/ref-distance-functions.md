# distance-functions · L1Distance 至 cosineDistanceTransposed

> 在 ClickHouse 查 distance-functions 的参数、写法或返回结果时读。

### L1Distance

`L1Distance(vector1, vector2)`

适用于 21.11.0 起。别名 distanceL1。

示例 `SELECT L1Distance((1, 2), (2, 3))`

### L1Norm

`L1Norm(vector)`

适用于 21.11.0 起。别名 normL1。返回 L1 范数或 出租车几何 (taxicab geometry) 距离。UInt* 或 Float* 或 Decimal

示例 `SELECT L1Norm((1, 2))`

### L1Normalize

`L1Normalize(tuple)`

适用于 21.11.0 起。别名 normalizeL1。返回单位向量。Tuple(Float64)

示例 `SELECT L1Normalize((1, 2))`

### L2Distance

`L2Distance(vector1, vector2)`

适用于 21.11.0 起。别名 distanceL2。返回 2 范数距离。对于 Array 输入，如果元素类型的最小共同超类型为 Float32 或 BFloat16，则返回 Float32，否则返回 Float64。对于 Tuple 输入，始终返回 Float64。Float*

示例 `SELECT L2Distance((1, 2), (2, 3))`

### L2DistanceTransposed

`L2DistanceTransposed(vector1, vector2, p)`

别名 distanceL2Transposed。返回近似的 2-范数距离。始终返回 Float64。Float64

示例 `SELECT L2DistanceTransposed(vec, array(1, 2), 16) FROM qbit`

### L2Norm

`L2Norm(vector)`

别名 normL2。返回 L2 范数或 欧氏距离。UInt* 或 Float*

示例 `SELECT L2Norm((1, 2))`

### L2Normalize

`L2Normalize(tuple)`

适用于 21.11.0 起。别名 normalizeL2。返回一个单位向量。Tuple(Float64)

示例 `SELECT L2Normalize((3, 4))`

### L2SquaredDistance

`L2SquaredDistance(vector1, vector2)`

别名 distanceL2Squared。

示例 `SELECT L2SquaredDistance([1, 2, 3], [0, 0, 0])`

### L2SquaredNorm

`L2SquaredNorm(vector)`

适用于 22.7.0 起。别名 normL2Squared。返回 L2 范数的平方。UInt* 或 Float* 或 Decimal

示例 `SELECT L2SquaredNorm((1, 2))`

### LinfDistance

`LinfDistance(vector1, vector2)`

适用于 21.11.0 起。别名 distanceLinf。返回无穷范数 (Infinity-norm) 距离。对于 Array 输入，如果元素类型的最小共同超类型为 Float32 或 BFloat16，则返回 Float32，否则返回 Float64。对于 Tuple 输入，始终返回 Float64。Float*

示例 `SELECT LinfDistance((1, 2), (2, 3))`

### LinfNorm

`LinfNorm(vector)`

适用于 21.11.0 起。别名 normLinf。返回 Linf 范数或最大绝对值。Float64

示例 `SELECT LinfNorm((1, -2))`

### LinfNormalize

`LinfNormalize(tuple)`

适用于 21.11.0 起。别名 normalizeLinf。返回单位向量。Tuple(Float64)

示例 `SELECT LinfNormalize((3, 4))`

### LpDistance

`LpDistance(vector1, vector2, p)`

适用于 21.11.0 起。别名 distanceLp。返回 p 范数距离。对于 Array 输入，如果元素类型的最小共同超类型为 Float32 或 BFloat16，则返回 Float32；否则返回 Float64。对于 Tuple 输入，始终返回 Float64。Float*

示例 `SELECT LpDistance((1, 2), (2, 3), 3)`

### LpNorm

`LpNorm(vector, p)`

别名 normLp。返回 [Lp 范数](https://en.wikipedia.org/wiki/Norm_(mathematics)#p-norm)。Float64

示例 `SELECT LpNorm((1, -2), 2)`

### LpNormalize

`LpNormalize(tuple, p)`

适用于 21.11.0 起。别名 normalizeLp。返回单位向量。Tuple(Float64)

示例 `SELECT LpNormalize((3, 4), 5)`

### cosineDistance

`cosineDistance(vector1, vector2)`

适用于 21.11.0 起。别名 distanceCosine。返回余弦距离 (即 1 减去余弦相似度) 。对于 Array 输入，如果元素类型的最小共同超类型为 Float32 或 BFloat16，则返回 Float32，否则返回 Float64。对于 Tuple 输入，始终返回 Float64。Float*

示例 `SELECT cosineDistance((1, 2), (2, 3))`

### cosineDistanceTransposed

`cosineDistanceTransposed(vector1, vector2, p)`

别名 distanceCosineTransposed。返回近似余弦距离 (1 减去余弦相似度) 。始终返回 Float64。Float64

示例 `SELECT cosineDistanceTransposed(vec, array(1, 2), 16) FROM qbit`

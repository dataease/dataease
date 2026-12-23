# 注册表 Distance · L2DistanceTransposedQuantized 至 normalizeLp

> 在 ClickHouse 26.11 查 注册表 Distance 的参数、写法或返回结果时读。

### L2DistanceTransposedQuantized

`L2DistanceTransposedQuantized(vectors, reference, p[, used_dims])`

起始版本 26.7.0。参数类型 vectors QBit(Int8, UInt64[, UInt64])；reference Array(Float32) / Array(Int8)；p UInt；used_dims UInt。返回 Float64。

示例 `SELECT L2DistanceTransposedQuantized(vec, [0.1, -0.5]::Array(Float32), 8) FROM qbit`

### cosineDistanceTransposedQuantized

`cosineDistanceTransposedQuantized(vectors, reference, p[, used_dims])`

起始版本 26.7.0。参数类型 vectors QBit(Int8, UInt64[, UInt64])；reference Array(Float32) / Array(Int8)；p UInt；used_dims UInt。返回 Float64。

示例 `SELECT round(cosineDistanceTransposedQuantized(vec, [0.1, -0.5]::Array(Float32), 8), 6) FROM qbit`

### distanceCosine

`distanceCosine(vector1, vector2)`

等价名称 cosineDistance。起始版本 21.11.0。参数类型 vector1 Tuple(T) / Array(T)；vector2 Tuple(T) / Array(T)。返回 Float*。

示例 `SELECT cosineDistance((1, 2), (2, 3))`

### distanceCosineTransposed

`distanceCosineTransposed(vector1, vector2, p[, used_dims])`

等价名称 cosineDistanceTransposed。起始版本 26.1.0。参数类型 vectors QBit(T, UInt64[, UInt64])；reference Array(T)；p UInt；used_dims UInt。返回 Float64。

示例 `SELECT round(cosineDistanceTransposed(vec, array(1, 2), 16), 6) FROM qbit`

### distanceL1

`distanceL1(vector1, vector2)`

等价名称 L1Distance。起始版本 21.11.0。参数类型 vector1 Tuple(T) / Array(T)；vector2 Tuple(T) / Array(T)。返回 (U)Int*, Float*。

示例 `SELECT L1Distance((1, 2), (2, 3))`

### distanceL2

`distanceL2(vector1, vector2)`

等价名称 L2Distance。起始版本 21.11.0。参数类型 vector1 Tuple(T) / Array(T)；vector2 Tuple(T) / Array(T)。返回 Float*。

示例 `SELECT L2Distance((1, 2), (2, 3))`

### distanceL2Squared

`distanceL2Squared(vector1, vector2)`

等价名称 L2SquaredDistance。起始版本 22.7.0。参数类型 vector1 Tuple(T) / Array(T)；vector2 Tuple(T) / Array(T)。返回 (U)Int*, Float*。

示例 `SELECT L2SquaredDistance([1, 2, 3], [0, 0, 0])`

### distanceL2Transposed

`distanceL2Transposed(vector1, vector2, p[, used_dims])`

等价名称 L2DistanceTransposed。起始版本 25.10.0。参数类型 vectors QBit(T, UInt64[, UInt64])；reference Array(T)；p UInt；used_dims UInt。返回 Float64。

示例 `SELECT L2DistanceTransposed(vec, array(1, 2), 16) FROM qbit`

### distanceLinf

`distanceLinf(vector1, vector2)`

等价名称 LinfDistance。起始版本 21.11.0。参数类型 vector1 Tuple(T) / Array(T)；vector2 Tuple(T) / Array(T)。返回 Float*。

示例 `SELECT LinfDistance((1, 2), (2, 3))`

### distanceLp

`distanceLp(vector1, vector2, p)`

等价名称 LpDistance。起始版本 21.11.0。参数类型 vector1 Tuple(T) / Array(T)；vector2 Tuple(T) / Array(T)；p UInt* / Int* / Float*。返回 Float*。

示例 `SELECT LpDistance((1, 2), (2, 3), 3)`

### dotProductTransposed

`dotProductTransposed(vector1, vector2, p[, used_dims])`

起始版本 26.7.0。参数类型 vectors QBit(T, UInt64[, UInt64])；reference Array(T)；p UInt；used_dims UInt。返回 Float64。

示例 `SELECT dotProductTransposed(vec, array(1, 2), 16) FROM qbit`

### dotProductTransposedQuantized

`dotProductTransposedQuantized(vectors, reference, p[, used_dims])`

起始版本 26.7.0。参数类型 vectors QBit(Int8, UInt64[, UInt64])；reference Array(Float32) / Array(Int8)；p UInt；used_dims UInt。返回 Float64。

示例 `SELECT dotProductTransposedQuantized(vec, [0.1, -0.5]::Array(Float32), 8) FROM qbit`

### normL1

`normL1(vector)`

等价名称 L1Norm。起始版本 21.11.0。参数类型 vector Array(T) / Tuple(T)。返回 UInt*, Float*, Decimal。

示例 `SELECT L1Norm((1, 2))`

### normL2

`normL2(vector)`

等价名称 L2Norm。起始版本 21.11.0。参数类型 vector Tuple(T) / Array(T)。返回 UInt*, Float*。

示例 `SELECT L2Norm((1, 2))`

### normL2Squared

`normL2Squared(vector)`

等价名称 L2SquaredNorm。起始版本 22.7.0。参数类型 vector Array(T) / Tuple(T)。返回 UInt*, Float*, Decimal。

示例 `SELECT L2SquaredNorm((1, 2))`

### normLinf

`normLinf(vector)`

等价名称 LinfNorm。起始版本 21.11.0。参数类型 vector Array(T) / Tuple(T)。返回 Float64。

示例 `SELECT LinfNorm((1, -2))`

### normLp

`normLp(vector, p)`

等价名称 LpNorm。起始版本 21.11.0。参数类型 vector Tuple(T) / Array(T)；p UInt* / Int* / Float*。返回 Float64。

示例 `SELECT LpNorm((1, -2), 2)`

### normalizeL1

`normalizeL1(vector)`

等价名称 L1Normalize。起始版本 21.11.0。参数类型 vector Tuple(T) / Array(T)。返回 Tuple(Float64), Array(Float32), Array(Float64)。

示例 `SELECT L1Normalize((1, 2))`

### normalizeL2

`normalizeL2(vector)`

等价名称 L2Normalize。起始版本 21.11.0。参数类型 vector Tuple(T) / Array(T)。返回 Tuple(Float64), Array(Float32), Array(Float64)。

示例 `SELECT L2Normalize((3, 4))`

### normalizeLinf

`normalizeLinf(vector)`

等价名称 LinfNormalize。起始版本 21.11.0。参数类型 vector Tuple(T) / Array(T)。返回 Tuple(Float64), Array(Float32), Array(Float64)。

示例 `SELECT LinfNormalize((3, 4))`

### normalizeLp

`normalizeLp(vector, p)`

等价名称 LpNormalize。起始版本 21.11.0。参数类型 vector Tuple(T) / Array(T)；p UInt* / Int* / Float*。返回 Tuple(Float64), Array(Float32), Array(Float64)。

示例 `SELECT LpNormalize((3, 4), 5)`

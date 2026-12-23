# 注册表 Distance · scalarProductTransposed

> 在 ClickHouse 26.11 查 注册表 Distance 的参数、写法或返回结果时读。

### scalarProductTransposed

`scalarProductTransposed(vector1, vector2, p[, used_dims])`

等价名称 dotProductTransposed。起始版本 26.7.0。参数类型 vectors QBit(T, UInt64[, UInt64])；reference Array(T)；p UInt；used_dims UInt。返回 Float64。

示例 `SELECT dotProductTransposed(vec, array(1, 2), 16) FROM qbit`

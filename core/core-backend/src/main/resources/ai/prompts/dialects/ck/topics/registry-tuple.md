# 注册表 Tuple · scalarProduct 至 vectorSum

> 在 ClickHouse 26.11 查 注册表 Tuple 的参数、写法或返回结果时读。

### scalarProduct

`scalarProduct(vector1, vector2)`

等价名称 dotProduct。起始版本 21.11.0。参数类型 vector1 Array(T) / Tuple(T)；vector2 Array(T) / Tuple(T)。返回 (U)Int*, Float*, Decimal。

示例 `SELECT dotProduct((1, 2), (3, 4))`

### vectorDifference

`vectorDifference(t1, t2[, tN, ...])`

等价名称 tupleMinus。起始版本 21.11.0。参数类型 t1 Tuple((U)Int*) / Tuple(Float*) / Tuple(Decimal)；t2, ..., tN Tuple((U)Int*) / Tuple(Float*) / Tuple(Decimal)。返回 Tuple((U)Int*), Tuple(Float*), Tuple(Decimal)。

示例 `SELECT tupleMinus((1, 2), (2, 3))`

### vectorSum

`vectorSum(t1, t2[, tN, ...])`

等价名称 tuplePlus。起始版本 21.11.0。参数类型 t1 Tuple((U)Int*) / Tuple(Float*) / Tuple(Decimal)；t2, ..., tN Tuple((U)Int*) / Tuple(Float*) / Tuple(Decimal)。返回 Tuple((U)Int*), Tuple(Float*), Tuple(Decimal)。

示例 `SELECT tuplePlus((1, 2), (2, 3))`

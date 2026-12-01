# tuple-functions · dotProduct 至 untuple

> 在 ClickHouse 查 tuple-functions 的参数、写法或返回结果时读。

### dotProduct

`dotProduct(vector1, vector2)`

适用于 21.11.0 起。别名 scalarProduct。返回两个向量的点积值。(U)Int* 或 Float* 或 Decimal

示例 `SELECT dotProduct((1, 2), (3, 4))`

### flattenTuple

`flattenTuple(input)`

适用于 22.6.0 起。返回一个输出元组，其元素为原始输入中的路径。Tuple(T)

示例 `SELECT flattenTuple(t) FROM tab`

### tuple

`tuple([t1[, t2[ ...]])`

适用于 1.1.0 起。**示例**

示例 `SELECT tuple(1, 2)`

### tupleConcat

`tupleConcat(tuple1[, tuple2, [...]])`

返回一个包含所有输入 Tuple 中元素的 Tuple。Tuple(T)

示例 `SELECT tupleConcat((1, 2), ('a',), (true, false))`

### tupleDivide

`tupleDivide(t1, t2[, tN, ...])`

适用于 21.11.0 起。返回一个包含按元素相除所得商的 Tuple。Tuple((U)Int*) 或 Tuple(Float*) 或 Tuple(Decimal)

示例 `SELECT tupleDivide((1, 2), (2, 3))`

### tupleDivideByNumber

`tupleDivideByNumber(tuple, number)`

返回一个各元素已被除后的 Tuple。Tuple((U)Int*) 或 Tuple(Float*) 或 Tuple(Decimal)

示例 `SELECT tupleDivideByNumber((1, 2), 0.5)`

### tupleElement

`tupleElement(tuple, index|name[, default_value])`

适用于 1.1.0 起。返回指定索引或名称处的元素。Any

示例 `SELECT tupleElement((1, 'hello'), 2)`

### tupleHammingDistance

`tupleHammingDistance(t1, t2)`

适用于 21.1.0 起。返回汉明距离。UInt8/16/32/64

示例 `SELECT tupleHammingDistance((1, 2, 3), (3, 2, 1))`

### tupleIntDiv

`tupleIntDiv(t1, t2[, tN, ...])`

适用于 23.8.0 起。返回由整型商组成的 Tuple。Tuple((U)Int*) 或 Tuple(Float*) 或 Tuple(Decimal)

示例 `SELECT tupleIntDiv((15, 10, 5), (5, 5, 5))`

### tupleIntDivByNumber

`tupleIntDivByNumber(tuple_num, div)`

适用于 23.8.0 起。返回一个由商值组成的元组。Tuple((U)Int*) 或 Tuple(Float*) 或 Tuple(Decimal)

示例 `SELECT tupleIntDivByNumber((15, 10, 5), 5)`

### tupleIntDivOrZero

`tupleIntDivOrZero(t1, t2[, tN, ...])`

适用于 23.8.0 起。返回一个由整数商组成的元组。对于除数为 0 的任意元素，返回 0。Tuple((U)Int*) 或 Tuple(Float*) 或 Tuple(Decimal)

示例 `SELECT tupleIntDivOrZero((5, 10, 15), (0, 0, 0))`

### tupleIntDivOrZeroByNumber

`tupleIntDivOrZeroByNumber(tuple_num, div)`

适用于 23.8.0 起。返回一个包含各个商的 Tuple，当除数为 0 时，对应位置的商为 0。Tuple((U)Int*) 或 Tuple(Float*) 或 Tuple(Decimal)

示例 `SELECT tupleIntDivOrZeroByNumber((15, 10, 5), 5)`

### tupleMinus

`tupleMinus(t1, t2[, tN, ...])`

适用于 21.11.0 起。别名 vectorDifference。返回一个包含按元素计算差值的 Tuple。Tuple((U)Int*) 或 Tuple(Float*) 或 Tuple(Decimal)

示例 `SELECT tupleMinus((1, 2), (2, 3))`

### tupleModulo

`tupleModulo(t1, t2[, tN, ...])`

适用于 23.8.0 起。返回一个由各元素余数组成的 Tuple。除以零时会抛出异常。Tuple((U)Int*) 或 Tuple(Float*) 或 Tuple(Decimal)

示例 `SELECT tupleModulo((15, 10, 5), (5, 3, 2))`

### tupleModuloByNumber

`tupleModuloByNumber(tuple_num, div)`

适用于 23.8.0 起。返回一个由各元素与除数相除所得余数组成的元组。当除数为零时会抛出错误。Tuple((U)Int*) 或 Tuple(Float*) 或 Tuple(Decimal)

示例 `SELECT tupleModuloByNumber((15, 10, 5), 2)`

### tupleMultiply

`tupleMultiply(t1, t2[, tN, ...])`

适用于 21.11.0 起。返回一个包含各元素乘积的 Tuple。Tuple((U)Int*) 或 Tuple(Float*) 或 Tuple(Decimal)

示例 `SELECT tupleMultiply((1, 2), (2, 3))`

### tupleMultiplyByNumber

`tupleMultiplyByNumber(tuple, number)`

适用于 21.11.0 起。返回一个其各元素已完成乘法运算的元组。Tuple((U)Int*) 或 Tuple(Float*) 或 Tuple(Decimal)

示例 `SELECT tupleMultiplyByNumber((1, 2), -2.1)`

### tupleNames

`tupleNames(tuple)`

适用于 24.8.0 起。**示例**

示例 `SELECT tupleNames(tuple(1 as a, 2 as b))`

### tupleNegate

`tupleNegate(t)`

返回一个包含取负结果的 Tuple。Tuple((U)Int*) 或 Tuple(Float*) 或 Tuple(Decimal)

示例 `SELECT tupleNegate((1, 2))`

### tuplePlus

`tuplePlus(t1, t2[, tN, ...])`

适用于 21.11.0 起。别名 vectorSum。返回一个包含各元素求和结果的 Tuple。Tuple((U)Int*) 或 Tuple(Float*) 或 Tuple(Decimal)

示例 `SELECT tuplePlus((1, 2), (2, 3))`

### tuplePositiveModuloByNumber

`tuplePositiveModuloByNumber(tuple_num, div)`

适用于 26.4.0 起。返回由非负余数组成的Tuple。Tuple((U)Int*) 或 Tuple(Float*) 或 Tuple(Decimal)

示例 `SELECT tuplePositiveModuloByNumber((15, 10, 5), 2)`

### tupleToNameValuePairs

`tupleToNameValuePairs(tuple)`

适用于 21.9.0 起。返回包含 (name, value) 对的数组。Array(Tuple(String, T))

示例 `SELECT tupleToNameValuePairs(tuple(1593 AS user_ID, 2502 AS session_ID))`

### untuple

`untuple(x)`

* 无。

示例 `SELECT untuple(v6) FROM kv`

# functions-for-nulls · assumeNotNull 至 toNullable

> 在 ClickHouse 查 functions-for-nulls 的参数、写法或返回结果时读。

### assumeNotNull

`assumeNotNull(x)`

适用于 1.1.0 起。如果原始值不是 NULL，则返回对应的非 Nullable 类型值；如果输入值为 NULL，则返回一个任意值。Any

示例 `SELECT assumeNotNull(y) FROM table`

### coalesce

`coalesce(x[, y, ...])`

返回第一个非 NULL 的参数；如果所有参数都是 NULL，则返回 NULL。Any 或 NULL

示例 `SELECT name, coalesce(mail, phone, CAST(telegram,'Nullable(String)')) FROM aBook`

### firstNonDefault

`firstNonDefault(arg1[, arg2[ ...]])`

适用于 25.9.0 起。返回类型是所有参数的公共超类型

示例 `SELECT firstNonDefault(0, 1, 2)`

### ifNull

`ifNull(x, alt)`

如果 x 不是 NULL，则返回 x 的值，否则返回 alt。Any

示例 `SELECT ifNull('a', 'b'), ifNull(NULL, 'b')`

### isNotNull

`isNotNull(x)`

如果 x 不为 NULL，则返回 1，否则返回 0。UInt8

示例 `SELECT x FROM t_null WHERE isNotNull(y)`

### isNull

`isNull(x)`

当 x 为 NULL 时返回 1，否则返回 0。UInt8

示例 `SELECT x FROM t_null WHERE isNull(y)`

### isNullable

`isNullable(x)`

适用于 22.7.0 起。如果 x 的数据类型是 Nullable，则返回 1，否则返回 0。UInt8

示例 `SELECT isNullable(ordinary_col), isNullable(nullable_col) FROM tab`

### isZeroOrNull

`isZeroOrNull(x)`

当 x 为 NULL 或等于零时返回 1，否则返回 0。返回类型为 UInt8/16/32/64 或 Float32/Float64

示例 `SELECT x FROM t_null WHERE isZeroOrNull(y)`

### nullIf

`nullIf(x, y)`

如果两个参数相等，则返回 NULL，否则返回第一个参数。NULL 或 Nullable(x)

示例 `SELECT nullIf(1, 1), nullIf(1, 2)`

### toNullable

`toNullable(x)`

适用于 1.1.0 起。返回输入值，但其类型为 Nullable。Nullable(Any)

示例 `SELECT toTypeName(10), toTypeName(toNullable(10))`

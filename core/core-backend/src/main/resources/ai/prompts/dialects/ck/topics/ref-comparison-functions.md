# comparison-functions · equals 至 nullInIgnoreSet

> 在 ClickHouse 查 comparison-functions 的参数、写法或返回结果时读。

### equals

`equals(a, b) -- a = b -- a == b`

返回 UInt8 类型的值：如果 a 等于 b 则返回 1，否则返回 0。

示例 `SELECT 1 = 1, 1 = 2`

### globalIn

`globalIn(x, set)`

如果 x 在 set 中则返回 1，否则返回 0。UInt8

示例 `SELECT 1 IN (1, 2, 3)`

### globalInIgnoreSet

`globalIn(x, set)`

适用于 1.1.0 起。如果 x 在 Set 中则返回 1，否则返回 0。 UInt8

示例 `SELECT 1 IN (1, 2, 3)`

### globalNotIn

`globalNotIn(x, set)`

适用于 1.1.0 起。如果 x 不在该 Set 中，则返回 1，否则返回 0。UInt8

示例 `SELECT 4 NOT IN (1, 2, 3)`

### globalNotInIgnoreSet

`globalNotIn(x, set)`

适用于 1.1.0 起。如果 x 不在该集合中，返回 1，否则返回 0。UInt8

示例 `SELECT 4 NOT IN (1, 2, 3)`

### globalNotNullIn

`globalNotNullIn(x, set)`

适用于 1.1.0 起。如果 x 不在该集合中，则返回 1，否则返回 0。UInt8

示例 `SELECT notNullIn(NULL, tuple(1, NULL))`

### globalNotNullInIgnoreSet

`globalNotNullIn(x, set)`

适用于 1.1.0 起。若 x 不在 Set 中，则返回 1，否则返回 0。UInt8

示例 `SELECT notNullIn(NULL, tuple(1, NULL))`

### globalNullIn

`globalNullIn(x, set)`

适用于 1.1.0 起。如果 x 在 Set 中，则返回 1，否则返回 0。UInt8

示例 `SELECT nullIn(NULL, tuple(1, NULL))`

### globalNullInIgnoreSet

`globalNullIn(x, set)`

适用于 1.1.0 起。如果 x 在 Set 中则返回 1，否则返回 0。UInt8

示例 `SELECT nullIn(NULL, tuple(1, NULL))`

### greater

`greater(a, b) -- a > b`

如果 a 大于 b，则返回 1，否则返回 0，类型为 UInt8

示例 `SELECT 2 > 1, 1 > 2`

### greaterOrEquals

`greaterOrEquals(a, b) -- a >= b`

适用于 1.1.0 起。如果 a 大于或等于 b，则返回 1，否则返回 0，返回类型为 UInt8

示例 `SELECT 2 >= 1, 2 >= 2, 1 >= 2`

### in

`in(x, set)`

适用于 1.1.0 起。如果 x 在集合中则返回 1，否则返回 0。 UInt8

示例 `SELECT 1 IN (1, 2, 3)`

### inIgnoreSet

`in(x, set)`

适用于 1.1.0 起。如果 x 在该集合中则返回 1，否则返回 0。 UInt8

示例 `SELECT 1 IN (1, 2, 3)`

### isDistinctFrom

`isDistinctFrom(x, y)`

适用于 25.11.0 起。如果两个值不相同，则返回 true，并将 NULL 当作可比较的值处理：

### isNotDistinctFrom

`isNotDistinctFrom(x, y)`

适用于 23.8.0 起。在将 NULL 视为可比较值的情况下，如果两个值相等，则返回 true：

### less

`less(a, b) -- a < b`

如果 a 小于 b，则返回 1，否则返回 0，类型为 UInt8

示例 `SELECT 1 < 2, 2 < 1`

### lessOrEquals

`lessOrEquals(a, b) -- a <= b`

如果 a 小于或等于 b，则返回 1，否则返回 0，类型为 UInt8

示例 `SELECT 1 <= 2, 2 <= 2, 3 <= 2`

### notEquals

`notEquals(a, b) -- a != b -- a <> b`

如果 a 不等于 b，返回 1，否则返回 0。UInt8

示例 `SELECT 1 != 2, 1 != 1`

### notIn

`notIn(x, set)`

适用于 1.1.0 起。如果 x 不在 Set 中，则返回 1，否则返回 0。UInt8

示例 `SELECT 4 NOT IN (1, 2, 3)`

### notInIgnoreSet

`notIn(x, set)`

适用于 1.1.0 起。如果 x 不在该集合中，则返回 1，否则返回 0。UInt8

示例 `SELECT 4 NOT IN (1, 2, 3)`

### notNullIn

`notNullIn(x, set)`

适用于 1.1.0 起。如果 x 不在 Set 中，则返回 1；否则返回 0。UInt8

示例 `SELECT notNullIn(NULL, tuple(1, NULL))`

### notNullInIgnoreSet

`notNullIn(x, set)`

适用于 1.1.0 起。如果 x 不在 set 中则返回 1，否则返回 0。UInt8

示例 `SELECT notNullIn(NULL, tuple(1, NULL))`

### nullIn

`nullIn(x, set)`

如果 x 在 Set 中则返回 1，否则返回 0。 UInt8

示例 `SELECT nullIn(NULL, tuple(1, NULL))`

### nullInIgnoreSet

`nullIn(x, set)`

适用于 1.1.0 起。如果 x 在集合中，则返回 1；否则返回 0。UInt8

示例 `SELECT nullIn(NULL, tuple(1, NULL))`

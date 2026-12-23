# rounding-functions · ceil 至 trunc

> 在 ClickHouse 查 rounding-functions 的参数、写法或返回结果时读。

### ceil

`ceiling(x[, N])`

别名 ceiling。返回与 x 类型相同的舍入结果。Float* 或 Decimal* 或 (U)Int*

示例 `SELECT ceiling(123.45, 1) AS rounded`

### floor

`floor(x[, N])`

适用于 1.1.0 起。返回与 x 类型相同的舍入结果值。Float* 或 Decimal* 或 (U)Int*

示例 `SELECT floor(123.45, 1) AS rounded`

### round

`round(x[, N])`

返回与 x 类型相同的舍入结果。Float* 或 Decimal* 或 (U)Int*

### roundAge

`roundAge(num)`

适用于 1.1.0 起。返回 age 所属区间的最小或最大年龄值。UInt8

### roundBankers

`roundBankers(x[, N])`

适用于 20.1.0 起。返回按银行家舍入法得到的取整结果。(U)Int* 或 Decimal* 或 Float*

### roundDown

`roundDown(num, arr)`

返回将 num 向下取整到 arr 中某个元素后的数值。如果该值小于最小边界值，则返回最小边界值。(U)Int* 或 Float*

### roundDuration

`roundDuration(num)`

适用于 1.1.0 起。当 num &lt; 1 时返回 0。否则返回以下值之一：1, 10, 30, 60, 120, 180, 240, 300, 600, 1200, 1800, 3600, 7200, 18000, 36000。UInt16

### roundToExp2

`roundToExp2(num)`

适用于 1.1.0 起。返回将 num 向下取整为最接近的 2 的非负整数次幂的结果，当 num < 1 时返回 0。(U)Int* 或 Float*

### trunc

`truncate(x[, N])`

适用于 1.1.0 起。别名 truncate。返回与 x 类型相同的舍入后数值。Float* 或 Decimal* 或 (U)Int*

示例 `SELECT truncate(123.499, 1) AS res`

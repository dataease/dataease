# conditional-functions · clamp 至 multiIf

> 在 ClickHouse 查 conditional-functions 的参数、写法或返回结果时读。

### clamp

`clamp(value, min, max)`

适用于 24.5.0 起。返回被限制在 [min, max] 区间内的值。

示例 `SELECT clamp(5, 1, 10) AS result`

### greatest

`greatest(x1[, x2, ...])`

适用于 1.1.0 起。返回参数中最大的值，并提升为兼容的最大类型。Any

示例 `SELECT greatest(1, 2, toUInt8(3), 3.) AS result, toTypeName(result) AS type`

### if

`if(cond, then, else)`

适用于 1.1.0 起。根据条件 cond，返回 then 或 else 表达式的结果。

示例 `SELECT if(1, 2 + 2, 2 + 6) AS res`

### least

`least(x1[, x2, ...])`

返回参数中的最小值，并提升到其可兼容的最大类型。Any

示例 `SELECT least(1, 2, toUInt8(3), 3.) AS result, toTypeName(result) AS type`

### multiIf

`multiIf(cond_1, then_1, cond_2, then_2, ..., else)`

适用于 1.1.0 起。别名 caseWithoutExpression, caseWithoutExpr。对于与 cond_N 匹配的条件，返回对应的 then_N 结果，否则返回 else 分支的结果。

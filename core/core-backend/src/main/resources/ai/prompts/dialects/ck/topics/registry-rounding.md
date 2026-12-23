# 注册表 Rounding · ceiling 至 truncate

> 在 ClickHouse 26.11 查 注册表 Rounding 的参数、写法或返回结果时读。

### ceiling

`ceiling(x[, N])`

等价名称 ceil。起始版本 1.1.0。参数类型 x Float* / Decimal* / (U)Int*；N (U)Int*。返回 Float*, Decimal*, (U)Int*。

示例 `SELECT ceiling(123.45, 1) AS rounded`

### truncate

`truncate(x[, N])`

等价名称 trunc。起始版本 1.1.0。参数类型 x Float* / Decimal* / (U)Int*；N (U)Int*。返回 Float*, Decimal*, (U)Int*。

示例 `SELECT truncate(123.499, 1) AS res`

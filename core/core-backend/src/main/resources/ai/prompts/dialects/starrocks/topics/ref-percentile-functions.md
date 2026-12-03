# percentile functions · percentile_approx_raw 至 percentile_union

> 在 StarRocks 3.5 查询 percentile functions 的参数、写法或返回值时读。

### percentile_approx_raw

`PERCENTILE_APPROX_RAW(x, y)`

计算给定参数 `x` 的百分位数。`x` 可以是列或者数值。如果 `x` 是列，则先对该列进行升序排序，然后取精确的第 `y` 位百分数。

### percentile_empty

`PERCENTILE_EMPTY()`

构造一个 `percentile` 类型的数值，主要用于 INSERT 或 Stream Load 导入时填充默认值。

### percentile_hash

`PERCENTILE_HASH(x)`

将 `double` 类型数值构造成 `percentile` 类型数值。

示例 `select percentile_approx_raw(percentile_hash(234.234), 0.99)`

### percentile_union

`percentile_union(expr)`

用于对分组结果进行聚合。

# quantile functions · QUANTILE_PERCENT 至 TO_QUANTILE_STATE

> 在 Apache Doris 3.x 查询 quantile functions 的参数、写法或返回值时读。

### QUANTILE_PERCENT

`QUANTILE_PERCENT(<quantile_state>, <percent>)`

`QUANTILE_PERCENT` 函数用于计算给定百分比的分位数值。它接受两个参数：一个 quantile_state 列和一个表示百分比的常量浮点数。该函数返回一个浮点数，表示给定百分比位置的分位数值。

### QUANTILE_STATE_EMPTY

`QUANTILE_STATE_EMPTY()`

返回一个空的 `quantile_state` 类型列。

示例 `select quantile_percent(quantile_union(quantile_state_empty()), 0)`

### TO_QUANTILE_STATE

`TO_QUANTILE_STATE(<raw_data>, <compression>)`

此函数将数值类型转化成 `QUANTILE_STATE` 类型。 compression 参数是可选项，可设置范围是[2048, 10000]，值越大，后续分位数近似计算的精度越高，内存消耗越大，计算耗时越长。 compression 参数未指定或设置的值在[2048, 10000]范围外，以 2048 的默认值运行

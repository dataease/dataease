# combinators · FOREACH 至 UNION

> 在 Apache Doris 3.x 查询 combinators 的参数、写法或返回值时读。

### FOREACH

`AGGREGATE_FUNCTION_FOREACH(arg...)`

将表的聚合函数转换为聚合相应数组项并返回结果数组的数组的聚合函数。例如，`sum_foreach` 对于数组 [1, 2], [3, 4, 5]和[6, 7]返回结果 [10, 13, 5] 之后将相应的数组项添加在一起。

### MERGE

`AGGREGATE_FUNCTION_MERGE(agg_state)`

将聚合中间结果进行聚合并计算获得实际结果。 结果的类型与`AGGREGATE_FUNCTION`一致。

### STATE

`AGGREGATE_FUNCTION_STATE(arg...)`

返回聚合函数的中间结果，可以用于后续的聚合或者通过 merge 组合器获得实际计算结果，也可以直接写入 agg_state 类型的表保存下来。 结果的类型为 agg_state，agg_state 中的函数签名为`AGGREGATE_FUNCTION(arg...)`。

### UNION

`AGGREGATE_FUNCTION_UNION(agg_state)`

将多个聚合中间结果聚合为一个。 结果的类型为 agg_state，函数签名与入参一致。

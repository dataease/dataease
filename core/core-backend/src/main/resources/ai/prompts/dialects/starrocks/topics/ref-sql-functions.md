# sql functions · CAST 至 Window functions

> 在 StarRocks 3.5 查询 sql functions 的参数、写法或返回值时读。

### CAST

`cast (input as type)`

将 `input` 转换成指定数据类型的值，如 `cast (input as BIGINT)` 将当前 `input` 转换为 BIGINT 类型的值。

示例 `select cast('9.5' as DECIMAL(10,2))`

### Lambda expression

`parameter -> expression`

Lambda 表达式（Lambda expression）是一种匿名函数，可以作为高阶函数的传入参数，不能单独使用。Lambda 表达式可以让代码更加简洁、紧凑、可扩展。

### Window functions

`function(arguments) OVER ([PARTITION BY keys] [ORDER BY keys] [window_frame])`

按分区、排序与窗口帧逐行计算。函数支持的子句各异，具体写法见窗口专题。

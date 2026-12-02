# table functions · generate_series

> 在 StarRocks 3.5 查询 table functions 的参数、写法或返回值时读。

### generate_series

`GENERATE_SERIES(start, end [, step])`

逐步生成整数序列，包括能到达的终值。步长默认为 1 且不能为 0。常量参数在 FROM 中使用 TABLE 包装。

示例 `SELECT generate_series FROM TABLE(generate_series(1, 3)) ORDER BY generate_series`

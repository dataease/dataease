# struct functions · named_struct 至 row

> 在 StarRocks 3.5 查询 struct functions 的参数、写法或返回值时读。

### named_struct

`STRUCT named_struct({STRING name1, ANY val1} [, ...] )`

根据给定的字段名和字段值来构建 STRUCT。该参数支持 named struct，使用该函数时需要指定字段名称。

示例 `SELECT named_struct('a', 1, 'b', 2, 'c', 3)`

### row

`STRUCT row(ANY val, ...)`

根据给定的一个或多个值来构建 STRUCT。该函数支持 unnamed struct，使用该函数时无需指定字段名，StarRocks 会自动生成字段名，例如 `col1, col2,...`。

示例 `select row(1,"Apple","Pear")`

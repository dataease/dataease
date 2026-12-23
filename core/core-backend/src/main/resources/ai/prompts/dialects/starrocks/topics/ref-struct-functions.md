# struct functions · named_struct 至 row

> 在 StarRocks 3.5 按名称访问结构体字段或构造有名、匿名的 STRUCT时读。

### named_struct

`STRUCT named_struct({STRING name1, ANY val1} [, ...] )`

按给定名称和值创建有类型的字段。若 `NAMED_STRUCT('qty',2)` 的结果列名为 s，外层 `s.qty` 得到整数 2。
字段名按 STRUCT 的已知结构解析。

示例 `SELECT named_struct('a', 1, 'b', 2, 'c', 3)`

### row

`STRUCT row(ANY val, ...)`

根据给定的一个或多个值来构建 STRUCT。该函数支持 unnamed struct，使用该函数时无需指定字段名，StarRocks 会自动生成字段名，例如 `col1, col2,...`。

示例 `select row(1,"Apple","Pear")`

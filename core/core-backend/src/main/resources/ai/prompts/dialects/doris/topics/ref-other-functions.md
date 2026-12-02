# other functions · CONVERT_TO 至 FIELD

> 在 Apache Doris 3.x 查询 other functions 的参数、写法或返回值时读。

### CONVERT_TO

`CONVERT_TO(<column>, <character>)`

将指定的 VARCHAR 列的字符编码转换为目标字符集，常用于 ORDER BY 子句中对包含中文的列进行按拼音排序。当前仅支持将 `<character>` 转换为 `'gbk'` 编码。

### ESQUERY

`ESQUERY(<field>, <query_dsl>)`

`ESQUERY(<field>, <query_dsl>)` 函数用于将无法用 SQL 表达的查询下推到 Elasticsearch 进行过滤。 第一个参数 `<field>` 用于关联索引，第二个参数 `<query_dsl>` 为 Elasticsearch 的基本 Query DSL 的 JSON 表达式， JSON 需使用 `{}` 包裹，并且必须包含且仅包含一个根键，例如 `match_phrase`、`geo_shape`、`bool` 等。

### FIELD

`FIELD(<expr>, <param> [, ...])`

返回 `<expr>` 在参数列表中的位置（基于 1 的索引），常用于 `ORDER BY` 子句中实现自定义排序。如果 `<expr>` 不在参数列表中，或 `<expr>` 为 `NULL`，则返回 `0`。在自定义排序中，不在参数列表中的数据会被排到最前面，可通过 `asc` 或 `desc` 控制整体排序顺序；对于 `NULL` 值，可以使用 `nulls first` 或 `nulls last` 控制排序顺序。

示例 `SELECT FIELD(2, 3, 1, 2, 5)`

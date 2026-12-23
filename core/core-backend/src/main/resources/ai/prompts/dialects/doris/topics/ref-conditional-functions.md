# conditional functions · COALESCE 至 NULLIF

> 在 Apache Doris 3.x 查询 conditional functions 的参数、写法或返回值时读。

### COALESCE

`COALESCE(<expr> [, ...])`

返回参数列表中从左到右第一个非空表达式。如果所有参数都为 NULL，则返回 NULL。

示例 `SELECT COALESCE(NULL, '1111', '0000')`

### GREATEST

`GREATEST(<expr> [, ...])`

比较多个表达式的大小，并返回其中的最大值。如果任意参数为 `NULL`，则返回 `NULL`。

示例 `SELECT GREATEST(-1, 0, 5, 8)`

### IF

`IF(<condition>, <value_true>, <value_false_or_null>)`

如果表达式 `<condition>` 成立，则返回 `<value_true>`；否则返回 `<value_false_or_null>`。 返回类型：`<value_true>` 表达式的结果类型。

### IFNULL

`IFNULL(<expr1>, <expr2>)`

如果 `<expr1>` 的值不为 `NULL`，则返回 `<expr1>`；否则返回 `<expr2>`。

示例 `SELECT IFNULL(1, 0)`

### LEAST

`LEAST(<expr> [, ...])`

比较多个表达式的大小，返回其中的最小值。如果任意参数为 `NULL`，则返回 `NULL`。

示例 `SELECT LEAST(-1, 0, 5, 8)`

### NOT_NULL_OR_EMPTY

`NOT_NULL_OR_EMPTY (<str>)`

`not_null_or_empty` 函数用于判断给定的值是否为非 NULL 且非空。如果输入值不为 NULL 且不为空，则返回 true；否则返回 false。

示例 `select not_null_or_empty(null)`

### NULL_OR_EMPTY

`NULL_OR_EMPTY (<str>)`

`null_or_empty` 函数用于判断给定的值是否为 NULL 或空。如果输入值为 NULL 或空字符串，则返回 true，否则返回 false。

示例 `select null_or_empty(null)`

### NULLIF

`NULLIF(<expr1>, <expr2>)`

- Returns NULL if <expr1> is equal to <expr2>. - Otherwise, returns the value of <expr1>.

示例 `SELECT NULLIF(1, 1)`

# type-conversion · CAST 至 CONVERT

> 在 Elasticsearch SQL 8.17 查 type-conversion 的参数、写法或返回结果时读。

### CAST

同一函数的登记名称为 `CAST`、`CONVERT`。

`CAST( expression AS data_type)`

示例 `SELECT CAST('123' AS INT) AS int`

### CONVERT

`CONVERT( expression, data_type)`

示例 `SELECT CONVERT('123', SQL_INTEGER) AS int`

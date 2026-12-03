# operators · exists

> 在 ClickHouse 查 operators 的参数、写法或返回结果时读。

### exists

`EXISTS(subquery)`

示例 `SELECT EXISTS(SELECT * FROM numbers(10) WHERE number > 8), EXISTS(SELECT * FROM numbers(10) WHERE number > 11)`

# search · MATCH 至 SCORE

> 在 Elasticsearch SQL 8.17 查 search 的参数、写法或返回结果时读。

### MATCH

`MATCH( field_exp, constant_exp [, options])`

示例 `SELECT author, name FROM library WHERE MATCH(author, 'frank')`

### QUERY

`QUERY( constant_exp [, options])`

示例 `SELECT author, name, SCORE() FROM library WHERE QUERY('name:dune')`

### SCORE

`SCORE()`

返回 double numeric value。

示例 `SELECT SCORE(), * FROM library WHERE MATCH(name, 'dune') ORDER BY SCORE() DESC`

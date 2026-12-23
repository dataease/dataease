# like-rlike · LIKE 至 RLIKE

> 在 Elasticsearch SQL 8.17 查 like-rlike 的参数、写法或返回结果时读。

### LIKE

`expression LIKE constant_exp`

示例 `SELECT author, name FROM library WHERE name LIKE 'Dune%'`

### RLIKE

`expression RLIKE constant_exp`

示例 `SELECT author, name FROM library WHERE name RLIKE 'Child.* Dune'`

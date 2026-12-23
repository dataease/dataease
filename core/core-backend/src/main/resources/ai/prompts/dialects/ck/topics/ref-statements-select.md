# statements select · all 至 union

> 在 ClickHouse 查 statements select 的参数、写法或返回结果时读。

### all

示例 `SELECT sum(ALL number) FROM numbers(10)`

### join

`SELECT <expr_list> FROM <left_table> [GLOBAL] [INNER|LEFT|RIGHT|FULL|CROSS] [OUTER|SEMI|ANTI|ANY|ALL|ASOF] JOIN <right_table> (ON <expr_list>)|(USING <column_list>) ...`

示例 `SELECT l.number, r.number FROM numbers(2) AS l INNER JOIN numbers(2) AS r ON l.number = r.number ORDER BY l.number`

### replace_modifier

示例 `SELECT * REPLACE (number + 1 AS number) FROM numbers(2)`

### union

示例 `SELECT 1 AS n UNION ALL SELECT 2 AS n`

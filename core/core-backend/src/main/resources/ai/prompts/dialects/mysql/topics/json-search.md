# JSON 路径取值、判断与展开行

> 按 JSON_EXTRACT、JSON_VALUE 或箭头找键，检查数组成员，或用 JSON_TABLE 展开数组时读。

路径从 `$` 开始，`$.a[0]` 为 a 数组首项，含空格的键可写 `$."sale price"`。`.*`、`[*]`、`**` 用于允许通配的函数。
包含/修改等函数对通配有单独限制。箭头 `->` 返回 JSON，`->>` 取未加引号的文本。JSON null 是一个文档值。缺失路径和 SQL NULL
含义不同。

- `JSON_EXTRACT(doc,path[,path...])` 返回 JSON，多路径/多匹配可包装为数组。无匹配返回 SQL NULL。
  `json_col->'$.a'` 是列加字符串字面路径的简写，`json_col->>'$.a'` 再做 JSON_UNQUOTE。
  `JSON_EXTRACT('{"a":[2,4]}','$.a[1]')` 得 JSON 数 4。
  `JSON_UNQUOTE(JSON_EXTRACT('{"s":"A"}','$.s'))` 得 SQL 文本 A。
- `JSON_VALUE(doc,path [RETURNING type]
  [NULL|ERROR|DEFAULT literal ON EMPTY] [NULL|ERROR|DEFAULT literal ON ERROR])`
  自 8.0.21 起取单个标量。默认 VARCHAR(512)，无值和转换错误默认 NULL。可返回 SIGNED、UNSIGNED、DECIMAL、
  FLOAT、DOUBLE、DATE、TIME、DATETIME、YEAR、CHAR 或 JSON 等允许目标。
  `JSON_VALUE('{"qty":"4"}','$.qty' RETURNING UNSIGNED)` 得整数 4。非法 JSON
  文本或路径本身仍会报错。
- `JSON_CONTAINS(target,candidate[,path])` 判断包含关系。候选本身是合法 JSON。
  `JSON_CONTAINS_PATH(doc,'one'|'all',p[,p...])` 判断任一/全体路径存在。
  `JSON_OVERLAPS(doc1,doc2)`（8.0.17+）判定是否共享数组元素或完全相同的键值对。
  `v MEMBER OF(json_array)`（8.0.17+）按类型匹配数组成员。`SELECT 2 MEMBER OF('[2,"3"]')` 为
  1，数值 3 不等于字符串 "3"。
- `JSON_KEYS(doc[,path])` 返回对象最外层键的 JSON 数组，非对象/缺失返回 NULL。
  `JSON_SEARCH(doc,'one'|'all',pattern[,escape[,path...]])` 查字符串，返回路径字符串、多个路径数组或
  NULL。模式的 %/_ 同 LIKE。如 `JSON_SEARCH('["A","B"]','one','B')` 得 "$[1]"。
- `JSON_TABLE(doc,row_path COLUMNS (...)) AS jt`（8.0.4+）把路径每个匹配转换为一行，别名必需。列可写
  `seq FOR ORDINALITY`（从 1 起）、`col type PATH path`、
  `has_col INT EXISTS PATH path`，或 `NESTED [PATH] path COLUMNS (...)`。值列可依次指定
  `{NULL|DEFAULT json_text|ERROR} ON EMPTY`、
  `{NULL|DEFAULT json_text|ERROR} ON ERROR`。8.0.21+ JSON null 转 SQL NULL。兄弟
  NESTED 依次贡献行，缺失子路径按外连接方式补空。允许引用同一 FROM 中较早的列。

```sql
SELECT j.seq,j.qty FROM JSON_TABLE(
  '[{"qty":2},{}]', '$[*]' COLUMNS (
    seq FOR ORDINALITY, qty INT PATH '$.qty' DEFAULT '0' ON EMPTY
  )
) AS j ORDER BY j.seq
```

结果为 (1,2)、(2,0)。JSON_TABLE 是 SQL 行源。计算字段需核对当前支持的标量公式。

MySQL 8.0.46 · 2026-12-01。
[json-search-functions](https://dev.mysql.com/doc/refman/8.0/en/json-search-functions.html)
[json-table-functions](https://dev.mysql.com/doc/refman/8.0/en/json-table-functions.html)
[json](https://dev.mysql.com/doc/refman/8.0/en/json.html)

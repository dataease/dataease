# JSON 路径取值、判断与展开行

> 按路径取值、区分缺键与 JSON null、检查数组成员或用 JSON_TABLE 展开数组时读。

以下涉及 JSON_OVERLAPS 和 MEMBER OF 的写法要求 MySQL 8.0.17 或更高版本。

{{shared:mysql/json-path}}

- `JSON_VALUE(doc,path [RETURNING type]
  [NULL|ERROR|DEFAULT literal ON EMPTY] [NULL|ERROR|DEFAULT literal ON ERROR])`
  自 8.0.21 起取单个标量。默认 VARCHAR(512)，无值和转换错误默认 NULL。可返回 SIGNED、UNSIGNED、DECIMAL、
  FLOAT、DOUBLE、DATE、TIME、DATETIME、YEAR、CHAR 或 JSON 等允许目标。
  `JSON_VALUE('{"qty":"4"}','$.qty' RETURNING UNSIGNED)` 得整数 4。非法 JSON
  文本或路径本身仍会报错。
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

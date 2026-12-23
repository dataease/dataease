路径从 `$` 开始，`$.a[0]` 为 a 数组首项，含空格的键可写 `$."sale price"`。`.*`、`[*]`、`**` 用于允许通配的函数。
包含/修改等函数对通配有单独限制。箭头 `->` 返回 JSON，`->>` 取未加引号的文本。
用 `JSON_TYPE(JSON_EXTRACT(doc,path))` 区分结果。
键存在且值为 JSON null 时得到文本 `'NULL'`，缺键或输入文档为 SQL NULL 时得到 SQL NULL。
先用 `doc IS NULL` 判断输入。

- `JSON_EXTRACT(doc,path[,path...])` 返回 JSON，多路径/多匹配可包装为数组。无匹配返回 SQL NULL。
  `json_col->'$.a'` 是列加字符串字面路径的简写，`json_col->>'$.a'` 再做 JSON_UNQUOTE。
  `JSON_EXTRACT('{"a":[2,4]}','$.a[1]')` 得 JSON 数 4。
  `JSON_UNQUOTE(JSON_EXTRACT('{"s":"A"}','$.s'))` 得 SQL 文本 A。
- `JSON_CONTAINS(target,candidate[,path])` 判断包含关系。候选本身是合法 JSON。
  `JSON_CONTAINS_PATH(doc,'one'|'all',p[,p...])` 判断任一/全体路径存在。
  `JSON_OVERLAPS(doc1,doc2)` 判定是否共享数组元素或完全相同的键值对。
  `v MEMBER OF(json_array)` 按类型匹配数组成员。`SELECT 2 MEMBER OF('[2,"3"]')` 为
  1，数值 3 不等于字符串 "3"。
- `JSON_KEYS(doc[,path])` 返回对象最外层键的 JSON 数组，非对象/缺失返回 NULL。
  `JSON_SEARCH(doc,'one'|'all',pattern[,escape[,path...]])` 查字符串，返回路径字符串、多个路径数组或
  NULL。模式的 %/_ 同 LIKE。如 `JSON_SEARCH('["A","B"]','one','B')` 得 "$[1]"。

~~~sql
WITH x AS (SELECT CAST('{"qty":2,"tags":["A",null]}' AS JSON) AS j)
SELECT CAST(j->>'$.qty' AS UNSIGNED)+1, JSON_LENGTH(j,'$.tags'),
       JSON_CONTAINS(j,'"A"','$.tags'), JSON_TYPE(JSON_EXTRACT(j,'$.tags[1]')),
       JSON_EXTRACT(j,'$.missing') IS NULL FROM x
~~~

应得到 3、2、1、文本 'NULL'、1。需要进行数值运算时先显式 CAST。计算字段需要这个标量时，可在单源数据集 SQL 中提取并命名，在公式中引用该字段。

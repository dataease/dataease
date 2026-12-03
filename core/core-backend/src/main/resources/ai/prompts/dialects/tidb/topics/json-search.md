# JSON 路径、成员、键值、校验与存储空间

> 取 JSON 字段、判断数组成员、查找路径、区分缺键与 JSON null 或校验文档结构时读。

路径从 $ 起，$.field 取键，$[0] 取首项，带特殊字符的键用双引号。通配符 .*、[*] 可返回多个命中；修改路径或要求唯一位置的函数按其参数限制使用。SQL NULL、路径未命中与 JSON null 有不同语义。

- `JSON_EXTRACT(doc,path[,path,...])` 得到 JSON；单路径缺失为 SQL NULL，多值可包装为数组。`column->'$.k'` 是单路径形式，`column->>'$.k'` 等于 `JSON_UNQUOTE(JSON_EXTRACT(column,'$.k'))`。JSON_UNQUOTE(x) 返回文本；数值运算前显式 CAST。JSON_KEYS(doc[,path]) 返回对象键名数组。
- `JSON_CONTAINS(doc,candidate[,path])` 返回包含关系的 1/0，candidate 应为 JSON 文档。`JSON_CONTAINS_PATH(doc,'one'|'all',path,...)` 判断路径存在性。JSON_OVERLAPS(a,b) 查数组共同元素或对象共同键值对。`value MEMBER OF(array)` 测精确成员，数值和字符串区分类型。
- `JSON_SEARCH(doc,'one'|'all',search_str[,escape_char[,path,...]])` 按类似 LIKE 的文本模式搜索字符串叶节点，返回路径或路径数组，未找到为 SQL NULL。
- `JSON_TYPE(doc)` 返回根类型名称，JSON_DEPTH(doc) 返回嵌套深度，JSON_LENGTH(doc[,path]) 取数组长度、对象键数或标量的 1。JSON_VALID(text) 检查能否解析，JSON_SCHEMA_VALID(schema,doc) 按受支持的 JSON Schema 关键字返回布尔结果。验证失败原因应依据业务 schema 检查，8.5 缺少 JSON_SCHEMA_VALIDATION_REPORT。
- `JSON_PRETTY(doc)` 得可读文本；JSON_STORAGE_SIZE(doc) 估计二进制表示的字节数，TiKV 压缩后的物理大小另计。JSON_STORAGE_FREE(doc) 对合法值恒为 0。JSON_VALUE 和表值 JSON_TABLE 在此基线未实现。

~~~sql
WITH x AS (SELECT CAST('{"qty":2,"tags":["A",null]}' AS JSON) AS j)
SELECT CAST(j->>'$.qty' AS UNSIGNED)+1, JSON_LENGTH(j,'$.tags'),
       JSON_CONTAINS(j,'"A"','$.tags'), JSON_TYPE(JSON_EXTRACT(j,'$.tags[1]')),
       JSON_EXTRACT(j,'$.missing') IS NULL FROM x
~~~

应得到 3、2、1、文本 'NULL'、1。JSON_TYPE 对 JSON null 返回文本 `'NULL'`，
对 SQL NULL 返回 SQL NULL。若要区分输入文档为 SQL NULL 和文档缺键，先判断 `j IS NULL`。
计算字段需要这个标量时，可在单源数据集 SQL 中提取并命名，在公式中引用该字段。

无效的 schema 会使 JSON_SCHEMA_VALID 报错。简单的结构约束可用 `SELECT JSON_SCHEMA_VALID('{"type":"array","minItems":2}', '[1]')`，结果为 0。

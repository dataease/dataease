# 构造、转换、验证和测量 JSON

> 生成 JSON 对象/数组，修改返回的文档，验证 JSON Schema 或估算存储大小时读。

以下修改函数在 SELECT 中返回新的 JSON 值。以 `d='{"a":[2],"b":"x"}'` 为文档示例，可用该字面量直接替换 d。普通 SQL
字符串作为值保留其字符串类型，需插入对象时用 JSON_OBJECT 或 CAST(... AS JSON)。多组路径按从左到右的顺序作用于中间结果。

- `JSON_ARRAY([v,...])` 返回数组，`JSON_OBJECT([key,v,...])` 返回对象，键不能为空且键值成对。
  `JSON_OBJECT('a',JSON_ARRAY(2,4))` 得 {"a":[2,4]}。`JSON_QUOTE(text)` 把文本转为带
  JSON 引号和转义的文本。`JSON_UNQUOTE(j)` 解开 JSON 字符串引号。
- `JSON_SET(d,path,v[,path,v...])` 可覆盖或新增。`JSON_INSERT` 同一签名仅创建缺失项。`JSON_REPLACE`
  仅替换存在项。`JSON_SET(d,'$.b',3)` 得 b 为数字 3 的文档，同参数用于 INSERT 则保留原 b，REPLACE 替换 b。
  `JSON_REMOVE(d,path[,path...])` 删除指定项，例 `JSON_REMOVE(d,'$.b')` 得 {"a":[2]}。
  修改路径禁止 * 或 **，删除根路径不合法。
- `JSON_ARRAY_APPEND(d,path,v[,path,v...])` 追加到目标数组，对匹配的非数组值可先包装为数组。
  `JSON_ARRAY_INSERT(d,path,v[,path,v...])` 在路径指定的数组元素前插入。
  `JSON_ARRAY_APPEND(d,'$.a',4)` 得 a=[2,4]，`JSON_ARRAY_INSERT(d,'$.a[0]',4)` 得
  a=[4,2]。
- `JSON_MERGE_PATCH(d1,d2[,d...])` 按 RFC 7396 合并，对象重复键使用后值，补丁的 null 值可删除键。
  `JSON_MERGE_PRESERVE(d1,d2[,d...])` 合并并保留重复值，`JSON_MERGE` 是其弃用别名。如
  `JSON_MERGE_PRESERVE('{"a":2}','{"a":3}')` 的 a 为 [2,3]，PATCH 的 a 为 3。
- `JSON_DEPTH(d)` 返回最大嵌套层数，`JSON_LENGTH(d[,path])` 返回所选对象成员数或数组元素数（标量为 1）。
  `JSON_TYPE(j)` 返回 'OBJECT'、'ARRAY' 等类型名。`JSON_VALID(v)` 判断文本是否是合法 JSON，
  `JSON_VALID('x')` 为 0。`JSON_PRETTY(d)` 返回缩进格式的字符串。`JSON_STORAGE_SIZE(d)` 为二进制
  JSON 所需字节，`JSON_STORAGE_FREE(json_col)` 返回部分更新释放的空间，字面量返回 0。
- 8.0.17+ `JSON_SCHEMA_VALID(schema,doc)` 返回 1/0，
  `JSON_SCHEMA_VALIDATION_REPORT(schema,doc)` 返回含 valid 以及失败时位置、原因的 JSON 对象。
  `JSON_SCHEMA_VALID('{"type":"array"}','[2]')` 为 1。支持 JSON Schema Draft 4 的受限实现，
  不支持外部引用。非法 JSON/schema 可能报错。

MySQL 8.0.46 · 2026-12-01。
[json-creation-functions](https://dev.mysql.com/doc/refman/8.0/en/json-creation-functions.html)
[json-modification-functions](https://dev.mysql.com/doc/refman/8.0/en/json-modification-functions.html)
[json-attribute-functions](https://dev.mysql.com/doc/refman/8.0/en/json-attribute-functions.html)
[json-utility-functions](https://dev.mysql.com/doc/refman/8.0/en/json-utility-functions.html)
[json-validation-functions](https://dev.mysql.com/doc/refman/8.0/en/json-validation-functions.html)

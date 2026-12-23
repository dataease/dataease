以下修改函数在 SELECT 中返回新的 JSON 值。以 `d='{"a":[2],"b":"x"}'` 为文档示例，可用该字面量直接替换 d。普通 SQL
字符串作为值保留其字符串类型，需插入对象时用 JSON_OBJECT 或 CAST(... AS JSON)。多组路径按从左到右的顺序作用于中间结果。

- `JSON_ARRAY([v,...])` 返回数组，SQL NULL 元素成为 JSON null。
  `JSON_OBJECT([key,v,...])` 接受成对的键和值，键不能为 SQL NULL，允许空字符串键。
  `JSON_OBJECT('a',JSON_ARRAY(2,4))` 得 {"a":[2,4]}。`JSON_QUOTE(text)` 把文本转为带
  JSON 引号和转义的文本。`JSON_UNQUOTE(j)` 解开 JSON 字符串引号。
- `JSON_SET(d,path,v[,path,v...])` 可覆盖或新增。`JSON_INSERT` 同一签名仅创建缺失项。`JSON_REPLACE`
  仅替换存在项。`JSON_SET(d,'$.b',3)` 得 b 为数字 3 的文档，同参数用于 INSERT 则保留原 b，REPLACE 替换 b。
  `JSON_REMOVE(d,path[,path...])` 删除指定项，例 `JSON_REMOVE(d,'$.b')` 得 {"a":[2]}。
  修改路径禁止 * 或 **，删除根路径不合法。
- `JSON_ARRAY_APPEND(d,path,v[,path,v...])` 追加到目标数组，对匹配的非数组值可先包装为数组。
  `JSON_ARRAY_INSERT(d,path,v[,path,v...])` 在路径指定的数组元素前插入，后续下标可能移动。
  `JSON_ARRAY_APPEND(d,'$.a',4)` 得 a=[2,4]，`JSON_ARRAY_INSERT(d,'$.a[0]',4)` 得
  a=[4,2]。
- `JSON_MERGE_PATCH(d1,d2[,d...])` 按 RFC 7396 逐个套用补丁。对象成员递归合并，标量用后值覆盖，补丁对象中的 null 可删除对应旧键。
  `JSON_MERGE_PRESERVE(d1,d2[,d...])` 合并并保留重复值，`JSON_MERGE` 是其旧名。如
  `JSON_MERGE_PRESERVE('{"a":2}','{"a":3}')` 的 a 为 [2,3]，PATCH 的 a 为 3。

~~~sql
SELECT JSON_SET('{"a":1}','$.a',2,'$.b',3),
       JSON_ARRAY_INSERT('[1,3]','$[1]',2),
       JSON_MERGE_PATCH('{"a":1,"b":2}','{"a":null,"c":3}')
~~~

预期依次为对象 {"a":2,"b":3}、数组 [1,2,3]、对象 {"b":2,"c":3}。对象键的展示次序不影响含义。跨行收集用 JSON_ARRAYAGG(v)、JSON_OBJECTAGG(k,v)。

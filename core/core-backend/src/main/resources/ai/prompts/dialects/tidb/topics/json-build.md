# 构造、变换、合并 JSON 文档

> 组装对象、追加数组、按路径覆盖或合并两份文档，同时保留原列时读。

以下函数在 SELECT 中返回新值。普通 SQL 字符串插入时成为 JSON 字符串，需要嵌套数组/对象时先 CAST(... AS JSON)。

- `JSON_ARRAY([v,...])` 按顺序生成数组，SQL NULL 成为 JSON null。`JSON_OBJECT([k,v,...])` 接受成对的键和值，键必须非 NULL。`JSON_QUOTE(text)` 得到 JSON 字符串表示，JSON_UNQUOTE 可取回内容。
- `JSON_SET(doc,path,v[,path,v,...])` 新增或覆盖；相同参数形式的 JSON_INSERT 只新增缺失位置，JSON_REPLACE 只修改已存在位置。`JSON_REMOVE(doc,path[,path,...])` 删除指定成员。多个路径从左到右作用在中间结果上。
- `JSON_ARRAY_APPEND(doc,path,v[,path,v,...])` 追加到目标数组末尾，标量目标可自动包装。手册也列出旧名 JSON_APPEND，生成 SQL 选用在 8.5.8 注册表中可确认的 JSON_ARRAY_APPEND。`JSON_ARRAY_INSERT(doc,path,v[,path,v,...])` 在数组位置前插入，后续下标可能移动。
- `JSON_MERGE_PATCH(doc,doc2[,doc3,...])` 逐个套用补丁，对象中 JSON null 会删除对应旧键。JSON_MERGE_PRESERVE 同样接两个或多个文档，将重复键的值合并保留；JSON_MERGE 是它的旧名。跨行收集用 JSON_ARRAYAGG(v)、JSON_OBJECTAGG(k,v)。

~~~sql
SELECT JSON_SET('{"a":1}','$.a',2,'$.b',3),
       JSON_ARRAY_INSERT('[1,3]','$[1]',2),
       JSON_MERGE_PATCH('{"a":1,"b":2}','{"a":null,"c":3}')
~~~

预期依次为对象 {"a":2,"b":3}、数组 [1,2,3]、对象 {"b":2,"c":3}；对象键的展示次序不影响含义。

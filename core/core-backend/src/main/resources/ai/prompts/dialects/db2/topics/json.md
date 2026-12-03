# JSON 标量、对象、数组与关系表

> 需要提取 JSON 类型化字段、判断路径存在、构造 JSON 文档、处理嵌套对象或将 JSON 映射成关系表时读。

Db2 SQL/JSON 路径使用 strict 或 lax 和根标记 `$`。 对需要数值计算的属性指定 RETURNING INTEGER 或 DECIMAL；区分路径不存在、JSON null、类型转换失败和 SQL NULL。

### JSON_VALUE

`JSON_VALUE(doc, path [RETURNING type] [on_empty] [on_error])`。取单一标量，默认 CLOB(2G)。可用 NULL、ERROR 或 DEFAULT ... ON EMPTY/ERROR 决定异常行为。例如 `JSON_VALUE('{"qty":3}','strict $.qty' RETURNING INTEGER)`。

### JSON_QUERY

`JSON_QUERY(doc, path [RETURNING type] [wrapper] [on_empty] [on_error])`。返回 JSON 表示，默认 CLOB(2G)；可指定数组包装。例如 `JSON_QUERY('{"items":[1,2]}','strict $.items')`。

### JSON_OBJECT

`JSON_OBJECT(KEY k VALUE v [, ...] [ABSENT ON NULL | NULL ON NULL])`。将键值组装为 JSON 对象，默认 NULL ON NULL。例如 `JSON_OBJECT(KEY 'qty' VALUE 3)`。

### JSON_ARRAY

`JSON_ARRAY(v [, ...] [ABSENT ON NULL | NULL ON NULL])`。构造 JSON 数组，默认 ABSENT ON NULL。例如 `JSON_ARRAY(1,2,NULL NULL ON NULL)`。

### JSON_TO_BSON

`JSON_TO_BSON(json_text)`。将有效 JSON 文本编码为 BSON 二进制字符串。例如 `JSON_TO_BSON('{"id":7}')`。

### BSON_TO_JSON

`BSON_TO_JSON(bson_bytes)`。将 BSON 解码为 JSON 字符串。例如 `BSON_TO_JSON(JSON_TO_BSON('{"id":7}'))`。

### JSON_ARRAYAGG

`JSON_ARRAYAGG(x ORDER BY sort_key [NULL ON NULL])`。分组聚合成 JSON 数组，显式排序固定元素次序，默认忽略 SQL NULL。例如 `JSON_ARRAYAGG(amount ORDER BY order_id)`。

### JSON_EXISTS

`JSON_EXISTS(doc, path [TRUE/FALSE/UNKNOWN/ERROR ON ERROR])`。在谓词中检查路径是否能定位元素，指定错误处理方式。例如 `WHERE JSON_EXISTS(doc,'strict $.id' FALSE ON ERROR)`。

### JSON_TABLE

`JSON_TABLE(doc, 'strict $' COLUMNS (name type PATH column_path, ...))`。将 JSON 对象的属性投影成有 SQL 类型的关系列；11.5 本参考的行路径固定为 strict $，具体属性路径写在列定义中。例如 `SELECT j.qty FROM orders o, JSON_TABLE(o.doc,'strict $' COLUMNS (qty INTEGER PATH 'strict $.qty')) AS j`。

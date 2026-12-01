# JSON、JSONB 与 JSONPath · json_query 至 jsonb_each_text

> 构造、提取、聚合或查询 JSON 与 JSONB时读。

SQL NULL、JSON null 和缺失字段有不同含义。数组按零起始。-> 保持 JSON，->> 变成 text。JSONPath 使用 $ 指根，@ 指过滤项。例如 `jsonb_path_query_array('[2,8,10]', '$[*] ? (@ > 5)')` 得 [8,10]。SQL/JSON 的 ON EMPTY、ON ERROR、包装数组及引号选项按各函数选择。

## json_query

json_exists / json_value / json_query，SQL/JSON 路径查询。分别测试路径存在、取单个标量、返回 JSON 片段。按 ON EMPTY、ON ERROR 处理缺项或错误。

- `JSON_QUERY(context_item, path_expression [ PASSING { value AS varname } [, ...]] [ RETURNING data_type [ FORMAT JSON [ ENCODING UTF8 ] ] ] [ { WITHOUT | WITH { CONDITIONAL | [UNCONDITIONAL] } } [ ARRAY ] WRAPPER ] [ { KEEP | OMIT } QUOTES [ ON SCALAR STRING ] ] [ { ERROR | NULL | EMPTY { [ ARRAY ] | OBJECT } | DEFAULT expression } ON EMPTY ] [ { ERROR | NULL | EMPTY { [ ARRAY ] | OBJECT } | DEFAULT expression } ON ERROR ]) jsonb`

例如 `json_query('{"qty":[8]}', '$.qty')`。该样例得到 `[8]`。

## json_scalar

将 SQL 标量转为 JSON 标量，SQL NULL 得到 SQL NULL。

- `json_scalar(expression)`

例如 `json_scalar(8)`。该样例得到 `8`。

## json_serialize

将 SQL/JSON 值序列化为指定的字符或二进制类型。

- `json_serialize(expression [ FORMAT JSON [ ENCODING UTF8 ] ] [ RETURNING data_type [ FORMAT JSON [ ENCODING UTF8 ] ] ])`

例如 `json_serialize(json '{"qty":8}' RETURNING text)`。该样例得到 `{"qty":8}`。

## json_strip_nulls

递归移除对象中值为 JSON null 的键。

- `json_strip_nulls(json) → json`

目录重载（参数 → 返回）

- `json_strip_nulls(json) → json`

例如 `json_strip_nulls('{"qty":null,"q":8}')`。该样例得到 `{"q":8}`。

## json_table

FROM 中按行路径产生关系，COLUMNS 用 PATH、EXISTS、FOR ORDINALITY 或 NESTED PATH 定义结果列。

- `JSON_TABLE(
  context_item, path_expression [ AS json_path_name ] [ PASSING { value AS varname } [, ...] ]
  COLUMNS(json_table_column [, ...])
  [ { ERROR | EMPTY [ARRAY]} ON ERROR ]
  )
  where json_table_column is:
  name FOR ORDINALITY
  | name type
  [ FORMAT JSON [ENCODING UTF8]]
  [ PATH path_expression ]
  [ { WITHOUT | WITH { CONDITIONAL | [UNCONDITIONAL] } } [ ARRAY ] WRAPPER ]
  [ { KEEP | OMIT } QUOTES [ ON SCALAR STRING ] ]
  [ { ERROR | NULL | EMPTY { [ARRAY] | OBJECT } | DEFAULT expression } ON EMPTY ]
  [ { ERROR | NULL | EMPTY { [ARRAY] | OBJECT } | DEFAULT expression } ON ERROR ]
  | name type EXISTS [ PATH path_expression ]
  [ { ERROR | TRUE | FALSE | UNKNOWN } ON ERROR ]
  | NESTED [ PATH ] path_expression [ AS json_path_name ] COLUMNS(json_table_column [, ...])`

例如 `SELECT * FROM JSON_TABLE('[{"qty":8}]', '$[*]' COLUMNS (n FOR ORDINALITY, qty int PATH '$.qty')) AS items`。

## json_to_record

在 FROM 为结果指定列名和 SQL 类型，将对象转一行。

- `json_to_record(json) → record`

目录重载（参数 → 返回）

- `json_to_record(json) → record`

例如 `SELECT * FROM json_to_record('{"qty":8}') AS t(qty integer)`。该样例得到 `8`。

## json_to_recordset

在 FROM 为结果指定结构，将对象数组转多行。

- `json_to_recordset(json) → setof record`

目录重载（参数 → 返回）

- `json_to_recordset(json) → SETOF record`

例如 `SELECT * FROM json_to_recordset('[{"qty":8}]') AS t(qty integer)`。该样例得到 `8`。

## json_typeof

返回 JSON 顶层种类的文本标签。JSON null 返回字符串 null。

- `json_typeof(json) → text`

目录重载（参数 → 返回）

- `json_typeof(json) → text`

例如 `json_typeof('[8]')`。该样例得到 `array`。

## json_value

json_exists / json_value / json_query，SQL/JSON 路径查询。分别测试路径存在、取单个标量、返回 JSON 片段。按 ON EMPTY、ON ERROR 处理缺项或错误。

- `JSON_VALUE(context_item, path_expression [ PASSING { value AS varname } [, ...]] [ RETURNING data_type ] [ { ERROR | NULL | DEFAULT expression } ON EMPTY ] [ { ERROR | NULL | DEFAULT expression } ON ERROR ]) text`

例如 `json_value('{"qty":8}', '$.qty' RETURNING integer)`。该样例得到 `8`。

## jsonb_array_elements

将数组的每个元素展开为保留 JSON 类型的一行。

- `jsonb_array_elements(jsonb) → setof jsonb`

目录重载（参数 → 返回）

- `jsonb_array_elements(from_json jsonb, OUT value jsonb) → SETOF jsonb`

例如 `jsonb_array_elements('[8,null,10]')`。该样例得到 `8、null、10`。

## jsonb_array_elements_text

将数组元素展开为文本行，JSON null 转 SQL NULL。

- `jsonb_array_elements_text(jsonb) → setof text`

目录重载（参数 → 返回）

- `jsonb_array_elements_text(from_json jsonb, OUT value text) → SETOF text`

例如 `jsonb_array_elements_text('[8,null,10]')`。该样例得到 `8、NULL、10`。

## jsonb_array_length

计算最外层数组的元素数。

- `jsonb_array_length(jsonb) → integer`

目录重载（参数 → 返回）

- `jsonb_array_length(jsonb) → integer`

例如 `jsonb_array_length('[8,null,10]')`。该样例得到 `3`。

## jsonb_build_array

按实参位置构造异构数组。

- `jsonb_build_array(VARIADIC "any") → jsonb`

目录重载（参数 → 返回）

- `jsonb_build_array() → jsonb`
- `jsonb_build_array(VARIADIC "any") → jsonb`

例如 `jsonb_build_array(8,'Q2'::text)`。该样例得到 `[8, "Q2"]`。

## jsonb_build_object

按键、值交替构造对象，键不能为空。

- `jsonb_build_object(VARIADIC "any") → jsonb`

目录重载（参数 → 返回）

- `jsonb_build_object() → jsonb`
- `jsonb_build_object(VARIADIC "any") → jsonb`

例如 `jsonb_build_object('qty',8)`。该样例得到 `{"qty": 8}`。

## jsonb_each

把对象拆成键和 JSON 值两列。

- `jsonb_each(jsonb)(key text, value jsonb) → setof record`

目录重载（参数 → 返回）

- `jsonb_each(from_json jsonb, OUT key text, OUT value jsonb) → SETOF record`

例如 `jsonb_each('{"qty":8}')`。该样例得到 `(qty,8)`。

## jsonb_each_text

把对象拆成键和文本值两列。

- `jsonb_each_text(jsonb)(key text, value text) → setof record`

目录重载（参数 → 返回）

- `jsonb_each_text(from_json jsonb, OUT key text, OUT value text) → SETOF record`

例如 `jsonb_each_text('{"qty":8}')`。该样例得到 `(qty,8)`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-json.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

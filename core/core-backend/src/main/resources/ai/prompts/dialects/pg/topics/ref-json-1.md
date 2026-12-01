# JSON、JSONB 与 JSONPath · array_to_json 至 json_populate_recordset

> 构造、提取、聚合或查询 JSON 与 JSONB时读。

SQL NULL、JSON null 和缺失字段有不同含义。数组按零起始。-> 保持 JSON，->> 变成 text。JSONPath 使用 $ 指根，@ 指过滤项。例如 `jsonb_path_query_array('[2,8,10]', '$[*] ? (@ > 5)')` 得 [8,10]。SQL/JSON 的 ON EMPTY、ON ERROR、包装数组及引号选项按各函数选择。

## array_to_json

array_to_json / row_to_json，分别将 SQL 数组、复合行转换为 JSON 数组、对象。

- `array_to_json(anyarray [, boolean ]) → json`

目录重载（参数 → 返回）

- `array_to_json(anyarray) → json`
- `array_to_json(anyarray, boolean) → json`

例如 `array_to_json(ARRAY[2,4])`。该样例得到 `[2,4]`。

## json

从文本解析 JSON，可要求对象键唯一。

- `json(expression [ FORMAT JSON [ ENCODING UTF8 ]] [ { WITH | WITHOUT } UNIQUE [ KEYS ]]) → json`

例如 `json('{"qty":8}' WITH UNIQUE KEYS)`。该样例得到 `{"qty":8}`。

## json_array

以给定值或单列查询结果构造 JSON 数组，可控制空值策略及返回类型。

- `json_array([ { value_expression [ FORMAT JSON ] } [, ...] ] [ { NULL | ABSENT } ON NULL ] [ RETURNING data_type [ FORMAT JSON [ ENCODING UTF8 ] ] ])`
- `json_array([ query_expression ] [ RETURNING data_type [ FORMAT JSON [ ENCODING UTF8 ] ] ])`

例如 `json_array(8, NULL ABSENT ON NULL RETURNING jsonb)`。该样例得到 `[8]`。

## json_array_elements

将数组的每个元素展开为保留 JSON 类型的一行。

- `json_array_elements(json) → setof json`

目录重载（参数 → 返回）

- `json_array_elements(from_json json, OUT value json) → SETOF json`

例如 `json_array_elements('[8,null,10]')`。该样例得到 `8、null、10`。

## json_array_elements_text

将数组元素展开为文本行，JSON null 转 SQL NULL。

- `json_array_elements_text(json) → setof text`

目录重载（参数 → 返回）

- `json_array_elements_text(from_json json, OUT value text) → SETOF text`

例如 `json_array_elements_text('[8,null,10]')`。该样例得到 `8、NULL、10`。

## json_array_length

计算最外层数组的元素数。

- `json_array_length(json) → integer`

目录重载（参数 → 返回）

- `json_array_length(json) → integer`

例如 `json_array_length('[8,null,10]')`。该样例得到 `3`。

## json_build_array

按实参位置构造异构数组。

- `json_build_array(VARIADIC "any") → json`

目录重载（参数 → 返回）

- `json_build_array() → json`
- `json_build_array(VARIADIC "any") → json`

例如 `json_build_array(8,'Q2'::text)`。该样例得到 `[8, "Q2"]`。

## json_build_object

按键、值交替构造对象，键不能为空。

- `json_build_object(VARIADIC "any") → json`

目录重载（参数 → 返回）

- `json_build_object() → json`
- `json_build_object(VARIADIC "any") → json`

例如 `json_build_object('qty',8)`。该样例得到 `{"qty" : 8}`。

## json_each

把对象拆成键和 JSON 值两列。

- `json_each(json)(key text, value json) → setof record`

目录重载（参数 → 返回）

- `json_each(from_json json, OUT key text, OUT value json) → SETOF record`

例如 `json_each('{"qty":8}')`。该样例得到 `(qty,8)`。

## json_each_text

把对象拆成键和文本值两列。

- `json_each_text(json)(key text, value text) → setof record`

目录重载（参数 → 返回）

- `json_each_text(from_json json, OUT key text, OUT value text) → SETOF record`

例如 `json_each_text('{"qty":8}')`。该样例得到 `(qty,8)`。

## json_exists

json_exists / json_value / json_query，SQL/JSON 路径查询。分别测试路径存在、取单个标量、返回 JSON 片段。按 ON EMPTY、ON ERROR 处理缺项或错误。

- `JSON_EXISTS(context_item, path_expression [ PASSING { value AS varname } [, ...]] [{ TRUE | FALSE | UNKNOWN | ERROR } ON ERROR ]) boolean`

例如 `json_exists('{"qty":8}', '$.qty')`。该样例得到 `t`。

## json_extract_path

按顺序逐层读取，保持 JSON 类型。缺失路径返回 SQL NULL。

- `json_extract_path(from_json json, VARIADIC path_elems text[]) → json`

目录重载（参数 → 返回）

- `json_extract_path(from_json json, VARIADIC path_elems text[]) → json`

例如 `json_extract_path('{"q":[8]}','q','0')`。该样例得到 `8`。

## json_extract_path_text

逐层读取指定路径并转为文本。

- `json_extract_path_text(from_json json, VARIADIC path_elems text[]) → text`

目录重载（参数 → 返回）

- `json_extract_path_text(from_json json, VARIADIC path_elems text[]) → text`

例如 `json_extract_path_text('{"q":[8]}','q','0')`。该样例得到 `8`。

## json_object

从交替键值的 text[] 或两个平行 text[] 构造对象。JSON_OBJECT 还支持 SQL/JSON 的 KEY/VALUE、唯一性与空值策略。

- `json_object([ { key_expression { VALUE | ':' } value_expression [ FORMAT JSON [ ENCODING UTF8 ] ] }[, ...] ] [ { NULL | ABSENT } ON NULL ] [ { WITH | WITHOUT } UNIQUE [ KEYS ] ] [ RETURNING data_type [ FORMAT JSON [ ENCODING UTF8 ] ] ])`
- `json_object(text[]) → json`
- `json_object(keys text[], values text[]) → json`

目录重载（参数 → 返回）

- `json_object(text[]) → json`
- `json_object(text[], text[]) → json`

例如 `json_object(ARRAY['qty','8'])`。该样例得到 `{"qty" : "8"}`。

## json_object_keys

逐行列最外层对象的键。

- `json_object_keys(json) → setof text`

目录重载（参数 → 返回）

- `json_object_keys(json) → SETOF text`

例如 `json_object_keys('{"qty":8}')`。该样例得到 `qty`。

## json_populate_record

根据命名字段填充给定复合行。缺失字段取基础行的原值。

- `json_populate_record(base anyelement, from_json json) → anyelement`

目录重载（参数 → 返回）

- `json_populate_record(base anyelement, from_json json, use_json_as_text boolean DEFAULT false) → anyelement`

例如 `json_populate_record(NULL::pg_catalog.pg_class,'{"relpages":3}')`。该样例得到 `(,,,,,,,,,3,,,,,,,,,,,,,,,,,,,,,,,)`。

## json_populate_recordset

将对象数组展开为复合类型的多行。

- `json_populate_recordset(base anyelement, from_json json) → setof anyelement`

目录重载（参数 → 返回）

- `json_populate_recordset(base anyelement, from_json json, use_json_as_text boolean DEFAULT false) → SETOF anyelement`

例如 `json_populate_recordset(NULL::pg_catalog.pg_class,'[{"relpages":3}]')`。该样例得到 `(,,,,,,,,,3,,,,,,,,,,,,,,,,,,,,,,,)`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-json.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

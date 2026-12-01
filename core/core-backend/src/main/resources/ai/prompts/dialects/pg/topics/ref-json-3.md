# JSON、JSONB 与 JSONPath · jsonb_extract_path 至 jsonb_path_query_first

> 构造、提取、聚合或查询 JSON 与 JSONB时读。

SQL NULL、JSON null 和缺失字段有不同含义。数组按零起始。-> 保持 JSON，->> 变成 text。JSONPath 使用 $ 指根，@ 指过滤项。例如 `jsonb_path_query_array('[2,8,10]', '$[*] ? (@ > 5)')` 得 [8,10]。SQL/JSON 的 ON EMPTY、ON ERROR、包装数组及引号选项按各函数选择。

## jsonb_extract_path

按顺序逐层读取，保持 JSON 类型。缺失路径返回 SQL NULL。

- `jsonb_extract_path(from_json jsonb, VARIADIC path_elems text[]) → jsonb`

目录重载（参数 → 返回）

- `jsonb_extract_path(from_json jsonb, VARIADIC path_elems text[]) → jsonb`

例如 `jsonb_extract_path('{"q":[8]}','q','0')`。该样例得到 `8`。

## jsonb_extract_path_text

逐层读取指定路径并转为文本。

- `jsonb_extract_path_text(from_json jsonb, VARIADIC path_elems text[]) → text`

目录重载（参数 → 返回）

- `jsonb_extract_path_text(from_json jsonb, VARIADIC path_elems text[]) → text`

例如 `jsonb_extract_path_text('{"q":[8]}','q','0')`。该样例得到 `8`。

## jsonb_insert

按路径在数组元素之前或之后插入值，也可填入尚不存在的对象键。

- `jsonb_insert(jsonb_in jsonb, path text[], replacement jsonb [, insert_after boolean ]) → jsonb`

目录重载（参数 → 返回）

- `jsonb_insert(jsonb_in jsonb, path text[], replacement jsonb, insert_after boolean DEFAULT false) → jsonb`

例如 `jsonb_insert('[8,9]','{1}','10')`。该样例得到 `[8, 10, 9]`。

## jsonb_object

从交替键值的 text[] 或两个平行 text[] 构造对象。JSON_OBJECT 还支持 SQL/JSON 的 KEY/VALUE、唯一性与空值策略。

- `jsonb_object(text[]) → jsonb`
- `jsonb_object(keys text[], values text[]) → jsonb`

目录重载（参数 → 返回）

- `jsonb_object(text[]) → jsonb`
- `jsonb_object(text[], text[]) → jsonb`

例如 `jsonb_object(ARRAY['qty','8'])`。该样例得到 `{"qty": "8"}`。

## jsonb_object_keys

逐行列最外层对象的键。

- `jsonb_object_keys(jsonb) → setof text`

目录重载（参数 → 返回）

- `jsonb_object_keys(jsonb) → SETOF text`

例如 `jsonb_object_keys('{"qty":8}')`。该样例得到 `qty`。

## jsonb_path_exists

路径选出任一项时返回真。传 vars 可给路径变量赋值，silent 可压制特定执行错误。

- `jsonb_path_exists(target jsonb, path jsonpath [, vars jsonb [, silent boolean ]]) → boolean`

目录重载（参数 → 返回）

- `jsonb_path_exists(target jsonb, path jsonpath, vars jsonb DEFAULT '{}'::jsonb, silent boolean DEFAULT false) → boolean`

例如 `jsonb_path_exists('{"qty":8}','$.qty')`。该样例得到 `t`。

## jsonb_path_exists_tz

路径选出任一项时返回真。日期和时间比较依赖当前时区，函数稳定性为 stable。传 vars 可给路径变量赋值，silent 可压制特定执行错误。

- `jsonb_path_exists_tz(target jsonb, path jsonpath [, vars jsonb [, silent boolean ]]) → boolean`

目录重载（参数 → 返回）

- `jsonb_path_exists_tz(target jsonb, path jsonpath, vars jsonb DEFAULT '{}'::jsonb, silent boolean DEFAULT false) → boolean`

例如 `jsonb_path_exists_tz('{"qty":8}','$.qty')`。该样例得到 `t`。

## jsonb_path_match

取路径谓词的布尔结果。传 vars 可给路径变量赋值，silent 可压制特定执行错误。

- `jsonb_path_match(target jsonb, path jsonpath [, vars jsonb [, silent boolean ]]) → boolean`

目录重载（参数 → 返回）

- `jsonb_path_match(target jsonb, path jsonpath, vars jsonb DEFAULT '{}'::jsonb, silent boolean DEFAULT false) → boolean`

例如 `jsonb_path_match('{"qty":8}','$.qty > 5')`。该样例得到 `t`。

## jsonb_path_match_tz

取路径谓词的布尔结果。日期和时间比较依赖当前时区，函数稳定性为 stable。传 vars 可给路径变量赋值，silent 可压制特定执行错误。

- `jsonb_path_match_tz(target jsonb, path jsonpath [, vars jsonb [, silent boolean ]]) → boolean`

目录重载（参数 → 返回）

- `jsonb_path_match_tz(target jsonb, path jsonpath, vars jsonb DEFAULT '{}'::jsonb, silent boolean DEFAULT false) → boolean`

例如 `jsonb_path_match_tz('{"qty":8}','$.qty > 5')`。该样例得到 `t`。

## jsonb_path_query

逐行返回路径选出的所有项。传 vars 可给路径变量赋值，silent 可压制特定执行错误。

- `jsonb_path_query(target jsonb, path jsonpath [, vars jsonb [, silent boolean ]]) → setof jsonb`

目录重载（参数 → 返回）

- `jsonb_path_query(target jsonb, path jsonpath, vars jsonb DEFAULT '{}'::jsonb, silent boolean DEFAULT false) → SETOF jsonb`

例如 `jsonb_path_query('{"qty":8}','$.qty')`。该样例得到 `8`。

## jsonb_path_query_array

把路径结果包装成数组。传 vars 可给路径变量赋值，silent 可压制特定执行错误。

- `jsonb_path_query_array(target jsonb, path jsonpath [, vars jsonb [, silent boolean ]]) → jsonb`

目录重载（参数 → 返回）

- `jsonb_path_query_array(target jsonb, path jsonpath, vars jsonb DEFAULT '{}'::jsonb, silent boolean DEFAULT false) → jsonb`

例如 `jsonb_path_query_array('{"qty":8}','$.qty')`。该样例得到 `[8]`。

## jsonb_path_query_array_tz

把路径结果包装成数组。日期和时间比较依赖当前时区，函数稳定性为 stable。传 vars 可给路径变量赋值，silent 可压制特定执行错误。

- `jsonb_path_query_array_tz(target jsonb, path jsonpath [, vars jsonb [, silent boolean ]]) → jsonb`

目录重载（参数 → 返回）

- `jsonb_path_query_array_tz(target jsonb, path jsonpath, vars jsonb DEFAULT '{}'::jsonb, silent boolean DEFAULT false) → jsonb`

例如 `jsonb_path_query_array_tz('{"qty":8}','$.qty')`。该样例得到 `[8]`。

## jsonb_path_query_first

取路径结果的首项，缺失时返回 NULL。传 vars 可给路径变量赋值，silent 可压制特定执行错误。

- `jsonb_path_query_first(target jsonb, path jsonpath [, vars jsonb [, silent boolean ]]) → jsonb`

目录重载（参数 → 返回）

- `jsonb_path_query_first(target jsonb, path jsonpath, vars jsonb DEFAULT '{}'::jsonb, silent boolean DEFAULT false) → jsonb`

例如 `jsonb_path_query_first('{"qty":8}','$.qty')`。该样例得到 `8`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-json.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

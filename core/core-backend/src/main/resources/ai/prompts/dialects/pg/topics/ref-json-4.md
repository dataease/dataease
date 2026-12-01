# JSON、JSONB 与 JSONPath · jsonb_path_query_first_tz 至 jsonb_typeof

> 构造、提取、聚合或查询 JSON 与 JSONB时读。

SQL NULL、JSON null 和缺失字段有不同含义。数组按零起始。-> 保持 JSON，->> 变成 text。JSONPath 使用 $ 指根，@ 指过滤项。例如 `jsonb_path_query_array('[2,8,10]', '$[*] ? (@ > 5)')` 得 [8,10]。SQL/JSON 的 ON EMPTY、ON ERROR、包装数组及引号选项按各函数选择。

## jsonb_path_query_first_tz

取路径结果的首项，缺失时返回 NULL。日期和时间比较依赖当前时区，函数稳定性为 stable。传 vars 可给路径变量赋值，silent 可压制特定执行错误。

- `jsonb_path_query_first_tz(target jsonb, path jsonpath [, vars jsonb [, silent boolean ]]) → jsonb`

目录重载（参数 → 返回）

- `jsonb_path_query_first_tz(target jsonb, path jsonpath, vars jsonb DEFAULT '{}'::jsonb, silent boolean DEFAULT false) → jsonb`

例如 `jsonb_path_query_first_tz('{"qty":8}','$.qty')`。该样例得到 `8`。

## jsonb_path_query_tz

逐行返回路径选出的所有项。日期和时间比较依赖当前时区，函数稳定性为 stable。传 vars 可给路径变量赋值，silent 可压制特定执行错误。

- `jsonb_path_query_tz(target jsonb, path jsonpath [, vars jsonb [, silent boolean ]]) → setof jsonb`

目录重载（参数 → 返回）

- `jsonb_path_query_tz(target jsonb, path jsonpath, vars jsonb DEFAULT '{}'::jsonb, silent boolean DEFAULT false) → SETOF jsonb`

例如 `jsonb_path_query_tz('{"qty":8}','$.qty')`。该样例得到 `8`。

## jsonb_populate_record

根据命名字段填充给定复合行。缺失字段取基础行的原值。

- `jsonb_populate_record(base anyelement, from_json jsonb) → anyelement`

目录重载（参数 → 返回）

- `jsonb_populate_record(anyelement, jsonb) → anyelement`

例如 `jsonb_populate_record(NULL::pg_catalog.pg_class,'{"relpages":3}')`。该样例得到 `(,,,,,,,,,3,,,,,,,,,,,,,,,,,,,,,,,)`。

## jsonb_populate_record_valid

判断 JSONB 能否转换为指定复合行类型并满足字段输入约束。

- `jsonb_populate_record_valid(base anyelement, from_json json) → boolean`

目录重载（参数 → 返回）

- `jsonb_populate_record_valid(anyelement, jsonb) → boolean`

例如 `jsonb_populate_record_valid(NULL::pg_catalog.pg_class,'{"relpages":3}')`。该样例得到 `t`。

## jsonb_populate_recordset

将对象数组展开为复合类型的多行。

- `jsonb_populate_recordset(base anyelement, from_json jsonb) → setof anyelement`

目录重载（参数 → 返回）

- `jsonb_populate_recordset(anyelement, jsonb) → SETOF anyelement`

例如 `jsonb_populate_recordset(NULL::pg_catalog.pg_class,'[{"relpages":3}]')`。该样例得到 `(,,,,,,,,,3,,,,,,,,,,,,,,,,,,,,,,,)`。

## jsonb_pretty

输出带缩进的 JSONB 文本，便于阅读。

- `jsonb_pretty(jsonb) → text`

目录重载（参数 → 返回）

- `jsonb_pretty(jsonb) → text`

例如 `jsonb_pretty('{"qty":8}')`。该样例得到 `{、    "qty": 8、}`。

## jsonb_set

按 text[] 路径替换或创建末级节点。lax 重载另行定义传入 SQL NULL 时的行为。

- `jsonb_set(jsonb_in jsonb, path text[], replacement jsonb [, create_if_missing boolean ]) → jsonb`

目录重载（参数 → 返回）

- `jsonb_set(jsonb_in jsonb, path text[], replacement jsonb, create_if_missing boolean DEFAULT true) → jsonb`

例如 `jsonb_set('{"qty":8}','{qty}','9')`。该样例得到 `{"qty": 9}`。

## jsonb_set_lax

按 text[] 路径替换或创建末级节点。lax 重载另行定义传入 SQL NULL 时的行为。

- `jsonb_set_lax(jsonb_in jsonb, path text[], replacement jsonb [, create_if_missing boolean [, null_value_treatment text ]]) → jsonb`

目录重载（参数 → 返回）

- `jsonb_set_lax(jsonb_in jsonb, path text[], replacement jsonb, create_if_missing boolean DEFAULT true, null_value_treatment text DEFAULT 'use_json_null'::text) → jsonb`

例如 `jsonb_set_lax('{"qty":8}','{qty}','9')`。该样例得到 `{"qty": 9}`。

## jsonb_strip_nulls

递归移除对象中值为 JSON null 的键。

- `jsonb_strip_nulls(jsonb) → jsonb`

目录重载（参数 → 返回）

- `jsonb_strip_nulls(jsonb) → jsonb`

例如 `jsonb_strip_nulls('{"qty":null,"q":8}')`。该样例得到 `{"q": 8}`。

## jsonb_to_record

在 FROM 为结果指定列名和 SQL 类型，将对象转一行。

- `jsonb_to_record(jsonb) → record`

目录重载（参数 → 返回）

- `jsonb_to_record(jsonb) → record`

例如 `SELECT * FROM jsonb_to_record('{"qty":8}') AS t(qty integer)`。该样例得到 `8`。

## jsonb_to_recordset

在 FROM 为结果指定结构，将对象数组转多行。

- `jsonb_to_recordset(jsonb) → setof record`

目录重载（参数 → 返回）

- `jsonb_to_recordset(jsonb) → SETOF record`

例如 `SELECT * FROM jsonb_to_recordset('[{"qty":8}]') AS t(qty integer)`。该样例得到 `8`。

## jsonb_typeof

返回 JSON 顶层种类的文本标签。JSON null 返回字符串 null。

- `jsonb_typeof(jsonb) → text`

目录重载（参数 → 返回）

- `jsonb_typeof(jsonb) → text`

例如 `jsonb_typeof('[8]')`。该样例得到 `array`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-json.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

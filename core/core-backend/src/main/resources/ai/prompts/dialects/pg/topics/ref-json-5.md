# JSON、JSONB 与 JSONPath · jsonpath 方法 至 运算符与谓词

> 构造、提取、聚合或查询 JSON 与 JSONB时读。

SQL NULL、JSON null 和缺失字段有不同含义。数组按零起始。-> 保持 JSON，->> 变成 text。JSONPath 使用 $ 指根，@ 指过滤项。例如 `jsonb_path_query_array('[2,8,10]', '$[*] ? (@ > 5)')` 得 [8,10]。SQL/JSON 的 ON EMPTY、ON ERROR、包装数组及引号选项按各函数选择。

## jsonpath 方法

这些形式在 jsonpath 路径内部使用。比较或过滤返回三值逻辑。路径方法可转换类型、计算大小或返回对象各键值。

- `expression IS [ NOT ] JSON [ { VALUE | SCALAR | ARRAY | OBJECT } ] [ { WITH | WITHOUT } UNIQUE [ KEYS ] ]`
- `number + number → number`
- `+ number → number`
- `number - number → number`
- `- number → number`
- `number * number → number`
- `number / number → number`
- `number % number → number`
- `value . type() → string`
- `value . size() → number`
- `value . boolean() → boolean`
- `value . string() → string`
- `value . double() → number`
- `number . ceiling() → number`
- `number . floor() → number`
- `number . abs() → number`
- `value . bigint() → bigint`
- `value . decimal([ precision [ , scale ] ]) → decimal`
- `value . integer() → integer`
- `value . number() → numeric`
- `string . datetime()(see note) → datetime_type`
- `string . datetime(template)(see note) → datetime_type`
- `string . date() → date`
- `string . time() → time without time zone`
- `string . time(precision) → time without time zone`
- `string . time_tz() → time with time zone`
- `string . time_tz(precision) → time with time zone`
- `string . timestamp() → timestamp without time zone`
- `string . timestamp(precision) → timestamp without time zone`
- `string . timestamp_tz() → timestamp with time zone`
- `string . timestamp_tz(precision) → timestamp with time zone`
- `object . keyvalue() → array`

例如 `jsonb_path_query_array('[8,12]','$[*] ? (@ >= 10)')`。该样例得到 `[12]`。

## jsonpath 谓词

这些形式在 jsonpath 路径内部使用。比较或过滤返回三值逻辑。路径方法可转换类型、计算大小或返回对象各键值。

- `?(condition)`
- `value == value → boolean`
- `value != value → boolean`
- `value <> value → boolean`
- `value < value → boolean`
- `value <= value → boolean`
- `value > value → boolean`
- `value >= value → boolean`
- `true → boolean`
- `false → boolean`
- `null → value`
- `boolean && boolean → boolean`
- `boolean || boolean → boolean`
- `! boolean → boolean`
- `boolean is unknown → boolean`
- `string like_regex string [ flag string ] → boolean`
- `string starts with string → boolean`
- `exists(path_expression) → boolean`

例如 `jsonb_path_query_array('[8,12]','$[*] ? (@ >= 10)')`。该样例得到 `[12]`。

## row_to_json

array_to_json / row_to_json，分别将 SQL 数组、复合行转换为 JSON 数组、对象。

- `row_to_json(record [, boolean ]) → json`

目录重载（参数 → 返回）

- `row_to_json(record) → json`
- `row_to_json(record, boolean) → json`

例如 `row_to_json(ROW(2,'Q2'))`。该样例得到 `{"f1":2,"f2":"Q2"}`。

## to_json

按 SQL 输入类型生成相应 JSON 值，数组或复合类型递归转换。

- `to_json(anyelement) → json`

目录重载（参数 → 返回）

- `to_json(anyelement) → json`

例如 `to_json(ARRAY[2,4])`。该样例得到 `[2,4]`。

## to_jsonb

按 SQL 输入类型生成相应 JSON 值，数组或复合类型递归转换。

- `to_jsonb(anyelement) → jsonb`

目录重载（参数 → 返回）

- `to_jsonb(anyelement) → jsonb`

例如 `to_jsonb(ARRAY[2,4])`。该样例得到 `[2, 4]`。

## 运算符与谓词

- `json -> integer → json`
- `jsonb -> integer → jsonb`
- `json -> text → json`
- `jsonb -> text → jsonb`
- `json ->> integer → text`
- `jsonb ->> integer → text`
- `json ->> text → text`
- `jsonb ->> text → text`
- `json #> text[] → json`
- `jsonb #> text[] → jsonb`
- `json #>> text[] → text`
- `jsonb #>> text[] → text`
- `jsonb @> jsonb → boolean`
- `jsonb <@ jsonb → boolean`
- `jsonb ? text → boolean`
- `jsonb ?| text[] → boolean`
- `jsonb ?& text[] → boolean`
- `jsonb || jsonb → jsonb`
- `jsonb - text → jsonb`
- `jsonb - text[] → jsonb`
- `jsonb - integer → jsonb`
- `jsonb #- text[] → jsonb`
- `jsonb @? jsonpath → boolean`
- `jsonb @@ jsonpath → boolean`

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-json.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

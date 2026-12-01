# JSON、JSONB 与 JSONPath的运算符重载

> 按符号和左右操作数类型选择JSON、JSONB 与 JSONPath操作符时读。

SQL NULL、JSON null 和缺失字段有不同含义。数组按零起始。-> 保持 JSON，->> 变成 text。JSONPath 使用 $ 指根，@ 指过滤项。例如 `jsonb_path_query_array('[2,8,10]', '$[*] ? (@ > 5)')` 得 [8,10]。SQL/JSON 的 ON EMPTY、ON ERROR、包装数组及引号选项按各函数选择。

## #-

- `jsonb #- text[] → jsonb`　删除路径对应的元素。

例如 `SELECT '{"qty":8}'::jsonb #- ARRAY['qty','cost']` 得到 `{"qty": 8}`。

## #>

- `jsonb #> text[] → jsonb`　按键路径取值，保留 JSON 类型。
- `json #> text[] → json`　按键路径取值，保留 JSON 类型。

## #>>

- `jsonb #>> text[] → text`　按键路径取值并转为文本。
- `json #>> text[] → text`　按键路径取值并转为文本。

## -

- `jsonb - text → jsonb`　删除对象键。
- `jsonb - integer → jsonb`　删除数组指定下标。
- `jsonb - text[] → jsonb`　删除多个对象键。

例如 `SELECT '{"qty":8}'::jsonb - 'qty'::text` 得到 `{}`。

## ->

- `jsonb -> text → jsonb`　按对象键取值，保留 JSON 类型。
- `jsonb -> integer → jsonb`　按数组下标取值，保留 JSON 类型。
- `json -> text → json`　按对象键取值，保留 JSON 类型。
- `json -> integer → json`　按数组下标取值，保留 JSON 类型。

例如 `SELECT '{"qty":8}'::jsonb -> 'qty'::text` 得到 `8`。

## ->>

- `jsonb ->> text → text`　按对象键取值并转为文本。
- `jsonb ->> integer → text`　按数组下标取值并转为文本。
- `json ->> text → text`　按对象键取值并转为文本。
- `json ->> integer → text`　按数组下标取值并转为文本。

例如 `SELECT '{"qty":8}'::jsonb ->> 'qty'::text` 得到 `8`。

## <

- `jsonb < jsonb → boolean`　小于。

例如 `SELECT '{"qty":8}'::jsonb < '{"qty":8}'::jsonb` 得到 `f`。

## <=

- `jsonb <= jsonb → boolean`　小于等于。

例如 `SELECT '{"qty":8}'::jsonb <= '{"qty":8}'::jsonb` 得到 `t`。

## <>

- `jsonb <> jsonb → boolean`　不相等。

例如 `SELECT '{"qty":8}'::jsonb <> '{"qty":8}'::jsonb` 得到 `f`。

## <@

- `jsonb <@ jsonb → boolean`　被右操作数包含。

例如 `SELECT '{"qty":8}'::jsonb <@ '{"qty":8}'::jsonb` 得到 `t`。

## =

- `jsonb = jsonb → boolean`　相等。

例如 `SELECT '{"qty":8}'::jsonb = '{"qty":8}'::jsonb` 得到 `t`。

## >

- `jsonb > jsonb → boolean`　大于。

例如 `SELECT '{"qty":8}'::jsonb > '{"qty":8}'::jsonb` 得到 `f`。

## >=

- `jsonb >= jsonb → boolean`　大于等于。

例如 `SELECT '{"qty":8}'::jsonb >= '{"qty":8}'::jsonb` 得到 `t`。

## ?

- `jsonb ? text → boolean`　存在目标键。

例如 `SELECT '{"qty":8}'::jsonb ? 'qty'::text` 得到 `t`。

## ?&

- `jsonb ?& text[] → boolean`　全部目标键存在。

例如 `SELECT '{"qty":8}'::jsonb ?& ARRAY['qty','cost']` 得到 `f`。

## ?|

- `jsonb ?| text[] → boolean`　至少一个目标键存在。

例如 `SELECT '{"qty":8}'::jsonb ?| ARRAY['qty','cost']` 得到 `t`。

## @>

- `jsonb @> jsonb → boolean`　包含右操作数。

例如 `SELECT '{"qty":8}'::jsonb @> '{"qty":8}'::jsonb` 得到 `t`。

## @?

- `jsonb @? jsonpath → boolean`　路径是否返回任一项。

例如 `SELECT '{"qty":8}'::jsonb @? '$.qty'::jsonpath` 得到 `t`。

## @@

- `jsonb @@ jsonpath → boolean`　计算路径谓词的布尔值。

例如 `SELECT '{"qty":8}'::jsonb @@ '$.qty > 4'::jsonpath` 得到 `t`。

## ||

- `jsonb || jsonb → jsonb`　顺序拼接。

例如 `SELECT '{"qty":8}'::jsonb || '{"qty":8}'::jsonb` 得到 `{"qty": 8}`。

PostgreSQL 17.12，2026-12-01 核对。[运算符目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_operator.dat) · [表达式](https://www.postgresql.org/docs/17/sql-expressions.html)

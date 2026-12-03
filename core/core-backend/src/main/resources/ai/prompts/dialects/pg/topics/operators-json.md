# JSON、JSONB 与 JSONPath的运算符重载

> 按键或路径从 JSON 提取值，区分缺键、JSON null、SQL NULL、文本和结构结果时读。

SQL NULL、JSON null 和缺失字段有不同含义。数组按零起始。-> 保持 JSON，->> 变成 text。JSONPath 使用 $ 指根，@ 指过滤项。例如 `jsonb_path_query_array('[2,8,10]', '$[*] ? (@ > 5)')` 得 [8,10]。SQL/JSON 的 ON EMPTY、ON ERROR、包装数组及引号选项按各函数选择。

缺键时，有类型的提取也返回 SQL NULL。键存在且值为 JSON null 时，
`jsonb_typeof(j -> 'nil')` 返回文本 `null`，`j ->> 'nil'` 为 SQL NULL。JSON 数组从 0 开始。
取首个颜色可用 `jsonb_extract_path_text('{"items":["blue"]}'::jsonb,'items','0')`，
返回文本 blue。DataEase SQL 编辑器若在解析路径符号时失败，改用该 PostgreSQL 函数。
计算字段仅接受公式目录支持的函数；需要原生 JSON 提取时，可在数据集 SQL 中生成标量列，再绑定该列。

## #-

- `jsonb #- text[] → jsonb`　删除路径对应的元素。

例如 `SELECT '{"qty":8}'::jsonb #- ARRAY['qty','cost']` 得到 `{"qty": 8}`。

## #>

- `jsonb #> text[] → jsonb`　按键路径取值，保留 JSON 类型。
- `json #> text[] → json`　按键路径取值，保留 JSON 类型。

例如 `SELECT '{"a":["red"]}'::json #> ARRAY['a','0'], '{"a":["red"]}'::jsonb #> ARRAY['a','0']`。两列均得到 JSON 字符串 `"red"`，结果类型分别为 json、jsonb。

## #>>

- `jsonb #>> text[] → text`　按键路径取值并转为文本。
- `json #>> text[] → text`　按键路径取值并转为文本。

例如 `SELECT '{"a":["red"]}'::json #>> ARRAY['a','0'], '{}'::jsonb #>> ARRAY['a','0']`。第一列是文本 red，路径缺失的第二列为 SQL NULL。

## -

- `jsonb - text → jsonb`　删除对象键。
- `jsonb - integer → jsonb`　删除数组指定下标。
- `jsonb - text[] → jsonb`　删除多个对象键。

例如 `SELECT '{"qty":8}'::jsonb - 'qty'::text` 得到 `{}`。

例如 `SELECT '["red","blue"]'::jsonb - 0, '{"a":1,"b":2}'::jsonb - ARRAY['a','b']`。得到 `["blue"]` 与 `{}`。整数按零起始下标删数组元素，键数组逐键删除。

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

例如 `SELECT '{"a":1}'::jsonb || '{"a":2}'::jsonb, '[1]'::jsonb || '[2,1]'::jsonb`。重复的对象键取右值，得到 `{"a": 2}`。两个数组按原顺序拼接为 `[1, 2, 1]`。

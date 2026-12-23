# GaussDB JSON 路径、文本提取与包含判断

> 取嵌套 JSON 属性，区分缺键、JSON null、SQL NULL 和文本结果时读。

{{shared:pg/postgresql-first}}

{{shared:pg/json-operators}}

{{shared:pg/json-path}}

- `Array-json(b) -> int` → json(b)。
- `object-json(b) -> text` → json(b)。
- `Array-json(b) ->> int` → text。
- `object-json(b) ->> text` → text。
- `container-json (b) #> text[]` → json(b)。
- `container-json (b) #>> text[]` → text。
- `jsonb @> jsonb` → boolean。左值包含右值。
- `jsonb <@ jsonb` → boolean。右值包含左值。
- `jsonb ? text` → boolean。顶层是否存在一个键或元素。
- `jsonb ?| text[]` → boolean。顶层是否命中任一给定键。
- `jsonb ?& text[]` → boolean。顶层是否包含全部给定键。
- `jsonb = jsonb` → boolean。相等。
- `jsonb <> jsonb` → boolean。不等于。
- `jsonb < jsonb` → boolean。小于。
- `jsonb > jsonb` → boolean。大于。
- `jsonb <= jsonb` → boolean。小于或等于。
- `jsonb >= jsonb` → boolean。大于或等于。

# GaussDB JSON 路径、文本提取与包含判断

> 取嵌套 JSON 属性，区分缺键、JSON null、SQL NULL 和文本结果时读。

同一个对象分别用 -> 和 ->> 访问数字，结果类型不同。`('{"qty":12}'::jsonb ->> 'qty')::int` 可用于数值排序。数组下标从 0 开始；路径找不到时得到 SQL NULL。

SQL 编辑器与计算字段助手均先尝试 PostgreSQL 表达式。
缺键时 `jsonb_extract_path(j,'nil')` 为 SQL NULL，键存在且为 JSON null 时，
`jsonb_typeof(jsonb_extract_path(j,'nil'))` 返回文本 null。两种输入的文本提取结果均为 SQL NULL。
比如 `jsonb_extract_path_text('{"items":["blue"]}'::jsonb,'items','0')` 得到文本 blue，
DataEase 中路径符号报错时可用这个函数。计算字段公式按目录校验，需要原生 SQL 的提取可先生成标量列。

- `Array-json(b) -> int` → json(b)。按索引或键返回原生 JSON 值。
- `object-json(b) -> text` → json(b)。按索引或键返回原生 JSON 值。
- `Array-json(b) ->> int` → text。取普通文本。
- `object-json(b) ->> text` → text。取普通文本。
- `container-json (b) #> text[]` → json(b)。按路径取 JSON。
- `container-json (b) #>> text[]` → text。按路径取文本。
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

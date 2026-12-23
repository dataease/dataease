`->` 按键或下标取值并保留 JSON 或 JSONB 类型，`->>` 返回 text。数字按值排序前可转换类型，如 `('{"qty":12}'::jsonb ->> 'qty')::int`。
`#>` 和 `#>>` 按 text[] 路径分别提取结构值和文本，路径不存在时返回 SQL NULL。例如 `jsonb_typeof(j -> 'nil')` 在缺键时为 SQL NULL，在键值为 JSON null 时返回文本 `null`，`j ->> 'nil'` 会把两者都转成 SQL NULL。

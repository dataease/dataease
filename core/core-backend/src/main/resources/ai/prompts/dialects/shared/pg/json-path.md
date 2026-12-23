JSON 数组下标从 0 开始。`jsonb_extract_path_text('{"items":["blue"]}'::jsonb,'items','0')` 得到文本 blue。若 DataEase SQL 编辑器解析路径符号失败，可改用这个 PostgreSQL 函数。

缺键时 `jsonb_extract_path(j,'nil')` 返回 SQL NULL。键存在且值为 JSON null 时，`jsonb_typeof(jsonb_extract_path(j,'nil'))` 返回文本 `null`。两种情况下，`jsonb_extract_path_text(j,'nil')` 均为 SQL NULL。

计算字段仅接受公式目录支持的函数。需要原生 JSON 提取时，可在数据集 SQL 中生成标量列，再绑定该列。

# like predicate functions · like 至 regexp_replace

> 在 StarRocks 3.5 查询 like predicate functions 的参数、写法或返回值时读。

### like

`BOOLEAN like(VARCHAR expr, VARCHAR pattern)`

判断字符串 `expr` 是否模糊匹配给定的模式 `pattern`，匹配成功返回 1，否则返回 0。LIKE 通常与 `%`、`_` 结合使用，`%` 表示 0 个、一个或多个字符，`_` 表示单个字符。

示例 `select like("star","star")`

### regexp

`BOOLEAN regexp(VARCHAR expr, VARCHAR pattern)`

判断目标字符串 `expr` 是否匹配给定的正则表达式 `pattern`。匹配成功返回 1，否则返回 0。如果任何一个输入参数为 NULL，则返回 NULL。

示例 `select regexp("abc123","abc*")`

### regexp_extract

`VARCHAR regexp_extract(VARCHAR str, VARCHAR pattern, int pos)`

对字符串 str 进行正则匹配，抽取符合 pattern 的第 pos 个匹配部分，需要 pattern 完全匹配 str 中的某部分，才能返回 pattern 部分中需匹配部分，如果没有匹配就返回空字符串。

### regexp_extract_all

`ARRAY<VARCHAR> regexp_extract_all(VARCHAR str, VARCHAR pattern, BIGINT pos)`

从 `str` 中提取与正则表达式 `pattern` 相匹配的子字符串并返回一个字符串数组。字符串必须匹配 `pos` 指定的正则分组。

### regexp_replace

`VARCHAR regexp_replace(VARCHAR str, VARCHAR pattern, VARCHAR repl)`

对字符串 str 进行正则匹配，将命中 pattern 的部分使用 repl 来进行替换。

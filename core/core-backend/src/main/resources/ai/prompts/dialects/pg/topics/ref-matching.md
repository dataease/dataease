# LIKE、SIMILAR TO 与正则匹配

> 按前缀筛选、匹配字面下划线或百分号、比较通配符与正则时读。

LIKE 的 % 跨零或多个字符，_ 匹配一个字符，ILIKE 用当前区域规则忽略大小写，ESCAPE 指定转义。SIMILAR TO 匹配整个字符串，POSIX `~` 匹配任意子串，`~*` 忽略大小写，`!~` 与 `!~*` 取反。例如 `'Q2-east' LIKE 'Q_-%' AND 'Q2-east' ~ '^Q[0-9]'` 为 true。匹配字面下划线时可写 `sku LIKE 'DE!_%' ESCAPE '!'`；输入为 NULL 时谓词返回未知。PostgreSQL 17 的 LIKE、SIMILAR TO 和 POSIX 正则均要求确定性排序规则，其他版本请核对该版本手册。

## like / similar to / posix

- `string LIKE pattern [ESCAPE escape-character]
  string NOT LIKE pattern [ESCAPE escape-character]`
- `string SIMILAR TO pattern [ESCAPE escape-character]
  string NOT SIMILAR TO pattern [ESCAPE escape-character]`
- `substring(string similar pattern escape escape-character)`
- `substring(string from pattern for escape-character)`
- `substring(string, pattern, escape-character)`
- `text ~ text → boolean`
- `text ~* text → boolean`
- `text !~ text → boolean`
- `text !~* text → boolean`

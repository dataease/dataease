# LIKE、SIMILAR TO 与正则匹配

> 用通配符、正则或 POSIX 模式过滤时读。

LIKE 的 % 跨零或多个字符，_ 匹配一个字符，ILIKE 用当前区域规则忽略大小写，ESCAPE 指定转义。SIMILAR TO 匹配整个字符串，POSIX `~` 匹配任意子串，`~*` 忽略大小写，`!~` 与 `!~*` 取反。例如 `'Q2-east' LIKE 'Q_-%' AND 'Q2-east' ~ '^Q[0-9]'` 为 true。非确定性排序规则对模式匹配有限制。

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

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-matching.html)

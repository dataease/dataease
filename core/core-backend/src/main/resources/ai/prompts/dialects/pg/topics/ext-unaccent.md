# unaccent · 去重音文本

> 目标库启用了 unaccent，需要去重音文本时读。

需要在本数据库启用 unaccent 1.1，并可解析扩展所在模式。按已安装词典规则替换带音标字符。可指定词典，也可使用扩展同模式的 unaccent 词典。

例如 `SELECT unaccent('Été')`。结果为默认规则下为 Ete。

## unaccent

可指定词典，也可使用扩展同模式的 unaccent 词典。

- `unaccent(regdictionary, text) → text`
- `unaccent(text) → text`

例如 `SELECT unaccent('unaccent'::regdictionary,'Été'),unaccent('Été')`。使用默认词典文件时两列均为 Ete。

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/unaccent.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/unaccent)

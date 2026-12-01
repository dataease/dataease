# GaussDB 分词诊断

> 查看分词配置、词典和解析结果时读。

例如 `SELECT * FROM ts_debug('simple','green blue')` 查解析器产出的词条。

### ts_debug

- `ts_debug([ config regconfig, ] document text, OUT alias text, OUT description text, OUT token text, OUT dictionaries regdictionary[], OUT dictionary regdictionary, OUT lexemes text[])` → setof record。

### ts_lexize

- `ts_lexize(dict regdictionary, token text)` → text[]。

### ts_parse

- `ts_parse(parser_name text, document text, OUT tokid integer, OUT token text)` → setof record。
- `ts_parse(parser_oid oid, document text, OUT tokid integer, OUT token text)` → setof record。

### ts_stat

- `ts_stat(sqlquery text, [ weights text, ] OUT word text, OUT ndoc integer, OUT nentry integer)` → setof record。

### ts_token_type

- `ts_token_type(parser_name text, OUT tokid integer, OUT alias text, OUT description text)` → setof record。
- `ts_token_type(parser_oid oid, OUT tokid integer, OUT alias text, OUT description text)` → setof record。

[华为云 GaussDB 集中式 V2.0-8.x · 文本检索调试函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2030.html)

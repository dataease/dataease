# 全文检索与相关度 · ts_filter 至 tsvector_to_array

> 分词、检索、权重、短语或匹配评分时读。

显式指定文本搜索配置可固定分词行为。例如 `to_tsvector('simple','red pen') @@ plainto_tsquery('simple','pen')` 为 true。

## ts_filter

从向量移除指定词元，或只保留给定权重的位置。

- `ts_filter(vector tsvector, weights "char"[]) → tsvector`

目录重载（参数 → 返回）

- `ts_filter(tsvector, "char"[]) → tsvector`

例如 `ts_filter(to_tsvector('simple','red pen'),ARRAY['D']::"char"[])`。该样例得到 `'pen':2 'red':1`。

## ts_headline

根据查询生成带突出标记的文档片段。

- `ts_headline([ config regconfig, ] document text, query tsquery [, options text ]) → text`
- `ts_headline([ config regconfig, ] document json, query tsquery [, options text ]) → text`
- `ts_headline([ config regconfig, ] document jsonb, query tsquery [, options text ]) → text`

目录重载（参数 → 返回）

- `ts_headline(json, tsquery) → json`
- `ts_headline(json, tsquery, text) → json`
- `ts_headline(jsonb, tsquery) → jsonb`
- `ts_headline(jsonb, tsquery, text) → jsonb`
- `ts_headline(regconfig, json, tsquery) → json`
- `ts_headline(regconfig, json, tsquery, text) → json`
- `ts_headline(regconfig, jsonb, tsquery) → jsonb`
- `ts_headline(regconfig, jsonb, tsquery, text) → jsonb`
- `ts_headline(regconfig, text, tsquery) → text`
- `ts_headline(regconfig, text, tsquery, text) → text`
- `ts_headline(text, tsquery) → text`
- `ts_headline(text, tsquery, text) → text`

例如 `ts_headline('simple','red pen',to_tsquery('simple','pen'))`。

## ts_lexize

ts_debug / ts_parse / ts_token_type / ts_lexize，检查解析器、词典及分词结果。分别展示全流程、原始 token、token 类型或单词词元。

- `ts_lexize(dict regdictionary, token text) → text[]`

目录重载（参数 → 返回）

- `ts_lexize(regdictionary, text) → text[]`

例如 `ts_lexize('simple','PEN')`。该样例得到 `{pen}`。

## ts_parse

ts_debug / ts_parse / ts_token_type / ts_lexize，检查解析器、词典及分词结果。分别展示全流程、原始 token、token 类型或单词词元。

- `ts_parse(parser_name text, txt text)(tokid integer, token text) → setof record`
- `ts_parse(parser_oid oid, txt text)(tokid integer, token text) → setof record`

目录重载（参数 → 返回）

- `ts_parse(parser_name text, txt text, OUT tokid integer, OUT token text) → SETOF record`
- `ts_parse(parser_oid oid, txt text, OUT tokid integer, OUT token text) → SETOF record`

例如 `ts_parse('default','red pen')`。该样例得到 `(1,red)、(12," ")、(1,pen)`。

## ts_rank

算全文匹配的相关度。后者还利用词元位置的接近程度。

- `ts_rank([ weights real[], ] vector tsvector, query tsquery [, normalization integer ]) → real`

目录重载（参数 → 返回）

- `ts_rank(real[], tsvector, tsquery) → real`
- `ts_rank(real[], tsvector, tsquery, integer) → real`
- `ts_rank(tsvector, tsquery) → real`
- `ts_rank(tsvector, tsquery, integer) → real`

例如 `ts_rank(to_tsvector('simple','red pen'),to_tsquery('simple','pen'))`。该样例得到 `0.06079271`。

## ts_rank_cd

算全文匹配的相关度。后者还利用词元位置的接近程度。

- `ts_rank_cd([ weights real[], ] vector tsvector, query tsquery [, normalization integer ]) → real`

目录重载（参数 → 返回）

- `ts_rank_cd(real[], tsvector, tsquery) → real`
- `ts_rank_cd(real[], tsvector, tsquery, integer) → real`
- `ts_rank_cd(tsvector, tsquery) → real`
- `ts_rank_cd(tsvector, tsquery, integer) → real`

例如 `ts_rank_cd(to_tsvector('simple','red pen'),to_tsquery('simple','pen'))`。该样例得到 `0.1`。

## ts_rewrite

按目标子树与替换子树改写查询。接受 SQL 文本的重载只用可信只读来源。

- `ts_rewrite(query tsquery, target tsquery, substitute tsquery) → tsquery`
- `ts_rewrite(query tsquery, select text) → tsquery`

目录重载（参数 → 返回）

- `ts_rewrite(tsquery, text) → tsquery`
- `ts_rewrite(tsquery, tsquery, tsquery) → tsquery`

例如 `ts_rewrite(to_tsquery('simple','red'),to_tsquery('simple','red'),to_tsquery('simple','blue'))`。该样例得到 `'blue'`。

## ts_stat

对只读 SQL 返回的 tsvector 列统计词元出现的文档数和总次数。仅使用已授权的固定查询。

- `ts_stat(query text [, weights text ])(word text, ndoc integer, nentry integer) → setof record`

目录重载（参数 → 返回）

- `ts_stat(query text, OUT word text, OUT ndoc integer, OUT nentry integer) → SETOF record`
- `ts_stat(query text, weights text, OUT word text, OUT ndoc integer, OUT nentry integer) → SETOF record`

例如 `ts_stat('SELECT to_tsvector(''simple'',''red pen'')')`。

## ts_token_type

ts_debug / ts_parse / ts_token_type / ts_lexize，检查解析器、词典及分词结果。分别展示全流程、原始 token、token 类型或单词词元。

- `ts_token_type(parser_name text)(tokid integer, alias text, description text) → setof record`
- `ts_token_type(parser_oid oid)(tokid integer, alias text, description text) → setof record`

目录重载（参数 → 返回）

- `ts_token_type(parser_name text, OUT tokid integer, OUT alias text, OUT description text) → SETOF record`
- `ts_token_type(parser_oid oid, OUT tokid integer, OUT alias text, OUT description text) → SETOF record`

例如 `ts_token_type('default')`。

## tsquery_phrase

构造按距离匹配的短语，默认相邻。

- `tsquery_phrase(query1 tsquery, query2 tsquery) → tsquery`
- `tsquery_phrase(query1 tsquery, query2 tsquery, distance integer) → tsquery`

目录重载（参数 → 返回）

- `tsquery_phrase(tsquery, tsquery) → tsquery`
- `tsquery_phrase(tsquery, tsquery, integer) → tsquery`

例如 `tsquery_phrase(to_tsquery('simple','red'),to_tsquery('simple','pen'))`。

## tsvector_to_array

在词元文本数组与 tsvector 间转换，转换为数组时不含位置权重。

- `tsvector_to_array(tsvector) → text[]`

目录重载（参数 → 返回）

- `tsvector_to_array(tsvector) → text[]`

例如 `tsvector_to_array(array_to_tsvector(ARRAY['sale','order']))`。该样例得到 `{order,sale}`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-textsearch.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

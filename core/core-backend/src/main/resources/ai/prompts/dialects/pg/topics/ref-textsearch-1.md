# 全文检索与相关度 · array_to_tsvector 至 ts_delete

> 分词、检索、权重、短语或匹配评分时读。

显式指定文本搜索配置可固定分词行为。例如 `to_tsvector('simple','red pen') @@ plainto_tsquery('simple','pen')` 为 true。

## array_to_tsvector

在词元文本数组与 tsvector 间转换，转换为数组时不含位置权重。

- `array_to_tsvector(text[]) → tsvector`

目录重载（参数 → 返回）

- `array_to_tsvector(text[]) → tsvector`

例如 `tsvector_to_array(array_to_tsvector(ARRAY['sale','order']))`。该样例得到 `{order,sale}`。

## get_current_ts_config

返回会话默认全文检索配置。

- `get_current_ts_config() → regconfig`

目录重载（参数 → 返回）

- `get_current_ts_config() → regconfig`

例如 `get_current_ts_config()`。

## json_to_tsvector

按过滤数组选择字符串、数字、布尔或键，将 JSON 数据转换为词元向量。

- `json_to_tsvector([ config regconfig, ] document json, filter jsonb) → tsvector`

目录重载（参数 → 返回）

- `json_to_tsvector(json, jsonb) → tsvector`
- `json_to_tsvector(regconfig, json, jsonb) → tsvector`

例如 `json_to_tsvector('simple','{"sku":"Q2"}','["string"]')`。该样例得到 `'q2':1`。

## jsonb_to_tsvector

按过滤数组选择字符串、数字、布尔或键，将 JSON 数据转换为词元向量。

- `jsonb_to_tsvector([ config regconfig, ] document jsonb, filter jsonb) → tsvector`

目录重载（参数 → 返回）

- `jsonb_to_tsvector(jsonb, jsonb) → tsvector`
- `jsonb_to_tsvector(regconfig, jsonb, jsonb) → tsvector`

例如 `jsonb_to_tsvector('simple','{"sku":"Q2"}','["string"]')`。该样例得到 `'q2':1`。

## length

length / numnode，分别返回 tsvector 中的词元数、tsquery 的词元和运算符节点数。

- `length(tsvector) → integer`

目录重载（参数 → 返回）

- `length(tsvector) → integer`

例如 `length(to_tsvector('simple','red pen'))`。该样例得到 `2`。

## numnode

length / numnode，分别返回 tsvector 中的词元数、tsquery 的词元和运算符节点数。

- `numnode(tsquery) → integer`

目录重载（参数 → 返回）

- `numnode(tsquery) → integer`

例如 `numnode(to_tsquery('simple','red & pen'))`。该样例得到 `3`。

## phraseto_tsquery

plainto_tsquery / phraseto_tsquery / websearch_to_tsquery，将人类输入转换为 tsquery。分别按逻辑与、保留词序的短语或网页搜索语法处理。

- `phraseto_tsquery([ config regconfig, ] query text) → tsquery`

目录重载（参数 → 返回）

- `phraseto_tsquery(regconfig, text) → tsquery`
- `phraseto_tsquery(text) → tsquery`

例如 `phraseto_tsquery('simple','red pen')`。

## plainto_tsquery

plainto_tsquery / phraseto_tsquery / websearch_to_tsquery，将人类输入转换为 tsquery。分别按逻辑与、保留词序的短语或网页搜索语法处理。

- `plainto_tsquery([ config regconfig, ] query text) → tsquery`

目录重载（参数 → 返回）

- `plainto_tsquery(regconfig, text) → tsquery`
- `plainto_tsquery(text) → tsquery`

例如 `plainto_tsquery('simple','red pen')`。该样例得到 `'red' & 'pen'`。

## querytree

提取查询中可用于索引查找的部分。

- `querytree(tsquery) → text`

目录重载（参数 → 返回）

- `querytree(tsquery) → text`

例如 `querytree(to_tsquery('simple','pen & blue'))`。该样例得到 `'pen' & 'blue'`。

## setweight

给全部或指定词元位置分配 A 至 D 权重。

- `setweight(vector tsvector, weight "char") → tsvector`
- `setweight(vector tsvector, weight "char", lexemes text[]) → tsvector`

目录重载（参数 → 返回）

- `setweight(tsvector, "char") → tsvector`
- `setweight(tsvector, "char", text[]) → tsvector`

例如 `setweight(to_tsvector('simple','red pen'),'A')`。该样例得到 `'pen':2A 'red':1A`。

## strip

移除位置与权重，保留词元。

- `strip(tsvector) → tsvector`

目录重载（参数 → 返回）

- `strip(tsvector) → tsvector`

例如 `strip(to_tsvector('simple','red pen'))`。该样例得到 `'pen' 'red'`。

## to_tsquery

用显式布尔运算符构建查询。

- `to_tsquery([ config regconfig, ] query text) → tsquery`

目录重载（参数 → 返回）

- `to_tsquery(regconfig, text) → tsquery`
- `to_tsquery(text) → tsquery`

例如 `to_tsquery('simple','red & pen')`。该样例得到 `'red' & 'pen'`。

## to_tsvector

用指定或默认配置将文档标准化为词元向量。

- `to_tsvector([ config regconfig, ] document text) → tsvector`
- `to_tsvector([ config regconfig, ] document json) → tsvector`
- `to_tsvector([ config regconfig, ] document jsonb) → tsvector`

目录重载（参数 → 返回）

- `to_tsvector(json) → tsvector`
- `to_tsvector(jsonb) → tsvector`
- `to_tsvector(regconfig, json) → tsvector`
- `to_tsvector(regconfig, jsonb) → tsvector`
- `to_tsvector(regconfig, text) → tsvector`
- `to_tsvector(text) → tsvector`

例如 `to_tsvector('simple','red pen')`。该样例得到 `'pen':2 'red':1`。

## ts_debug

ts_debug / ts_parse / ts_token_type / ts_lexize，检查解析器、词典及分词结果。分别展示全流程、原始 token、token 类型或单词词元。

- `ts_debug([ config regconfig, ] document text)(alias text, description text, token text, dictionaries regdictionary[], dictionary regdictionary, lexemes text[]) → setof record`

目录重载（参数 → 返回）

- `ts_debug(config regconfig, document text, OUT alias text, OUT description text, OUT token text, OUT dictionaries regdictionary[], OUT dictionary regdictionary, OUT lexemes text[]) → SETOF record`
- `ts_debug(document text, OUT alias text, OUT description text, OUT token text, OUT dictionaries regdictionary[], OUT dictionary regdictionary, OUT lexemes text[]) → SETOF record`

例如 `ts_debug('simple','red pen')`。

## ts_delete

从向量移除指定词元，或只保留给定权重的位置。

- `ts_delete(vector tsvector, lexeme text) → tsvector`
- `ts_delete(vector tsvector, lexemes text[]) → tsvector`

目录重载（参数 → 返回）

- `ts_delete(tsvector, text) → tsvector`
- `ts_delete(tsvector, text[]) → tsvector`

例如 `ts_delete(to_tsvector('simple','red pen'),'red')`。该样例得到 `'pen':2`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-textsearch.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

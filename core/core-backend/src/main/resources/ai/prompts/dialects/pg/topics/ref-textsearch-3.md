# 全文检索与相关度 · unnest 至 运算符与谓词

> 分词、检索、权重、短语或匹配评分时读。

显式指定文本搜索配置可固定分词行为。例如 `to_tsvector('simple','red pen') @@ plainto_tsquery('simple','pen')` 为 true。

## unnest

将 tsvector 拆成每词元一行，含位置与权重。

- `unnest(tsvector)(lexeme text, positions smallint[], weights text) → setof record`

目录重载（参数 → 返回）

- `unnest(tsvector tsvector, OUT lexeme text, OUT positions smallint[], OUT weights text[]) → SETOF record`

例如 `unnest(to_tsvector('simple','red pen'))`。该样例得到 `(pen,{2},{D})、(red,{1},{D})`。

## websearch_to_tsquery

plainto_tsquery / phraseto_tsquery / websearch_to_tsquery，将人类输入转换为 tsquery。分别按逻辑与、保留词序的短语或网页搜索语法处理。

- `websearch_to_tsquery([ config regconfig, ] query text) → tsquery`

目录重载（参数 → 返回）

- `websearch_to_tsquery(regconfig, text) → tsquery`
- `websearch_to_tsquery(text) → tsquery`

例如 `websearch_to_tsquery('simple','red pen')`。该样例得到 `'red' & 'pen'`。

## 运算符与谓词

- `tsvector @@ tsquery → boolean`
- `tsquery @@ tsvector → boolean`
- `text @@ tsquery → boolean`
- `tsvector || tsvector → tsvector`
- `tsquery && tsquery → tsquery`
- `tsquery || tsquery → tsquery`
- `!! tsquery → tsquery`
- `tsquery <-> tsquery → tsquery`
- `tsquery @> tsquery → boolean`
- `tsquery <@ tsquery → boolean`

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-textsearch.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

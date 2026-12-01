# pg_trgm · 三元组字符串相似度

> 目标库启用了 pg_trgm，需要三元组字符串相似度时读。

需要在本数据库启用 pg_trgm 1.6，并可解析扩展所在模式。按字符三元组计算。相似度范围 0 至 1。% 使用当前 similarity_threshold，<% 与 <<% 分别使用单词相似度及严格词边界阈值。对应距离为 1 减相似度。

例如 `SELECT similarity('order','order')`。结果为1。

## show_limit

查看旧式相似度阈值或列出一个字符串的三元组。

- `show_limit() → real`

例如 `SELECT show_limit()`。默认阈值为 0.3，实际值依会话设置。

## show_trgm

查看旧式相似度阈值或列出一个字符串的三元组。

- `show_trgm(text) → text[]`

例如 `SELECT show_trgm('Q2'::text)`，得到 `{"  q"," q2","q2 "}`。

## similarity

整串相似度、最佳部分匹配相似度、以词边界为约束的部分匹配相似度。

- `similarity(text, text) → real`

例如 `SELECT similarity('Q2'::text,'Q2'::text)`，得到 `1`。

## strict_word_similarity

整串相似度、最佳部分匹配相似度、以词边界为约束的部分匹配相似度。

- `strict_word_similarity(text, text) → real`

例如 `SELECT strict_word_similarity('Q2'::text,'Q2'::text)`，得到 `1`。

## word_similarity

整串相似度、最佳部分匹配相似度、以词边界为约束的部分匹配相似度。

- `word_similarity(text, text) → real`

例如 `SELECT word_similarity('Q2'::text,'Q2'::text)`，得到 `1`。

## %

- `text % text → boolean`　与阈值比较（整串匹配）。

例如 `SELECT 'Q2'::text % 'qty'::text` 得到 `f`。

## %>

- `text %> text → boolean`　与阈值比较（部分匹配）。

例如 `SELECT 'Q2'::text %> 'qty'::text` 得到 `f`。

## %>>

- `text %>> text → boolean`　与阈值比较（严格词边界匹配）。

例如 `SELECT 'Q2'::text %>> 'qty'::text` 得到 `f`。

## <%

- `text <% text → boolean`　与阈值比较（部分匹配）。

例如 `SELECT 'Q2'::text <% 'qty'::text` 得到 `f`。

## <->

- `text <-> text → real`　返回 1 减相似度（整串匹配）。

例如 `SELECT 'Q2'::text <-> 'qty'::text` 得到 `0.8333333`。

## <->>

- `text <->> text → real`　返回 1 减相似度（部分匹配）。

例如 `SELECT 'Q2'::text <->> 'qty'::text` 得到 `0.75`。

## <->>>

- `text <->>> text → real`　返回 1 减相似度（严格词边界匹配）。

例如 `SELECT 'Q2'::text <->>> 'qty'::text` 得到 `0.8333333`。

## <<%

- `text <<% text → boolean`　与阈值比较（严格词边界匹配）。

例如 `SELECT 'Q2'::text <<% 'qty'::text` 得到 `f`。

## <<->

- `text <<-> text → real`　返回 1 减相似度（部分匹配）。

例如 `SELECT 'Q2'::text <<-> 'qty'::text` 得到 `0.6666666`。

## <<<->

- `text <<<-> text → real`　返回 1 减相似度（严格词边界匹配）。

例如 `SELECT 'Q2'::text <<<-> 'qty'::text` 得到 `0.8333333`。

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/pgtrgm.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/pg_trgm)

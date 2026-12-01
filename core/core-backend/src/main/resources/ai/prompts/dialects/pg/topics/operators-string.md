# 文本与正则函数的运算符重载

> 按符号和左右操作数类型选择文本与正则函数操作符时读。

字符位置从 1 起计。长度、编码字节与显示宽度各自不同。默认排序规则 en_US.utf8，实际库的编码、排序规则决定大小写与比较。

## !~

- `name !~ text → boolean`　区分大小写的正则匹配取反。
- `text !~ text → boolean`　区分大小写的正则匹配取反。
- `character !~ text → boolean`　区分大小写的正则匹配取反。

例如 `SELECT 'pg_catalog'::name !~ 'qty'::text` 得到 `t`。

## !~*

- `name !~* text → boolean`　忽略大小写的正则匹配取反。
- `text !~* text → boolean`　忽略大小写的正则匹配取反。
- `character !~* text → boolean`　忽略大小写的正则匹配取反。

例如 `SELECT 'pg_catalog'::name !~* 'qty'::text` 得到 `t`。

## !~~

- `name !~~ text → boolean`　不匹配 LIKE 模式。
- `text !~~ text → boolean`　不匹配 LIKE 模式。
- `character !~~ text → boolean`　不匹配 LIKE 模式。

例如 `SELECT 'pg_catalog'::name !~~ 'qty'::text` 得到 `t`。

## !~~*

- `name !~~* text → boolean`　忽略大小写的LIKE匹配取反。
- `text !~~* text → boolean`　忽略大小写的LIKE匹配取反。
- `character !~~* text → boolean`　忽略大小写的LIKE匹配取反。

例如 `SELECT 'pg_catalog'::name !~~* 'qty'::text` 得到 `t`。

## <

- `name < text → boolean`　小于。
- `text < name → boolean`　小于。
- `name < name → boolean`　小于。
- `text < text → boolean`　小于。
- `character < character → boolean`　小于。

例如 `SELECT 'pg_catalog'::name < 'qty'::text` 得到 `t`。

## <=

- `name <= text → boolean`　小于等于。
- `text <= name → boolean`　小于等于。
- `name <= name → boolean`　小于等于。
- `text <= text → boolean`　小于等于。
- `character <= character → boolean`　小于等于。

例如 `SELECT 'pg_catalog'::name <= 'qty'::text` 得到 `t`。

## <>

- `name <> text → boolean`　不相等。
- `text <> name → boolean`　不相等。
- `text <> text → boolean`　不相等。
- `name <> name → boolean`　不相等。
- `character <> character → boolean`　不相等。

例如 `SELECT 'pg_catalog'::name <> 'qty'::text` 得到 `t`。

## =

- `name = name → boolean`　相等。
- `text = text → boolean`　相等。
- `name = text → boolean`　相等。
- `text = name → boolean`　相等。
- `character = character → boolean`　相等。

例如 `SELECT 'pg_catalog'::name = 'pg_catalog'::name` 得到 `t`。

## >

- `name > text → boolean`　大于。
- `text > name → boolean`　大于。
- `name > name → boolean`　大于。
- `text > text → boolean`　大于。
- `character > character → boolean`　大于。

例如 `SELECT 'pg_catalog'::name > 'qty'::text` 得到 `f`。

## >=

- `name >= text → boolean`　大于等于。
- `text >= name → boolean`　大于等于。
- `name >= name → boolean`　大于等于。
- `text >= text → boolean`　大于等于。
- `character >= character → boolean`　大于等于。

例如 `SELECT 'pg_catalog'::name >= 'qty'::text` 得到 `f`。

## @@

- `text @@ text → boolean`　全文检索匹配。

例如 `SELECT 'Q2'::text @@ 'qty'::text` 得到 `f`。

## ^@

- `text ^@ text → boolean`　是否以前缀开头。

例如 `SELECT 'Q2'::text ^@ 'qty'::text` 得到 `f`。

## ||

- `text || text → text`　顺序拼接。
- `text || anynonarray → text`　顺序拼接。
- `anynonarray || text → text`　顺序拼接。

例如 `SELECT 'Q2'::text || 'qty'::text` 得到 `Q2qty`。

## ~

- `name ~ text → boolean`　区分大小写的正则匹配。
- `text ~ text → boolean`　区分大小写的正则匹配。
- `character ~ text → boolean`　区分大小写的正则匹配。

例如 `SELECT 'pg_catalog'::name ~ 'qty'::text` 得到 `f`。

## ~*

- `name ~* text → boolean`　忽略大小写的正则匹配。
- `text ~* text → boolean`　忽略大小写的正则匹配。
- `character ~* text → boolean`　忽略大小写的正则匹配。

例如 `SELECT 'pg_catalog'::name ~* 'qty'::text` 得到 `f`。

## ~<=~

- `text ~<=~ text → boolean`　小于等于。
- `character ~<=~ character → boolean`　小于等于。

例如 `SELECT 'Q2'::text ~<=~ 'qty'::text` 得到 `t`。

## ~<~

- `text ~<~ text → boolean`　小于。
- `character ~<~ character → boolean`　小于。

例如 `SELECT 'Q2'::text ~<~ 'qty'::text` 得到 `t`。

## ~>=~

- `text ~>=~ text → boolean`　大于等于。
- `character ~>=~ character → boolean`　大于等于。

例如 `SELECT 'Q2'::text ~>=~ 'qty'::text` 得到 `f`。

## ~>~

- `text ~>~ text → boolean`　大于。
- `character ~>~ character → boolean`　大于。

例如 `SELECT 'Q2'::text ~>~ 'qty'::text` 得到 `f`。

## ~~

- `name ~~ text → boolean`　按 LIKE 模式匹配。
- `text ~~ text → boolean`　按 LIKE 模式匹配。
- `character ~~ text → boolean`　按 LIKE 模式匹配。

例如 `SELECT 'pg_catalog'::name ~~ 'qty'::text` 得到 `f`。

## ~~*

- `name ~~* text → boolean`　忽略大小写的LIKE匹配。
- `text ~~* text → boolean`　忽略大小写的LIKE匹配。
- `character ~~* text → boolean`　忽略大小写的LIKE匹配。

例如 `SELECT 'pg_catalog'::name ~~* 'qty'::text` 得到 `f`。

PostgreSQL 17.12，2026-12-01 核对。[运算符目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_operator.dat) · [表达式](https://www.postgresql.org/docs/17/sql-expressions.html)

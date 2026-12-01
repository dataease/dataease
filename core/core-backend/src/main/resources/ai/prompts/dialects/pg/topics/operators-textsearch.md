# 全文检索与相关度的运算符重载

> 按符号和左右操作数类型选择全文检索与相关度操作符时读。

显式指定文本搜索配置可固定分词行为。例如 `to_tsvector('simple','red pen') @@ plainto_tsquery('simple','pen')` 为 true。

## !!

- `!! tsquery → tsquery`　查询取反。

例如 `SELECT !! to_tsquery('simple','pen')` 得到 `!'pen'`。

## &&

- `tsquery && tsquery → tsquery`　合成 AND 查询。

例如 `SELECT to_tsquery('simple','pen') && to_tsquery('simple','pen')` 得到 `'pen' & 'pen'`。

## <

- `tsvector < tsvector → boolean`　小于。
- `tsquery < tsquery → boolean`　小于。

例如 `SELECT to_tsvector('simple','red pen') < to_tsvector('simple','red pen')` 得到 `f`。

## <->

- `tsquery <-> tsquery → tsquery`　生成相邻词短语查询。

例如 `SELECT to_tsquery('simple','pen') <-> to_tsquery('simple','pen')` 得到 `'pen' <-> 'pen'`。

## <=

- `tsvector <= tsvector → boolean`　小于等于。
- `tsquery <= tsquery → boolean`　小于等于。

例如 `SELECT to_tsvector('simple','red pen') <= to_tsvector('simple','red pen')` 得到 `t`。

## <>

- `tsvector <> tsvector → boolean`　不相等。
- `tsquery <> tsquery → boolean`　不相等。

例如 `SELECT to_tsvector('simple','red pen') <> to_tsvector('simple','red pen')` 得到 `f`。

## <@

- `tsquery <@ tsquery → boolean`　被右操作数包含。

例如 `SELECT to_tsquery('simple','pen') <@ to_tsquery('simple','pen')` 得到 `t`。

## =

- `tsvector = tsvector → boolean`　相等。
- `tsquery = tsquery → boolean`　相等。

例如 `SELECT to_tsvector('simple','red pen') = to_tsvector('simple','red pen')` 得到 `t`。

## >

- `tsvector > tsvector → boolean`　大于。
- `tsquery > tsquery → boolean`　大于。

例如 `SELECT to_tsvector('simple','red pen') > to_tsvector('simple','red pen')` 得到 `f`。

## >=

- `tsvector >= tsvector → boolean`　大于等于。
- `tsquery >= tsquery → boolean`　大于等于。

例如 `SELECT to_tsvector('simple','red pen') >= to_tsvector('simple','red pen')` 得到 `t`。

## @>

- `tsquery @> tsquery → boolean`　包含右操作数。

例如 `SELECT to_tsquery('simple','pen') @> to_tsquery('simple','pen')` 得到 `t`。

## @@

- `tsvector @@ tsquery → boolean`　全文检索匹配。
- `tsquery @@ tsvector → boolean`　全文检索匹配。
- `text @@ tsquery → boolean`　全文检索匹配。

例如 `SELECT to_tsvector('simple','red pen') @@ to_tsquery('simple','pen')` 得到 `t`。

## @@@

- `tsvector @@@ tsquery → boolean`　历史别名，优先使用 @@。
- `tsquery @@@ tsvector → boolean`　历史别名，优先使用 @@。

例如 `SELECT to_tsvector('simple','red pen') @@@ to_tsquery('simple','pen')` 得到 `t`。

## ||

- `tsvector || tsvector → tsvector`　顺序拼接。
- `tsquery || tsquery → tsquery`　合成 OR 查询。

例如 `SELECT to_tsvector('simple','red pen') || to_tsvector('simple','red pen')` 得到 `'pen':2,4 'red':1,3`。

PostgreSQL 17.12，2026-12-01 核对。[运算符目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_operator.dat) · [表达式](https://www.postgresql.org/docs/17/sql-expressions.html)

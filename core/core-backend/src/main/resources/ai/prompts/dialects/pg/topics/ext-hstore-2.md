# hstore · 文本键值对 · <@ 至 ||

> 目标库启用了 hstore，需要文本键值对时读。

需要在本数据库启用 hstore 1.8，并可解析扩展所在模式。hstore 的键为 text，值可为 NULL。exist 检验键存在，defined 还要求其值非空。-> 按键或键数组取值，@> 检查包含，|| 合并。

例如 `SELECT hstore(ARRAY['sku','qty'],ARRAY['Q2','8'])->'qty'`。结果为文本 8。

## <@

- `hstore <@ hstore → boolean`　被右值包含。

例如 `SELECT hstore('qty','8') <@ hstore('qty','8')` 得到 `t`。

## =

- `hstore = hstore → boolean`　相等。

例如 `SELECT hstore('qty','8') = hstore('qty','8')` 得到 `t`。

## ?

- `hstore ? text → boolean`　键存在。

例如 `SELECT hstore('qty','8') ? 'qty'::text` 得到 `t`。

## ?&

- `hstore ?& text[] → boolean`　所有键都存在。

例如 `SELECT hstore('qty','8') ?& ARRAY['qty','cost']` 得到 `f`。

## ?|

- `hstore ?| text[] → boolean`　任一键存在。

例如 `SELECT hstore('qty','8') ?| ARRAY['qty','cost']` 得到 `t`。

## @>

- `hstore @> hstore → boolean`　包含右值。

例如 `SELECT hstore('qty','8') @> hstore('qty','8')` 得到 `t`。

## ||

- `hstore || hstore → hstore`　拼接。

例如 `SELECT hstore('qty','8') || hstore('qty','8')` 得到 `"qty"=>"8"`。

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/hstore.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/hstore)

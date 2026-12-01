# btree_gist · 标量 GiST 距离

> 目标库启用了 btree_gist，需要标量 GiST 距离时读。

需要在本数据库启用 btree_gist 1.7，并可解析扩展所在模式。该扩展同时提供索引支持和可直接在查询中使用的 <-> 距离运算符，支持的类型和结果单位见重载。

例如 `SELECT 8::integer <-> 3::integer`。结果为5。

## <->

- `bigint <-> bigint → bigint`　标量绝对距离。
- `smallint <-> smallint → smallint`　标量绝对距离。
- `integer <-> integer → integer`　标量绝对距离。
- `oid <-> oid → oid`　标量绝对距离。
- `real <-> real → real`　标量绝对距离。
- `float8 <-> float8 → float8`　标量绝对距离。
- `money <-> money → money`　标量绝对距离。
- `date <-> date → integer`　标量绝对距离。
- `time <-> time → interval`　标量绝对距离。
- `timestamp <-> timestamp → interval`　标量绝对距离。
- `timestamptz <-> timestamptz → interval`　标量绝对距离。
- `interval <-> interval → interval`　标量绝对距离。

例如 `SELECT 8::bigint <-> 2::bigint` 得到 `6`。

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/btree-gist.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/btree_gist)

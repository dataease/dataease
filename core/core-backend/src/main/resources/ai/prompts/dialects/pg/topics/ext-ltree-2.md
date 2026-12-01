# ltree · 层级路径 · || 至 ~

> 目标库启用了 ltree，需要层级路径时读。

需要在本数据库启用 ltree 1.3，并可解析扩展所在模式。ltree 路径按点分隔，@> 判祖先或相同路径，<@ 判后代或相同路径。lquery 为层级通配模式，ltxtquery 为标签全文查询。数组重载与 ? 开头的取首匹配操作符返回类型不同。

例如 `SELECT nlevel('sales.eu.nl'::ltree), 'sales'::ltree @> 'sales.eu.nl'::ltree`。结果为3、true。

## ||

- `text || ltree → ltree`　拼接。
- `ltree || text → ltree`　拼接。
- `ltree || ltree → ltree`　拼接。

例如 `SELECT 'Q2'::text || 'sales.eu'::ltree` 得到 `Q2.sales.eu`。

## ~

- `ltree ~ lquery → boolean`　按层级模式匹配。
- `ltree[] ~ lquery → boolean`　按层级模式匹配。
- `lquery ~ ltree → boolean`　按层级模式匹配。
- `lquery ~ ltree[] → boolean`　按层级模式匹配。

例如 `SELECT 'sales.eu'::ltree ~ 'sales.*'::lquery` 得到 `t`。

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/ltree.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/ltree)

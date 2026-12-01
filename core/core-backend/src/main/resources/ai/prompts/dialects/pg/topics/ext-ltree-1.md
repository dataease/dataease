# ltree · 层级路径 · index 至 ^~

> 目标库启用了 ltree，需要层级路径时读。

需要在本数据库启用 ltree 1.3，并可解析扩展所在模式。ltree 路径按点分隔，@> 判祖先或相同路径，<@ 判后代或相同路径。lquery 为层级通配模式，ltxtquery 为标签全文查询。数组重载与 ? 开头的取首匹配操作符返回类型不同。

例如 `SELECT nlevel('sales.eu.nl'::ltree), 'sales'::ltree @> 'sales.eu.nl'::ltree`。结果为3、true。

## index

搜索子路径位置，或按两个位置、起点和长度截取路径。

- `index(ltree, ltree) → integer`
- `index(ltree, ltree, integer) → integer`

例如 `SELECT index('r.a.r.b'::ltree,'r'::ltree),index('r.a.r.b'::ltree,'r'::ltree,1)`。(0,2)。不传第三参从开头搜索，传 1 从下标 1 开始。

## lca

求多条路径的最近公共祖先，或取单条路径的层数。

- `lca(ltree[]) → ltree`
- `lca(ltree, ltree) → ltree`
- `lca(ltree, ltree, ltree) → ltree`
- `lca(ltree, ltree, ltree, ltree) → ltree`
- `lca(ltree, ltree, ltree, ltree, ltree) → ltree`
- `lca(ltree, ltree, ltree, ltree, ltree, ltree) → ltree`
- `lca(ltree, ltree, ltree, ltree, ltree, ltree, ltree) → ltree`
- `lca(ltree, ltree, ltree, ltree, ltree, ltree, ltree, ltree) → ltree`

例如 `SELECT lca('shop.eu.nl'::ltree,'shop.eu.be'::ltree),lca(ARRAY['shop.eu.nl','shop.eu.be']::ltree[])`。两列均为 shop.eu。可传 2 至 8 条路径，或把路径放进一个数组。

## ltree2text

在层级路径与文本间转换。

- `ltree2text(ltree) → text`

例如 `SELECT ltree2text('sales.eu.nl'::ltree)`，得到 `sales.eu.nl`。

## nlevel

求多条路径的最近公共祖先，或取单条路径的层数。

- `nlevel(ltree) → integer`

例如 `SELECT nlevel('sales.eu.nl'::ltree)`，得到 `3`。

## subltree

搜索子路径位置，或按两个位置、起点和长度截取路径。

- `subltree(ltree, integer, integer) → ltree`

例如 `SELECT subltree('sales.eu.nl'::ltree,2,2)`。起点和终点相同，得到零层路径。

## subpath

搜索子路径位置，或按两个位置、起点和长度截取路径。

- `subpath(ltree, integer) → ltree`
- `subpath(ltree, integer, integer) → ltree`

例如 `SELECT subpath('shop.eu.nl'::ltree,1),subpath('shop.eu.nl'::ltree,1,1)`。(eu.nl,eu)。起点从 0 计，省略长度截取到末尾。

## text2ltree

在层级路径与文本间转换。

- `text2ltree(text) → ltree`

例如 `SELECT text2ltree('Q2'::text)`，得到 `Q2`。

## <

- `ltree < ltree → boolean`　小于。

例如 `SELECT 'sales.eu'::ltree < 'sales.eu'::ltree` 得到 `f`。

## <=

- `ltree <= ltree → boolean`　小于等于。

例如 `SELECT 'sales.eu'::ltree <= 'sales.eu'::ltree` 得到 `t`。

## <>

- `ltree <> ltree → boolean`　不相等。

例如 `SELECT 'sales.eu'::ltree <> 'sales.eu'::ltree` 得到 `f`。

## <@

- `ltree <@ ltree → boolean`　被右值包含。
- `ltree <@ ltree[] → boolean`　被右值包含。
- `ltree[] <@ ltree → boolean`　被右值包含。

例如 `SELECT 'sales.eu'::ltree <@ 'sales.eu'::ltree` 得到 `t`。

## =

- `ltree = ltree → boolean`　相等。

例如 `SELECT 'sales.eu'::ltree = 'sales.eu'::ltree` 得到 `t`。

## >

- `ltree > ltree → boolean`　大于。

例如 `SELECT 'sales.eu'::ltree > 'sales.eu'::ltree` 得到 `f`。

## >=

- `ltree >= ltree → boolean`　大于等于。

例如 `SELECT 'sales.eu'::ltree >= 'sales.eu'::ltree` 得到 `t`。

## ?

- `ltree ? lquery[] → boolean`　匹配模式数组中的任一模式。
- `ltree[] ? lquery[] → boolean`　匹配模式数组中的任一模式。
- `lquery[] ? ltree → boolean`　匹配模式数组中的任一模式。
- `lquery[] ? ltree[] → boolean`　匹配模式数组中的任一模式。

例如 `SELECT 'sales.eu'::ltree ? ARRAY['sales.*']::lquery[]` 得到 `t`。

## ?<@

- `ltree[] ?<@ ltree → ltree`　取首个后代。

例如 `SELECT ARRAY['sales','sales.eu']::ltree[] ?<@ 'sales.eu'::ltree` 得到 `sales.eu`。

## ?@

- `ltree[] ?@ ltxtquery → ltree`　取首个符合全文条件的路径。

例如 `SELECT ARRAY['sales','sales.eu']::ltree[] ?@ 'sales'::ltxtquery` 得到 `sales`。

## ?@>

- `ltree[] ?@> ltree → ltree`　取首个祖先。

例如 `SELECT ARRAY['sales','sales.eu']::ltree[] ?@> 'sales.eu'::ltree` 得到 `sales`。

## ?~

- `ltree[] ?~ lquery → ltree`　取首个匹配路径。

例如 `SELECT ARRAY['sales','sales.eu']::ltree[] ?~ 'sales.*'::lquery` 得到 `sales`。

## @

- `ltree @ ltxtquery → boolean`　按标签全文表达式匹配。
- `ltree[] @ ltxtquery → boolean`　按标签全文表达式匹配。
- `ltxtquery @ ltree → boolean`　按标签全文表达式匹配。
- `ltxtquery @ ltree[] → boolean`　按标签全文表达式匹配。

例如 `SELECT 'sales.eu'::ltree @ 'sales'::ltxtquery` 得到 `t`。

## @>

- `ltree @> ltree → boolean`　包含右值。
- `ltree @> ltree[] → boolean`　包含右值。
- `ltree[] @> ltree → boolean`　包含右值。

例如 `SELECT 'sales.eu'::ltree @> 'sales.eu'::ltree` 得到 `t`。

## ^<@

- `ltree ^<@ ltree → boolean`　同 <@ 层级匹配，不利用索引。
- `ltree ^<@ ltree[] → boolean`　同 <@ 层级匹配，不利用索引。
- `ltree[] ^<@ ltree → boolean`　同 <@ 层级匹配，不利用索引。

例如 `SELECT 'sales.eu'::ltree ^<@ 'sales.eu'::ltree` 得到 `t`。

## ^?

- `ltree ^? lquery[] → boolean`　同 ? 层级匹配，不利用索引。
- `ltree[] ^? lquery[] → boolean`　同 ? 层级匹配，不利用索引。
- `lquery[] ^? ltree → boolean`　同 ? 层级匹配，不利用索引。
- `lquery[] ^? ltree[] → boolean`　同 ? 层级匹配，不利用索引。

例如 `SELECT 'sales.eu'::ltree ^? ARRAY['sales.*']::lquery[]` 得到 `t`。

## ^@

- `ltree ^@ ltxtquery → boolean`　同 @ 层级匹配，不利用索引。
- `ltree[] ^@ ltxtquery → boolean`　同 @ 层级匹配，不利用索引。
- `ltxtquery ^@ ltree → boolean`　同 @ 层级匹配，不利用索引。
- `ltxtquery ^@ ltree[] → boolean`　同 @ 层级匹配，不利用索引。

例如 `SELECT 'sales.eu'::ltree ^@ 'sales'::ltxtquery` 得到 `t`。

## ^@>

- `ltree ^@> ltree → boolean`　同 @> 层级匹配，不利用索引。
- `ltree ^@> ltree[] → boolean`　同 @> 层级匹配，不利用索引。
- `ltree[] ^@> ltree → boolean`　同 @> 层级匹配，不利用索引。

例如 `SELECT 'sales.eu'::ltree ^@> 'sales.eu'::ltree` 得到 `t`。

## ^~

- `ltree ^~ lquery → boolean`　同 ~ 层级匹配，不利用索引。
- `ltree[] ^~ lquery → boolean`　同 ~ 层级匹配，不利用索引。
- `lquery ^~ ltree → boolean`　同 ~ 层级匹配，不利用索引。
- `lquery ^~ ltree[] → boolean`　同 ~ 层级匹配，不利用索引。

例如 `SELECT 'sales.eu'::ltree ^~ 'sales.*'::lquery` 得到 `t`。

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/ltree.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/ltree)

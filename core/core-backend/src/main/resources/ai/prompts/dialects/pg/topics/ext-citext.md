# citext · 大小写无关文本

> 目标库启用了 citext，需要大小写无关文本时读。

需要在本数据库启用 citext 1.6，并可解析扩展所在模式。citext 根据数据库区域折叠大小写。与 text 混用时明确两边类型和 search_path，避免解析到区分大小写的重载。

例如 `SELECT 'Order'::citext = 'order'::citext`。结果为true。

## citext

将布尔、定长字符或 inet 转成保留原始展示的 citext。

- `citext(boolean) → citext`
- `citext(character) → citext`
- `citext(inet) → citext`

例如 `SELECT citext(true),citext('X'::character),citext(inet '192.0.2.4/24')`。(true,X,192.0.2.4/24)。

## max

取可排序非空值的最大、最小值。

- `max(citext) → citext`

例如 `SELECT max('Qty'::citext)`，得到 `Qty`。

## min

取可排序非空值的最大、最小值。

- `min(citext) → citext`

例如 `SELECT min('Qty'::citext)`，得到 `Qty`。

## regexp_match

默认忽略大小写并取首组匹配，c 开启区分大小写。

- `regexp_match(citext, citext) → text[]`
- `regexp_match(citext, citext, text) → text[]`

例如 `SELECT regexp_match('abAB'::citext,'(AB)'::citext),regexp_match('abAB'::citext,'(AB)'::citext,'c')`。{ab} 与 {AB}。

## regexp_matches

省略 g 只取首个匹配，g 遍历所有匹配。

- `regexp_matches(citext, citext) → SETOF text[]`
- `regexp_matches(citext, citext, text) → SETOF text[]`

例如 `SELECT regexp_matches('abAB'::citext,'(AB)'::citext,'g')`。两行 {ab}、{AB}。

## regexp_replace

默认替换首个匹配，g 替换全部。

- `regexp_replace(citext, citext, text) → text`
- `regexp_replace(citext, citext, text, text) → text`

例如 `SELECT regexp_replace('abAB'::citext,'ab'::citext,'X'),regexp_replace('abAB'::citext,'ab'::citext,'X','g')`。(XAB,XX)。

## regexp_split_to_array

按正则分隔符切成数组，c 标志区分大小写。

- `regexp_split_to_array(citext, citext) → text[]`
- `regexp_split_to_array(citext, citext, text) → text[]`

例如 `SELECT regexp_split_to_array('aXbxC'::citext,'x'::citext),regexp_split_to_array('aXbxC'::citext,'x'::citext,'c')`。{a,b,C} 与 {aXb,C}。

## regexp_split_to_table

与数组版本使用相同的标志，逐段返回行。

- `regexp_split_to_table(citext, citext) → SETOF text`
- `regexp_split_to_table(citext, citext, text) → SETOF text`

例如 `SELECT regexp_split_to_table('aXbxC'::citext,'x'::citext,'c')`。两行 aXb、C，省略 c 将得到三行 a、b、C。

## replace

忽略大小写替换所有相同的字面子串。

- `replace(citext, citext, citext) → text`

例如 `SELECT replace('abAB'::citext,'ab'::citext,'x'::citext)`，得到 `xx`。

## split_part

按忽略大小写的固定分隔符取第 n 段。

- `split_part(citext, citext, integer) → text`

例如 `SELECT split_part('aXbxc'::citext,'x'::citext,2)`。b。

## strpos

返回首个匹配位置，从 1 起计。找不到时返回 0。

- `strpos(citext, citext) → integer`

例如 `SELECT strpos('report'::citext,'PO'::citext)`，得到 `3`。

## translate

按字符表逐字替换。源字符无相应目标字符时删除。

- `translate(citext, citext, text) → text`

例如 `SELECT translate('Qty'::citext,'Qty'::citext,'Q2'::text)`，得到 `Q2`。

## !~

- `citext !~ text → boolean`　忽略大小写的正则匹配取反。
- `citext !~ citext → boolean`　忽略大小写的正则匹配取反。

例如 `SELECT 'Qty'::citext !~ 'qty'::text` 得到 `f`。

## !~*

- `citext !~* text → boolean`　忽略大小写的正则匹配取反。
- `citext !~* citext → boolean`　忽略大小写的正则匹配取反。

例如 `SELECT 'Qty'::citext !~* 'qty'::text` 得到 `f`。

## !~~

- `citext !~~ text → boolean`　忽略大小写的 LIKE 匹配取反。
- `citext !~~ citext → boolean`　忽略大小写的 LIKE 匹配取反。

例如 `SELECT 'Qty'::citext !~~ 'qty'::text` 得到 `f`。

## !~~*

- `citext !~~* text → boolean`　忽略大小写的 LIKE 匹配取反。
- `citext !~~* citext → boolean`　忽略大小写的 LIKE 匹配取反。

例如 `SELECT 'Qty'::citext !~~* 'qty'::text` 得到 `f`。

## <

- `citext < citext → boolean`　小于。

例如 `SELECT 'Qty'::citext < 'Qty'::citext` 得到 `f`。

## <=

- `citext <= citext → boolean`　小于等于。

例如 `SELECT 'Qty'::citext <= 'Qty'::citext` 得到 `t`。

## <>

- `citext <> citext → boolean`　不相等。

例如 `SELECT 'Qty'::citext <> 'Qty'::citext` 得到 `f`。

## =

- `citext = citext → boolean`　相等。

例如 `SELECT 'Qty'::citext = 'Qty'::citext` 得到 `t`。

## >

- `citext > citext → boolean`　大于。

例如 `SELECT 'Qty'::citext > 'Qty'::citext` 得到 `f`。

## >=

- `citext >= citext → boolean`　大于等于。

例如 `SELECT 'Qty'::citext >= 'Qty'::citext` 得到 `t`。

## ~

- `citext ~ text → boolean`　忽略大小写的正则匹配。
- `citext ~ citext → boolean`　忽略大小写的正则匹配。

例如 `SELECT 'Qty'::citext ~ 'qty'::text` 得到 `t`。

## ~*

- `citext ~* text → boolean`　忽略大小写的正则匹配。
- `citext ~* citext → boolean`　忽略大小写的正则匹配。

例如 `SELECT 'Qty'::citext ~* 'qty'::text` 得到 `t`。

## ~<=~

- `citext ~<=~ citext → boolean`　按模式比较小于等于。

例如 `SELECT 'Qty'::citext ~<=~ 'Qty'::citext` 得到 `t`。

## ~<~

- `citext ~<~ citext → boolean`　按模式比较小于。

例如 `SELECT 'Qty'::citext ~<~ 'Qty'::citext` 得到 `f`。

## ~>=~

- `citext ~>=~ citext → boolean`　按模式比较大于等于。

例如 `SELECT 'Qty'::citext ~>=~ 'Qty'::citext` 得到 `t`。

## ~>~

- `citext ~>~ citext → boolean`　按模式比较大于。

例如 `SELECT 'Qty'::citext ~>~ 'Qty'::citext` 得到 `f`。

## ~~

- `citext ~~ text → boolean`　忽略大小写的 LIKE 匹配。
- `citext ~~ citext → boolean`　忽略大小写的 LIKE 匹配。

例如 `SELECT 'Qty'::citext ~~ 'qty'::text` 得到 `t`。

## ~~*

- `citext ~~* text → boolean`　忽略大小写的 LIKE 匹配。
- `citext ~~* citext → boolean`　忽略大小写的 LIKE 匹配。

例如 `SELECT 'Qty'::citext ~~* 'qty'::text` 得到 `t`。

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/citext.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/citext)

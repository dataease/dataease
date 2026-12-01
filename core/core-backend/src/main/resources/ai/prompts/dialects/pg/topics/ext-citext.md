# citext · 大小写无关文本

> 目标库启用了 citext，需要大小写无关文本时读。

需要在本数据库启用 citext 1.6，并可解析扩展所在模式。citext 根据数据库区域折叠大小写。与 text 混用时明确两边类型和 search_path，避免解析到区分大小写的重载。

例如 `SELECT 'Order'::citext = 'order'::citext`。结果为true。

## citext

在 citext 与普通文本间转换。

- `citext(boolean) → citext`
- `citext(character) → citext`
- `citext(inet) → citext`

例如 `SELECT citext(inet '192.0.2.4/24')`。

## max

取可排序非空值的最大、最小值。

- `max(citext) → citext`

例如 `SELECT max('Qty'::citext)`。

## min

取可排序非空值的最大、最小值。

- `min(citext) → citext`

例如 `SELECT min('Qty'::citext)`。

## regexp_match

取匹配的捕获组 text[]。前者取首个，后者返回集合并支持 g 标志。

- `regexp_match(citext, citext) → text[]`
- `regexp_match(citext, citext, text) → text[]`

例如 `SELECT regexp_match('Qty'::citext,'Qty'::citext)`。

## regexp_matches

取匹配的捕获组 text[]。前者取首个，后者返回集合并支持 g 标志。

- `regexp_matches(citext, citext) → SETOF text[]`
- `regexp_matches(citext, citext, text) → SETOF text[]`

例如 `SELECT regexp_matches('Qty'::citext,'Qty'::citext) LIMIT 1`。

## regexp_replace

用替换串改写匹配项。g 标志替换所有匹配。

- `regexp_replace(citext, citext, text) → text`
- `regexp_replace(citext, citext, text, text) → text`

例如 `SELECT regexp_replace('Qty'::citext,'Qty'::citext,'Q2'::text)`。

## regexp_split_to_array

regexp_split_to_array / regexp_split_to_table，按正则分割，分别返回数组或多行。

- `regexp_split_to_array(citext, citext) → text[]`
- `regexp_split_to_array(citext, citext, text) → text[]`

例如 `SELECT regexp_split_to_array('Qty'::citext,'Qty'::citext)`。

## regexp_split_to_table

regexp_split_to_array / regexp_split_to_table，按正则分割，分别返回数组或多行。

- `regexp_split_to_table(citext, citext) → SETOF text`
- `regexp_split_to_table(citext, citext, text) → SETOF text`

例如 `SELECT regexp_split_to_table('Qty'::citext,'Qty'::citext) LIMIT 1`。

## replace

repeat / replace / reverse，分别重复文本、替换所有字面子串、倒转字符顺序。

- `replace(citext, citext, citext) → text`

例如 `SELECT replace('Qty'::citext,'Qty'::citext,'Qty'::citext)`。

## split_part

按固定分隔符取第 n 段，负序号从右计。

- `split_part(citext, citext, integer) → text`

例如 `SELECT split_part('Qty'::citext,'Qty'::citext,2)`。

## strpos

返回子串首次出现的字符位置。未找到返回 0。两种调用的参数顺序不同。

- `strpos(citext, citext) → integer`

例如 `SELECT strpos('Qty'::citext,'Qty'::citext)`。

## translate

按字符表逐字替换。源字符无相应目标字符时删除。

- `translate(citext, citext, text) → text`

例如 `SELECT translate('Qty'::citext,'Qty'::citext,'Q2'::text)`。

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

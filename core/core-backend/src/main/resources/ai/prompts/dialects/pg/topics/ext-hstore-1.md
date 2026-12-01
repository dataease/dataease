# hstore · 文本键值对 · akeys 至 <>

> 目标库启用了 hstore，需要文本键值对时读。

需要在本数据库启用 hstore 1.8，并可解析扩展所在模式。hstore 的键为 text，值可为 NULL。exist 检验键存在，defined 还要求其值非空。-> 按键或键数组取值，@> 检查包含，|| 合并。

例如 `SELECT hstore(ARRAY['sku','qty'],ARRAY['Q2','8'])->'qty'`。结果为文本 8。

## akeys

前两者以数组返回键或值，后两者以行集返回键或值。

- `akeys(hstore) → text[]`

例如 `SELECT akeys(hstore('qty','8'))`，得到 `{qty}`。

## avals

前两者以数组返回键或值，后两者以行集返回键或值。

- `avals(hstore) → text[]`

例如 `SELECT avals(hstore('qty','8'))`，得到 `{8}`。

## defined

测试键有非空值、存在、全部存在或任一存在。按函数名区分。

- `defined(hstore, text) → boolean`

例如 `SELECT defined(hstore('qty','8'),'Q2'::text)`，得到 `false`。

## delete

产生删除目标键或键值对的新 hstore。

- `delete(hstore, hstore) → hstore`
- `delete(hstore, text) → hstore`
- `delete(hstore, text[]) → hstore`

例如 `WITH t(h) AS (VALUES ('a=>1,b=>2'::hstore)) SELECT delete(h,'a'::text),delete(h,ARRAY['a','b']),delete(h,'a=>2'::hstore) FROM t`。按单键删 a、按键数组清空、按键值删时因值不同而保留映射。

## each

每个键值对输出一行，列为 key 和 value。

- `each(hs hstore, OUT key text, OUT value text) → SETOF record`

例如 `SELECT each(hstore('qty','8')) LIMIT 1`，得到 `(qty,8)`。

## exist

测试键有非空值、存在、全部存在或任一存在。按函数名区分。

- `exist(hstore, text) → boolean`

例如 `SELECT exist(hstore('qty','8'),'Q2'::text)`，得到 `false`。

## exists_all

测试键有非空值、存在、全部存在或任一存在。按函数名区分。

- `exists_all(hstore, text[]) → boolean`

例如 `SELECT exists_all(hstore('qty','8'),ARRAY['Q2'::text])`，得到 `false`。

## exists_any

测试键有非空值、存在、全部存在或任一存在。按函数名区分。

- `exists_any(hstore, text[]) → boolean`

例如 `SELECT exists_any(hstore('qty','8'),ARRAY['Q2'::text])`，得到 `false`。

## fetchval

读取单键值、多键值数组或保留给定键的子 hstore。

- `fetchval(hstore, text) → text`

例如 `SELECT fetchval(hstore('qty','8'),'Q2'::text)`，得到 `NULL`。

## hstore

从键值、数组或行构造文本键值映射，按重载选择输入形式。

- `hstore(record) → hstore`
- `hstore(text[]) → hstore`
- `hstore(text, text) → hstore`
- `hstore(text[], text[]) → hstore`

例如 `SELECT hstore(ROW('a',1))->'f2',hstore(ARRAY['a','1'])->'a',hstore('a','1')->'a',hstore(ARRAY['a'],ARRAY['1'])->'a'`。四列均为文本 1，输入分别为复合行、交替键值数组、键值、并行键和值数组。

## hstore_to_array

将键与值平铺成一维交替数组，或生成每行一对的二维数组。

- `hstore_to_array(hstore) → text[]`

例如 `SELECT hstore_to_array(hstore('qty','8'))`，得到 `{qty,8}`。

## hstore_to_json

转成 JSON 对象。loose 重载尝试识别布尔和数值。

- `hstore_to_json(hstore) → json`

例如 `SELECT hstore_to_json(hstore('qty','8'))`，得到 `{"qty": "8"}`。

## hstore_to_json_loose

转成 JSON 对象。loose 重载尝试识别布尔和数值。

- `hstore_to_json_loose(hstore) → json`

例如 `SELECT hstore_to_json_loose(hstore('qty','8'))`，得到 `{"qty": 8}`。

## hstore_to_jsonb

转成 JSON 对象。loose 重载尝试识别布尔和数值。

- `hstore_to_jsonb(hstore) → jsonb`

例如 `SELECT hstore_to_jsonb(hstore('qty','8'))`，得到 `{"qty": "8"}`。

## hstore_to_jsonb_loose

转成 JSON 对象。loose 重载尝试识别布尔和数值。

- `hstore_to_jsonb_loose(hstore) → jsonb`

例如 `SELECT hstore_to_jsonb_loose(hstore('qty','8'))`，得到 `{"qty": 8}`。

## hstore_to_matrix

将键与值平铺成一维交替数组，或生成每行一对的二维数组。

- `hstore_to_matrix(hstore) → text[]`

例如 `SELECT hstore_to_matrix(hstore('qty','8'))`，得到 `{{qty,8}}`。

## isdefined

测试键有非空值、存在、全部存在或任一存在。按函数名区分。

- `isdefined(hstore, text) → boolean`

例如 `SELECT isdefined(hstore('qty','8'),'Q2'::text)`，得到 `false`。

## isexists

测试键有非空值、存在、全部存在或任一存在。按函数名区分。

- `isexists(hstore, text) → boolean`

例如 `SELECT isexists(hstore('qty','8'),'Q2'::text)`，得到 `false`。

## populate_record

按键名将值应用到给定复合行的字段。

- `populate_record(anyelement, hstore) → anyelement`

例如 `SELECT populate_record(NULL::pg_catalog.pg_class,hstore('relpages','8'))`。返回 relpages 为 8 的复合行。

## skeys

前两者以数组返回键或值，后两者以行集返回键或值。

- `skeys(hstore) → SETOF text`

例如 `SELECT skeys(hstore('qty','8')) LIMIT 1`，得到 `qty`。

## slice

读取单键值、多键值数组或保留给定键的子 hstore。

- `slice(hstore, text[]) → hstore`

例如 `SELECT slice(hstore('qty','8'),ARRAY['Q2'::text])`。未命中任何键，得到空 hstore。

## slice_array

读取单键值、多键值数组或保留给定键的子 hstore。

- `slice_array(hstore, text[]) → text[]`

例如 `SELECT slice_array(hstore('qty','8'),ARRAY['Q2'::text])`，得到 `{NULL}`。

## svals

前两者以数组返回键或值，后两者以行集返回键或值。

- `svals(hstore) → SETOF text`

例如 `SELECT svals(hstore('qty','8')) LIMIT 1`，得到 `8`。

## tconvert

从键值、数组或行构造文本键值映射，按重载选择输入形式。

- `tconvert(text, text) → hstore`

例如 `SELECT tconvert('Q2'::text,'Q2'::text)`，得到 `"Q2"=>"Q2"`。

## #<#

- `hstore #<# hstore → boolean`　小于。

例如 `SELECT hstore('qty','8') #<# hstore('qty','8')` 得到 `f`。

## #<=#

- `hstore #<=# hstore → boolean`　小于等于。

例如 `SELECT hstore('qty','8') #<=# hstore('qty','8')` 得到 `t`。

## #=

- `anyelement #= hstore → anyelement`　按键填充行。

例如 `SELECT (NULL::pg_catalog.pg_class #= hstore('relpages','8')).relpages` 得到 `8`。

## #>#

- `hstore #># hstore → boolean`　大于。

例如 `SELECT hstore('qty','8') #># hstore('qty','8')` 得到 `f`。

## #>=#

- `hstore #>=# hstore → boolean`　大于等于。

例如 `SELECT hstore('qty','8') #>=# hstore('qty','8')` 得到 `t`。

## %#

- `%# hstore → text[]`　转二维数组。

例如 `SELECT %# hstore('qty','8')` 得到 `{{qty,8}}`。

## %%

- `%% hstore → text[]`　转交替键值数组。

例如 `SELECT %% hstore('qty','8')` 得到 `{qty,8}`。

## -

- `hstore - text → hstore`　产生移除目标项的新值。
- `hstore - text[] → hstore`　产生移除目标项的新值。
- `hstore - hstore → hstore`　产生移除目标项的新值。

例如 `WITH t(h) AS (VALUES ('a=>1,b=>2'::hstore)) SELECT h-'a'::text,h-ARRAY['a','b'],h-'a=>2'::hstore FROM t`。分别剩下 b、为空映射、保留原映射。传 hstore 时须同时匹配键和值。

## ->

- `hstore -> text → text`　按键或键数组取值。
- `hstore -> text[] → text[]`　按键或键数组取值。

例如 `SELECT hstore('qty','8') -> 'qty'::text` 得到 `8`。

## <>

- `hstore <> hstore → boolean`　不相等。

例如 `SELECT hstore('qty','8') <> hstore('qty','8')` 得到 `f`。

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/hstore.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/hstore)

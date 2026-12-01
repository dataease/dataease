# pageinspect · GIN、GiST 与 hash

> 目标库启用 pageinspect，需要检查GIN、GiST 与 hash时读。

在已启用 pageinspect 1.12 的库中，这些函数要求超级用户权限。示例假设已授权读取相应访问方法的非空索引 demo_gin、demo_gist、demo_hash。$1 是绑定参数。读取当前索引块数可用 pg_relation_size 除以 current_setting('block_size')::bigint，在有效块号中按页头标志选择所需类型。

## gin_leafpage_items

绑定由 gin_page_opaque_info 确认为同时含 data、leaf、compressed 标志的块号。

- `gin_leafpage_items(page bytea, OUT first_tid tid, OUT nbytes smallint, OUT tids tid[]) → SETOF record`

例如 `SELECT first_tid,cardinality(tids) AS n FROM gin_leafpage_items(get_raw_page('demo_gin',$1::bigint)) LIMIT 1`。对带内容的压缩数据叶页返回一个段的首个 TID 和 TID 数。

## gin_metapage_info

只接受 GIN 元页（块 0）。

- `gin_metapage_info(page bytea, OUT pending_head bigint, OUT pending_tail bigint, OUT tail_free_size integer, OUT n_pending_pages bigint, OUT n_pending_tuples bigint, OUT n_total_pages bigint, OUT n_entry_pages bigint, OUT n_data_pages bigint, OUT n_entries bigint, OUT version integer) → record`

例如 `SELECT n_pending_pages,n_pending_tuples FROM gin_metapage_info(get_raw_page('demo_gin',0))`。待处理列表的页数与元组数，空列表为 (0,0)。

## gin_page_opaque_info

返回页标志、右兄弟块和该页的最大偏移。

- `gin_page_opaque_info(page bytea, OUT rightlink bigint, OUT maxoff integer, OUT flags text[]) → record`

例如 `SELECT flags FROM gin_page_opaque_info(get_raw_page('demo_gin',0))`。{meta}。

## gist_page_items

传原始页与所属 GiST 索引，以索引定义解释键。

- `gist_page_items(page bytea, index_oid regclass, OUT itemoffset smallint, OUT ctid tid, OUT itemlen smallint, OUT dead boolean, OUT keys text) → SETOF record`

例如 `SELECT itemoffset,keys FROM gist_page_items(get_raw_page('demo_gist',0),'demo_gist') LIMIT 1`。已填充的根页返回一个项的位置及可读键值。

## gist_page_items_bytea

检查 GiST 原始键时无需关系名。

- `gist_page_items_bytea(page bytea, OUT itemoffset smallint, OUT ctid tid, OUT itemlen smallint, OUT dead boolean, OUT key_data bytea) → SETOF record`

例如 `SELECT itemoffset,octet_length(key_data) FROM gist_page_items_bytea(get_raw_page('demo_gist',0)) LIMIT 1`。返回一个索引项位置及原始字节长度。

## gist_page_opaque_info

读取 GiST 页尾的访问方法信息。

- `gist_page_opaque_info(page bytea, OUT lsn pg_lsn, OUT nsn pg_lsn, OUT rightlink bigint, OUT flags text[]) → record`

例如 `SELECT flags,rightlink FROM gist_page_opaque_info(get_raw_page('demo_gist',0))`。返回根页标志和右兄弟块号，无右兄弟时为无效块号 4294967295。

## hash_bitmap_info

绑定由 hash_page_type 确认为 overflow 的块号。普通桶页和位图页不能作为这一参数。

- `hash_bitmap_info(index_oid regclass, blkno bigint, OUT bitmapblkno bigint, OUT bitmapbit integer, OUT bitstatus boolean) → SETOF record`

例如 `SELECT bitmapblkno,bitmapbit,bitstatus FROM hash_bitmap_info('demo_hash',$1::bigint)`。使用中的溢出页返回所属位图块、位偏移和 true。

## hash_metapage_info

读取 hash 索引元页的配置与统计。

- `hash_metapage_info(page bytea, OUT magic bigint, OUT version bigint, OUT ntuples float8, OUT ffactor integer, OUT bsize integer, OUT bmsize integer, OUT bmshift integer, OUT maxbucket bigint, OUT highmask bigint, OUT lowmask bigint, OUT ovflpoint bigint, OUT firstfree bigint, OUT nmaps bigint, OUT procid oid, OUT spares bigint[], OUT mapp bigint[]) → record`

例如 `SELECT maxbucket,ntuples FROM hash_metapage_info(get_raw_page('demo_hash',0))`。最大桶编号及元页记录的索引元组数量。

## hash_page_items

逐项读取 bucket 或 overflow 页。ctid 指向堆元组。

- `hash_page_items(page bytea, OUT itemoffset integer, OUT ctid tid, OUT data bigint) → SETOF record`

例如 `SELECT itemoffset,ctid FROM hash_page_items(get_raw_page('demo_hash',1)) LIMIT 1`。非空桶返回一行，空桶返回零行。

## hash_page_stats

汇总 hash 桶页或溢出页。

- `hash_page_stats(page bytea, OUT live_items integer, OUT dead_items integer, OUT page_size integer, OUT free_size integer, OUT hasho_prevblkno bigint, OUT hasho_nextblkno bigint, OUT hasho_bucket bigint, OUT hasho_flag integer, OUT hasho_page_id integer) → record`

例如 `SELECT hasho_bucket,live_items FROM hash_page_stats(get_raw_page('demo_hash',1))`。该页所属桶编号和有效索引项数。

## hash_page_type

区分元页、桶页、位图页、溢出页和未使用页。

- `hash_page_type(page bytea) → text`

例如 `SELECT hash_page_type(get_raw_page('demo_hash',0)),hash_page_type(get_raw_page('demo_hash',1))`。(metapage,bucket)。

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/pageinspect.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/pageinspect)

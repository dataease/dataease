# pageinspect · 物理页检查 · brin_metapage_info 至 hash_page_items

> 目标库启用了 pageinspect，需要物理页检查时读。

需要在本数据库启用 pageinspect 1.12，并可解析扩展所在模式。按表、访问方法、页号解释物理页，需要高权限。只针对明确授权的管理员诊断，数据布局随版本而异。

例如 `SELECT pagesize FROM page_header(get_raw_page('pg_catalog.pg_class',0))`。结果为当前构建的页面大小。

## brin_metapage_info

BRIN的页级诊断。按签名传入适当类型的原始页或关系及页号，返回对应页项或统计。

- `brin_metapage_info(page bytea, OUT magic text, OUT version integer, OUT pagesperrange integer, OUT lastrevmappage bigint) → record`

## brin_page_items

BRIN的页级诊断。按签名传入适当类型的原始页或关系及页号，返回对应页项或统计。

- `brin_page_items(page bytea, index_oid regclass, OUT itemoffset integer, OUT blknum bigint, OUT attnum integer, OUT allnulls boolean, OUT hasnulls boolean, OUT placeholder boolean, OUT empty boolean, OUT value text) → SETOF record`

## brin_page_type

BRIN的页级诊断。按签名传入适当类型的原始页或关系及页号，返回对应页项或统计。

- `brin_page_type(page bytea) → text`

## brin_revmap_data

BRIN的页级诊断。按签名传入适当类型的原始页或关系及页号，返回对应页项或统计。

- `brin_revmap_data(page bytea, OUT pages tid) → SETOF tid`

## bt_metap

B-tree的页级诊断。按签名传入适当类型的原始页或关系及页号，返回对应页项或统计。

- `bt_metap(relname text, OUT magic integer, OUT version integer, OUT root bigint, OUT level bigint, OUT fastroot bigint, OUT fastlevel bigint, OUT last_cleanup_num_delpages bigint, OUT last_cleanup_num_tuples float8, OUT allequalimage boolean) → record`

## bt_multi_page_stats

B-tree的页级诊断。按签名传入适当类型的原始页或关系及页号，返回对应页项或统计。

- `bt_multi_page_stats(relname text, blkno bigint, blk_count bigint, OUT blkno bigint, OUT type "char", OUT live_items integer, OUT dead_items integer, OUT avg_item_size integer, OUT page_size integer, OUT free_size integer, OUT btpo_prev bigint, OUT btpo_next bigint, OUT btpo_level bigint, OUT btpo_flags integer) → SETOF record`

## bt_page_items

B-tree的页级诊断。按签名传入适当类型的原始页或关系及页号，返回对应页项或统计。

- `bt_page_items(page bytea, OUT itemoffset smallint, OUT ctid tid, OUT itemlen smallint, OUT nulls boolean, OUT vars boolean, OUT data text, OUT dead boolean, OUT htid tid, OUT tids tid[]) → SETOF record`
- `bt_page_items(relname text, blkno bigint, OUT itemoffset smallint, OUT ctid tid, OUT itemlen smallint, OUT nulls boolean, OUT vars boolean, OUT data text, OUT dead boolean, OUT htid tid, OUT tids tid[]) → SETOF record`

## bt_page_stats

B-tree的页级诊断。按签名传入适当类型的原始页或关系及页号，返回对应页项或统计。

- `bt_page_stats(relname text, blkno bigint, OUT blkno bigint, OUT type "char", OUT live_items integer, OUT dead_items integer, OUT avg_item_size integer, OUT page_size integer, OUT free_size integer, OUT btpo_prev bigint, OUT btpo_next bigint, OUT btpo_level bigint, OUT btpo_flags integer) → record`

## fsm_page_contents

空闲空间映射的页级诊断。按签名传入适当类型的原始页或关系及页号，返回对应页项或统计。

- `fsm_page_contents(page bytea) → text`

## get_raw_page

取原始页、解析页头或计算指定块号的页校验值。

- `get_raw_page(text, bigint) → bytea`
- `get_raw_page(text, text, bigint) → bytea`

## gin_leafpage_items

GIN的页级诊断。按签名传入适当类型的原始页或关系及页号，返回对应页项或统计。

- `gin_leafpage_items(page bytea, OUT first_tid tid, OUT nbytes smallint, OUT tids tid[]) → SETOF record`

## gin_metapage_info

GIN的页级诊断。按签名传入适当类型的原始页或关系及页号，返回对应页项或统计。

- `gin_metapage_info(page bytea, OUT pending_head bigint, OUT pending_tail bigint, OUT tail_free_size integer, OUT n_pending_pages bigint, OUT n_pending_tuples bigint, OUT n_total_pages bigint, OUT n_entry_pages bigint, OUT n_data_pages bigint, OUT n_entries bigint, OUT version integer) → record`

## gin_page_opaque_info

GIN的页级诊断。按签名传入适当类型的原始页或关系及页号，返回对应页项或统计。

- `gin_page_opaque_info(page bytea, OUT rightlink bigint, OUT maxoff integer, OUT flags text[]) → record`

## gist_page_items

GiST的页级诊断。按签名传入适当类型的原始页或关系及页号，返回对应页项或统计。

- `gist_page_items(page bytea, index_oid regclass, OUT itemoffset smallint, OUT ctid tid, OUT itemlen smallint, OUT dead boolean, OUT keys text) → SETOF record`

## gist_page_items_bytea

GiST的页级诊断。按签名传入适当类型的原始页或关系及页号，返回对应页项或统计。

- `gist_page_items_bytea(page bytea, OUT itemoffset smallint, OUT ctid tid, OUT itemlen smallint, OUT dead boolean, OUT key_data bytea) → SETOF record`

## gist_page_opaque_info

GiST的页级诊断。按签名传入适当类型的原始页或关系及页号，返回对应页项或统计。

- `gist_page_opaque_info(page bytea, OUT lsn pg_lsn, OUT nsn pg_lsn, OUT rightlink bigint, OUT flags text[]) → record`

## hash_bitmap_info

哈希索引的页级诊断。按签名传入适当类型的原始页或关系及页号，返回对应页项或统计。

- `hash_bitmap_info(index_oid regclass, blkno bigint, OUT bitmapblkno bigint, OUT bitmapbit integer, OUT bitstatus boolean) → SETOF record`

## hash_metapage_info

哈希索引的页级诊断。按签名传入适当类型的原始页或关系及页号，返回对应页项或统计。

- `hash_metapage_info(page bytea, OUT magic bigint, OUT version bigint, OUT ntuples float8, OUT ffactor integer, OUT bsize integer, OUT bmsize integer, OUT bmshift integer, OUT maxbucket bigint, OUT highmask bigint, OUT lowmask bigint, OUT ovflpoint bigint, OUT firstfree bigint, OUT nmaps bigint, OUT procid oid, OUT spares bigint[], OUT mapp bigint[]) → record`

## hash_page_items

哈希索引的页级诊断。按签名传入适当类型的原始页或关系及页号，返回对应页项或统计。

- `hash_page_items(page bytea, OUT itemoffset integer, OUT ctid tid, OUT data bigint) → SETOF record`

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/pageinspect.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/pageinspect)

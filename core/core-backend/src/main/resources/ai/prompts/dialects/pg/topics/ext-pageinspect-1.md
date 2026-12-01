# pageinspect · BRIN 与 B-tree

> 目标库启用 pageinspect，需要检查BRIN 与 B-tree时读。

在已启用 pageinspect 1.12 的库中，这些函数要求超级用户权限。示例假设已授权读取 BRIN 索引 demo_brin 和至少含两个数据页的 B-tree 索引 demo_bt。BRIN 示例使用首次构建后常见的 0 号元页、1 号 revmap 页和 2 号 regular 页，先用 brin_page_type 确认实际页型。

## brin_metapage_info

BRIN 第 0 块是元页。

- `brin_metapage_info(page bytea, OUT magic text, OUT version integer, OUT pagesperrange integer, OUT lastrevmappage bigint) → record`

例如 `SELECT pagesperrange FROM brin_metapage_info(get_raw_page('demo_brin',0))`。每个汇总范围的堆页数，默认 128。

## brin_page_items

第二参数须是该页所属的 BRIN 索引，供函数解析操作符类存储的值。

- `brin_page_items(page bytea, index_oid regclass, OUT itemoffset integer, OUT blknum bigint, OUT attnum integer, OUT allnulls boolean, OUT hasnulls boolean, OUT placeholder boolean, OUT empty boolean, OUT value text) → SETOF record`

例如 `SELECT attnum,value FROM brin_page_items(get_raw_page('demo_brin',2),'demo_brin') WHERE attnum=1 LIMIT 1`。在 2 号块为已汇总的 regular 页时，返回首个索引列的范围摘要。

## brin_page_type

根据原始页区分 meta、revmap 和 regular。

- `brin_page_type(page bytea) → text`

例如 `SELECT brin_page_type(get_raw_page('demo_brin',0)),brin_page_type(get_raw_page('demo_brin',1))`。(meta,revmap)。

## brin_revmap_data

在 revmap 页中逐项读取指向摘要的指针。

- `brin_revmap_data(page bytea, OUT pages tid) → SETOF tid`

例如 `SELECT pages FROM brin_revmap_data(get_raw_page('demo_brin',1)) LIMIT 1`。第一个范围对应的摘要 TID，未使用条目为 (0,0)。

## bt_metap

以 B-tree 索引名读取元页。

- `bt_metap(relname text, OUT magic integer, OUT version integer, OUT root bigint, OUT level bigint, OUT fastroot bigint, OUT fastlevel bigint, OUT last_cleanup_num_delpages bigint, OUT last_cleanup_num_tuples float8, OUT allequalimage boolean) → record`

例如 `SELECT root,level FROM bt_metap('demo_bt')`。根页号和根页层级，0 层表示叶页。

## bt_multi_page_stats

第二参数为起始非元页块号，第三参数为页数，负数表示扫描到末尾。

- `bt_multi_page_stats(relname text, blkno bigint, blk_count bigint, OUT blkno bigint, OUT type "char", OUT live_items integer, OUT dead_items integer, OUT avg_item_size integer, OUT page_size integer, OUT free_size integer, OUT btpo_prev bigint, OUT btpo_next bigint, OUT btpo_level bigint, OUT btpo_flags integer) → SETOF record`

例如 `SELECT blkno,type FROM bt_multi_page_stats('demo_bt',1,2) ORDER BY blkno`。至少有两个数据页时返回块 1、2 的页类型。

## bt_page_items

按索引名和块号或原始 B-tree 页读取索引项。

- `bt_page_items(page bytea, OUT itemoffset smallint, OUT ctid tid, OUT itemlen smallint, OUT nulls boolean, OUT vars boolean, OUT data text, OUT dead boolean, OUT htid tid, OUT tids tid[]) → SETOF record`
- `bt_page_items(relname text, blkno bigint, OUT itemoffset smallint, OUT ctid tid, OUT itemlen smallint, OUT nulls boolean, OUT vars boolean, OUT data text, OUT dead boolean, OUT htid tid, OUT tids tid[]) → SETOF record`

例如 `SELECT itemoffset FROM bt_page_items('demo_bt',1) ORDER BY itemoffset LIMIT 1`。非空页上为 1。已读取原始页时可调用 bt_page_items(get_raw_page('demo_bt',1))。

## bt_page_stats

读取单个非元页的计数、层级与剩余空间。

- `bt_page_stats(relname text, blkno bigint, OUT blkno bigint, OUT type "char", OUT live_items integer, OUT dead_items integer, OUT avg_item_size integer, OUT page_size integer, OUT free_size integer, OUT btpo_prev bigint, OUT btpo_next bigint, OUT btpo_level bigint, OUT btpo_flags integer) → record`

例如 `SELECT blkno,live_items FROM bt_page_stats('demo_bt',1)`。块 1 及其有效索引项数。

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/pageinspect.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/pageinspect)

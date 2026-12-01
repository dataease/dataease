# pageinspect · 物理页检查 · hash_page_stats 至 tuple_data_split

> 目标库启用了 pageinspect，需要物理页检查时读。

需要在本数据库启用 pageinspect 1.12，并可解析扩展所在模式。按表、访问方法、页号解释物理页，需要高权限。只针对明确授权的管理员诊断，数据布局随版本而异。

例如 `SELECT pagesize FROM page_header(get_raw_page('pg_catalog.pg_class',0))`。结果为当前构建的页面大小。

## hash_page_stats

哈希索引的页级诊断。按签名传入适当类型的原始页或关系及页号，返回对应页项或统计。

- `hash_page_stats(page bytea, OUT live_items integer, OUT dead_items integer, OUT page_size integer, OUT free_size integer, OUT hasho_prevblkno bigint, OUT hasho_nextblkno bigint, OUT hasho_bucket bigint, OUT hasho_flag integer, OUT hasho_page_id integer) → record`

## hash_page_type

哈希索引的页级诊断。按签名传入适当类型的原始页或关系及页号，返回对应页项或统计。

- `hash_page_type(page bytea) → text`

## heap_page_item_attrs

堆表的页级诊断。按签名传入适当类型的原始页或关系及页号，返回对应页项或统计。

- `heap_page_item_attrs(page bytea, rel_oid regclass, do_detoast boolean, OUT lp smallint, OUT lp_off smallint, OUT lp_flags smallint, OUT lp_len smallint, OUT t_xmin xid, OUT t_xmax xid, OUT t_field3 integer, OUT t_ctid tid, OUT t_infomask2 integer, OUT t_infomask integer, OUT t_hoff smallint, OUT t_bits text, OUT t_oid oid, OUT t_attrs bytea[]) → SETOF record`
- `heap_page_item_attrs(page bytea, rel_oid regclass, OUT lp smallint, OUT lp_off smallint, OUT lp_flags smallint, OUT lp_len smallint, OUT t_xmin xid, OUT t_xmax xid, OUT t_field3 integer, OUT t_ctid tid, OUT t_infomask2 integer, OUT t_infomask integer, OUT t_hoff smallint, OUT t_bits text, OUT t_oid oid, OUT t_attrs bytea[]) → SETOF record`

## heap_page_items

堆表的页级诊断。按签名传入适当类型的原始页或关系及页号，返回对应页项或统计。

- `heap_page_items(page bytea, OUT lp smallint, OUT lp_off smallint, OUT lp_flags smallint, OUT lp_len smallint, OUT t_xmin xid, OUT t_xmax xid, OUT t_field3 integer, OUT t_ctid tid, OUT t_infomask2 integer, OUT t_infomask integer, OUT t_hoff smallint, OUT t_bits text, OUT t_oid oid, OUT t_data bytea) → SETOF record`

## heap_tuple_infomask_flags

堆表的页级诊断。按签名传入适当类型的原始页或关系及页号，返回对应页项或统计。

- `heap_tuple_infomask_flags(t_infomask integer, t_infomask2 integer, OUT raw_flags text[], OUT combined_flags text[]) → record`

## page_checksum

取原始页、解析页头或计算指定块号的页校验值。

- `page_checksum(page bytea, blkno bigint) → smallint`

## page_header

取原始页、解析页头或计算指定块号的页校验值。

- `page_header(page bytea, OUT lsn pg_lsn, OUT checksum smallint, OUT flags smallint, OUT lower integer, OUT upper integer, OUT special integer, OUT pagesize integer, OUT version smallint, OUT prune_xid xid) → record`

## tuple_data_split

堆元组的页级诊断。按签名传入适当类型的原始页或关系及页号，返回对应页项或统计。

- `tuple_data_split(rel_oid oid, t_data bytea, t_infomask integer, t_infomask2 integer, t_bits text) → bytea[]`
- `tuple_data_split(rel_oid oid, t_data bytea, t_infomask integer, t_infomask2 integer, t_bits text, do_detoast boolean) → bytea[]`

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/pageinspect.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/pageinspect)

# pageinspect · 堆页、页头与空闲空间

> 目标库启用 pageinspect，需要检查堆页、页头与空闲空间时读。

在已启用 pageinspect 1.12 的库中，这些函数要求超级用户权限。示例读取非空堆表 demo_heap 的第 0 块。涉及 fsm 的调用要求表已分配空闲空间映射分支。

## fsm_page_contents

读取已有空闲空间映射分支的页，输出非零节点及 next slot。

- `fsm_page_contents(page bytea) → text`

例如 `SELECT length(fsm_page_contents(get_raw_page('demo_heap','fsm',0)))>0`。已分配 FSM 且记录了空间时为 true。

## get_raw_page

块号从 0 开始。三参形式可选 main、fsm、vm、init 等已分配的分支。

- `get_raw_page(text, bigint) → bytea`
- `get_raw_page(text, text, bigint) → bytea`

例如 `SELECT octet_length(get_raw_page('demo_heap',0))=octet_length(get_raw_page('demo_heap','main',0))`，得到 `true`，两参形式默认读取 main 分支。

## heap_page_item_attrs

需传原表才能按物理布局拆列。true 会解引用外部存储值。

- `heap_page_item_attrs(page bytea, rel_oid regclass, do_detoast boolean, OUT lp smallint, OUT lp_off smallint, OUT lp_flags smallint, OUT lp_len smallint, OUT t_xmin xid, OUT t_xmax xid, OUT t_field3 integer, OUT t_ctid tid, OUT t_infomask2 integer, OUT t_infomask integer, OUT t_hoff smallint, OUT t_bits text, OUT t_oid oid, OUT t_attrs bytea[]) → SETOF record`
- `heap_page_item_attrs(page bytea, rel_oid regclass, OUT lp smallint, OUT lp_off smallint, OUT lp_flags smallint, OUT lp_len smallint, OUT t_xmin xid, OUT t_xmax xid, OUT t_field3 integer, OUT t_ctid tid, OUT t_infomask2 integer, OUT t_infomask integer, OUT t_hoff smallint, OUT t_bits text, OUT t_oid oid, OUT t_attrs bytea[]) → SETOF record`

例如 `SELECT lp,cardinality(t_attrs) FROM heap_page_item_attrs(get_raw_page('demo_heap',0),'demo_heap',false) WHERE lp_flags=1 LIMIT 1`。普通元组的行指针编号及属性数。省略第三参数也保留 TOAST 指针。

## heap_page_items

读取堆页的全部行指针与元组头，包含对当前快照不可见的项。

- `heap_page_items(page bytea, OUT lp smallint, OUT lp_off smallint, OUT lp_flags smallint, OUT lp_len smallint, OUT t_xmin xid, OUT t_xmax xid, OUT t_field3 integer, OUT t_ctid tid, OUT t_infomask2 integer, OUT t_infomask integer, OUT t_hoff smallint, OUT t_bits text, OUT t_oid oid, OUT t_data bytea) → SETOF record`

例如 `SELECT lp,lp_flags,lp_len FROM heap_page_items(get_raw_page('demo_heap',0)) ORDER BY lp LIMIT 1`。非空页返回首个行指针、状态和元组字节数。

## heap_tuple_infomask_flags

必须传入同一条元组的两个掩码，输出独立标志和组合标志。

- `heap_tuple_infomask_flags(t_infomask integer, t_infomask2 integer, OUT raw_flags text[], OUT combined_flags text[]) → record`

例如 `SELECT f.raw_flags FROM heap_page_items(get_raw_page('demo_heap',0)) h CROSS JOIN LATERAL heap_tuple_infomask_flags(h.t_infomask,h.t_infomask2) f WHERE h.lp_flags=1 LIMIT 1`。返回一条普通元组头的标志名数组。

## page_checksum

第二参数必须是该原始页的真实块号。

- `page_checksum(page bytea, blkno bigint) → smallint`

例如 `SELECT page_checksum(get_raw_page('demo_heap',0),0)`。块 0 的计算校验值（smallint）。保存值见 page_header 的 checksum，核对保存值需启用数据校验。

## page_header

解析页头，输出页大小、布局版本和已保存的校验值。

- `page_header(page bytea, OUT lsn pg_lsn, OUT checksum smallint, OUT flags smallint, OUT lower integer, OUT upper integer, OUT special integer, OUT pagesize integer, OUT version smallint, OUT prune_xid xid) → record`

例如 `SELECT pagesize,version FROM page_header(get_raw_page('demo_heap',0))`。常规 8 KiB 构建为 (8192,4)。

## tuple_data_split

原表 OID、元组数据、两个掩码与 NULL 位图须匹配。可选末参 true 解引用 TOAST，默认 false。

- `tuple_data_split(rel_oid oid, t_data bytea, t_infomask integer, t_infomask2 integer, t_bits text) → bytea[]`
- `tuple_data_split(rel_oid oid, t_data bytea, t_infomask integer, t_infomask2 integer, t_bits text, do_detoast boolean) → bytea[]`

例如 `SELECT cardinality(tuple_data_split('demo_heap'::regclass,h.t_data,h.t_infomask,h.t_infomask2,h.t_bits,false)) FROM heap_page_items(get_raw_page('demo_heap',0)) h WHERE h.lp_flags=1 LIMIT 1`。返回该普通元组包含的属性数。

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/pageinspect.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/pageinspect)

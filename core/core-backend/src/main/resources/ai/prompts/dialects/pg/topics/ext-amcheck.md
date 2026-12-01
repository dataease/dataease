# amcheck · 关系与索引一致性诊断

> 目标库启用了 amcheck，需要关系与索引一致性诊断时读。

需要在本数据库启用 amcheck 1.4，并可解析扩展所在模式。需要指定关系的适当权限。可能长时间扫描并加锁。仅用于管理员请求的完整性检查。普通业务汇总不需读取物理结构。

例如 `SELECT * FROM verify_heapam('pg_catalog.pg_class'::regclass) LIMIT 1`。结果为返回检测到的问题。健康堆表是空集。

## bt_index_check

示例以现有唯一 B-tree 索引 demo_bt 为输入。heapallindexed 检查应建索引的堆元组，checkunique 检查重复键可见性。省略的布尔参数均为 false。

- `bt_index_check(index regclass) → void`
- `bt_index_check(index regclass, heapallindexed boolean) → void`
- `bt_index_check(index regclass, heapallindexed boolean, checkunique boolean) → void`

例如 `SELECT bt_index_check('demo_bt'::regclass,true,true)`。正常完成返回 void，违反检查条件会报错。

## bt_index_parent_check

检查父子链接。额外开关依次为核对堆覆盖、从根重新定位叶项、核对唯一性。省略的开关均为 false。

- `bt_index_parent_check(index regclass) → void`
- `bt_index_parent_check(index regclass, heapallindexed boolean) → void`
- `bt_index_parent_check(index regclass, heapallindexed boolean, rootdescend boolean) → void`
- `bt_index_parent_check(index regclass, heapallindexed boolean, rootdescend boolean, checkunique boolean) → void`

例如 `SELECT bt_index_parent_check('demo_bt'::regclass,true,true,true)`。结构正常返回 void。检查期间持有的锁会阻塞并发写入。

## verify_heapam

起止块均包含在范围内。可在出现问题的块后停止、检查关联 TOAST，或用 skip 跳过 all-visible、all-frozen 页。

- `verify_heapam(relation regclass, on_error_stop boolean DEFAULT false, check_toast boolean DEFAULT false, skip text DEFAULT 'none'::text, startblock bigint DEFAULT NULL::bigint, endblock bigint DEFAULT NULL::bigint, OUT blkno bigint, OUT offnum integer, OUT attnum integer, OUT msg text) → SETOF record`

例如 `SELECT blkno,offnum,msg FROM verify_heapam('demo_heap',on_error_stop=>true,startblock=>0,endblock=>0)`。健康堆表第 0 块返回零行。

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/amcheck.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/amcheck)

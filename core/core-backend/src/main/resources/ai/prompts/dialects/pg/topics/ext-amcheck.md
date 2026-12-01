# amcheck · 关系与索引一致性诊断

> 目标库启用了 amcheck，需要关系与索引一致性诊断时读。

需要在本数据库启用 amcheck 1.4，并可解析扩展所在模式。需要指定关系的适当权限。可能长时间扫描并加锁。仅用于管理员请求的完整性检查。普通业务汇总不需读取物理结构。

例如 `SELECT * FROM verify_heapam('pg_catalog.pg_class'::regclass) LIMIT 1`。结果为返回检测到的问题。健康堆表是空集。

## bt_index_check

检查 B-tree 基本结构、额外的父子一致性或堆表页，权限与锁开销按检查深度而异。

- `bt_index_check(index regclass) → void`
- `bt_index_check(index regclass, heapallindexed boolean) → void`
- `bt_index_check(index regclass, heapallindexed boolean, checkunique boolean) → void`

## bt_index_parent_check

检查 B-tree 基本结构、额外的父子一致性或堆表页，权限与锁开销按检查深度而异。

- `bt_index_parent_check(index regclass) → void`
- `bt_index_parent_check(index regclass, heapallindexed boolean) → void`
- `bt_index_parent_check(index regclass, heapallindexed boolean, rootdescend boolean) → void`
- `bt_index_parent_check(index regclass, heapallindexed boolean, rootdescend boolean, checkunique boolean) → void`

## verify_heapam

检查 B-tree 基本结构、额外的父子一致性或堆表页，权限与锁开销按检查深度而异。

- `verify_heapam(relation regclass, on_error_stop boolean DEFAULT false, check_toast boolean DEFAULT false, skip text DEFAULT 'none'::text, startblock bigint DEFAULT NULL::bigint, endblock bigint DEFAULT NULL::bigint, OUT blkno bigint, OUT offnum integer, OUT attnum integer, OUT msg text) → SETOF record`

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/amcheck.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/amcheck)

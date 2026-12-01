# lo · 大对象 OID 转换

> 目标库启用了 lo，需要大对象 OID 转换时读。

需要在本数据库启用 lo 1.1，并可解析扩展所在模式。lo_oid 提取引用的大对象 OID。lo_manage 是触发器回调。读取大对象须有相应访问权。

例如 `SELECT lo_oid(7::lo)`。结果为OID 7。

## lo_oid

从大对象引用类型取出 OID 数值。

- `lo_oid(lo) → oid`

例如 `SELECT lo_oid(7::lo)`，得到 `7`。

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/lo.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/lo)

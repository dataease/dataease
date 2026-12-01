# pgrowlocks · 行级锁诊断

> 目标库启用了 pgrowlocks，需要行级锁诊断时读。

需要在本数据库启用 pgrowlocks 1.2，并可解析扩展所在模式。扫描指定关系读取锁持有者信息，可能耗时且结果会随并发状态变化。

例如 `SELECT * FROM pgrowlocks('pg_catalog.pg_class') LIMIT 1`。结果为有锁时返回行标识与锁模式。

## pgrowlocks

列出目标表已锁定的元组及事务、锁模式和持有进程。

- `pgrowlocks(relname text, OUT locked_row tid, OUT locker xid, OUT multi boolean, OUT xids xid[], OUT modes text[], OUT pids integer[]) → SETOF record`

例如 `SELECT * FROM pgrowlocks('pg_catalog.pg_class') LIMIT 1`。没有被锁定的行时返回零行。

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/pgrowlocks.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/pgrowlocks)

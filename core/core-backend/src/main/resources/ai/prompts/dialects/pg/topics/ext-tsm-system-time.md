# tsm_system_time · 按时间预算抽样

> 目标库启用了 tsm_system_time，需要按时间预算抽样时读。

需要在本数据库启用 tsm_system_time 1.0，并可解析扩展所在模式。在 FROM 中使用 SYSTEM_TIME(ms)，时间预算控制读取而非返回行数，不支持 REPEATABLE。

例如 `SELECT * FROM pg_catalog.pg_class TABLESAMPLE SYSTEM_TIME(1)`。结果为在给定时间预算内抽到的行。

SQL 用法由上述查询示例展示。

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/tsm-system-time.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/tsm_system_time)
